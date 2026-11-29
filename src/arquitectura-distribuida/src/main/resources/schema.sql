CREATE TABLE IF NOT EXISTS p4_devices (
  id VARCHAR(256) PRIMARY KEY, transformer_id VARCHAR(256), source_kind VARCHAR(32) NOT NULL
);
CREATE TABLE IF NOT EXISTS p4_jobs (
  id VARCHAR(256) PRIMARY KEY, run_id VARCHAR(256) NOT NULL, kind VARCHAR(32) NOT NULL,
  fingerprint VARCHAR(64) NOT NULL, payload JSONB NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'QUEUED' CHECK (status IN ('QUEUED','RUNNING','COMPLETED','DEAD')),
  attempts INTEGER NOT NULL DEFAULT 0, available_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
  lease_until TIMESTAMPTZ, lease_token UUID, error_code VARCHAR(128),
  accepted_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(), completed_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS p4_queue ON p4_jobs(kind, available_at, accepted_at) WHERE status IN ('QUEUED','RUNNING');
CREATE INDEX IF NOT EXISTS p4_run ON p4_jobs(run_id,kind,status);
CREATE TABLE IF NOT EXISTS p4_results (
  job_id VARCHAR(256) PRIMARY KEY REFERENCES p4_jobs(id), result JSONB NOT NULL
);
CREATE TABLE IF NOT EXISTS p4_network_state (
  meter_id VARCHAR(256) PRIMARY KEY, measured_at VARCHAR(19) NOT NULL,
  event_code VARCHAR(256) NOT NULL, message_id VARCHAR(256) NOT NULL
);
CREATE TABLE IF NOT EXISTS p4_notifications (
  cursor BIGSERIAL PRIMARY KEY, job_id VARCHAR(256) UNIQUE NOT NULL REFERENCES p4_jobs(id),
  event_type VARCHAR(32) NOT NULL, payload JSONB NOT NULL,
  committed_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);
CREATE TABLE IF NOT EXISTS p4_annual_runs (
  run_id VARCHAR(256) PRIMARY KEY, fingerprint VARCHAR(64) NOT NULL,
  manifest JSONB NOT NULL, expected_partitions INTEGER NOT NULL CHECK(expected_partitions > 0)
);
