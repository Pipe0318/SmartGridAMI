-- Almacenamiento del cluster (N6). Un solo PostgreSQL con un esquema por cada artefacto del diagrama,
-- asi la lectura, el evento y el outbox quedan en la misma transaccion.
--   ts  -> Time-Series DB
--   ev  -> Event Store (+ outbox transaccional)
--   rel -> Base relacional

CREATE SCHEMA IF NOT EXISTS ts;
CREATE SCHEMA IF NOT EXISTS ev;
CREATE SCHEMA IF NOT EXISTS rel;

-- ---------------------------------------------------------------- Base relacional
CREATE TABLE IF NOT EXISTS rel.circuitos (
  id text PRIMARY KEY, nombre text NOT NULL, subestacion text NOT NULL, zona text NOT NULL, tension_kv numeric);
CREATE TABLE IF NOT EXISTS rel.transformadores (
  id text PRIMARY KEY, circuito_id text NOT NULL REFERENCES rel.circuitos(id), macro_id text NOT NULL UNIQUE,
  capacidad_kva numeric, latitud double precision, longitud double precision, barrio text);
CREATE TABLE IF NOT EXISTS rel.medidores (
  id text PRIMARY KEY, transformador_id text NOT NULL REFERENCES rel.transformadores(id), tipo_usuario text,
  latitud double precision, longitud double precision, estrato int);
CREATE TABLE IF NOT EXISTS rel.ultimo_estado (
  medidor_id text PRIMARY KEY, transformador_id text NOT NULL, fecha_hora timestamp, estado_red text NOT NULL DEFAULT 'NORMAL',
  codigo text NOT NULL DEFAULT 'SIN_DATOS', voltaje double precision NOT NULL DEFAULT 0,
  potencia double precision NOT NULL DEFAULT 0);

CREATE TABLE IF NOT EXISTS rel.usuarios (
  usuario text PRIMARY KEY, nombre text NOT NULL, rol text NOT NULL, alcance text NOT NULL DEFAULT '',
  sal text NOT NULL, hash text NOT NULL, activo boolean NOT NULL DEFAULT true);
CREATE TABLE IF NOT EXISTS rel.permisos (rol text NOT NULL, permiso text NOT NULL, PRIMARY KEY (rol, permiso));
CREATE TABLE IF NOT EXISTS rel.asignaciones (
  operador text NOT NULL REFERENCES rel.usuarios(usuario), tipo text NOT NULL CHECK (tipo IN ('ZONA','CIRCUITO')),
  valor text NOT NULL, PRIMARY KEY (operador, tipo, valor));
CREATE TABLE IF NOT EXISTS rel.sesiones_cerradas (id text PRIMARY KEY, expira bigint NOT NULL);

-- Inbox del consumidor confiable (COD) y su vista del estado
CREATE TABLE IF NOT EXISTS rel.cod_inbox (id_evento text PRIMARY KEY, procesado timestamptz NOT NULL DEFAULT clock_timestamp());
CREATE TABLE IF NOT EXISTS rel.cod_estado (
  medidor_id text PRIMARY KEY, transformador_id text NOT NULL, fecha_hora timestamp, estado_red text NOT NULL,
  codigo text NOT NULL, voltaje double precision, potencia double precision);

-- Resultados del anio que consultan las APIs externas
CREATE TABLE IF NOT EXISTS rel.consumo_mensual (
  medidor_id text NOT NULL, transformador_id text NOT NULL, mes text NOT NULL, energia_kwh numeric NOT NULL,
  muestras bigint NOT NULL, PRIMARY KEY (medidor_id, mes));
CREATE TABLE IF NOT EXISTS rel.calidad_mensual (
  transformador_id text NOT NULL, mes text NOT NULL, muestras bigint NOT NULL, fuera_tension bigint NOT NULL,
  sin_servicio bigint NOT NULL, manipulacion bigint NOT NULL, PRIMARY KEY (transformador_id, mes));

-- ---------------------------------------------------------------- Time-Series DB
-- identidad de cada mensaje: hace idempotente la escritura (entrega al menos una vez)
CREATE TABLE IF NOT EXISTS ts.mensajes (id_mensaje text PRIMARY KEY, recibido timestamptz NOT NULL DEFAULT clock_timestamp());

-- particionada por periodo (mes) y por medidor (hash)
CREATE TABLE IF NOT EXISTS ts.lecturas (
  medidor_id text NOT NULL, transformador_id text NOT NULL, fecha_hora timestamp NOT NULL, origen text NOT NULL,
  voltaje double precision NOT NULL, potencia_kw double precision NOT NULL, energia_kwh double precision NOT NULL,
  codigo text NOT NULL, id_mensaje text NOT NULL, recibido timestamptz NOT NULL DEFAULT clock_timestamp()
) PARTITION BY RANGE (fecha_hora);

DO $$
DECLARE inicio date; nombre text; i int;
BEGIN
  FOR inicio IN SELECT generate_series(date '2025-01-01', date '2027-12-01', interval '1 month')::date LOOP
    nombre := 'lecturas_' || to_char(inicio, 'YYYY_MM');
    EXECUTE format('CREATE TABLE IF NOT EXISTS ts.%I PARTITION OF ts.lecturas FOR VALUES FROM (%L) TO (%L) PARTITION BY HASH (medidor_id)',
                   nombre, inicio, (inicio + interval '1 month')::date);
    FOR i IN 0..3 LOOP
      EXECUTE format('CREATE TABLE IF NOT EXISTS ts.%I PARTITION OF ts.%I FOR VALUES WITH (MODULUS 4, REMAINDER %s)',
                     nombre || '_h' || i, nombre, i);
    END LOOP;
  END LOOP;
END $$;
CREATE TABLE IF NOT EXISTS ts.lecturas_otras PARTITION OF ts.lecturas DEFAULT;
CREATE INDEX IF NOT EXISTS ix_lecturas_medidor ON ts.lecturas (medidor_id, fecha_hora);

-- ---------------------------------------------------------------- Event Store
CREATE TABLE IF NOT EXISTS ev.eventos (
  id_mensaje text PRIMARY KEY, activo_id text NOT NULL, transformador_id text NOT NULL, codigo text NOT NULL,
  categoria text NOT NULL, prioridad int NOT NULL, estado_red text NOT NULL, fecha_hora timestamp NOT NULL,
  fuente text NOT NULL, registrado timestamptz NOT NULL DEFAULT clock_timestamp());
CREATE INDEX IF NOT EXISTS ix_eventos_registrado ON ev.eventos (registrado DESC);
CREATE TABLE IF NOT EXISTS ev.reportes (
  id_mensaje text PRIMARY KEY, tecnico_id text NOT NULL, transformador_id text NOT NULL, medidor_id text NOT NULL,
  tipo text NOT NULL, fecha_hora timestamp NOT NULL, observacion text NOT NULL DEFAULT '');
CREATE TABLE IF NOT EXISTS ev.outbox (
  seq bigserial PRIMARY KEY, id_evento text NOT NULL, contenido text NOT NULL,
  publicado boolean NOT NULL DEFAULT false, creado timestamptz NOT NULL DEFAULT clock_timestamp());
CREATE INDEX IF NOT EXISTS ix_outbox_pendiente ON ev.outbox (seq) WHERE NOT publicado;
