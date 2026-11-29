/** C14 handoff: await model application before acknowledging a C7 update. */
export function connectGridWebSocket({ url = 'wss://127.0.0.1:8443/ws', onSnapshot, onEvent, onConnection = () => {} }) {
  if (new URL(url).protocol !== 'wss:' || typeof onSnapshot !== 'function' || typeof onEvent !== 'function') throw new TypeError('Se requieren WSS, onSnapshot y onEvent');
  let socket, timer, stopped = false, generation = 0, cursor = null;
  let chain = Promise.resolve();
  const state = value => { try { onConnection(value); } catch { } };
  function open() {
    const token = ++generation;
    const target = new URL(url);
    if (cursor !== null) target.searchParams.set('after', cursor);
    const connection = new WebSocket(target); socket = connection;
    connection.onopen = () => state('connected');
    connection.onmessage = event => {
      chain = chain.then(async () => {
        if (stopped || token !== generation) return;
        const frame = JSON.parse(event.data);
        if (!/^\d+$/.test(frame.cursor)) throw new Error('Cursor invalido');
        if (frame.type === 'snapshot') await onSnapshot(frame.data);
        else if (frame.type === 'event') await onEvent(frame.data);
        else throw new Error('Mensaje no reconocido');
        if (stopped || token !== generation) return;
        cursor = frame.cursor;
        if (connection.readyState === WebSocket.OPEN) connection.send(JSON.stringify({ type: 'ack', cursor }));
      }).catch(() => { if (token === generation) { generation++; connection.close(4000, 'Replay desde cursor aplicado'); } });
    };
    connection.onclose = () => { if (!stopped && socket === connection) { state('reconnecting'); timer = setTimeout(open, 1000); } };
    connection.onerror = () => state('reconnecting');
  }
  open();
  return () => { stopped = true; generation++; clearTimeout(timer); socket.close(1000); };
}
