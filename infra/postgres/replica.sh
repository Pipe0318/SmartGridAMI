#!/bin/bash
# Replica en streaming del cluster de almacenamiento ("replicacion de datos" del despliegue).
set -e
if [ ! -s "$PGDATA/PG_VERSION" ]; then
  echo "Clonando el primario..."
  until PGPASSWORD="$AMI_REPLICA_PASSWORD" pg_basebackup -h postgres -U replicador -D "$PGDATA" -R -X stream -S replica_1; do
    rm -rf "${PGDATA:?}"/*
    sleep 2
  done
  chmod 700 "$PGDATA"
fi
exec postgres -c max_connections=200
