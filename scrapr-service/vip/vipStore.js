const fs = require('fs');
const os = require('os');
const path = require('path');
const crypto = require('crypto');

const TX_STATUS = {
  PENDING: 'PENDING',
  WAITING_VERIFICATION: 'WAITING_VERIFICATION',
  PAID: 'PAID',
  REJECTED: 'REJECTED',
  EXPIRED: 'EXPIRED',
  REFUNDED: 'REFUNDED'
};

const PAYMENT_METHODS = {
  BCA_TRANSFER: 'BCA_TRANSFER',
  QRIS_STATIC: 'QRIS_STATIC',
  QRIS_GATEWAY: 'QRIS_GATEWAY'
};

const REAL_VIP_BENEFITS = [
  'Ekspor Video Poster Live 1080p MP4 & Hapus Background Otomatis',
  'Format Kartu Poster Live Lengkap (Semi-3D, Neon, Vinyl, Minimal)',
  'Background Poster Custom & Lagu Custom per Bagian',
  'Tema Warna Aplikasi Custom'
];

const DEFAULT_PACKAGES = [
  {
    id: 'vip_30',
    name: 'VIP 30 Hari',
    durationDays: 30,
    isLifetime: false,
    price: 5000,
    active: true,
    badge: 'Hemat',
    benefits: REAL_VIP_BENEFITS
  },
  {
    id: 'vip_90',
    name: 'VIP 90 Hari',
    durationDays: 90,
    isLifetime: false,
    price: 15000,
    active: true,
    badge: 'Populer',
    benefits: REAL_VIP_BENEFITS
  },
  {
    id: 'vip_180',
    name: 'VIP 180 Hari',
    durationDays: 180,
    isLifetime: false,
    price: 30000,
    active: true,
    badge: '6 Bulan',
    benefits: REAL_VIP_BENEFITS
  },
  {
    id: 'vip_lifetime',
    name: 'VIP Selamanya',
    durationDays: 0,
    isLifetime: true,
    price: 35000,
    active: true,
    badge: 'Terbaik',
    benefits: REAL_VIP_BENEFITS
  }
];

function hashToken(token) {
  return crypto.createHash('sha256').update(String(token)).digest('hex');
}

class VipStore {
  constructor(dbPath = process.env.VERCEL
    ? path.join(os.tmpdir(), 'zellora-vip-db.json')
    : path.join(__dirname, '..', 'data', 'vip-db.json')) {
    this.dbPath = dbPath;
    this.state = this._loadOrInit();
  }

  _loadOrInit() {
    const dir = path.dirname(this.dbPath);
    if (!fs.existsSync(dir)) {
      fs.mkdirSync(dir, { recursive: true });
    }
    if (fs.existsSync(this.dbPath)) {
      try {
        const raw = fs.readFileSync(this.dbPath, 'utf8');
        const parsed = JSON.parse(raw);
        return {
          users: parsed.users || {},
          packages: Array.isArray(parsed.packages) && parsed.packages.length ? parsed.packages : DEFAULT_PACKAGES,
          transactions: parsed.transactions || {},
          statusLogs: parsed.statusLogs || [],
          processedWebhookKeys: parsed.processedWebhookKeys || {}
        };
      } catch (_) {
        // Fall back to fresh DB if corrupted
      }
    }
    const fresh = {
      users: {},
      packages: DEFAULT_PACKAGES,
      transactions: {},
      statusLogs: [],
      processedWebhookKeys: {}
    };
    this._persist(fresh);
    return fresh;
  }

  _persist(targetState = this.state) {
    const tmpPath = `${this.dbPath}.tmp`;
    fs.writeFileSync(tmpPath, JSON.stringify(targetState, null, 2), 'utf8');
    fs.renameSync(tmpPath, this.dbPath);
  }

  getPaymentConfig() {
    const gatewayEnabled = process.env.PAYMENT_GATEWAY_ENABLED === 'true';
    const bcaNumber = (process.env.BCA_ACCOUNT_NUMBER || '0462086910').trim();
    const bcaName = (process.env.BCA_ACCOUNT_NAME || 'Zellora Official').trim();
    const qrisMerchant = (process.env.QRIS_MERCHANT_NAME || 'Zellora Official').trim();

    return {
      bca: {
        bankName: 'BCA',
        accountNumber: bcaNumber,
        accountName: bcaName,
        configured: Boolean(bcaNumber)
      },
      qris: {
        mode: gatewayEnabled ? 'DYNAMIC_GATEWAY' : 'STATIC_ADMIN_VERIFIED',
        merchantName: qrisMerchant,
        autoVerifySupported: gatewayEnabled
      }
    };
  }

