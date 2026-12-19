-- Rate-limit code-only pairing claims by a hashed client IP.
CREATE TABLE IF NOT EXISTS pairing_claim_limits (
  ip_hash TEXT PRIMARY KEY,
  window_started_at INTEGER NOT NULL,
  attempts INTEGER NOT NULL DEFAULT 0
);
