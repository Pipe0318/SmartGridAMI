import { readFile, mkdir, writeFile, open } from 'node:fs/promises';
import { spawn } from 'node:child_process';
import { resolve, dirname } from 'node:path';
import { pathToFileURL } from 'node:url';
import { randomUUID } from 'node:crypto';
import { sha256, summarize } from './lib/evidence.mjs';

export async function validate(configFile, architecture) {
  const file = resolve(configFile);
  const config = JSON.parse((await readFile(file, 'utf8')).replace(/^\uFEFF/, ''));
  if (!['monolith', 'distributed'].includes(architecture)) throw new Error('Destino: monolith o distributed');
  for (const key of ['scenario', 'datasetVersion', 'libraryCommit', 'policyVersion', 'hardwareAndResourceLimits'])
    if (typeof config[key] !== 'string' || !config[key].trim() || /PENDING|TEMPLATE/.test(config[key])) throw new Error(`Falta ${key}`);
  if (!Number.isSafeInteger(config.plannedMessages) || config.plannedMessages < 1) throw new Error('plannedMessages invalido');
  if (config.maxIds != null && (!Number.isSafeInteger(config.maxIds) || config.maxIds < 1)) throw new Error('maxIds invalido');
  for (const key of ['emitterTimeoutSeconds', 'collectorTimeoutSeconds'])
    if (!Number.isFinite(config[key]) || config[key] <= 0) throw new Error(`Falta ${key}`);
  const target = config.targets?.[architecture];
  for (const key of ['emitterCommand', 'collectorCommand']) {
    if (!Array.isArray(target?.[key]) || !target[key].length || target[key].some(x => typeof x !== 'string' || !x.trim()))
      throw new Error(`Falta targets.${architecture}.${key}; no se ejecuta un sustituto del companero`);
  }
  const scheduleFile = resolve(dirname(file), config.scheduleFile);
  const digest = await sha256(scheduleFile);
  if (digest !== config.scheduleSha256) throw new Error('Digest de agenda distinto al manifiesto');
  return { config, target, scheduleFile, configFile: file };
}

function command(argv, variables) {
  return argv.map(arg => arg.replace(/\{(runId|outputDir|scheduleFile)\}/g, (_, key) => variables[key]));
}

async function execute(argv, seconds, cwd, output) {
  const stdout = await open(`${output}.stdout.log`, 'wx');
  const stderr = await open(`${output}.stderr.log`, 'wx');
  try {
    await new Promise((resolvePromise, reject) => {
      const child = spawn(argv[0], argv.slice(1), { cwd, shell: false, windowsHide: true, stdio: ['ignore', stdout.fd, stderr.fd] });
      let timedOut = false;
      const timer = setTimeout(() => { timedOut = true; child.kill(); }, seconds * 1000);
      child.once('error', error => { clearTimeout(timer); reject(error); });
      child.once('close', code => {
        clearTimeout(timer);
        if (timedOut) reject(new Error(`Timeout de ${seconds}s; conservar evidencia y comprobar que el comando termino`));
        else if (code !== 0) reject(new Error(`Comando termino con codigo ${code}; ver ${output}.stderr.log`));
        else resolvePromise();
      });
    });
  } finally { await stdout.close(); await stderr.close(); }
}

export async function run(configFile, architecture, outputDir) {
  const { config, target, scheduleFile } = await validate(configFile, architecture);
  const output = resolve(outputDir);
  await mkdir(dirname(output), { recursive: true });
  await mkdir(output); // Never overwrite a previous run.
  const runId = `${architecture}-${randomUUID()}`;
  const manifest = { ...config, architecture, runId, status: 'RUNNING', startedAt: new Date().toISOString() };
  const manifestFile = resolve(output, 'manifest.json');
  await writeFile(manifestFile, JSON.stringify(manifest, null, 2));
  const start = performance.now();
  try {
    const variables = { runId, outputDir: output, scheduleFile };
    await execute(command(target.emitterCommand, variables), config.emitterTimeoutSeconds, dirname(resolve(configFile)), resolve(output, 'emitter'));
    const sender = JSON.parse((await readFile(resolve(output, 'sender-manifest.json'), 'utf8')).replace(/^\uFEFF/, ''));
    if (sender.scheduleSha256 !== config.scheduleSha256 || sender.runId !== runId || sender.plannedMessages !== config.plannedMessages)
      throw new Error('El manifiesto del emisor no coincide con agenda, corrida o plan');
    await execute(command(target.collectorCommand, variables), config.collectorTimeoutSeconds, dirname(resolve(configFile)), resolve(output, 'collector'));
    const elapsedSeconds = (performance.now() - start) / 1000;
    // Re-read the agenda after the run; a changed source invalidates the comparison.
    if (await sha256(scheduleFile) !== config.scheduleSha256) throw new Error('La agenda cambio durante la corrida');
    manifest.summary = await summarize({ offeredFile: resolve(output, 'offered.jsonl'), outcomesFile: resolve(output, 'outcomes.jsonl'), elapsedSeconds, plannedMessages: config.plannedMessages, maxIds: config.maxIds ?? 1000000 });
    manifest.status = 'COMPLETED';
  } catch (error) {
    manifest.status = 'FAILED'; manifest.error = error.message; throw error;
  } finally {
    manifest.endedAt = new Date().toISOString();
    await writeFile(manifestFile, JSON.stringify(manifest, null, 2));
  }
  return manifest;
}

if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) {
  const [mode, config, architecture, output] = process.argv.slice(2);
  try {
    if (mode === 'preflight' && config && architecture) { await validate(config, architecture); console.log('Preflight correcto; no se ejecuto carga.'); }
    else if (mode === 'run' && config && architecture && output) console.log(JSON.stringify((await run(config, architecture, output)).summary, null, 2));
    else throw new Error('Uso: node run.mjs preflight CONFIG monolith|distributed | run CONFIG DESTINO DIRECTORIO_NUEVO');
  } catch (error) { console.error(error.message); process.exitCode = 1; }
}
