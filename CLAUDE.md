# HomeCtrl

Native Home Assistant app in the VKNXWorks Ctrl series. The Android port of HomeCtrl-Linux (Rust/GTK, `~/HomeCtrl-Linux` on the dev PC): same features, strings, servers.json format and behaviour where Android allows. Kotlin, Jetpack Compose, Material 3, manual DI (`AppContainer`), DataStore for settings, OkHttp for HTTP and the WebSocket. Template: DocCtrl.

## Layout

- `data/ha/` is pure Kotlin (Android-free except the string ids), tested on the JVM:
  - `Servers.kt`: `Server` (Linux servers.json field names), `ServerStore`, secrets sealed with the data key or, with the app lock on and nothing in the background, the lock's vault key (`Sealer`).
  - `Api.kt`: `ApiError`, TOFU certificate pinning (`Tls`), `httpClient` (refuses redirects to another origin), `Session` (local address first, then remote; token refresh).
  - `OAuth.kt`: browser sign-in with a loopback client id (http://127.0.0.1:47803/), as on Linux. `Rest.kt`: history, logbook, camera, Assist, mobile app registration and webhook.
  - `Live.kt`: `Conn` (the WebSocket protocol: subscribe_entities, registries, persistent notifications, calls, reconnect with backoff, ping). `Hub.kt`: one connection per server per user (UI, NOTIFY).
  - `Model.kt` (states in words, quick actions), `Look.kt` (colours, MDI icons and fallbacks), `Cards.kt` (`Cond` visibility rules, `Grid` sizes and placing), `Lovelace.kt` (dashboards, sidebar order, generated dashboard), `HomeStrategy.kt` (the Overview), `Fmt.kt`.
- `data/ha/Custom.kt`: the custom cards' logic (remote keys, sources and typing per platform, the ccwgtv geometry, the vacuum map's calibration, modes, selections and service calls from `assets/vacuum-platforms.json`, the Bambu Lab device and entity lookup, errors and trays); `ui/dash/Custom.kt` draws them.
- `notify/Background.kt`: notifications, events, the push channel, battery sensors, the specialUse foreground service ("Run in the background"), boot and action receivers.
- `ui/dash/`: dashboards drawn natively (`Views.kt` sections grid, `Cards.kt` every card, `Actions.kt` taps, `Markdown.kt`). `ui/home/`: the drawer shell and HomeCtrl's own layout. `ui/entity/`: the details sheet and controls. `ui/panels/`, `ui/screens/`, `ui/server/`, `ui/settings/`.
- Icons: `assets/mdi.tsv` (the Linux app's Material Design Icons subset, Apache-2.0), drawn by `ui/icons/Mdi.kt`.

## Hard rules

- Connects only to the user's own servers (and 127.0.0.1 while signing in). No analytics, no WebView, Google-free (no FCM: pushes use Home Assistant's WebSocket push channel). arm64-v8a only (`-Pctrl.emulatorAbi=x86_64` for local emulator tests).
- A self-signed certificate is only trusted after the user confirms its SHA-256, per host:port; the token never follows a redirect to another server.
- Every user-facing string in `strings.xml` in en/nl/fr/de. New strings: add them to `~/ctrl-android-tools/homectrl-strings.py` and run `android-strings.py` (translations from HomeCtrl-Linux's `data/i18n`).
- Settings file format `homectrl-settings` v1; privacy settings only get stricter on restore.

## Tests

`./gradlew testDebugUnitTest`: JUnit 4 tests for `data/ha` (the Linux tests' vectors) and settings. `scripts/mock-ha.py` is a synthetic Home Assistant (REST + WebSocket, standard library only, 127.0.0.1); with it running, `HOMECTRL_MOCK=http://127.0.0.1:18123 ./gradlew testDebugUnitTest` also runs `MockServerTest` against it. The emulator reaches the mock at http://10.0.2.2:18123 (token `test-token`). Never test against a real server.

## Build, signing, releasing, changelog

As DocCtrl: AGP 9.5.1, Gradle 9.9.2, Kotlin 2.4.21, Compose BOM 2026.09.00, compileSdk 37, minSdk 35, targetSdk 36; OkHttp 4.12.0 (as ProxCtrl/JellyCtrl/SynapseCtrl); dependency verification in `gradle/verification-metadata.xml`; `build.yml` with an unsigned build job and a separate sign job checking `EXPECTED_CERT_SHA256` (must match README.md and SECURITY.md); a release only when `versionName` is bumped, with a CHANGELOG section for it.