  createOrResumeSession({ existingToken, displayName }) {
    const now = Date.now();
    if (existingToken) {
      const tokenHash = hashToken(existingToken);
      const found = Object.values(this.state.users).find(u => u.authTokenHash === tokenHash);
      if (found) {
        if (displayName && displayName.trim()) {
          found.displayName = displayName.trim().slice(0, 60);
          found.updatedAt = now;
          this._persist();
        }
        return { user: found, token: existingToken };
      }
    }

    const userId = `usr_${crypto.randomBytes(8).toString('hex')}`;
    const token = crypto.randomBytes(24).toString('hex');
    const user = {
      userId,
      displayName: (displayName && displayName.trim()) ? displayName.trim().slice(0, 60) : 'Pendengar Zellora',
      authTokenHash: hashToken(token),
      vipStartedAt: null,
      vipExpiresAt: null,
      isLifetime: false,
      createdAt: now,
      updatedAt: now
    };
    this.state.users[userId] = user;
    this._persist();
    return { user, token };
  }

  authenticateToken(token) {
    if (!token || typeof token !== 'string') return null;
    const tokenHash = hashToken(token.trim());
    return Object.values(this.state.users).find(u => u.authTokenHash === tokenHash) || null;
  }

  getUserVipStatus(userId, now = Date.now()) {
    const user = this.state.users[userId];
    if (!user) return null;
    const isVip = Boolean(user.isLifetime) || (typeof user.vipExpiresAt === 'number' && user.vipExpiresAt > now);
    return {
      userId: user.userId,
      displayName: user.displayName,
      isVip,
      isLifetime: Boolean(user.isLifetime),
      vipStartedAt: user.vipStartedAt,
      vipExpiresAt: user.vipExpiresAt,
      serverTime: now
    };
  }

  getActivePackages() {
    return this.state.packages.filter(p => p.active);
  }

  upsertPackage({ id, name, durationDays, isLifetime, price, active = true, badge = '' }) {
    if (!id || !name || typeof price !== 'number' || price <= 0) {
      throw new Error('Invalid package payload');
    }
    const existingIdx = this.state.packages.findIndex(p => p.id === id);
    const pkg = {
      id: String(id).trim(),
      name: String(name).trim(),
      durationDays: isLifetime ? 0 : Math.max(1, Math.floor(durationDays || 30)),
      isLifetime: Boolean(isLifetime),
      price: Math.floor(price),
      active: Boolean(active),
      badge: String(badge || ''),
      benefits: REAL_VIP_BENEFITS
    };
    if (existingIdx >= 0) {
      this.state.packages[existingIdx] = pkg;
    } else {
      this.state.packages.push(pkg);
    }
    this._persist();
    return pkg;
  }

  expireOverdueTransactions(now = Date.now()) {
    let changed = false;
    for (const tx of Object.values(this.state.transactions)) {
      if (tx.status === TX_STATUS.PENDING && tx.expiresAt <= now) {
        this._appendStatusLog(tx.transactionId, tx.status, TX_STATUS.EXPIRED, 'system', 'Invoice expired', now);
        tx.status = TX_STATUS.EXPIRED;
        tx.updatedAt = now;
        changed = true;
      }
    }
    if (changed) this._persist();
  }

  createTransaction({ userId, packageId, paymentMethod, now = Date.now() }) {
    this.expireOverdueTransactions(now);
    const user = this.state.users[userId];
    if (!user) throw new Error('USER_NOT_FOUND');

    const pkg = this.state.packages.find(p => p.id === packageId && p.active);
    if (!pkg) throw new Error('PACKAGE_NOT_FOUND');

    if (!Object.values(PAYMENT_METHODS).includes(paymentMethod)) {
      throw new Error('INVALID_PAYMENT_METHOD');
    }

    const gatewayEnabled = process.env.PAYMENT_GATEWAY_ENABLED === 'true';
    if (paymentMethod === PAYMENT_METHODS.QRIS_GATEWAY && !gatewayEnabled) {
      throw new Error('GATEWAY_NOT_CONFIGURED');
    }

    const txId = `ZLR-${now}-${crypto.randomBytes(3).toString('hex').toUpperCase()}`;
    const expiresAt = now + 24 * 60 * 60 * 1000;

    const tx = {
      transactionId: txId,
      userId,
      packageId: pkg.id,
      packageName: pkg.name,
      durationDays: pkg.durationDays,
      isLifetime: Boolean(pkg.isLifetime),
      amount: pkg.price,
      paymentMethod,
      status: TX_STATUS.PENDING,
      proofReference: null,
      proofNote: null,
      proofAttempts: 0,
      gatewayRef: null,
      createdAt: now,
      updatedAt: now,
      expiresAt,
      verifiedAt: null,
      verifiedBy: null
    };

    this.state.transactions[txId] = tx;
    this._appendStatusLog(txId, null, TX_STATUS.PENDING, userId, 'Invoice created', now);
    this._persist();
    return tx;
  }

  listUserTransactions(userId, now = Date.now()) {
    this.expireOverdueTransactions(now);
    return Object.values(this.state.transactions)
      .filter(tx => tx.userId === userId)
      .sort((a, b) => b.createdAt - a.createdAt);
  }

  listAllTransactions(statusFilter = null, now = Date.now()) {
    this.expireOverdueTransactions(now);
    return Object.values(this.state.transactions)
      .filter(tx => !statusFilter || tx.status === statusFilter)
      .sort((a, b) => b.createdAt - a.createdAt);
  }

