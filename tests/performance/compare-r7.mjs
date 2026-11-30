import { resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
import { jsonl } from './lib/evidence.mjs';

const decimals = ['macro_kwh', 'smart_kwh', 'loss_kwh', 'loss_pct', 'coverage_fraction'];
const tokens = ['quality_status', 'classification', 'data_version', 'topology_version', 'normalization_version', 'policy_version', 'reporting_zone', 'analytics_jar_sha256'];
const allowed = new Set(['entity_type', 'entity_id', 'month', 'expected_count', 'observed_count', 'quality_flags', ...decimals, ...tokens]);

export function decimal(value) {
  if (value === null) return null;
  // Decimal strings retain BigDecimal precision; never round through a JS Number.
  if (typeof value !== 'string' || !/^-?\d+(\.\d+)?$/.test(value)) throw new Error('Energia/porcentaje debe ser decimal textual o null');
  let [integer, fraction = ''] = value.split('.');
  const negative = integer.startsWith('-');
  integer = integer.replace(/^-/, '').replace(/^0+(?=\d)/, '');
  fraction = fraction.replace(/0+$/, '');
  const magnitude = integer + (fraction ? `.${fraction}` : '');
  return negative && magnitude !== '0' ? `-${magnitude}` : magnitude;
}

export function canonical(row) {
  if (Object.keys(row).some(key => !allowed.has(key))) throw new Error('Campo R7 no reconocido; acordar el contrato antes de comparar');
  if (!['TRANSFORMER', 'CIRCUIT'].includes(row.entity_type) || typeof row.entity_id !== 'string' || !row.entity_id.trim()
      || !/^\d{4}-(0[1-9]|1[0-2])$/.test(row.month)) throw new Error('Clave entidad/mes invalida');
  const result = { entity_type: row.entity_type, entity_id: row.entity_id, month: row.month };
  for (const key of decimals) result[key] = decimal(row[key]);
  for (const key of tokens) {
    if (typeof row[key] !== 'string' || !row[key]) throw new Error(`Falta ${key}`);
    result[key] = row[key];
  }
  if (!/^[0-9a-f]{64}$/.test(row.analytics_jar_sha256)) throw new Error('Huella del JAR R7 invalida');
  for (const key of ['expected_count', 'observed_count']) {
    if (!Number.isSafeInteger(row[key]) || row[key] < 0) throw new Error(`Poblacion invalida: ${key}`);
    result[key] = row[key];
  }
  if (row.observed_count > row.expected_count) throw new Error('Poblacion observada supera la esperada');
  if (!Array.isArray(row.quality_flags) || row.quality_flags.some(flag => typeof flag !== 'string')
      || new Set(row.quality_flags).size !== row.quality_flags.length) throw new Error('Flags invalidos/duplicados');
  result.quality_flags = [...row.quality_flags].sort();
  return result;
}

function key(row) { return JSON.stringify([row.entity_type, row.entity_id, row.month]); }
export async function compare(leftFile, rightFile, maxRows = 1000000) {
  const left = new Map();
  let leftRows = 0, rightRows = 0, different = 0, rightOnly = 0;
  const details = [];
  const note = value => { if (details.length < 20) details.push(value); };
  for await (const row of jsonl(leftFile)) {
    const value = canonical(row), id = key(value);
    if (left.has(id)) throw new Error(`Particion duplicada en baseline: ${id}`);
    if (++leftRows > maxRows) throw new Error('Se excedio maxRows; no se trunca evidencia');
    left.set(id, JSON.stringify(value));
  }
  const seen = new Set();
  for await (const row of jsonl(rightFile)) {
    const value = canonical(row), id = key(value);
    if (seen.has(id)) throw new Error(`Particion duplicada en distribuido: ${id}`);
    if (++rightRows > maxRows) throw new Error('Se excedio maxRows; no se trunca evidencia');
    seen.add(id);
    if (!left.has(id)) { rightOnly++; note({ id, reason: 'DISTRIBUTED_ONLY' }); }
    else if (left.get(id) !== JSON.stringify(value)) { different++; note({ id, reason: 'DIFFERENT_VALUES_OR_METADATA' }); }
  }
  let leftOnly = 0;
  for (const id of left.keys()) if (!seen.has(id)) { leftOnly++; note({ id, reason: 'BASELINE_ONLY' }); }
  return { equivalent: leftRows > 0 && rightRows > 0 && leftOnly === 0 && rightOnly === 0 && different === 0,
    leftRows, rightRows, leftOnly, rightOnly, different, details };
}

if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) {
  try {
    const [left, right] = process.argv.slice(2);
    if (!left || !right) throw new Error('Uso: node compare-r7.mjs MONOLITO.jsonl DISTRIBUIDO.jsonl');
    const result = await compare(left, right);
    console.log(JSON.stringify(result, null, 2));
    if (!result.equivalent) process.exitCode = 1;
  } catch (error) { console.error(error.message); process.exitCode = 1; }
}
