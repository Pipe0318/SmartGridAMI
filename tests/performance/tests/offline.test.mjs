import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, writeFile, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { summarize } from '../lib/evidence.mjs';
import { compare } from '../compare-r7.mjs';
import { validate, run } from '../run.mjs';
import { sha256 } from '../lib/evidence.mjs';
import { connectGridEvents } from '../../../src/arquitectura-distribuida/integracion/dashboard-events.mjs';

async function fixture(t, offered, outcomes) {
  const dir = await mkdtemp(join(tmpdir(), 'p4-offline-'));
  t.after(() => rm(dir, { recursive: true, force: true }));
  const write = async (name, rows) => {
    const path = join(dir, name);
    await writeFile(path, rows.map(row => JSON.stringify(row)).join('\n'));
    return path;
  };
  return { dir, write, offeredFile: await write('offered.jsonl', offered), outcomesFile: await write('outcomes.jsonl', outcomes) };
}
test('IDs, retries y resultados se concilian sin contar ACK ni duplicados como throughput', async t => {
  const files = await fixture(t, [{ messageId: 'a', attempt: 1 }, { messageId: 'a', attempt: 2 }, { messageId: 'b', attempt: 1 }, { messageId: 'c', attempt: 1 }],
    [{ messageId: 'a', status: 'REJECTED' }, { messageId: 'a', status: 'COMPLETED', latencyMs: 12, clockBasis: 'same-client-monotonic' }, { messageId: 'a', status: 'COMPLETED' }, { messageId: 'b', status: 'DEAD' }]);
  const result = await summarize({ ...files, elapsedSeconds: 2, plannedMessages: 4 });
  assert.equal(result.uniqueOffered, 3); assert.equal(result.attempts, 4);
  assert.equal(result.uniqueProcessed, 1); assert.equal(result.uniqueRejected, 1);
  assert.equal(result.unknownAtCutoff, 1); assert.equal(result.notOffered, 1);
  assert.equal(result.throughputPerSecond, .5); assert.equal(result.latency.p99Ms, 12);
});
test('un ACK de cola no pasa como procesamiento final', async t => {
  const files = await fixture(t, [{ messageId: 'a', attempt: 1 }], [{ messageId: 'a', status: 'Accepted' }]);
  await assert.rejects(summarize({ ...files, elapsedSeconds: 1, plannedMessages: 1 }), /ACK de cola/);
});
test('latencias entre relojes no comparables y resultados ajenos son rechazados', async t => {
  const files = await fixture(t, [{ messageId: 'a', attempt: 1 }], [{ messageId: 'a', status: 'COMPLETED', latencyMs: 1, clockBasis: 'server-utc' }]);
  await assert.rejects(summarize({ ...files, elapsedSeconds: 1, plannedMessages: 1 }), /reloj comparable/);
  await writeFile(files.outcomesFile, JSON.stringify({ messageId: 'unknown', status: 'COMPLETED' }));
  await assert.rejects(summarize({ ...files, elapsedSeconds: 1, plannedMessages: 1 }), /no ofrecido/);
});
test('corrida sin oferta conserva tasas no evaluables y no acredita exito', async t => {
  const files = await fixture(t, [], []);
  const result = await summarize({ ...files, elapsedSeconds: 1, plannedMessages: 10 });
  assert.equal(result.successRatePct, null); assert.equal(result.notOffered, 10); assert.equal(result.uniqueProcessed, 0);
});
const row = {
  entity_type: 'TRANSFORMER', entity_id: 'T1', month: '2026-01', macro_kwh: '9007199254740993.010', smart_kwh: '0', loss_kwh: '-0.00', loss_pct: null,
  coverage_fraction: '1.000', expected_count: 1, observed_count: 1, quality_status: 'VALID', quality_flags: ['B', 'A'],
  classification: 'NORMAL', data_version: 'd1', topology_version: 't1', normalization_version: 'n1', policy_version: 'p1', reporting_zone: 'America/Bogota', analytics_jar_sha256: 'a'.repeat(64)
};
test('R7 conserva precision decimal y compara flags como conjunto', async t => {
  const files = await fixture(t, [], []);
  const a = await files.write('a.jsonl', [row]);
  const b = await files.write('b.jsonl', [{ ...row, macro_kwh: '9007199254740993.01', loss_kwh: '0', quality_flags: ['A', 'B'] }]);
  assert.equal((await compare(a, b)).equivalent, true);
  await files.write('b.jsonl', [{ ...row, macro_kwh: '9007199254740992.01' }]);
  assert.equal((await compare(a, b)).equivalent, false);
});
test('R7 detecta particiones faltantes, duplicadas y la diferencia entre null y cero', async t => {
  const files = await fixture(t, [], []);
  const a = await files.write('a.jsonl', [row]);
  const b = await files.write('b.jsonl', []);
  assert.equal((await compare(a, b)).leftOnly, 1);
  await files.write('b.jsonl', [row, row]);
  await assert.rejects(compare(a, b), /duplicada/);
  await files.write('b.jsonl', [{ ...row, loss_pct: '0' }]);
  assert.equal((await compare(a, b)).different, 1);
  assert.equal((await compare(await files.write('empty.jsonl', []), await files.write('empty2.jsonl', []))).equivalent, false);
});
test('preflight rechaza comandos ausentes sin iniciar procesos', async t => {
  const files = await fixture(t, [], []);
  const config = join(files.dir, 'config.json');
  await writeFile(config, JSON.stringify({ scenario: 'steady', datasetVersion: 'd1', libraryCommit: 'abc', policyVersion: 'p1', hardwareAndResourceLimits: 'local', plannedMessages: 1, emitterTimeoutSeconds: 5, collectorTimeoutSeconds: 5, targets: { distributed: {} } }));
  await assert.rejects(validate(config, 'distributed'), /emitterCommand/);
});
test('el controlador ejecuta argv con espacios, concilia y conserva cada corrida sin sobrescribir', async t => {
  const files = await fixture(t, [], []);
  const schedule = join(files.dir, 'agenda con espacios.jsonl');
  await writeFile(schedule, 'FIXTURE_OFFLINE_NO_BACKEND\n');
  const digest = await sha256(schedule);
  const adapter = join(files.dir, 'adaptador con espacios.mjs');
  await writeFile(adapter, `import {writeFile} from 'node:fs/promises'; import {join} from 'node:path';
    const [mode,output,runId,digest]=process.argv.slice(2);
    if(mode==='emit') {
      await writeFile(join(output,'sender-manifest.json'),JSON.stringify({runId,scheduleSha256:digest,plannedMessages:1}));
      await writeFile(join(output,'offered.jsonl'),JSON.stringify({messageId:'fixture',attempt:1}));
    } else await writeFile(join(output,'outcomes.jsonl'),JSON.stringify({messageId:'fixture',status:'COMPLETED'}));`);
  const argv = mode => [process.execPath, adapter, mode, '{outputDir}', '{runId}', digest];
  const config = { scenario: 'offline-control-check', datasetVersion: 'synthetic', libraryCommit: 'fixture', policyVersion: 'fixture', hardwareAndResourceLimits: 'local-fixture',
    scheduleFile: schedule, scheduleSha256: digest, plannedMessages: 1, emitterTimeoutSeconds: 10, collectorTimeoutSeconds: 10,
    targets: { distributed: { emitterCommand: argv('emit'), collectorCommand: argv('collect') } } };
  const configFile = join(files.dir, 'config.json'); await writeFile(configFile, JSON.stringify(config));
  const output = join(files.dir, 'resultado con espacios');
  const result = await run(configFile, 'distributed', output);
  assert.equal(result.status, 'COMPLETED'); assert.equal(result.summary.uniqueProcessed, 1);
  await assert.rejects(run(configFile, 'distributed', output), { code: 'EEXIST' });
  await writeFile(schedule, 'changed');
  await assert.rejects(validate(configFile, 'distributed'), /Digest/);
});
test('SSE espera al consumidor y reabre desde cursor aplicado si falla', async () => {
  const values = new Map(); const sources = []; const received = [];
  const storage = { getItem: key => values.get(key), setItem: (key, value) => values.set(key, value) };
  let fail = true;
  const stop = connectGridEvents({ storage, retryDelayMs: 5,
    createEventSource: url => { const handlers = {}; const source = { url, closed: false, addEventListener: (type, fn) => { handlers[type] = fn; }, close() { this.closed = true; }, send: (id, payload) => handlers['grid-event']({ lastEventId: id, data: JSON.stringify(payload) }) }; sources.push(source); return source; },
    onEvent: async event => { if (fail) { fail = false; throw new Error('interrupcion de UI'); } received.push(event.messageId); }
  });
  try {
    sources[0].send('1', { messageId: 'a' }); sources[0].send('2', { messageId: 'b' });
    for (let i = 0; i < 100 && sources.length < 2; i++) await new Promise(resolve => setTimeout(resolve, 5));
    assert.equal(sources.length, 2); assert.equal(sources[0].closed, true); assert.match(sources[1].url, /after=0$/);
    sources[1].send('1', { messageId: 'a' }); sources[1].send('2', { messageId: 'b' });
    for (let i = 0; i < 100 && received.length < 2; i++) await new Promise(resolve => setTimeout(resolve, 5));
    assert.deepEqual(received, ['a', 'b']); assert.equal(values.get('p4-events:http://127.0.0.1:8080'), '2');
  } finally { stop(); }
});
