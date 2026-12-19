-- Add fields required by the one-time TV/mobile pairing flow.
-- Public keys and short-lived token hashes only; never store plaintext secrets.

ALTER TABLE pairing_sessions ADD COLUMN tv_public_key TEXT;
ALTER TABLE pairing_sessions ADD COLUMN mobile_public_key TEXT;
ALTER TABLE pairing_sessions ADD COLUMN upload_token_hash TEXT;
ALTER TABLE pairing_sessions ADD COLUMN upload_expires_at INTEGER;

CREATE INDEX IF NOT EXISTS idx_pairing_upload_expiry
  ON pairing_sessions(upload_expires_at);
