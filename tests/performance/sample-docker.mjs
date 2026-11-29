import { open } from 'node:fs/promises';
import { execFile } from 'node:child_process';
import { promisify } from 'node:util';

const exec = promisify(execFile);
const [outputFile, secondsText, intervalText, ...containers] = process.argv.slice(2);
let output;
let interrupted = false;
try {
  const seconds = Number(secondsText), intervalMs = Number(intervalText);
  if (!outputFile || !Number.isFinite(seconds) || seconds <= 0 || !Number.isFinite(intervalMs) || intervalMs < 1000
      || !containers.length || containers.some(id => !/^[a-zA-Z0-9][a-zA-Z0-9_.-]*$/.test(id)))
    throw new Error('Uso: node sample-docker.mjs SALIDA_NUEVA.jsonl SEGUNDOS INTERVALO_MS ID_CONTENEDOR... (intervalo >=1000)');
  output = await open(outputFile, 'wx');
  process.on('SIGINT', () => { interrupted = true; });
  process.on('SIGTERM', () => { interrupted = true; });
  const start = performance.now();
  let samples = 0;
  while (!interrupted && performance.now() - start < seconds * 1000) {
    const sampleStart = performance.now();
    const sampleAt = new Date().toISOString();
    const { stdout } = await exec('docker', ['stats', '--no-stream', '--format', '{{json .}}', ...containers], {
      windowsHide: true, timeout: 15000, maxBuffer: 1024 * 1024
    });
    const rows = stdout.trim().split(/\r?\n/).filter(Boolean).map(line => JSON.parse(line));
    if (rows.length !== containers.length) throw new Error('Muestreo incompleto: falta algun contenedor seleccionado');
    await output.write(JSON.stringify({ type: 'resource-sample', sampleAt, elapsedMs: sampleStart - start,
      collectionMs: performance.now() - sampleStart, requestedContainers: containers, rawDockerStats: rows }) + '\n');
    samples++;
    const wait = Math.max(0, Math.min(intervalMs - (performance.now() - sampleStart), seconds * 1000 - (performance.now() - start)));
    if (wait > 0 && !interrupted) await new Promise(resolve => setTimeout(resolve, wait));
  }
  await output.write(JSON.stringify({ type: 'resource-end', observedSeconds: (performance.now() - start) / 1000,
    requestedSeconds: seconds, interrupted, samples }) + '\n');
} catch (error) {
  if (output) await output.write(JSON.stringify({ type: 'resource-error', message: error.message }) + '\n');
  console.error(error.message); process.exitCode = 1;
} finally { if (output) await output.close(); }
