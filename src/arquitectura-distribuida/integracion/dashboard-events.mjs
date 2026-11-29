/** Handoff a P3: importar desde su adaptador de red cuando se acuerde el snapshot. */
export function connectGridEvents({ baseUrl = 'http://127.0.0.1:8080', onEvent, onConnection = () => {}, storage = globalThis.sessionStorage }) {
  if (typeof onEvent !== 'function') throw new TypeError('Falta onEvent');
  const key = `p4-events:${baseUrl}`;
  let cursor = storage.getItem(key) || '0';
  if (!/^\d+$/.test(cursor)) cursor = '0';
  const stream = new EventSource(`${baseUrl}/api/v1/stream?after=${encodeURIComponent(cursor)}`);
  stream.addEventListener('open', () => onConnection('connected'));
  stream.addEventListener('error', () => onConnection('reconnecting'));
  stream.addEventListener('grid-event', event => {
    const notification = JSON.parse(event.data);
    // Acknowledge the cursor only after the consumer applies the notification.
    // P3 must make onEvent idempotent using notification.messageId.
    onEvent(notification);
    storage.setItem(key, event.lastEventId);
  });
  return () => stream.close();
}
