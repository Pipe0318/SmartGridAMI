// Controlador COD (MVC). Recibe las acciones del operador desde la Vista (IAccionesOperador),
// llama a los servicios del COD y actualiza el Modelo (IGestionEstadoCOD).
import { ModeloCOD } from './modelo.js';
import { VistaCOD } from './vista.js';
import { ServiciosCOD } from './servicios.js';

const ANIO = 2025;
const modelo = new ModeloCOD();
const vista = new VistaCOD(modelo);
const servicios = new ServiciosCOD();
let cerrarCanal = null;

/** Ejecuta una accion y muestra el error en pantalla en vez de dejarlo en la consola. */
async function intentar(accion) {
  try {
    await accion();
    return true;
  } catch (error) {
    if (error.codigo === 401 && modelo.sesion) terminarSesion();
    vista.aviso(error.message);
    return false;
  }
}

function terminarSesion() {
  cerrarCanal?.();
  cerrarCanal = null;
  servicios.token = '';
  sessionStorage.removeItem('sesion');
  modelo.fijarSesion(null);
}

function empezar(sesion) {
  servicios.token = sesion.token;
  sessionStorage.setItem('sesion', JSON.stringify(sesion));
  modelo.fijarSesion(sesion);
  cerrarCanal = servicios.escucharMapa({
    alCambiarConexion: ok => modelo.fijarConexion(ok),
    alRecibir: mensaje => {
      if (mensaje.tipo === 'foto') modelo.cargarFoto(mensaje.datos);
      else if (mensaje.tipo === 'cambio') {
        modelo.aplicarCambio(mensaje);
        if (mensaje.transformadorId === modelo.seleccionado) refrescarDetalle();
      }
    },
  });
}

let pendiente = null;
function refrescarDetalle() {
  // varias novedades seguidas del mismo transformador generan una sola consulta
  clearTimeout(pendiente);
  pendiente = setTimeout(() => modelo.seleccionado && acciones.verTransformador(modelo.seleccionado), 600);
}

async function cargarAsignaciones() {
  const datos = await servicios.pedir('GET', '/api/cod/asignaciones');
  vista.pintarAsignaciones(datos.asignaciones, datos.opciones, modelo.tiene('asignaciones.gestionar'));
}

async function cargarUsuarios() {
  const [usuarios, roles] = await Promise.all([
    servicios.pedir('GET', '/api/cod/usuarios'), servicios.pedir('GET', '/api/cod/roles')]);
  vista.pintarUsuarios(usuarios, roles);
}

async function seguirCalculo() {
  const estado = await servicios.pedir('GET', '/api/analitica/estado');
  vista.estadoCalculo(estado.particiones ? `${estado.estado}: ${estado.listas}/${estado.particiones} particiones` : estado.estado);
  if (estado.estado === 'EN_CURSO') setTimeout(() => intentar(seguirCalculo), 2000);
}

const acciones = {
  ingresar: async (usuario, clave) => {
    try {
      empezar(await servicios.pedir('POST', '/api/auth/login', { usuario, clave }));
    } catch (error) {
      vista.errorIngreso(error.message);
    }
  },
  salir: async () => {
    await intentar(() => servicios.pedir('POST', '/api/auth/logout'));
    terminarSesion();
  },
  abrir: nombre => intentar(async () => {
    if (nombre === 'balances') {
      vista.meses(ANIO);
      await seguirCalculo();
    } else if (nombre === 'asignaciones') await cargarAsignaciones();
    else if (nombre === 'usuarios') await cargarUsuarios();
  }),
  verTransformador: id => intentar(async () => {
    modelo.seleccionar(id, await servicios.pedir('GET', `/api/cod/transformadores/${encodeURIComponent(id)}`));
  }),
  consultarBalances: filtros => intentar(async () => {
    const consulta = new URLSearchParams(filtros);
    vista.pintarBalances(await servicios.pedir('GET', `/api/analitica/balances?${consulta}`), filtros.nivel);
  }),
  calcular: () => intentar(async () => {
    await servicios.pedir('POST', '/api/analitica/calcular', { anio: ANIO });
    await seguirCalculo();
  }),
  asignar: datos => intentar(async () => {
    await servicios.pedir('POST', '/api/cod/asignaciones', datos);
    await cargarAsignaciones();
  }),
  retirar: fila => intentar(async () => {
    await servicios.pedir('DELETE', `/api/cod/asignaciones?${new URLSearchParams(fila)}`);
    await cargarAsignaciones();
  }),
  guardarUsuario: datos => intentar(async () => {
    await servicios.pedir('POST', '/api/cod/usuarios', datos);
    await cargarUsuarios();
  }),
  desactivar: usuario => intentar(async () => {
    await servicios.pedir('DELETE', `/api/cod/usuarios/${encodeURIComponent(usuario)}`);
    await cargarUsuarios();
  }),
};

vista.enlazar(acciones);
const guardada = sessionStorage.getItem('sesion');
if (guardada) {
  const sesion = JSON.parse(guardada);
  if (sesion.expira * 1000 > Date.now()) empezar(sesion);
}
