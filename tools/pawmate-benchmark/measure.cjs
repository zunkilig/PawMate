const assert = require('node:assert/strict');
const fs = require('node:fs');
const http = require('node:http');
const { setTimeout: wait } = require('node:timers/promises');

const port = Number(process.argv[2]);
const output = process.argv[3];
const agent = new http.Agent({ keepAlive: true, maxSockets: 100, maxFreeSockets: 100 });
const results = { rounds: [], cacheEdges: [], bookings: [] };

function request(method, path, { token, source, body, expectedStatus = [200] } = {}) {
  const start = performance.now();
  const payload = body === undefined ? undefined : JSON.stringify(body);
  const headers = { cookie: 'petcare_visitor=142bb784-1262-43ab-9d1b-b276b9ecdc64' };
  if (token) headers.authorization = token;
  if (source) headers['x-benchmark-source'] = source;
  if (payload !== undefined) {
    headers['content-type'] = 'application/json';
    headers['content-length'] = Buffer.byteLength(payload);
  }
  return new Promise((resolve, reject) => {
    const req = http.request({ host: '127.0.0.1', port, method, path, agent, headers }, res => {
      const chunks = [];
      res.on('data', chunk => chunks.push(chunk));
      res.on('error', reject);
      res.on('end', () => {
        const ms = performance.now() - start;
        const raw = Buffer.concat(chunks).toString('utf8');
        try {
          assert.ok(expectedStatus.includes(res.statusCode),
            `${method} ${path}: HTTP ${res.statusCode} ${raw.slice(0, 250)}`);
          resolve({ status: res.statusCode, body: raw ? JSON.parse(raw) : null, ms });
        } catch (error) {
          reject(error);
        }
      });
    });
    req.on('error', reject);
    req.setTimeout(15000, () => req.destroy(new Error(`Timeout for ${method} ${path}`)));
    req.end(payload);
  });
}

async function parallel(total, concurrency, task) {
  let index = 0;
  const samples = new Array(total);
  await Promise.all(Array.from({ length: Math.min(total, concurrency) }, async () => {
    while (index < total) {
      const i = index++;
      samples[i] = await task(i);
    }
  }));
  return samples;
}

function summary(samples, elapsedMs) {
  const times = samples.map(sample => sample.ms).sort((a, b) => a - b);
  return {
    requests: times.length,
    wallMs: elapsedMs,
    requestsPerSecond: times.length * 1000 / elapsedMs,
    p50Ms: times[Math.ceil(times.length * 0.5) - 1],
    p95Ms: times[Math.ceil(times.length * 0.95) - 1],
    p99Ms: times[Math.ceil(times.length * 0.99) - 1],
    maxMs: times.at(-1),
  };
}

async function api(method, path, options) {
  return (await request(method, path, options)).body;
}

async function bookingAudit(path, token) {
  const response = await api('GET', path, { token });
  return Object.fromEntries(Object.entries(response).map(([field, value]) => {
    const number = Number(value);
    assert.ok(value != null && Number.isSafeInteger(number), `Invalid audit field ${field}`);
    return [field, number];
  }));
}

async function login() {
  const phone = '13800000001';
  const code = await api('POST', '/user/code?phone=' + phone);
  assert.equal(code.success, true, code.errorMsg);
  const loginResult = await api('POST', '/user/login', { body: { phone, code: code.data.demoCode } });
  assert.equal(loginResult.success, true, loginResult.errorMsg);
  return loginResult.data;
}

const metricPath = '/benchmark/shop-reads';
async function cacheCase(label, total, concurrency, shopId, token, source, expectFound, expectedReads) {
  const before = await api('GET', metricPath, { token });
  const start = performance.now();
  const samples = await parallel(total, concurrency, async i => {
    const id = shopId(i);
    const res = await request('GET', '/hospitals/' + id, { token, source });
    assert.equal(res.body.success, expectFound, res.body.errorMsg);
    if (expectFound) assert.equal(Number(res.body.data.id), id);
    else assert.match(res.body.errorMsg, /不存在/);
    return res;
  });
  const elapsed = performance.now() - start;
  const after = await api('GET', metricPath, { token });
  const row = { label, concurrency, shopSelects: after - before, ...summary(samples, elapsed), errors: 0 };
  if (expectedReads !== undefined) assert.equal(row.shopSelects, expectedReads, label);
  console.log(JSON.stringify(row));
  return row;
}

