import { createReadStream } from 'node:fs';
import { createInterface } from 'node:readline';
import { createHash } from 'node:crypto';

export async function sha256(file) {
  const hash = createHash('sha256');
  for await (const chunk of createReadStream(file)) hash.update(chunk);
  return hash.digest('hex');
}

export async function* jsonl(file) {
  const stream = createReadStream(file, { encoding: 'utf8' });
  const lines = createInterface({ input: stream, crlfDelay: Infinity });
  let line = 0;
  try {
    for await (let text of lines) {
      line++;
      if (line === 1) text = text.replace(/^\uFEFF/, '');
      if (!text.trim()) continue;
      try {
        const row = JSON.parse(text);
        if (!row || Array.isArray(row) || typeof row !== 'object') throw new Error('objeto requerido');
        yield row;
      } catch (error) { throw new Error(`${file}:${line}: ${error.message}`); }
    }
  } finally { lines.close(); stream.destroy(); }
}

export function messageId(row) {
  if (typeof row.messageId !== 'string' || !row.messageId.trim() || row.messageId.length > 256)
    throw new Error('messageId invalido');
  return row.messageId;
}

export async function offered(file, maxIds = 1000000) {
  const ids = new Map();
  for await (const row of jsonl(file)) {
    const id = messageId(row);
    if (!Number.isSafeInteger(row.attempt) || row.attempt < 1) throw new Error(`Intento invalido: ${id}`);
    if (!ids.has(id)) {
      if (ids.size >= maxIds) throw new Error(`Se excedio maxIds=${maxIds}; no se trunca evidencia`);
      ids.set(id, new Set());
    }
    if (ids.get(id).has(row.attempt)) throw new Error(`Intento duplicado en log: ${id}/${row.attempt}`);
    if (ids.get(id).size >= 100) throw new Error(`Mas de 100 intentos por ID: ${id}; revisar politica de retry`);
    ids.get(id).add(row.attempt);
  }
  return ids;
}

// Nearest-rank percentiles. Only same-client monotonic measurements are admitted.
function percentile(sorted, p) { return sorted.length ? sorted[Math.ceil(p * sorted.length) - 1] : null; }

export async function summarize({ offeredFile, outcomesFile, elapsedSeconds, plannedMessages, maxIds = 1000000 }) {
  if (!Number.isFinite(elapsedSeconds) || elapsedSeconds <= 0) throw new Error('Duracion invalida');
  const ids = await offered(offeredFile, maxIds);
  if (!Number.isSafeInteger(plannedMessages) || plannedMessages < ids.size) throw new Error('Plan invalido o hay mas IDs ofrecidos que planificados');
  const outcomes = new Map();
  const rank = { UNKNOWN: 0, REJECTED: 1, DEAD: 2, COMPLETED: 3 };
  let observations = 0;
  for await (const row of jsonl(outcomesFile)) {
    const id = messageId(row);
    if (!ids.has(id)) throw new Error(`Resultado de ID no ofrecido: ${id}`);
    if (!Object.hasOwn(rank, row.status)) throw new Error(`Estado final invalido: ${row.status}; un ACK de cola no es un COMPLETED`);
    if (row.latencyMs != null && (row.clockBasis !== 'same-client-monotonic' || !Number.isFinite(row.latencyMs) || row.latencyMs < 0))
      throw new Error(`Latencia sin reloj comparable: ${id}`);
    const prior = outcomes.get(id);
    if (!prior || rank[row.status] > rank[prior.status]) outcomes.set(id, row);
    observations++;
  }
  let processed = 0, rejected = 0, dead = 0, attempts = 0;
  const latencies = [];
  for (const [id, tries] of ids) {
    attempts += tries.size;
    const result = outcomes.get(id);
    if (result?.status === 'COMPLETED') {
      processed++;
      if (result.latencyMs != null) latencies.push(result.latencyMs);
    } else if (result?.status === 'DEAD') { rejected++; dead++; }
    else if (result?.status === 'REJECTED') rejected++;
  }
  latencies.sort((a, b) => a - b);
  const unknown = ids.size - processed - rejected;
  const rate = n => ids.size ? 100 * n / ids.size : null;
  return {
    plannedMessages, notOffered: plannedMessages - ids.size, uniqueOffered: ids.size,
    attempts, retryAttempts: attempts - ids.size, outcomeObservations: observations,
    uniqueProcessed: processed, uniqueRejected: rejected, deadSubset: dead, unknownAtCutoff: unknown,
    reconciled: ids.size === processed + rejected + unknown,
    successRatePct: rate(processed), rejectedRatePct: rate(rejected), missingRatePct: rate(unknown),
    elapsedSeconds, throughputPerSecond: processed / elapsedSeconds,
    measurementWindow: 'controller-start-through-collector-finish-including-drain',
    latency: { clockBasis: 'same-client-monotonic', sampleSize: latencies.length,
      percentileMethod: 'nearest-rank', p50Ms: percentile(latencies, .5), p95Ms: percentile(latencies, .95), p99Ms: percentile(latencies, .99) }
  };
}
