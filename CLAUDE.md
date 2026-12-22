# HomeCtrl

Home Assistant app in the VKNXWorks Ctrl series. Since 0.2 it shows Home Assistant's own frontend (from the user's server) in a hardened web view inside a native shell, the way the official companion apps work; everything around it is native (Kotlin, Jetpack Compose, Material 3, manual DI in `AppContainer`, DataStore for settings, OkHttp for HomeCtrl's own requests). Linux twin: `~/HomeCtrl-Linux` (Rust/GTK4, WebKitGTK). Template: DocCtrl.

## Layout

- `data/ha/WebRules.kt` (pure Kotlin, JVM-tested): which addresses are "the server" (only those fill the page, get the bridge and the token), what happens to every other address, the sign-in's authorize address and callback, the external-auth and external-bus messages, where `homectrl://` links open.
- `ui/web/WebHost.kt`: the one long-lived `WebView` (owned by the app, so lock, rotation and recreation never reload it): a profile per server, `addWebMessageListener("externalAppV2")` limited to the server's origins, external auth (`getExternalAuth` answered with `Session.tokenForPage`), external bus (`config/get`, `config_screen/show`, `theme-update`, `frontend/loaded`, `connection-status`, `haptic`; commands `navigate`, `notifications/show`), pinned certificates in `onReceivedSslError`, downloads, uploads, camera/mic prompts, fullscreen video, freeze + `pauseTimers` when hidden, the other address when one stops answering.
- `ui/web/ShellScreen.kt`: the main screen (web view between bar strips in the page's colours, splash, the "can't reach" page, Back). `ui/web/AuthWeb.kt`: Home Assistant's sign-in page (`/auth/authorize` with the loopback client id `http://127.0.0.1:47803/`; the callback is intercepted, never loaded).
- `data/ha/`: `Servers.kt` (`Server` in the Linux servers.json field names, `ServerStore`, secrets sealed with the data key or the lock's vault key), `Api.kt` (`ApiError`, TOFU pinning, `Session`: `connect` local-then-remote for background work, `connectQuickly` races both for the screen, token refresh), `Rest.kt` (config, mobile app registration and webhook, token exchange and revoke), `Live.kt` + `Hub.kt` (the WebSocket connection, used only by the background notifications).
- `notify/Background.kt`: notifications, events, the push channel, battery sensors, the specialUse foreground service ("Run in the background"), boot and action receivers. Unchanged from 0.1.
- `ui/server/`, `ui/settings/`, `ui/lock/`, `ui/components/`, `ui/theme/`: HomeCtrl's own screens in the series' style.

## Hard rules

- The main frame is only ever one of the active server's origins; the bridge and the token only go there. Never `addJavascriptInterface`, never file/content access, mixed content never, Safe Browsing and metrics off (they would talk to Google), geolocation refused. Google-free (no FCM: pushes use Home Assistant's WebSocket push channel). arm64-v8a only (`-Pctrl.emulatorAbi=x86_64` for local emulator tests).
- Scripts HomeCtrl runs in the page are fixed strings plus JSON-encoded values or values checked against a strict pattern (`WebRules`); nothing from a link or a notification is pasted into a script.
- A self-signed certificate is only trusted after the user confirms its SHA-256, per host:port; the token never follows a redirect to another server.
- No logging in `app/src/main` (CI checks it).
- Every user-facing string in `strings.xml` in en/nl/fr/de. New strings: add them to `~/ctrl-android-tools/homectrl2-strings.py` and run `android-strings.py`.
- Settings file format `homectrl-settings` v1; privacy settings only get stricter on restore. Old settings keys of 0.1 stay readable.

## Tests

`./gradlew testDebugUnitTest`: JUnit 4 tests for `data/ha` (`WebRulesTest` is the security spec of the web view) and settings. `scripts/mock-ha.py` is a synthetic Home Assistant for `MockServerTest` (`HOMECTRL_MOCK=http://127.0.0.1:18123`). The shell itself is tested on a phone against a real Home Assistant Core with the demo integration on the PC (127.0.0.1, `adb reverse`); never against a real server.

## Build, signing, releasing, changelog

As DocCtrl: AGP 9.5.1, Gradle 9.9.2, Kotlin 2.4.21, Compose BOM 2026.09.00, compileSdk 37, minSdk 35, targetSdk 36; OkHttp 4.12.0, androidx.webkit 1.12.1; dependency verification in `gradle/verification-metadata.xml`; `build.yml` with an unsigned build job and a separate sign job checking `EXPECTED_CERT_SHA256` (must match README.md and SECURITY.md); a release only when `versionName` is bumped, with a CHANGELOG section for it.
