// Vista COD (MVC). Pinta lo que hay en el Modelo (IEstadoSupervision) y le entrega al
// Controlador las acciones del operador (IAccionesOperador). Todo va con textContent.

const COLORES = { NORMAL: '#2e8b57', ADVERTENCIA_SOBRECARGA: '#d98a00', SOSPECHA_FRAUDE: '#7b3fb5', CORTE_ENERGIA: '#c62828' };
const NOMBRES = { NORMAL: 'Normal', ADVERTENCIA_SOBRECARGA: 'Sobrecarga / tension', SOSPECHA_FRAUDE: 'Fraude', CORTE_ENERGIA: 'Corte' };

const $ = selector => document.querySelector(selector);

function elemento(etiqueta, texto, clase) {
  const e = document.createElement(etiqueta);
  if (texto !== undefined && texto !== null) e.textContent = texto;
  if (clase) e.className = clase;
  return e;
}

function tabla(destino, columnas, filas, { claseDe, accion } = {}) {
  const cabeza = elemento('thead');
  const trCabeza = elemento('tr');
  columnas.forEach(c => trCabeza.append(elemento('th', c.titulo)));
  if (accion) trCabeza.append(elemento('th', ''));
  cabeza.append(trCabeza);
  const cuerpo = elemento('tbody');
  for (const fila of filas) {
    const tr = elemento('tr', null, claseDe?.(fila));
    columnas.forEach(c => tr.append(elemento('td', c.valor(fila))));
    if (accion) {
      const boton = elemento('button', accion.texto);
      boton.addEventListener('click', () => accion.hacer(fila));
      const td = elemento('td');
      td.append(boton);
      tr.append(td);
    }
    cuerpo.append(tr);
  }
  destino.replaceChildren(cabeza, cuerpo);
}

export class VistaCOD {
  #modelo;
  #mapa = null;
  #marcas = new Map();
  #acciones;

