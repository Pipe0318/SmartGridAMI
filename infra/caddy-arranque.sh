#!/bin/sh
# Arranca Caddy y, cuando cree su autoridad interna, publica solo el certificado (nunca la llave)
# para que los servidores internos puedan verificar el HTTPS.
caddy run --config /etc/caddy/Caddyfile --adapter caddyfile &
CADDY=$!
trap 'kill -TERM $CADDY' TERM INT
RAIZ=/data/caddy/pki/authorities/local/root.crt
until [ -s "$RAIZ" ]; do sleep 1; done
cp "$RAIZ" /ca/root.crt && chmod 644 /ca/root.crt
wait $CADDY