async function bookingCase(round, mode, admin, fixtures) {
  const duplicate = mode === 'duplicate';
  const capacity = duplicate ? 150 : 100;
  const remaining = duplicate ? 50 : 0;
  const total = 1000;
  const concurrency = 100;
  const scheduleId = await api('POST', `/benchmark/schedule?capacity=${capacity}&round=${round}`, { token: admin });
  const auditPath = '/benchmark/schedule/' + scheduleId;
  const before = await bookingAudit(auditPath, admin);
  assert.equal(before.pending, 0);
  const start = performance.now();
  const samples = await parallel(total, concurrency, async i => {
    const index = duplicate ? Math.floor(i / 10) : i;
    const res = await request('POST', '/expert-bookings', {
      token: fixtures.tokens[index],
      body: { scheduleId, petId: Number(fixtures.firstId) + index, reason: '本地并发验证' },
      expectedStatus: [200, 400],
    });
    return { ...res, index };
  });
  const elapsed = performance.now() - start;
  const accepted = samples.filter(res => res.body.success);
  const rejected = samples.filter(res => !res.body.success);
  assert.equal(accepted.length, 100);
  assert.equal(new Set(accepted.map(res => res.index)).size, 100);
  assert.equal(new Set(accepted.map(res => res.body.data)).size, 100);
  assert.ok(accepted.every(res => res.status === 200));
  assert.ok(rejected.every(res => res.status === 400 &&
    (duplicate ? /已提交或已预约/ : /名额已满/).test(res.body.errorMsg)),
    JSON.stringify(rejected.slice(0, 5).map(res => res.body)));
  let audit;
  while (performance.now() - start < 45000) {
    audit = await bookingAudit(auditPath, admin);
    if (audit.booked === accepted.length && audit.pending === 0) break;
    await wait(100);
  }
  const allCommittedMs = performance.now() - start;
  assert.deepEqual(audit, {
    booked: 100, distinctPets: 100, dbRemaining: remaining, redisRemaining: remaining,
    held: 100, pending: 0, streamLength: before.streamLength + 100,
  });
  await parallel(accepted.length, 32, async i => {
    const res = accepted[i];
    const state = await api('GET', '/expert-bookings/' + res.body.data, { token: fixtures.tokens[res.index] });
    assert.equal(state.success, true);
    assert.equal(state.data.status, 'CONFIRMED');
    assert.equal(state.data.appointmentStatus, 'BOOKED');
  });
  const row = {
    round, mode, concurrency, capacity, requestedPets: duplicate ? 100 : 1000,
    accepted: accepted.length, rejected: rejected.length, errors: 0, allCommittedMs,
    ...summary(samples, elapsed), ...audit,
  };
  console.log(JSON.stringify(row));
  return row;
}

async function main() {
  const admin = await login();
  const fixtures = await api('POST', '/benchmark/fixtures', { token: admin });
  const hospital = i => i % 3 + 1;
  await cacheCase('warmup-sql', 1000, 32, hospital, admin, 'sql', true, 1000);
  await cacheCase('warmup-redis', 1500, 32, hospital, admin, 'redis', true);
  for (const modes of [['sql', 'redis'], ['redis', 'sql'], ['sql', 'redis']]) {
    for (const mode of modes) {
      results.rounds.push(await cacheCase(mode, 2000, 32, hospital, admin, mode, true, mode === 'sql' ? 2000 : 0));
    }
  }
  for (let i = 0; i < 5; i++) {
    await api('DELETE', '/benchmark/cache/1', { token: admin });
    results.cacheEdges.push(await cacheCase('cold-hotspot', 50, 50, () => 1, admin, 'redis', true, 1));
  }
  results.cacheEdges.push(await cacheCase('missing-hospital', 300, 50, () => 999999, admin, 'redis', false, 1));
  // One full-size booking warmup, excluded from the measured rounds.
  await bookingCase(0, 'capacity', admin, fixtures);
  for (let i = 1; i <= 6; i++) {
    results.bookings.push(await bookingCase(i, i % 2 ? 'capacity' : 'duplicate', admin, fixtures));
  }
  results.finishedAt = new Date().toISOString();
  fs.writeFileSync(output, JSON.stringify(results, null, 2) + '\n');
}

main().catch(error => {
  console.error(error);
  process.exitCode = 1;
}).finally(() => agent.destroy());