  constructor(modelo) {
    this.#modelo = modelo;
    modelo.suscribir(que => this.#actualizar(que));
  }

  /** IAccionesOperador: el controlador registra que hacer ante cada gesto. */
  enlazar(acciones) {
    this.#acciones = acciones;
    const datos = formulario => Object.fromEntries(new FormData(formulario));
    const enviar = (selector, hacer) => $(selector).addEventListener('submit', ev => {
      ev.preventDefault();
      hacer(datos(ev.target), ev.target);
    });
    enviar('#form-ingreso', d => acciones.ingresar(d.usuario, d.clave));
    enviar('#form-balances', d => acciones.consultarBalances(d));
    enviar('#form-asignacion', d => acciones.asignar(d));
    enviar('#form-usuario', (d, f) => acciones.guardarUsuario(d).then(ok => ok && f.reset()));
    $('#salir').addEventListener('click', () => acciones.salir());
    $('#calcular').addEventListener('click', () => acciones.calcular());
    $('#form-asignacion [name=tipo]').addEventListener('change', () => this.pintarOpcionesAsignacion());
    document.querySelectorAll('[data-vista]').forEach(b => b.addEventListener('click', () => {
      this.mostrar(b.dataset.vista);
      acciones.abrir(b.dataset.vista);
    }));
  }

  mostrar(vista) {
    document.querySelectorAll('[data-vista]').forEach(b => b.classList.toggle('activa', b.dataset.vista === vista));
    document.querySelectorAll('main').forEach(m => { m.hidden = m.id !== `vista-${vista}`; });
    if (vista === 'supervision') setTimeout(() => this.#mapa?.invalidateSize(), 0);
  }

  aviso(texto) {
    const p = $('#aviso');
    p.textContent = texto ?? '';
    p.hidden = !texto;
    clearTimeout(this.reloj);
    if (texto) this.reloj = setTimeout(() => { p.hidden = true; }, 6000);
  }

  errorIngreso(texto) { $('#error-ingreso').textContent = texto; }

  #actualizar(que) {
    const m = this.#modelo;
    if (que === 'sesion') {
      $('#ingreso').hidden = Boolean(m.sesion);
      $('#app').hidden = !m.sesion;
      if (!m.sesion) {
        $('#form-ingreso').reset();
        return;
      }
      $('#error-ingreso').textContent = '';
      $('#quien').textContent = `${m.sesion.nombre} (${m.sesion.rol})`;
      document.querySelectorAll('[data-permiso]').forEach(b => { b.hidden = !m.tiene(b.dataset.permiso); });
      this.mostrar('supervision');
    } else if (que === 'conexion') {
      $('#conexion').textContent = m.conectado ? 'En vivo' : 'Reconectando…';
      $('#conexion').classList.toggle('ok', m.conectado);
    } else if (que === 'foto') {
      this.#dibujarMapa(true);
      this.#listas();
    } else if (que === 'cambio') {
      this.#dibujarMapa(false);
      this.#listas();
    } else if (que === 'detalle') {
      this.#pintarDetalle();
    }
  }

  #dibujarMapa(reencuadrar) {
    const puntos = [...this.#modelo.transformadores.values()];
    const contenedor = $('#mapa');
    const texto = t => `${t.id} · ${t.circuitoId} · ${NOMBRES[t.estado]}`;
    if (window.L) {
      if (!this.#mapa) {
        this.#mapa = L.map(contenedor).setView([3.43, -76.52], 13);
        L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { maxZoom: 19, attribution: '© OpenStreetMap' }).addTo(this.#mapa);
      }
      if (reencuadrar) {
        this.#marcas.forEach(marca => marca.remove());
        this.#marcas.clear();
      }
      for (const t of puntos) {
        let marca = this.#marcas.get(t.id);
        if (!marca) {
          marca = L.circleMarker([t.latitud, t.longitud], { radius: 9, color: '#fff', weight: 2, fillOpacity: 0.95 })
            .addTo(this.#mapa).on('click', () => this.#acciones.verTransformador(t.id));
          marca.bindTooltip('');
          this.#marcas.set(t.id, marca);
        }
        marca.setStyle({ fillColor: COLORES[t.estado] });
        marca.setTooltipContent(texto(t));
      }
      if (reencuadrar && puntos.length) {
        // se espera a que el panel termine de acomodarse antes de encuadrar
        setTimeout(() => {
          this.#mapa.invalidateSize({ animate: false });
          this.#mapa.fitBounds(puntos.map(t => [t.latitud, t.longitud]), { padding: [25, 25], animate: false });
        }, 150);
      }
      return;
    }
    // sin internet para Leaflet: se proyectan las coordenadas en un SVG
    const ns = 'http://www.w3.org/2000/svg';
    const svg = document.createElementNS(ns, 'svg');
    svg.setAttribute('viewBox', '0 0 1000 700');
    const lats = puntos.map(t => t.latitud), lons = puntos.map(t => t.longitud);
    const rango = v => [Math.min(...v), Math.max(...v) - Math.min(...v) || 1];
    const [latMin, latAncho] = rango(lats), [lonMin, lonAncho] = rango(lons);
    for (const t of puntos) {
      const c = document.createElementNS(ns, 'circle');
      c.setAttribute('cx', 30 + 940 * (t.longitud - lonMin) / lonAncho);
      c.setAttribute('cy', 670 - 640 * (t.latitud - latMin) / latAncho);
      c.setAttribute('r', 11);
      c.setAttribute('fill', COLORES[t.estado]);
      const titulo = document.createElementNS(ns, 'title');
      titulo.textContent = texto(t);
      c.append(titulo);
      c.addEventListener('click', () => this.#acciones.verTransformador(t.id));
      svg.append(c);
    }
    contenedor.replaceChildren(svg);
  }

  #listas() {
    const m = this.#modelo;
    $('#contadores').replaceChildren(...Object.entries(m.conteoPorEstado())
      .map(([estado, n]) => elemento('span', `${NOMBRES[estado]}: ${n}`, `e ${estado}`)));
    $('#circuitos').replaceChildren(...[...m.circuitos.values()].map(c => {
      const li = elemento('li');
      li.append(elemento('span', `${c.id} · ${c.zona}`), elemento('span', NOMBRES[c.estado], `e ${c.estado}`));
      return li;
    }));
    $('#novedades').replaceChildren(...m.novedades.map(n => {
      const li = elemento('li');
      li.append(elemento('span', `${n.fechaHora} ${n.medidorId} ${n.codigo}`),
        elemento('span', `P${n.prioridad}`, `e ${n.estadoMedidor}`));
      return li;
    }));
  }

  #pintarDetalle() {
    const d = this.#modelo.detalle;
    const caja = $('#detalle');
    if (!d) {
      caja.textContent = 'Selecciona un transformador en el mapa.';
      return;
    }
    const t = elemento('table');
    tabla(t, [
      { titulo: 'Medidor', valor: x => x.id }, { titulo: 'Tipo', valor: x => x.tipo },
      { titulo: 'Estado', valor: x => NOMBRES[x.estado] }, { titulo: 'V', valor: x => x.voltaje || '' },
      { titulo: 'kW', valor: x => x.potenciaKw || '' }, { titulo: 'Última lectura', valor: x => x.fechaHora },
    ], d.medidores);
    caja.replaceChildren(elemento('p', `${d.id} · ${d.circuitoId} · ${d.barrio} · ${NOMBRES[d.estado]}`), t);
  }

  pintarBalances(filas, nivel) {
    const columnas = [{ titulo: 'Mes', valor: f => f.mes }, { titulo: 'Circuito', valor: f => f.circuit_id }];
    if (nivel === 'transformador') columnas.push({ titulo: 'Transformador', valor: f => f.transformer_id });
    columnas.push(
      { titulo: 'Inyectada kWh', valor: f => f[nivel === 'circuito' ? 'energia_macromedidores_kwh' : 'energia_macromedidor_kwh'] },
      { titulo: 'Medidores kWh', valor: f => f.energia_medidores_kwh },
      { titulo: 'Pérdida kWh', valor: f => f.perdida_kwh },
      { titulo: '% pérdidas', valor: f => f.porcentaje_perdidas },
      { titulo: 'Calidad', valor: f => f.calidad },
      { titulo: 'Clasificación', valor: f => f.clasificacion });
    tabla($('#tabla-balances'), columnas, filas, { claseDe: f => f.clasificacion });
  }

  meses(anio) {
    const select = $('#form-balances [name=mes]');
    if (select.options.length) return;
    select.append(new Option('Todo el año', ''),
      ...Array.from({ length: 12 }, (_, i) => new Option(`${anio}-${String(i + 1).padStart(2, '0')}`)));
  }

  estadoCalculo(texto) { $('#estado-calculo').textContent = texto; }

  pintarAsignaciones(filas, opciones, puedeRetirar) {
    this.opciones = opciones;
    this.pintarOpcionesAsignacion();
    tabla($('#tabla-asignaciones'), [
      { titulo: 'Operador', valor: f => f.operador }, { titulo: 'Tipo', valor: f => f.tipo }, { titulo: 'Valor', valor: f => f.valor },
    ], filas, puedeRetirar ? { accion: { texto: 'Retirar', hacer: f => this.#acciones.retirar(f) } } : {});
  }

  pintarOpcionesAsignacion() {
    if (!this.opciones) return;
    const tipo = $('#form-asignacion [name=tipo]').value;
    const lista = tipo === 'ZONA' ? this.opciones.zonas : this.opciones.circuitos;
    $('#form-asignacion [name=valor]').replaceChildren(...lista.map(v => new Option(v)));
  }

  pintarUsuarios(usuarios, roles) {
    $('#form-usuario [name=rol]').replaceChildren(...Object.keys(roles).map(r => new Option(r)));
    tabla($('#tabla-usuarios'), [
      { titulo: 'Usuario', valor: f => f.usuario }, { titulo: 'Nombre', valor: f => f.nombre },
      { titulo: 'Rol', valor: f => f.rol }, { titulo: 'Activo', valor: f => (f.activo ? 'sí' : 'no') },
    ], usuarios, { accion: { texto: 'Desactivar', hacer: f => this.#acciones.desactivar(f.usuario) } });
    tabla($('#tabla-roles'), [
      { titulo: 'Rol', valor: f => f[0] }, { titulo: 'Permisos', valor: f => f[1].join(', ') },
    ], Object.entries(roles));
  }
}
