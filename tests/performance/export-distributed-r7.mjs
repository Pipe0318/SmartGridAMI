import { open, unlink } from 'node:fs/promises';
import { canonical } from './compare-r7.mjs';

const [baseUrl, runId, outputFile] = process.argv.slice(2);
let output;
try {
  if (!baseUrl || !runId || !outputFile) throw new Error('Uso: node export-distributed-r7.mjs API RUN_ID SALIDA_NUEVA.jsonl');
  const base = new URL(baseUrl);
  if (!['http:', 'https:'].includes(base.protocol)) throw new Error('API HTTP(S) requerida');
  const get = async path => {
    const response = await fetch(new URL(path, base), { signal: AbortSignal.timeout(10000) });
    if (!response.ok) throw new Error(`API no disponible: ${response.status}`);
    return response.json();
  };
  const run = await get(`/api/v1/runs/${encodeURIComponent(runId)}`);
  if (run.status !== 'COMPLETED' || !Array.isArray(run.partitions) || run.expected !== run.partitions.length || run.expected < 1)
    throw new Error('El run anual no esta completo; no se exporta una consolidacion parcial');
  const seen = new Set();
  const plans = new Set();
  let requestFingerprint;
  output = await open(outputFile, 'wx');
  for (const partition of run.partitions) {
    if (partition.status !== 'COMPLETED' || plans.has(partition.circuitId)) throw new Error('Particion incompleta/duplicada');
    plans.add(partition.circuitId);
    const message = await get(`/api/v1/messages/${encodeURIComponent(partition.messageId)}`);
    const result = message.result;
    if (message.status !== 'COMPLETED' || result?.circuitId !== partition.circuitId || result.request?.runId !== runId || result.months?.length !== 12)
      throw new Error('Resultado anual incompatible con el manifiesto');
    const request = result.request;
    if (result.analyticsJarSha256 !== request.analyticsJarSha256 || result.reportingZone !== request.reportingZone) throw new Error('JAR/zona ejecutados no coinciden con la solicitud');
    const fingerprint = JSON.stringify([request.year, request.dataVersion, request.topologyVersion, request.normalizationVersion, request.policyVersion, result.reportingZone, result.analyticsJarSha256]);
    if (requestFingerprint && fingerprint !== requestFingerprint) throw new Error('Versiones o zona mezcladas entre particiones');
    requestFingerprint = fingerprint;
    const months = [...result.months].sort((a, b) => a.month.localeCompare(b.month));
    for (let index = 0; index < 12; index++) {
      const expectedMonth = `${request.year}-${String(index + 1).padStart(2, '0')}`;
      const month = months[index];
      if (month.month !== expectedMonth || !Array.isArray(month.transformers)) throw new Error('Faltan meses/poblacion');
      for (const [kind, balances] of [['CIRCUIT', [month.circuit]], ['TRANSFORMER', month.transformers]]) {
        for (const balance of balances) {
          if (balance.month !== expectedMonth || balance.circuitId?.value !== partition.circuitId) throw new Error('Resultado fuera de su particion');
          const row = canonical({
            entity_type: kind, entity_id: kind === 'CIRCUIT' ? balance.circuitId.value : balance.transformerId.value, month: expectedMonth,
            macro_kwh: balance.macroKwh, smart_kwh: balance.smartKwh, loss_kwh: balance.lossKwh, loss_pct: balance.lossPct,
            coverage_fraction: balance.coverageFraction, quality_status: balance.qualityStatus, quality_flags: balance.qualityFlags,
            expected_count: kind === 'CIRCUIT' ? balance.expectedTransformerCount : balance.expectedSmartMeterCount,
            observed_count: kind === 'CIRCUIT' ? balance.observedTransformerCount : balance.observedSmartMeterCount,
            classification: balance.classification, data_version: request.dataVersion, topology_version: request.topologyVersion,
            normalization_version: request.normalizationVersion, policy_version: request.policyVersion,
            reporting_zone: result.reportingZone, analytics_jar_sha256: result.analyticsJarSha256
          });
          const key = JSON.stringify([row.entity_type, row.entity_id, row.month]);
          if (seen.has(key)) throw new Error('Resultado entidad/mes duplicado');
          seen.add(key);
          await output.write(`${JSON.stringify(row)}\n`);
        }
      }
    }
  }
  await output.close(); output = null;
  console.log(`Exportadas ${seen.size} filas de ${plans.size} particiones completas.`);
} catch (error) {
  if (output) { await output.close(); await unlink(outputFile); }
  console.error(error.message); process.exitCode = 1;
}
