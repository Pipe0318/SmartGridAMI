import { writeFile, readFile } from 'node:fs/promises';
import { resolve } from 'node:path';
import { offered } from './lib/evidence.mjs';

// Read-only collector for the current P4 API, not a load generator.
const [baseUrl, outputDir, drainSecondsText = '30'] = process.argv.slice(2);
try {
  const url = new URL(baseUrl);
  if (!['http:', 'https:'].includes(url.protocol)) throw new Error('API HTTP(S) requerida');
  const drainSeconds = Number(drainSecondsText);
  if (!Number.isFinite(drainSeconds) || drainSeconds < 0) throw new Error('Drenaje invalido');
  const ids = await offered(resolve(outputDir, 'offered.jsonl'));
  const manifest = JSON.parse((await readFile(resolve(outputDir, 'manifest.json'), 'utf8')).replace(/^\uFEFF/, ''));
  if (manifest.architecture !== 'distributed' || typeof manifest.runId !== 'string') throw new Error('Manifiesto distribuido requerido');
  const terminal = new Map();
  // Sender-side definitive rejections have no job row. They remain distinct from ambiguous errors.
  const rejections = new Set();
  const senderFile = resolve(outputDir, 'sender-rejections.json');
  try {
    const rows = JSON.parse(await readFile(senderFile, 'utf8'));
    if (!Array.isArray(rows)) throw new Error('sender-rejections debe ser un array de IDs');
    for (const id of rows) { if (!ids.has(id)) throw new Error('Rechazo de ID no ofrecido'); rejections.add(id); }
  } catch (error) { if (error.code !== 'ENOENT') throw error; }
  const deadline = performance.now() + drainSeconds * 1000;
  let apiErrors = 0;
  let identityConflict = false;
  do {
    const pending = [...ids.keys()].filter(id => !terminal.has(id));
    // Bound concurrency. Do not launch a request per meter simultaneously.
    for (let start = 0; start < pending.length; start += 16) {
      await Promise.all(pending.slice(start, start + 16).map(async id => {
        try {
          const response = await fetch(new URL(`/api/v1/messages/${encodeURIComponent(id)}`, url), { signal: AbortSignal.timeout(3000) });
          if (response.status === 404) {
            if (rejections.has(id)) terminal.set(id, { messageId: id, status: 'REJECTED' });
            return;
          }
          if (!response.ok) { apiErrors++; return; }
          const row = await response.json();
          if (row.runId !== manifest.runId || row.messageId !== id) { identityConflict = true; return; }
          if (row.status === 'COMPLETED' || row.status === 'DEAD') terminal.set(id, { messageId: id, status: row.status, acceptedAt: row.acceptedAt, completedAt: row.completedAt });
        } catch { apiErrors++; }
      }));
      if (performance.now() >= deadline) break;
    }
    if (terminal.size === ids.size || performance.now() >= deadline) break;
    await new Promise(resolvePromise => setTimeout(resolvePromise, 250));
  } while (performance.now() < deadline);
  if (identityConflict) throw new Error('La API devolvio IDs de otra corrida; no se mezclan resultados');
  const rows = [...ids.keys()].map(id => terminal.get(id) ?? { messageId: id, status: 'UNKNOWN' });
  await writeFile(resolve(outputDir, 'outcomes.jsonl'), rows.map(row => JSON.stringify(row)).join('\n') + (rows.length ? '\n' : ''), { flag: 'wx' });
  await writeFile(resolve(outputDir, 'collector-observation.json'), JSON.stringify({ apiErrors, cutoffAt: new Date().toISOString(), drainSeconds, note: 'DB timestamps retained for diagnostics; no cross-clock latency calculated.' }, null, 2), { flag: 'wx' });
} catch (error) { console.error(error.message); process.exitCode = 1; }
