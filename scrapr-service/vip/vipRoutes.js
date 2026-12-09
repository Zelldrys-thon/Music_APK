const express = require('express');
const crypto = require('crypto');
const { TX_STATUS, PAYMENT_METHODS } = require('./vipStore');

function timingSafeEquals(a, b) {
  if (typeof a !== 'string' || typeof b !== 'string') return false;
  const bufA = Buffer.from(a);
  const bufB = Buffer.from(b);
  if (bufA.length !== bufB.length) return false;
  return crypto.timingSafeEqual(bufA, bufB);
}

function createVipRouter(store) {
  const router = express.Router();

  function requireUserAuth(req, res, next) {
    const authHeader = req.headers.authorization || '';
    const token = authHeader.startsWith('Bearer ') ? authHeader.slice(7).trim() : '';
    const user = store.authenticateToken(token);
    if (!user) {
      return res.status(401).json({ success: false, message: 'Unauthorized: invalid or missing session token' });
    }
    req.vipUser = user;
    return next();
  }

  function requireAdminAuth(req, res, next) {
    const configuredKey = process.env.ADMIN_API_KEY;
    if (!configuredKey) {
      return res.status(503).json({
        success: false,
        message: 'Admin endpoint disabled: set ADMIN_API_KEY environment variable on server'
      });
    }
    const headerKey = (req.headers['x-admin-key'] || '').toString().trim();
    const authHeader = (req.headers.authorization || '').toString();
    const bearer = authHeader.startsWith('Bearer ') ? authHeader.slice(7).trim() : '';
    const candidate = headerKey || bearer;
    if (!timingSafeEquals(candidate, configuredKey)) {
      return res.status(401).json({ success: false, message: 'Unauthorized admin credentials' });
    }
    return next();
  }

  // 1. Session Auth
  router.post('/api/vip/auth/session', (req, res) => {
    const { token, displayName } = req.body || {};
    const result = store.createOrResumeSession({ existingToken: token, displayName });
    return res.json({
      success: true,
      userId: result.user.userId,
      token: result.token,
      displayName: result.user.displayName,
      vipStatus: store.getUserVipStatus(result.user.userId)
    });
  });

  // 2. Dynamic Packages & Payment Config (BCA + QRIS)
  router.get('/api/vip/config', (_req, res) => {
    return res.json({
      success: true,
      packages: store.getActivePackages(),
      paymentConfig: store.getPaymentConfig(),
      serverTime: Date.now()
    });
  });

  // 3. Authoritative User VIP Status
  router.get('/api/vip/status', requireUserAuth, (req, res) => {
    const status = store.getUserVipStatus(req.vipUser.userId);
    return res.json({ success: true, data: status });
  });

  // 4. Premium Feature Entitlement Check
  router.get('/api/vip/entitlement', requireUserAuth, (req, res) => {
    const status = store.getUserVipStatus(req.vipUser.userId);
    if (!status || !status.isVip) {
      return res.status(403).json({
        success: false,
        isVip: false,
        message: 'Fitur ini khusus pengguna VIP Zellora',
        serverTime: Date.now()
      });
    }
    return res.json({
      success: true,
      isVip: true,
      entitlements: ['POSTER_EXPORT_MP4', 'POSTER_EXTRA_CARD_STYLES', 'POSTER_CUSTOM_BG_AUDIO', 'APP_CUSTOM_THEMES'],
      vipStatus: status
    });
  });

  // 5. Create Transaction (server enforces package price & duration)
  router.post('/api/vip/transactions', requireUserAuth, (req, res) => {
    try {
      const { packageId, paymentMethod } = req.body || {};
      const tx = store.createTransaction({
        userId: req.vipUser.userId,
        packageId,
        paymentMethod
      });
      return res.status(201).json({
        success: true,
        data: tx,
        paymentConfig: store.getPaymentConfig()
      });
    } catch (err) {
      const statusMap = {
        PACKAGE_NOT_FOUND: 404,
        INVALID_PAYMENT_METHOD: 400,
        GATEWAY_NOT_CONFIGURED: 503
      };
      return res.status(statusMap[err.message] || 400).json({
        success: false,
        code: err.message,
        message: err.message
      });
    }
  });

  // 6. List Own Transactions
  router.get('/api/vip/transactions', requireUserAuth, (req, res) => {
    const list = store.listUserTransactions(req.vipUser.userId);
    return res.json({ success: true, data: list });
  });

  // 7. Get Single Transaction (ownership enforced)
  router.get('/api/vip/transactions/:id', requireUserAuth, (req, res) => {
    const tx = store.getTransaction(req.params.id);
    if (!tx) return res.status(404).json({ success: false, message: 'Transaction not found' });
    if (tx.userId !== req.vipUser.userId) {
      return res.status(403).json({ success: false, message: 'Forbidden' });
    }
    return res.json({ success: true, data: tx });
  });

  // 8. Submit Manual Payment Proof (BCA Transfer / Static QRIS) -> WAITING_VERIFICATION only
  router.post('/api/vip/transactions/:id/proof', requireUserAuth, (req, res) => {
    try {
      const { proofReference, proofNote } = req.body || {};
      if (!proofReference || String(proofReference).trim().length < 3) {
        return res.status(400).json({
          success: false,
          message: 'Masukkan referensi / nama pengirim / catatan transfer yang valid'
        });
      }
      const tx = store.submitManualProof({
        transactionId: req.params.id,
        userId: req.vipUser.userId,
        proofReference,
        proofNote
      });
      return res.json({
        success: true,
        message: 'Bukti pembayaran diterima. Menunggu verifikasi admin.',
        data: tx
      });
    } catch (err) {
      const codeMap = {
        TX_NOT_FOUND: 404,
        FORBIDDEN: 403,
        TX_EXPIRED: 410,
        TX_FINALIZED: 409,
        TOO_MANY_PROOF_ATTEMPTS: 429
      };
      return res.status(codeMap[err.message] || 400).json({
        success: false,
        code: err.message,
        message: err.message
      });
    }
  });

  // 9. Official Payment Gateway Webhook (HMAC-SHA256 verified + idempotent)
  router.post('/api/vip/webhook/gateway', (req, res) => {
    const webhookSecret = process.env.PAYMENT_WEBHOOK_SECRET;
    if (!webhookSecret) {
      return res.status(503).json({
        success: false,
        message: 'Webhook not active: PAYMENT_WEBHOOK_SECRET not configured'
      });
    }

    const signature = (req.headers['x-webhook-signature'] || '').toString().trim();
    const rawPayload = JSON.stringify(req.body || {});
    const expectedSig = crypto.createHmac('sha256', webhookSecret).update(rawPayload).digest('hex');

    if (!timingSafeEquals(signature, expectedSig)) {
      return res.status(401).json({ success: false, message: 'Invalid webhook signature' });
    }

    const { transactionId, amount, status, eventId, gatewayRef } = req.body || {};
    const tx = store.getTransaction(transactionId);
    if (!tx) {
      return res.status(404).json({ success: false, message: 'Transaction not found' });
    }

    if (Number(amount) !== tx.amount) {
      return res.status(400).json({ success: false, message: 'Amount mismatch' });
    }

    const normalized = String(status || '').toUpperCase();
    if (normalized === 'PAID' || normalized === 'SETTLEMENT') {
      const result = store.markPaidAndActivateVip({
        transactionId: tx.transactionId,
        actor: 'gateway_webhook',
        reason: `Webhook verified (${normalized})`,
        gatewayRef: gatewayRef || null,
        idempotencyKey: eventId || `gw_${tx.transactionId}_${normalized}`
      });
      return res.json({ success: true, idempotent: result.idempotent, data: result.tx });
    }

    if (normalized === 'EXPIRED' || normalized === 'FAILED') {
      const targetStatus = normalized === 'EXPIRED' ? TX_STATUS.EXPIRED : TX_STATUS.REJECTED;
      const updated = store.transitionStatus({
        transactionId: tx.transactionId,
        toStatus: targetStatus,
        actor: 'gateway_webhook',
        reason: `Webhook status ${normalized}`
      });
      return res.json({ success: true, data: updated });
    }

    return res.json({ success: true, ignored: true });
  });

  // 10. Admin APIs
  router.get('/api/admin/vip/transactions', requireAdminAuth, (req, res) => {
    const statusFilter = req.query.status ? String(req.query.status).toUpperCase() : null;
    return res.json({
      success: true,
      data: store.listAllTransactions(statusFilter)
    });
  });

  router.post('/api/admin/vip/transactions/:id/approve', requireAdminAuth, (req, res) => {
    try {
      const result = store.markPaidAndActivateVip({
        transactionId: req.params.id,
        actor: 'admin',
        reason: req.body?.reason || 'Approved by admin after verifying transfer/QRIS mutation'
      });
      return res.json({
        success: true,
        idempotent: result.idempotent,
        data: result.tx,
        vipStatus: result.vipStatus
      });
    } catch (err) {
      return res.status(400).json({ success: false, message: err.message });
    }
  });

  router.post('/api/admin/vip/transactions/:id/reject', requireAdminAuth, (req, res) => {
    try {
      const tx = store.transitionStatus({
        transactionId: req.params.id,
        toStatus: TX_STATUS.REJECTED,
        actor: 'admin',
        reason: req.body?.reason || 'Rejected by admin'
      });
      return res.json({ success: true, data: tx });
    } catch (err) {
      return res.status(400).json({ success: false, message: err.message });
    }
  });

  router.post('/api/admin/vip/transactions/:id/refund', requireAdminAuth, (req, res) => {
    try {
      const tx = store.transitionStatus({
        transactionId: req.params.id,
        toStatus: TX_STATUS.REFUNDED,
        actor: 'admin',
        reason: req.body?.reason || 'Refunded by admin'
      });
      return res.json({ success: true, data: tx });
    } catch (err) {
      return res.status(400).json({ success: false, message: err.message });
    }
  });

  router.post('/api/admin/vip/packages', requireAdminAuth, (req, res) => {
    try {
      const pkg = store.upsertPackage(req.body || {});
      return res.json({ success: true, data: pkg });
    } catch (err) {
      return res.status(400).json({ success: false, message: err.message });
    }
  });

  // 11. Minimal Admin Verification Dashboard HTML
  router.get('/admin/vip', (_req, res) => {
    res.type('html').send(`<!DOCTYPE html>
<html lang="id">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>Zellora VIP Admin Verification</title>
  <style>
    body { font-family: system-ui, sans-serif; background: #0f1018; color: #f3f4f6; margin: 24px; }
    .card { background: #1a1c29; border: 1px solid #2e324a; border-radius: 12px; padding: 16px; margin-bottom: 14px; }
    input, button { padding: 8px 12px; border-radius: 8px; border: 1px solid #3f4463; background: #121420; color: #fff; }
    button { cursor: pointer; background: #6d28d9; border: none; font-weight: 600; }
    button.reject { background: #b91c1c; margin-left: 8px; }
    .badge { display: inline-block; padding: 2px 8px; border-radius: 999px; font-size: 12px; background: #312e81; }
  </style>
</head>
<body>
  <h2>Zellora VIP — Dashboard Verifikasi Admin</h2>
  <div class="card">
    <label>Admin API Key: </label>
    <input id="adminKey" type="password" placeholder="Masukkan ADMIN_API_KEY" />
    <button onclick="loadTx()">Muat Transaksi</button>
  </div>
  <div id="list"></div>
  <script>
    async function loadTx() {
      const key = document.getElementById('adminKey').value;
      const res = await fetch('/api/admin/vip/transactions', { headers: { 'X-Admin-Key': key } });
      const json = await res.json();
      if (!json.success) { alert(json.message || 'Gagal'); return; }
      const root = document.getElementById('list');
      root.innerHTML = json.data.map(tx => \`
        <div class="card">
          <div><b>\${tx.transactionId}</b> <span class="badge">\${tx.status}</span></div>
          <div>User: \${tx.userId} | Paket: \${tx.packageName} | Nominal: Rp \${tx.amount} | Metode: \${tx.paymentMethod}</div>
          <div>Bukti: \${tx.proofReference || '-'} (\${tx.proofNote || '-'})</div>
          \${tx.status === 'WAITING_VERIFICATION' || tx.status === 'PENDING' ? \`
            <div style="margin-top:10px;">
              <button onclick="act('\${tx.transactionId}', 'approve')">Approve &amp; Aktifkan VIP</button>
              <button class="reject" onclick="act('\${tx.transactionId}', 'reject')">Reject</button>
            </div>\` : ''}
        </div>\`).join('');
    }
    async function act(id, action) {
      const key = document.getElementById('adminKey').value;
      const res = await fetch('/api/admin/vip/transactions/' + id + '/' + action, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'X-Admin-Key': key },
        body: JSON.stringify({ reason: 'Admin dashboard ' + action })
      });
      const json = await res.json();
      alert(json.success ? 'Berhasil' : json.message);
      loadTx();
    }
  </script>
</body>
</html>`);
  });

  return router;
}

module.exports = { createVipRouter };
