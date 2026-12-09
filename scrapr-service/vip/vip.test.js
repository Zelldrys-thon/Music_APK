const assert = require('assert');
const crypto = require('crypto');
const fs = require('fs');
const os = require('os');
const path = require('path');
const express = require('express');
const { VipStore, TX_STATUS, PAYMENT_METHODS } = require('./vipStore');
const { createVipRouter } = require('./vipRoutes');

async function runTests() {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'zellora-vip-test-'));
  const dbPath = path.join(tmpDir, 'vip-db.json');

  process.env.ADMIN_API_KEY = 'test_admin_secret_123';
  process.env.PAYMENT_WEBHOOK_SECRET = 'test_webhook_secret_456';

  const store = new VipStore(dbPath);
  const app = express();
  app.use(express.json());
  app.use(createVipRouter(store));

  const server = await new Promise((resolve) => {
    const s = app.listen(0, '127.0.0.1', () => resolve(s));
  });
  const baseUrl = `http://127.0.0.1:${server.address().port}`;

  try {
    // 1. Config check: packages & BCA 0462086910
    const cfgRes = await fetch(`${baseUrl}/api/vip/config`);
    const cfgJson = await cfgRes.json();
    assert.strictEqual(cfgRes.status, 200);
    assert.strictEqual(cfgJson.packages.length, 4);
    assert.strictEqual(cfgJson.paymentConfig.bca.accountNumber, '0462086910');
    assert.strictEqual(cfgJson.paymentConfig.qris.mode, 'STATIC_ADMIN_VERIFIED');

    // 2. Session auth for User A and User B
    const sA = await (await fetch(`${baseUrl}/api/vip/auth/session`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ displayName: 'User A' })
    })).json();
    const sB = await (await fetch(`${baseUrl}/api/vip/auth/session`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ displayName: 'User B' })
    })).json();
    assert.ok(sA.token && sB.token);

    // 3. Create BCA transaction (server enforces price 5000 even if client tries to send price=1)
    const txRes = await fetch(`${baseUrl}/api/vip/transactions`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${sA.token}`
      },
      body: JSON.stringify({ packageId: 'vip_30', paymentMethod: PAYMENT_METHODS.BCA_TRANSFER, amount: 1 })
    });
    const txJson = await txRes.json();
    assert.strictEqual(txRes.status, 201);
    assert.strictEqual(txJson.data.amount, 5000);
    assert.strictEqual(txJson.data.status, TX_STATUS.PENDING);
    const txId = txJson.data.transactionId;

    // 4. Ownership isolation: User B cannot read User A's transaction
    const hijackRes = await fetch(`${baseUrl}/api/vip/transactions/${txId}`, {
      headers: { Authorization: `Bearer ${sB.token}` }
    });
    assert.strictEqual(hijackRes.status, 403);

    // 5. Proof submission moves status to WAITING_VERIFICATION (NOT PAID) & rate limits at 4th attempt
    for (let i = 1; i <= 3; i++) {
      const pRes = await fetch(`${baseUrl}/api/vip/transactions/${txId}/proof`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${sA.token}` },
        body: JSON.stringify({ proofReference: `REF-${i}`, proofNote: 'Transfer BCA' })
      });
      const pJson = await pRes.json();
      assert.strictEqual(pRes.status, 200);
      assert.strictEqual(pJson.data.status, TX_STATUS.WAITING_VERIFICATION);
    }
    const p4Res = await fetch(`${baseUrl}/api/vip/transactions/${txId}/proof`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${sA.token}` },
      body: JSON.stringify({ proofReference: 'REF-4' })
    });
    assert.strictEqual(p4Res.status, 429);

    // 6. User A is still NOT VIP before admin approval
    const entBefore = await fetch(`${baseUrl}/api/vip/entitlement`, {
      headers: { Authorization: `Bearer ${sA.token}` }
    });
    assert.strictEqual(entBefore.status, 403);

    // 7. Admin endpoint rejects wrong key, approves with valid key
    const badAdmin = await fetch(`${baseUrl}/api/admin/vip/transactions/${txId}/approve`, {
      method: 'POST',
      headers: { 'X-Admin-Key': 'wrong_key' }
    });
    assert.strictEqual(badAdmin.status, 401);

    const approveRes = await fetch(`${baseUrl}/api/admin/vip/transactions/${txId}/approve`, {
      method: 'POST',
      headers: { 'X-Admin-Key': process.env.ADMIN_API_KEY, 'Content-Type': 'application/json' },
      body: JSON.stringify({ reason: 'Mutasi BCA cocok' })
    });
    const approveJson = await approveRes.json();
    assert.strictEqual(approveRes.status, 200);
    assert.strictEqual(approveJson.data.status, TX_STATUS.PAID);
    assert.strictEqual(approveJson.vipStatus.isVip, true);
    const firstExpiresAt = approveJson.vipStatus.vipExpiresAt;

    // 8. Webhook signature verification & idempotency + VIP extension
    const tx2Json = await (await fetch(`${baseUrl}/api/vip/transactions`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${sA.token}` },
      body: JSON.stringify({ packageId: 'vip_90', paymentMethod: PAYMENT_METHODS.QRIS_STATIC })
    })).json();
    const tx2Id = tx2Json.data.transactionId;

    const webhookBody = {
      transactionId: tx2Id,
      amount: 15000,
      status: 'PAID',
      eventId: 'evt_unique_001',
      gatewayRef: 'GW-999'
    };
    const badWh = await fetch(`${baseUrl}/api/vip/webhook/gateway`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-Webhook-Signature': 'bad' },
      body: JSON.stringify(webhookBody)
    });
    assert.strictEqual(badWh.status, 401);

    const validSig = crypto
      .createHmac('sha256', process.env.PAYMENT_WEBHOOK_SECRET)
      .update(JSON.stringify(webhookBody))
      .digest('hex');

    const wh1 = await (await fetch(`${baseUrl}/api/vip/webhook/gateway`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-Webhook-Signature': validSig },
      body: JSON.stringify(webhookBody)
    })).json();
    assert.strictEqual(wh1.success, true);
    assert.strictEqual(wh1.idempotent, false);

    // Duplicate webhook must be idempotent (must NOT extend VIP again)
    const wh2 = await (await fetch(`${baseUrl}/api/vip/webhook/gateway`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-Webhook-Signature': validSig },
      body: JSON.stringify(webhookBody)
    })).json();
    assert.strictEqual(wh2.idempotent, true);

    const statusAfter = await (await fetch(`${baseUrl}/api/vip/status`, {
      headers: { Authorization: `Bearer ${sA.token}` }
    })).json();
    const expectedExtended = firstExpiresAt + 90 * 24 * 60 * 60 * 1000;
    assert.strictEqual(statusAfter.data.vipExpiresAt, expectedExtended);

    console.log('ALL VIP BACKEND TESTS PASSED (8/8 scenarios)');
  } finally {
    server.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
}

runTests().catch((err) => {
  console.error(err);
  process.exit(1);
});
