/** Handoff a P3: importar desde su adaptador de red cuando se acuerde el snapshot. */
export function connectGridEvents({ baseUrl = 'http://127.0.0.1:8080', onEvent, onConnection = () => {}, storage = globalThis.sessionStorage,
  createEventSource = url => new EventSource(url), maxPending = 128, retryDelayMs = 1000 }) {
  if (typeof onEvent !== 'function') throw new TypeError('Falta onEvent');
  if (!Number.isSafeInteger(maxPending) || maxPending < 1 || !Number.isFinite(retryDelayMs) || retryDelayMs < 1) throw new TypeError('Limites invalidos');
  const key = `p4-events:${baseUrl}`;
  let cursor = storage.getItem(key) || '0';
  if (!/^\d+$/.test(cursor)) cursor = '0';
  let stream, timer, stopped = false, recovering = false, generation = 0, pending = 0;
  let chain = Promise.resolve();
  const state = value => { try { onConnection(value); } catch { /* Rendering status must not advance cursors. */ } };
  function replay() {
    if (stopped || recovering) return;
    recovering = true; stream.close(); generation++; state('retrying');
    timer = setTimeout(() => { if (!stopped) { recovering = false; connect(); } }, retryDelayMs);
  }
  function connect() {
    const token = generation;
    stream = createEventSource(`${baseUrl}/api/v1/stream?after=${encodeURIComponent(cursor)}`);
    stream.addEventListener('open', () => { if (!stopped && token === generation) state('connected'); });
    stream.addEventListener('error', () => { if (!stopped && token === generation) state('reconnecting'); });
    stream.addEventListener('grid-event', event => {
      if (stopped || token !== generation) return;
      if (pending >= maxPending) { replay(); return; }
      pending++;
      chain = chain.then(async () => {
        if (stopped || token !== generation) return;
        if (!/^\d+$/.test(event.lastEventId)) throw new Error('Cursor invalido');
        const notification = JSON.parse(event.data);
        // Await application before saving. On failure reopen from the saved cursor,
        // rather than EventSource's automatically advanced Last-Event-ID.
        await onEvent(notification);
        if (stopped || token !== generation) return;
        storage.setItem(key, event.lastEventId);
        cursor = event.lastEventId;
      }).catch(() => replay()).finally(() => { pending--; });
    });
  }
  connect();
  return () => { stopped = true; generation++; clearTimeout(timer); stream.close(); };
}
