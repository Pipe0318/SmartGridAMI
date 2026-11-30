// C15. Aplicacion movil de campo. Si no hay senal, el reporte queda guardado en el equipo y se
// reenvia despues con el mismo idMensaje (el servidor descarta repetidos).
const $ = s => document.querySelector(s);
const COLA = 'reportes-pendientes';
let token = '';
let tipo = '';

const leerCola = () => JSON.parse(localStorage.getItem(COLA) || '[]');
const guardarCola = lista => localStorage.setItem(COLA, JSON.stringify(lista));
const decir = texto => { $('#mensaje').textContent = texto; };

async function pedir(metodo, ruta, cuerpo) {
  const r = await fetch(ruta, {
    method: metodo,
    headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: cuerpo ? JSON.stringify(cuerpo) : undefined,
  });
  const datos = await r.json().catch(() => ({}));
  if (!r.ok) throw Object.assign(new Error(datos.detalle || datos.error || `Error ${r.status}`), { codigo: r.status });
  return datos;
}

function mostrarPendientes() {
  const n = leerCola().length;
  $('#pendientes').hidden = n === 0;
  $('#pendientes').textContent = `${n} reporte(s) esperando señal`;
}

async function enviarPendientes() {
  if (!token) return;
  for (const reporte of leerCola()) {
    try {
      const r = await pedir('POST', '/api/campo/reportes', reporte);
      decir(`Reporte ${r.estado === 'DUPLICADO' ? 'ya recibido' : 'enviado'} (${reporte.transformadorId})`);
    } catch (error) {
      // sin red o servidor caido: se deja para despues; rechazado: se avisa y se descarta
      if (!error.codigo || error.codigo >= 500) break;
      if (error.codigo === 401) break;
      decir(`Rechazado: ${error.message}`);
    }
    guardarCola(leerCola().filter(x => x.idMensaje !== reporte.idMensaje));
  }
  mostrarPendientes();
}

$('#ingreso').addEventListener('submit', async ev => {
  ev.preventDefault();
  try {
    const sesion = await pedir('POST', '/api/auth/login', Object.fromEntries(new FormData(ev.target)));
    token = sesion.token;
    const menu = await pedir('GET', '/api/campo/menu');
    $('#menu').replaceChildren(...Object.entries(menu).map(([codigo, regla]) => {
      const b = document.createElement('button');
      b.type = 'button';
      b.textContent = `${regla.descripcion} · prioridad ${regla.prioridad}`;
      b.addEventListener('click', () => {
        tipo = codigo;
        document.querySelectorAll('#menu button').forEach(x => x.classList.toggle('elegido', x === b));
      });
      return b;
    }));
    ev.target.hidden = true;
    ev.target.reset();
    $('#reporte').hidden = false;
    decir(`Hola ${sesion.nombre}`);
    await enviarPendientes();
  } catch (error) {
    decir(error.message);
  }
});

$('#reporte').addEventListener('submit', async ev => {
  ev.preventDefault();
  if (!tipo) return decir('Primero escoge el evento');
  const datos = Object.fromEntries(new FormData(ev.target));
  const ahora = new Date(Date.now() - new Date().getTimezoneOffset() * 60000);
  guardarCola([...leerCola(), {
    ...datos, tipoEvento: tipo, idMensaje: `campo-${crypto.randomUUID()}`,
    fechaHora: ahora.toISOString().slice(0, 19).replace('T', ' '),
  }]);
  ev.target.reset();
  decir('Reporte guardado, enviando…');
  await enviarPendientes();
});

$('#salir').addEventListener('click', async () => {
  await pedir('POST', '/api/auth/logout').catch(() => {});
  token = '';
  $('#reporte').hidden = true;
  $('#ingreso').hidden = false;
  decir('Sesión cerrada');
});

window.addEventListener('online', enviarPendientes);
setInterval(enviarPendientes, 15000);
mostrarPendientes();
