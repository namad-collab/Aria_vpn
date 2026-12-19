# Android TV app

## Baseline
- Kotlin and Jetpack Compose
- Compose for TV dependency included for TV-specific components
- minSdk 29 (Android 10)
- compileSdk 36
- Java 17

## Open in Android Studio
Open the `android/` directory as a project. Install Android SDK Platform 36 and a Java 17 JDK when prompted.

## Current implementation
The TV dashboard starts with an empty server list. Users add their own share links or HTTPS subscription URL; no provider, server, subscription, or usable sample profile is bundled.

The data layer includes:
- A common server profile model for SSH, VMess, VLESS, Trojan, and Shadowsocks share links.
- Subscription text parsing, including base64-wrapped link lists and VMess JSON links.
- HTTPS subscription fetching with response-size, redirect, and timeout limits.
- An app-private AES-256-GCM encrypted file store backed by Android Keystore. Connection URIs can contain credentials and must never be logged or sent to analytics.

The sync layer now includes Android-side cryptographic primitives for Sync Protocol v1:
- Ephemeral X25519 key pairs using Bouncy Castle, compatible with the Android 10 baseline.
- HKDF-SHA-256 key derivation and AES-256-GCM authenticated encryption.
- An eight-digit confirmation code derived from the shared key.
- JVM unit tests for peer key agreement, successful encryption/decryption, and pairing-context separation.

The TV pairing flow now has a browser-based mobile portal, numeric code + session ID entry, QR generation on the TV, device registration, Worker polling, X25519/HKDF key agreement, matching confirmation code, and encrypted payload download/decryption. On first use, the owner enters the deployed HTTPS Worker URL in the TV pairing dialog. The web portal and API are hosted on the same Worker origin; no connection profile is hardcoded. Device bearer credentials are stored in an Android Keystore-backed encrypted file. The browser and Android clients are wired to the v1 API, but a live end-to-end test is still pending deployment of the Worker/D1 database and the final portal domain.

The VPN service is registered in the manifest only. It deliberately does not establish a tunnel. The Connect action remains disabled until a supported VPN engine is integrated and tested.

## TV testing
Use an Android TV emulator or physical Android TV device. Verify launcher visibility, D-pad navigation, focus visibility at normal viewing distance, and search/page navigation without touch.