  getTransaction(transactionId, now = Date.now()) {
    this.expireOverdueTransactions(now);
    return this.state.transactions[transactionId] || null;
  }

  submitManualProof({ transactionId, userId, proofReference, proofNote, now = Date.now() }) {
    this.expireOverdueTransactions(now);
    const tx = this.state.transactions[transactionId];
    if (!tx) throw new Error('TX_NOT_FOUND');
    if (tx.userId !== userId) throw new Error('FORBIDDEN');
    if (tx.status === TX_STATUS.EXPIRED || tx.expiresAt <= now) {
      if (tx.status === TX_STATUS.PENDING) {
        this._appendStatusLog(tx.transactionId, tx.status, TX_STATUS.EXPIRED, 'system', 'Invoice expired', now);
        tx.status = TX_STATUS.EXPIRED;
        this._persist();
      }
      throw new Error('TX_EXPIRED');
    }
    if (tx.status === TX_STATUS.PAID || tx.status === TX_STATUS.REFUNDED || tx.status === TX_STATUS.REJECTED) {
      throw new Error('TX_FINALIZED');
    }
    if (tx.proofAttempts >= 3) {
      throw new Error('TOO_MANY_PROOF_ATTEMPTS');
    }

    const prevStatus = tx.status;
    tx.proofAttempts += 1;
    tx.proofReference = String(proofReference || '').trim().slice(0, 120);
    tx.proofNote = String(proofNote || '').trim().slice(0, 300);
    tx.status = TX_STATUS.WAITING_VERIFICATION;
    tx.updatedAt = now;

    this._appendStatusLog(
      tx.transactionId,
      prevStatus,
      TX_STATUS.WAITING_VERIFICATION,
      userId,
      `Proof submitted (attempt ${tx.proofAttempts})`,
      now
    );
    this._persist();
    return tx;
  }

  markPaidAndActivateVip({ transactionId, actor, reason, gatewayRef = null, idempotencyKey = null, now = Date.now() }) {
    if (idempotencyKey && this.state.processedWebhookKeys[idempotencyKey]) {
      return {
        tx: this.state.transactions[transactionId],
        idempotent: true
      };
    }

    const tx = this.state.transactions[transactionId];
    if (!tx) throw new Error('TX_NOT_FOUND');

    if (tx.status === TX_STATUS.PAID) {
      if (idempotencyKey) {
        this.state.processedWebhookKeys[idempotencyKey] = now;
        this._persist();
      }
      return { tx, idempotent: true };
    }

    if (tx.status === TX_STATUS.REFUNDED) {
      throw new Error('TX_REFUNDED');
    }

    const user = this.state.users[tx.userId];
    if (!user) throw new Error('USER_NOT_FOUND');

    const prevStatus = tx.status;
    tx.status = TX_STATUS.PAID;
    tx.verifiedAt = now;
    tx.verifiedBy = actor;
    tx.updatedAt = now;
    if (gatewayRef) tx.gatewayRef = gatewayRef;

    // Authoritative server-side VIP activation / extension
    if (tx.isLifetime) {
      if (!user.vipStartedAt) user.vipStartedAt = now;
      user.isLifetime = true;
      user.vipExpiresAt = null;
    } else if (!user.isLifetime) {
      const durationMs = tx.durationDays * 24 * 60 * 60 * 1000;
      const hasActiveVip = typeof user.vipExpiresAt === 'number' && user.vipExpiresAt > now;
      if (hasActiveVip) {
        user.vipExpiresAt = user.vipExpiresAt + durationMs;
      } else {
        user.vipStartedAt = now;
        user.vipExpiresAt = now + durationMs;
      }
    }
    user.updatedAt = now;

    if (idempotencyKey) {
      this.state.processedWebhookKeys[idempotencyKey] = now;
    }

    this._appendStatusLog(tx.transactionId, prevStatus, TX_STATUS.PAID, actor, reason || 'Verified & VIP activated', now);
    this._persist();

    return { tx, idempotent: false, vipStatus: this.getUserVipStatus(user.userId, now) };
  }

  transitionStatus({ transactionId, toStatus, actor, reason, now = Date.now() }) {
    const tx = this.state.transactions[transactionId];
    if (!tx) throw new Error('TX_NOT_FOUND');
    if (!Object.values(TX_STATUS).includes(toStatus)) throw new Error('INVALID_STATUS');

    const prevStatus = tx.status;
    tx.status = toStatus;
    tx.updatedAt = now;
    this._appendStatusLog(tx.transactionId, prevStatus, toStatus, actor, reason || '', now);
    this._persist();
    return tx;
  }

  _appendStatusLog(transactionId, fromStatus, toStatus, actor, reason, timestamp) {
    this.state.statusLogs.push({
      transactionId,
      fromStatus,
      toStatus,
      actor,
      reason,
      timestamp
    });
  }
}

module.exports = {
  VipStore,
  TX_STATUS,
  PAYMENT_METHODS,
  REAL_VIP_BENEFITS
};
