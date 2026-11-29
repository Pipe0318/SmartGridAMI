-- SOLO inventario sintetico para desarrollo; ejecutar explicitamente tras migrate.
INSERT INTO p4_devices(id,transformer_id,source_kind) VALUES
  ('SM-001','T-001','SMART_METER'), ('MM-001','T-001','MACRO_METER'),
  ('FT-001',NULL,'FIELD_TERMINAL')
ON CONFLICT(id) DO NOTHING;
