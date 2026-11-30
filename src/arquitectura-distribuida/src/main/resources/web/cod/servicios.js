// Acceso a las interfaces que C14 requiere del servidor (HTTPS/REST y WSS).
export class ServiciosCOD {
  token = '';

  async pedir(metodo, ruta, cuerpo) {
    const respuesta = await fetch(ruta, {
      method: metodo,
      headers: {
        ...(this.token ? { Authorization: `Bearer ${this.token}` } : {}),
        ...(cuerpo ? { 'Content-Type': 'application/json' } : {}),
      },
      body: cuerpo ? JSON.stringify(cuerpo) : undefined,
    });
    const datos = await respuesta.json().catch(() => ({}));
    if (!respuesta.ok) {
      const error = new Error(datos.error || `Error ${respuesta.status}`);
      error.codigo = respuesta.status;
      throw error;
    }
    return datos;
  }

  /** IActualizacionesMapa: se reconecta solo y cada vez recibe primero la foto completa. */
  escucharMapa({ alRecibir, alCambiarConexion }) {
    let cerrado = false;
    let socket;
    let espera = 500;
    const abrir = () => {
      const protocolo = location.protocol === 'https:' ? 'wss' : 'ws';
      socket = new WebSocket(`${protocolo}://${location.host}/ws`);
      socket.onopen = () => socket.send(JSON.stringify({ tipo: 'auth', token: this.token }));
      socket.onmessage = ev => {
        espera = 500;
        alCambiarConexion(true);
        alRecibir(JSON.parse(ev.data));
      };
      socket.onclose = ev => {
        alCambiarConexion(false);
        if (cerrado || ev.code === 1008) return;   // 1008: no autorizado
        setTimeout(abrir, espera);
        espera = Math.min(espera * 2, 10000);
      };
    };
    abrir();
    return () => { cerrado = true; socket?.close(); };
  }
}
