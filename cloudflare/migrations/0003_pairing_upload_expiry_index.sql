-- Add the upload-token expiry index separately from the already-applied pairing security migration.
CREATE INDEX IF NOT EXISTS idx_pairing_upload_expiry
  ON pairing_sessions(upload_expires_at);
