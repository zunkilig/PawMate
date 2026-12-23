const assert = require('node:assert/strict');
const fs = require('node:fs');
const http = require('node:http');
const { setTimeout: wait } = require('node:timers/promises');

const port = Number(process.argv[2]);
const output = process.argv[3];
const agent = new http.Agent({ keepAlive: true, maxSockets: 50 });
const results = { updateChecks: [], failedDeletes: [], queryComparisons: [] };

async function request(method, path, token, body, source) {
  const payload = body === undefined ? undefined : JSON.stringify(body);
  const headers = { cookie: 'petcare_visitor=142bb784-1262-43ab-9d1b-b276b9ecdc64' };
  if (token) headers.authorization = token;
  if (payload) {
    headers['content-type'] = 'application/json';
    headers['content-length'] = Buffer.byteLength(payload);
  }
  if (source) headers['x-benchmark-source'] = source;
  return new Promise((resolve, reject) => {
    const req = http.request({ host: '127.0.0.1', port, method, path, agent, headers }, res => {
      let raw = '';
      res.setEncoding('utf8');
      res.on('data', chunk => { raw += chunk; });
      res.on('end', () => {
        try {
          assert.equal(res.statusCode, 200, raw);
          resolve(raw ? JSON.parse(raw) : null);
        } catch (error) { reject(error); }
      });
      res.on('error', reject);
    });
    req.on('error', reject);
    req.setTimeout(10000, () => req.destroy(new Error('HTTP timeout')));
    req.end(payload);
  });
}

async function main() {
  const code = await request('POST', '/user/code?phone=13800000001');
  assert.equal(code.success, true);
  const login = await request('POST', '/user/login', undefined,
    { phone: '13800000001', code: code.data.demoCode });
  assert.equal(login.success, true);
  const token = login.data;
  const state = () => request('GET', '/benchmark/cache-state/1', token);
  const detail = () => request('GET', '/hospitals/1', token);
  const update = openHours => request('PUT', '/hospitals', token, { id: 1, openHours });

  // Each batch starts after the update response. Reads during an update can observe the old value.
  for (let round = 1; round <= 100; round++) {
    const old = await detail();
    assert.equal(old.success, true);
    const next = '正常营业-' + round;
    assert.notEqual(old.data.openHours, next);
    const written = await update(next);
    assert.equal(written.success, true);
    const replies = await Promise.all(Array.from({ length: 10 }, detail));
    assert.ok(replies.every(reply => reply.success && reply.data.openHours === next));
    const checked = await state();
    assert.equal(checked.databaseOpenHours, next);
    if (checked.cachedJson) assert.equal(JSON.parse(checked.cachedJson).openHours, next);
    results.updateChecks.push({ round, reads: 10, staleReads: 0 });
  }
  console.log(JSON.stringify({ scenario: 'read-after-update', updates: 100, reads: 1000, staleReads: 0 }));

  async function waitForRepairs() {
    const start = performance.now();
    let checked;
    do {
      checked = await state();
      if (Number(checked.pendingRepairs) === 0) return checked;
      await wait(50);
    } while (performance.now() - start < 12000);
    throw new Error('Cache repair did not finish');
  }
  await waitForRepairs();
  for (let round = 1; round <= 5; round++) {
    const old = await detail();
    const before = await state();
    const next = '故障恢复-' + round;
    await request('POST', '/benchmark/cache-delete-failure?enabled=true', token);
    assert.equal((await update(next)).success, true);
    const broken = await state();
    assert.equal(broken.databaseOpenHours, next);
    assert.equal(JSON.parse(broken.cachedJson).openHours, old.data.openHours);
    assert.ok(Number(broken.pendingRepairs) > 0);
    assert.equal((await detail()).data.openHours, old.data.openHours);
    // Allow the real scheduled worker to attempt at least one failed retry.
    await wait(3300);
    const retry = await state();
    const attempts = Number(retry.failedDeletes) - Number(before.failedDeletes);
    assert.ok(attempts >= 2, 'Expected failure in the write path and in the scheduled retry');
    assert.ok(Number(retry.pendingRepairs) > 0);
    const start = performance.now();
    await request('POST', '/benchmark/cache-delete-failure?enabled=false', token);
    await waitForRepairs();
    const repaired = await detail();
    assert.equal(repaired.success, true);
    assert.equal(repaired.data.openHours, next);
    const repairObservedMs = performance.now() - start;
    const checked = await state();
    assert.equal(checked.databaseOpenHours, next);
    if (checked.cachedJson) assert.equal(JSON.parse(checked.cachedJson).openHours, next);
    assert.equal(Number(checked.pendingRepairs), 0);
    const row = { round, failedDeleteAttempts: attempts, repairObservedMs, staleAfterRepair: 0 };
    results.failedDeletes.push(row);
    console.log(JSON.stringify({ scenario: 'delete-failure-recovery', ...row }));
  }

  // Same 50-request batch, comparing direct SQL with one cold-key rebuild.
  for (let round = 1; round <= 5; round++) {
    const row = { round };
    for (const mode of ['sql', 'redis']) {
      await request('DELETE', '/benchmark/cache/1', token);
      const before = Number(await request('GET', '/benchmark/shop-reads', token));
      const replies = await Promise.all(Array.from({ length: 50 }, () =>
        request('GET', '/hospitals/1', token, undefined, mode)));
      assert.ok(replies.every(reply => reply.success));
      const after = Number(await request('GET', '/benchmark/shop-reads', token));
      row[mode + 'Selects'] = after - before;
    }
    assert.equal(row.sqlSelects, 50);
    assert.equal(row.redisSelects, 1);
    row.queryReductionPercent = (row.sqlSelects - row.redisSelects) * 100 / row.sqlSelects;
    results.queryComparisons.push(row);
    console.log(JSON.stringify({ scenario: 'cold-key-database-queries', ...row }));
  }
  results.finishedAt = new Date().toISOString();
  fs.writeFileSync(output, JSON.stringify(results, null, 2) + '\n');
}

main().catch(error => {
  console.error(error);
  process.exitCode = 1;
}).finally(() => agent.destroy());
