# Security model

## Public repository

The repository is intentionally public. It must contain source code and safe examples only. Do not commit real subscription URLs, server addresses tied to user accounts, credentials, private keys, Cloudflare API tokens, device tokens, or production database exports.

## Sync data

The sync service is designed to store opaque client-encrypted payloads. Encryption and decryption should happen on the user's devices. The Worker should not need plaintext subscription contents.

## Pairing requirements

Before pairing endpoints are enabled, implementation must include:

- Short-lived pairing codes with cryptographically secure randomness.
- Store only a one-way hash of the pairing code.
- Expiration, one-time claim semantics, and strict attempt limits.
- Device-bound authentication tokens; store only token hashes server-side.
- Revoke support and replay protection.
- Rate limits for code creation and claim attempts.
- No secrets or pairing codes in logs, analytics, URLs, or error messages.

## Transport and storage

- HTTPS only for all API traffic.
- Client-side authenticated encryption for sync payloads (for example AES-GCM with a fresh nonce).
- Validate request sizes and schema versions.
- Use parameterized D1 statements.
- Set no-store on sensitive API responses.
- Keep production secrets in Cloudflare Secrets, never in wrangler.toml or GitHub.

## Release checklist

- Threat-model review of pairing and recovery.
- Automated tests for expiry, replay, brute-force throttling, and revoked devices.
- Verify that database rows and logs contain no plaintext user configuration.
- Review dependency licenses and Android permissions.


## Implemented Worker API controls

- Device tokens are generated with cryptographic randomness, returned only at registration, and stored as SHA-256 hashes.
- Pairing codes expire after five minutes, are stored as hashes, and allow at most five failed attempts.
- Pairing claims are one-time; the database update checks the unclaimed state to prevent concurrent reuse.
- Upload credentials expire after ten minutes and are invalidated after a successful upload.
- Sync payloads are size-limited and accepted only as opaque ciphertext plus nonce and schema version.
- The Worker never parses, logs, or stores plaintext server configurations.

The browser portal and Android client still need to implement the matching ephemeral key agreement and authenticated encryption/decryption. Do not enable production sync until both clients use the same reviewed protocol (for example X25519 + HKDF-SHA-256 + AES-256-GCM), verify peer keys, and pass replay/tamper tests. CORS is currently open to browser origins; bearer tokens and one-time codes remain mandatory for protected actions. Restrict the origin list when the production portal domain is finalized.
