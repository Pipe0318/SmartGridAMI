// Modelo COD (MVC). Guarda el estado de supervision; no sabe nada del DOM ni de la red.
// IGestionEstadoCOD: lo usa el Controlador para cambiar el estado.
// IEstadoSupervision: lo usa la Vista para leerlo y suscribirse.

const SEVERIDAD = ['NORMAL', 'ADVERTENCIA_SOBRECARGA', 'SOSPECHA_FRAUDE', 'CORTE_ENERGIA'];
export const peor = (a, b) => (SEVERIDAD.indexOf(a) >= SEVERIDAD.indexOf(b) ? a : b);

export class ModeloCOD {
  #oyentes = [];
  sesion = null;
  conectado = false;
  circuitos = new Map();
  transformadores = new Map();
  novedades = [];
  seleccionado = null;
  detalle = null;

  // ---- IEstadoSupervision
  suscribir(oyente) { this.#oyentes.push(oyente); }

  tiene(permiso) { return Boolean(this.sesion?.permisos.includes(permiso)); }

  conteoPorEstado() {
    const conteo = Object.fromEntries(SEVERIDAD.map(e => [e, 0]));
    for (const t of this.transformadores.values()) conteo[t.estado]++;
    return conteo;
  }

  // ---- IGestionEstadoCOD
  #avisar(que) { for (const oyente of this.#oyentes) oyente(que); }

  fijarSesion(sesion) {
    this.sesion = sesion;
    if (!sesion) {
      this.circuitos.clear();
      this.transformadores.clear();
      this.novedades = [];
      this.seleccionado = this.detalle = null;
    }
    this.#avisar('sesion');
  }

  fijarConexion(conectado) {
    this.conectado = conectado;
    this.#avisar('conexion');
  }

  cargarFoto({ circuitos, transformadores }) {
    this.circuitos = new Map(circuitos.map(c => [c.id, { ...c }]));
    this.transformadores = new Map(transformadores.map(t => [t.id, { ...t }]));
    this.#avisar('foto');
  }

  aplicarCambio(cambio) {
    const t = this.transformadores.get(cambio.transformadorId);
    if (!t) return;
    t.estado = cambio.estadoTransformador;
    const circuito = this.circuitos.get(t.circuitoId);
    if (circuito) {
      circuito.estado = [...this.transformadores.values()]
        .filter(x => x.circuitoId === circuito.id)
        .reduce((estado, x) => peor(estado, x.estado), 'NORMAL');
    }
    this.novedades = [cambio, ...this.novedades].slice(0, 40);
    this.#avisar('cambio');
  }

  seleccionar(id, detalle) {
    this.seleccionado = id;
    this.detalle = detalle;
    this.#avisar('detalle');
  }
}
