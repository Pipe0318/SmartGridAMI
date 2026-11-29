// datos completamente ficticios para probar c14 sin depender de la api de p4
export const STATES={NORMAL:{label:'Normal',rank:0},UNKNOWN:{label:'Sin datos',rank:1},OVERLOAD_WARNING:{label:'Sobrecarga',rank:2},FRAUD_SUSPECTED:{label:'Sospecha de fraude',rank:3},POWER_OUTAGE:{label:'Corte de energía',rank:4}};
const inventory=[
  {id:'TR-101',circuit:'CT-01',zone:'Norte',name:'Estación Norte 1',lat:3.484,lon:-76.514,state:'NORMAL',voltage:121.3,meters:3},
  {id:'TR-102',circuit:'CT-01',zone:'Norte',name:'Estación Norte 2',lat:3.494,lon:-76.493,state:'OVERLOAD_WARNING',voltage:118.7,meters:2},
  {id:'TR-103',circuit:'CT-02',zone:'Norte',name:'Estación Norte 3',lat:3.468,lon:-76.485,state:'NORMAL',voltage:120.5,meters:2},
  {id:'TR-201',circuit:'CT-03',zone:'Centro',name:'Estación Centro 1',lat:3.453,lon:-76.530,state:'NORMAL',voltage:120.1,meters:3},
  {id:'TR-202',circuit:'CT-03',zone:'Centro',name:'Estación Centro 2',lat:3.442,lon:-76.507,state:'POWER_OUTAGE',voltage:0,meters:2},
  {id:'TR-203',circuit:'CT-04',zone:'Centro',name:'Estación Centro 3',lat:3.425,lon:-76.490,state:'FRAUD_SUSPECTED',voltage:119.8,meters:2},
  {id:'TR-301',circuit:'CT-05',zone:'Sur',name:'Estación Sur 1',lat:3.407,lon:-76.522,state:'NORMAL',voltage:121.0,meters:3},
  {id:'TR-302',circuit:'CT-05',zone:'Sur',name:'Estación Sur 2',lat:3.388,lon:-76.507,state:'NORMAL',voltage:120.9,meters:2},
  {id:'TR-303',circuit:'CT-06',zone:'Sur',name:'Estación Sur 3',lat:3.396,lon:-76.477,state:'UNKNOWN',voltage:null,meters:2}
];
const events=[
  {id:'EV-004',transformer:'TR-202',code:'LAST_GASP',description:'Pérdida de suministro',priority:1,time:'09:42:18',state:'POWER_OUTAGE'},
  {id:'EV-003',transformer:'TR-203',code:'TAMPER',description:'Alarma de manipulación',priority:1,time:'09:38:54',state:'FRAUD_SUSPECTED'},
  {id:'EV-002',transformer:'TR-102',code:'OVERLOAD',description:'Advertencia de sobrecarga',priority:2,time:'09:31:12',state:'OVERLOAD_WARNING'},
  {id:'EV-001',transformer:'TR-101',code:'DIELECTRIC_OIL_DEGRADATION',description:'Reporte de campo: aceite degradado',priority:3,time:'09:15:06',state:'UNKNOWN'}
];
const balances=[{circuit:'CT-01',month:'2026-01',injected:18000,consumed:16900},{circuit:'CT-02',month:'2026-01',injected:11500,consumed:11000},{circuit:'CT-03',month:'2026-01',injected:22100,consumed:19300},{circuit:'CT-04',month:'2026-01',injected:14200,consumed:11900},{circuit:'CT-05',month:'2026-01',injected:18400,consumed:17800},{circuit:'CT-06',month:'2026-01',injected:13000,consumed:12500}];
export class FixtureProvider {
  async snapshot(){return structuredClone({mode:'demo',timestamp:'2026-01-15 09:42:18',transformers:inventory,events,balances});}
}
// contrato interno de presentacion, no define los endpoints de las dos arquitecturas
export function filterGrid(items,{zone='all',circuit='all',state='all',query=''}={}){
  const q=query.trim().toLocaleLowerCase('es');
  return items.filter(t=>(zone==='all'||t.zone===zone)&&(circuit==='all'||t.circuit===circuit)&&(state==='all'||t.state===state)&&(!q||[t.id,t.name,t.circuit,t.zone].some(v=>v.toLocaleLowerCase('es').includes(q))));
}
export function summarize(items){
  const counts=Object.fromEntries(Object.keys(STATES).map(k=>[k,0]));
  for(const t of items){if(!(t.state in counts))throw new Error('estado invalido');counts[t.state]++;}
  return {transformers:items.length,circuits:new Set(items.map(t=>t.circuit)).size,meters:items.reduce((sum,t)=>sum+t.meters,0),counts};
}
export function project(lat,lon){return {x:60+(lon+76.55)/0.09*500,y:36+(3.51-lat)/0.14*345};}
export function metersFor(t){return Array.from({length:t.meters},(_,i)=>({id:`SM-${t.id.slice(3)}-${String(i+1).padStart(2,'0')}`}));}
// solo se calcula una diferencia ilustrativa sobre agregados demo, no se implementa r7 aqui
export function illustrativeBalance(row){return {...row,loss:row.injected-row.consumed,percent:row.injected>0?(row.injected-row.consumed)/row.injected*100:null};}
export function escapeHtml(value){return String(value??'—').replace(/[&<>"']/g,ch=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[ch]));}
