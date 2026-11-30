// Comprueba el camino real de un operador: HTTPS + WSS por el gateway, con el certificado verificado.
//   NODE_EXTRA_CA_CERTS=caddy-root.crt AMI_CLAVE_DEMO=... node scripts/experimentos/ver_wss.mjs
const base = process.env.AMI_URL ?? 'https://localhost:8443';
const login = await fetch(`${base}/api/auth/login`, {
  method: 'POST', body: JSON.stringify({ usuario: 'op01', clave: process.env.AMI_CLAVE_DEMO }),
});
if (!login.ok) throw new Error(`login ${login.status}`);
const { token } = await login.json();

const socket = new WebSocket(`${base.replace('https', 'wss')}/ws`);
const limite = setTimeout(() => { console.error('sin respuesta'); process.exit(1); }, 15000);
socket.onopen = () => socket.send(JSON.stringify({ tipo: 'auth', token }));
socket.onmessage = ev => {
  const mensaje = JSON.parse(ev.data);
  if (mensaje.tipo !== 'foto') return;
  console.log(`WSS correcto: foto con ${mensaje.datos.transformadores.length} transformadores y `
    + `${mensaje.datos.circuitos.length} circuito(s) para op01`);
  clearTimeout(limite);
  socket.close();
};
socket.onerror = e => { console.error('error WSS', e.message ?? ''); process.exit(1); };
