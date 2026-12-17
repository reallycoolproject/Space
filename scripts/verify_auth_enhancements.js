const assert = require('assert');

const API_BASE = 'http://127.0.0.1:3000';

async function runTests() {
  console.log('====================================================');
  console.log('   VERIFYING AUTH & SECURITY ENHANCEMENTS');
  console.log('====================================================\n');

  let passed = 0;
  let total = 0;

  async function test(name, fn) {
    total++;
    try {
      await fn();
      console.log(`[PASS] ${name}`);
      passed++;
    } catch (err) {
      console.error(`[FAIL] ${name}`);
      console.error('       Error:', err.message);
    }
  }

  // 1. Email check: Non-existent domain
  await test('Reject fake/non-existent email domain', async () => {
    const res = await fetch(`${API_BASE}/api/auth/check-email`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: 'alice@nonexistentfakeemaildomain1290381023.com' })
    });
    const data = await res.json();
    assert.strictEqual(res.status, 400);
    assert.strictEqual(data.valid, false);
    assert.match(data.message, /domain does not exist|typos/i);
  });

  // 2. Email check: Disposable email
  await test('Reject disposable email domain (mailinator.com)', async () => {
    const res = await fetch(`${API_BASE}/api/auth/check-email`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: 'test_temp@mailinator.com' })
    });
    const data = await res.json();
    assert.strictEqual(res.status, 400);
    assert.strictEqual(data.valid, false);
    assert.match(data.message, /disposable|temporary/i);
  });

  // 3. Email check: Proton.me domain accepted
  await test('Accept real email domain: proton.me', async () => {
    const randomUser = 'proton_user_' + Date.now().toString().slice(-6);
    const res = await fetch(`${API_BASE}/api/auth/check-email`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: `${randomUser}@proton.me` })
    });
    const data = await res.json();
    assert.strictEqual(res.status, 200);
    assert.strictEqual(data.valid, true);
    assert.strictEqual(data.available, true);
  });

  // 4. Email check: Gmail domain accepted
  await test('Accept real email domain: gmail.com', async () => {
    const randomUser = 'gmail_user_' + Date.now().toString().slice(-6);
    const res = await fetch(`${API_BASE}/api/auth/check-email`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: `${randomUser}@gmail.com` })
    });
    const data = await res.json();
    assert.strictEqual(res.status, 200);
    assert.strictEqual(data.valid, true);
    assert.strictEqual(data.available, true);
  });

  // 5. HaveIBeenPwned: Breached password detected
  await test('Detect breached password via HIBP (password123)', async () => {
    const res = await fetch(`${API_BASE}/api/auth/check-password`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ password: 'password123' })
    });
    const data = await res.json();
    assert.strictEqual(res.status, 200);
    assert.strictEqual(data.isPwned, true);
    assert(data.breachCount > 1000000, `Expected high breach count, got: ${data.breachCount}`);
  });

  // 6. HaveIBeenPwned: Safe uncompromised password
  await test('Confirm safe password is not flagged as breached', async () => {
    const res = await fetch(`${API_BASE}/api/auth/check-password`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ password: 'Xy#99_SpaceSecure!2026_UnbreachedPass' })
    });
    const data = await res.json();
    assert.strictEqual(res.status, 200);
    assert.strictEqual(data.isPwned, false);
    assert.strictEqual(data.breachCount, 0);
  });

  // 7. Signup: Prevent signup with breached password unless acknowledged
  await test('Block signup when password is breached and not acknowledged', async () => {
    const username = 'pwn_block_' + Date.now().toString().slice(-5);
    const res = await fetch(`${API_BASE}/api/auth/signup`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        email: `${username}@proton.me`,
        username,
        password: 'password123',
        allowBreachedPassword: false
      })
    });
    const data = await res.json();
    assert.strictEqual(res.status, 400);
    assert.strictEqual(data.isPwned, true);
    assert.match(data.message, /data breaches|safer password|acknowledge/i);
  });

  // 8. Signup: Allow signup when user acknowledges breached password warning
  await test('Allow signup when user acknowledges breached password warning', async () => {
    const username = 'pwn_ack_' + Date.now().toString().slice(-5);
    const res = await fetch(`${API_BASE}/api/auth/signup`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        email: `${username}@proton.me`,
        username,
        password: 'password123',
        allowBreachedPassword: true
      })
    });
    const data = await res.json();
    assert.strictEqual(res.status, 201);
    assert.strictEqual(data.ok, true);
    assert(data.token);
    assert.strictEqual(data.user.username, username);
  });

  // 9. Signup: Clean signup with safe password
  await test('Clean signup with safe unbreached password', async () => {
    const username = 'safe_user_' + Date.now().toString().slice(-5);
    const res = await fetch(`${API_BASE}/api/auth/signup`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        email: `${username}@proton.me`,
        username,
        password: 'Xy#99_SpaceSecure!2026_UnbreachedPass',
        allowBreachedPassword: false
      })
    });
    const data = await res.json();
    assert.strictEqual(res.status, 201);
    assert.strictEqual(data.ok, true);
    assert(data.token);
  });

  // 10. Connections: Verify external connections are removed & disabled
  await test('Verify connections routes are disabled and return empty', async () => {
    // Generate valid auth token
    const username = 'conn_test_' + Date.now().toString().slice(-5);
    const signupRes = await fetch(`${API_BASE}/api/auth/signup`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        email: `${username}@proton.me`,
        username,
        password: 'SecurePass_2026_Space!'
      })
    });
    const { token } = await signupRes.json();

    const getRes = await fetch(`${API_BASE}/api/connections`, {
      headers: { Authorization: `Bearer ${token}` }
    });
    const getData = await getRes.json();
    assert.strictEqual(getRes.status, 200);
    assert.deepStrictEqual(getData.connections, []);
    assert.deepStrictEqual(getData.providers, {});

    const postRes = await fetch(`${API_BASE}/api/connections/connect`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`
      },
      body: JSON.stringify({ provider: 'xbox' })
    });
    const postData = await postRes.json();
    assert.strictEqual(postRes.status, 400);
    assert.match(postData.message, /disabled/i);
  });

  console.log('\n====================================================');
  console.log(`TOTAL TESTS: ${total}`);
  console.log(`PASSED: ${passed}`);
  console.log(`FAILED: ${total - passed}`);
  console.log('====================================================\n');

  if (passed === total) {
    process.exit(0);
  } else {
    process.exit(1);
  }
}

runTests();
