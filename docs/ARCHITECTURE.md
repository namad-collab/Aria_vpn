# Architecture

## Components

1. Android TV app: Kotlin, Compose for TV, local encrypted storage, subscription parsing, and VPN lifecycle.
2. Android VPN service: a dedicated VpnService implementation, separate from Activity/UI lifecycle.
3. Cloudflare Worker: pairing and sync API only; it should treat synced configuration as opaque ciphertext.
4. Cloudflare D1: pairing metadata, device token hashes, and encrypted sync blobs.
5. Mobile web portal: responsive interface for editing configurations and initiating sync.

## Pairing flow

1. TV creates a pairing session and displays a device identifier plus a short-lived code.
2. The TV offers two equivalent ways to open the same mobile web pairing page: enter the short numeric code on the portal, or scan a QR code that opens the portal with the pairing session prefilled.
3. The QR link carries only the pairing ID and short-lived code in the URL fragment; the web page removes the fragment from browser history immediately after reading it. Neither method bypasses the authenticated key exchange.
4. The phone and TV establish a shared encryption context through an authenticated pairing handshake and compare the same confirmation code on both screens.
4. The phone uploads only client-encrypted configuration data.
5. The TV retrieves and decrypts the payload locally.
6. Pairing credentials expire and cannot be reused; users can revoke a paired device.

The handshake protocol must be specified and reviewed before enabling the pairing API. Do not treat a short numeric code alone as an encryption key.

## Android lifecycle

The VPN connection is owned by a service, not by the main screen. The app UI observes service state. The service must follow Android foreground-service and VpnService requirements, handle revocation, and recover safely after process or network changes.

## Large subscriptions

Parse subscriptions off the UI thread. Store normalized entries locally, then apply pagination and search in the TV interface. Never render hundreds of rows at once.


## User-owned server configurations

- The application ships with an empty server list. No provider, endpoint, subscription URL, credential, or sample server is bundled as a usable profile.
- A user adds a profile by entering an individual supported share link or their own HTTPS subscription URL.
- Subscription contents are parsed and stored locally in the encrypted Android app store.
- A future web portal must follow the same rule: it starts empty and only edits data explicitly supplied by the user.
- Demo fixtures, if ever used in automated tests, must be synthetic test data and must never be included in release builds or production sync payloads.
- The Worker and D1 database must never receive plaintext server credentials; only client-encrypted sync payloads may be stored.


## Pairing API milestone

The Worker now exposes device registration, short-lived pairing creation, one-time mobile claim, TV claim-status polling, and encrypted-payload upload/download routes under `/v1`.

The TV supplies an ephemeral public key when creating a pairing session. The mobile portal supplies its own ephemeral public key when claiming the session. The Worker relays public keys and stores only a client-encrypted sync payload; it does not derive or hold the shared encryption key.

The mobile upload credential is short-lived and consumed after one successful upload. Pairing codes expire after five minutes and are limited to five failed attempts. Device bearer tokens are returned once at registration; only their SHA-256 hashes are stored.
