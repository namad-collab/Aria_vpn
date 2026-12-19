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
The first screen is a UI scaffold with sample server rows, search, pagination, visible focus styling, and connection-state placeholders.

The data layer now includes:
- A common server profile model for SSH, VMess, VLESS, Trojan, and Shadowsocks share links.
- Subscription text parsing, including base64-wrapped link lists and VMess JSON links.
- An app-private AES-256-GCM encrypted file store backed by Android Keystore. Connection URIs can contain credentials and must never be logged or sent to analytics.

Parser support is intentionally limited to share-link formats. It does not yet parse provider-specific YAML/JSON subscription formats, fetch remote subscription URLs, or establish connections. Unsupported or malformed links are skipped.

The VPN service is registered in the manifest only. It deliberately does not establish a tunnel. The Connect action remains disabled until a supported VPN engine is integrated and tested.

## TV testing
Use an Android TV emulator or physical Android TV device. Verify launcher visibility, D-pad navigation, focus visibility at normal viewing distance, and search/page navigation without touch.
