#!/bin/bash
# Se ejecuta una sola vez al crear el primario: usuario de replicacion y permiso para la replica.
set -e
psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v clave="$AMI_REPLICA_PASSWORD" <<'SQL'
CREATE ROLE replicador WITH REPLICATION LOGIN PASSWORD :'clave';
SELECT pg_create_physical_replication_slot('replica_1');
SQL
echo "host replication replicador all scram-sha-256" >> "$PGDATA/pg_hba.conf"
