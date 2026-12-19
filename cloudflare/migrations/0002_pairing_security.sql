-- Pairing handshake metadata. Public keys are ephemeral and contain no secrets.
ALTER TABLE pairing_sessions ADD COLUMN tv_public_key TEXT;
ALTER TABLE pairing_sessions ADD COLUMN mobile_public_key TEXT;
ALTER TABLE pairing_sessions ADD COLUMN upload_token_hash TEXT;
ALTER TABLE pairing_sessions ADD COLUMN upload_expires_at INTEGER;

CREATE INDEX IF NOT EXISTS idx_pairing_device_active
  ON pairing_sessions(device_id, expires_at, claimed_at);
