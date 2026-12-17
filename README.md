# HomeCtrl

**A native app for your Home Assistant.**

[![Latest release](https://img.shields.io/github/v/release/VoidedKN0X/HomeCtrl?label=download)](https://github.com/VoidedKN0X/HomeCtrl/releases/latest) ![Android 15+](https://img.shields.io/badge/Android-15%2B-3DDC84?logo=android&logoColor=white) [![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE) ![Telemetry-free](https://img.shields.io/badge/telemetry-none-brightgreen) ![Google-free](https://img.shields.io/badge/Google-free-brightgreen) [![Sponsor](https://img.shields.io/badge/sponsor-GitHub-ea4aaa?logo=githubsponsors&logoColor=white)](https://github.com/sponsors/VoidedKN0X)

HomeCtrl shows and controls your Home Assistant: your own dashboards drawn natively (no web view), every entity's controls, history, Activity, Assist, and Home Assistant's notifications on your phone, without Google services.

Part of the [Ctrl series](#the-ctrl-series) by VKNXWorks. It's the Android version of [HomeCtrl for Linux phones](https://github.com/VoidedKN0X/HomeCtrl-Linux), with the same features where Android allows.

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/VoidedKN0X/HomeCtrl"><img src=".github/assets/badge_obtainium.png" alt="Get it on Obtainium" height="80"></a> <a href="https://voidedkn0x.github.io/CtrlF-Droid/"><img src=".github/assets/badge_ctrlf-droid.png" alt="Get it from our F-Droid repo" height="80"></a>

## Features

- **Sign in** to one or several Home Assistant servers, each with a **local and a remote address**: the local one is tried first, the remote one when it can't be reached (also after you leave home). Sign in **through the browser** on Home Assistant's own login page (also with two-factor codes; HomeCtrl waits on 127.0.0.1 for the browser to come back, so no website of its own is involved), or with a **long-lived access token**. Access tokens are refreshed automatically
- **Self-signed certificates** are trusted only after you confirm their SHA-256 fingerprint, and only for that server; a changed certificate is refused. Your sign-in never follows a redirect to another server
- **Live:** every state as it changes over Home Assistant's WebSocket API, with areas, floors, devices and the entity registry; reconnects by itself with a growing pause, and a banner when it can't
- **Home Assistant's layout:** the navigation drawer (the ☰ at the top left) with Home Assistant's sidebar for you, in your order and without your hidden pages: your dashboards, then Energy, Map, Activity, History, Media, To-do lists and Calendar; at the bottom Settings (with the count of updates and repairs), Notifications (with their count) and you. Pages HomeCtrl doesn't draw (add-ons, custom panels) open in the browser. The top bar has the dashboard's **view tabs** and the **⋮ menu** with Search Home Assistant, Assist, Refresh and All entities; **subviews** get a back arrow
- **Your dashboards, drawn natively:** every dashboard you can see, starting with the one Home Assistant opens first (or the start dashboard you choose). **Sections** views in Home Assistant's 12-column grid (two tiles side by side, each card's own size and `grid_options`), **masonry** and **panel** views, **badges**, the view's header, and visibility rules of views, sections, cards and badges (state, numeric state, screen, user, time, and/or/not)
- **Cards:** tile (with brightness, cover, position, target temperature, HVAC and preset modes, fan speed, toggle, volume, alarm, lock, number and option features; vertical tiles), entities (all row types and the header toggle), button, glance, heading (with badges), entity, sensor (with its graph), gauge, history graph, statistics graph, thermostat (the **circular dial**), humidifier, light, media control, weather forecast, alarm panel (with its code), area, picture, picture entity, picture glance, **markdown** (with templates, rendered live by Home Assistant), logbook, to-do list, calendar, the Overview's summaries, grid, vertical and horizontal stack, conditional and entity filter. Web pages and maps open in the browser or list what they show
- **Custom cards HomeCtrl draws itself**, with their options, defaults and taps (also inside stacks, grids and sections):
  - the **Bambu Lab cards** of ha-bambulab: the print status card in its graphic, simple and minimal styles (the printer with progress, time left, end time, nozzle, bed and chamber temperatures, fans, the light, the door, humidity, the stage and the print's cover image), the print control card (speed, pause, resume and stop, asking first, and skip objects), the AMS cards (vector, graphic and gauge, with every tray's colour, type or name, remaining filament, the active tray, humidity and temperature), the spool, error, skip objects and filament inventory cards, finding the printer's and AMS's entities by device like the cards do
  - the **Chromecast with Google TV remote** (`ccwgtv-remote-card`): its d-pad, back, Assistant, home, mute, YouTube, Netflix, power, input and volume buttons at its `scale`, calling the services you mapped to them
  - the **universal / Android TV remote** (`android-tv-card`, `universal-remote-card`): rows and columns of buttons, d-pad, circle pad, touchpad (swipe and tap), volume slider and buttons, number pads and app shortcuts for its platform, with `custom_actions`, `remote_id`, `media_player_id`, `keyboard_id`, typing and search on the TV, hold to repeat and haptic feedback
  - the **vacuum map card** (`xiaomi-vacuum-map-card`, with the templates of its vacuum platforms, Tasshack's Dreame integration included): the map camera's picture kept fresh with its calibration, rooms tapped on the map, zones drawn with a finger, a point to go to, predefined zones and points, paths, repeats and the run button calling the platform's service, plus the vacuum's buttons, the platform's menus and its tiles
- Other custom cards become a tidy card with their entities
- Home Assistant's **icons** (its icon for each kind of entity and state, drawn with the Material Design Icons it uses), **state colours**, and taps as configured: tap, hold and double tap with toggle, more info, perform action, navigate, open a link, Assist, and confirmations
- **The Overview** when you haven't made your own: a welcome, the entities you use most, the summaries (lights, climate, security, media, maintenance, weather, energy; repairs and updates for admins), your floors and areas (each with its own page), and the Lights, Climate, Security, Maintenance and Media players pages. Servers with the old Overview get its generated dashboard (by area, then by device). The last dashboards are kept per server (encrypted), so they show at once, also offline
- **Details** for every entity as a bottom sheet laid out like Home Assistant's: the area and device, the state in big letters, and the **big control**: the tall brightness slider (with colour temperature, colour and effects), the tall switch, fan speed and oscillation, cover and valve position and tilt, the circular thermostat with mode, preset, fan mode and swing, media artwork and playback with volume, source and sound mode, locks (asking before unlocking or opening), alarm panels with their code, vacuums and lawn mowers, scenes, scripts, automations, buttons, counters, timers, updates, numbers, selects, texts, dates and times, **cameras** (a picture every few seconds and the **live MJPEG stream** full screen) and **weather** with the daily, twice-daily or hourly forecast. Then the **history graph** (6 h, 24 h, 7 days), all **attributes**, the **logbook** and a star for your favourites
- **HomeCtrl's own layout** (All entities in the ⋮ menu, or the whole Home with "Use my Home Assistant dashboards" off): a hero with the lights on and what's open, the weather and the connection, chips for All, Favourites and every area, and tiles by area and device. Hidden, configuration and diagnostic entities are left out as in Home Assistant, unless you show them
- **Search Home Assistant:** every entity by name, id or area, filtered by kind, with a switch for things that toggle
- **Favourites:** add, reorder and remove; they come first on HomeCtrl's own layout
- **Assist:** talk to Home Assistant in sentences, with the agent of your choice
- **Activity** (Home Assistant's logbook) from an hour to 7 days, **History** graphs of the entities you pick, **Energy** (today's grid, return, solar, battery, gas and water, and your devices), **Media** (Home Assistant's media sources, played on the player you pick), **To-do lists**, **Calendar** and **Map** (people and places)
- **Notifications:** Home Assistant's persistent notifications, read and dismiss
- **In the background**, opt-in per server: Home Assistant's notifications as phone notifications (dismissed from the notification too), **events** of the types you choose, **this phone as a notify target** (`notify.mobile_app_<name>` reaches it through Home Assistant's WebSocket push channel, with action buttons, `clear_notification` and tags; no Google services), and **battery sensors** (level, state, charging, temperature) every few minutes and when they change
- **Launcher shortcuts** (long-press the icon): Assist, Search entities, Favourites, Notifications; and `homectrl://` links (`homectrl://entity/light.kitchen`)
- **App lock** with a PIN and optional fingerprint, private notifications, settings backup, and **English, Dutch, French and German**

## Screenshots

<p><img src=".github/assets/screenshots/1-overview.png" width="200" alt=""> <img src=".github/assets/screenshots/2-light.png" width="200" alt=""> <img src=".github/assets/screenshots/3-thermostat.png" width="200" alt=""> <img src=".github/assets/screenshots/4-media-players.png" width="200" alt=""></p>

## Requirements

- Android 15 or newer, on a 64-bit ARM phone (nearly every phone from the last several years)
- A Home Assistant server you can reach from the phone (at home, over a VPN, or through Nabu Casa or your own address)
- **Google-free and de-Googled:** no Google Play services, Firebase or other Google libraries, and the app never contacts Google. Notifications to this phone come straight from your Home Assistant over the open connection, so they work the same on de-Googled phones (GrapheneOS, CalyxOS, /e/OS, LineageOS without Google apps).

## Install

1. Open the [latest release](https://github.com/VoidedKN0X/HomeCtrl/releases/latest) on your phone, scroll down to **Assets** and tap the file that ends in `.apk` (for example `HomeCtrl-v0.1.0.apk`). The "Source code" zip and tar.gz files are not the app; you don't need them.
2. Open it on your phone. Android may ask you to allow installing apps from your browser or file manager.
3. Updates install over the old version. Your servers and settings are kept.

**Automatic updates:** on your phone, tap one of the buttons above.

- **Obtainium:** install [Obtainium](https://github.com/ImranR98/Obtainium) first. The button adds HomeCtrl and installs every new release for you.
- **F-Droid:** adds the [CtrlF-Droid repo](https://voidedkn0x.github.io/CtrlF-Droid/) to F-Droid, Droid-ify or Neo Store, with every Ctrl app and automatic updates.

If the Obtainium button doesn't open the app, add `https://github.com/VoidedKN0X/HomeCtrl` in Obtainium by hand.

## Getting started

1. Tap **Add Home Assistant server** and type its local address (for example `homeassistant.local:8123`), its remote address, or both.
2. Tap **Sign in with the browser**, sign in on Home Assistant's page, then tap **Back to HomeCtrl** (or switch back yourself). Or tap **Use an access token instead** and paste a long-lived access token (your Home Assistant profile › Security).
3. Your dashboards show. The ☰ opens the drawer with your other dashboards and pages; tap an entity for its details.

**A tip for safety:** sign in with a Home Assistant user that isn't an administrator (Settings › People › Users in Home Assistant, **Administrator** off) unless you need the admin pages on your phone. A lost or stolen sign-in can then switch your lights, but not change your Home Assistant's settings, users or add-ons. An address over plain `http://` is only accepted for your own network (192.168…, `homeassistant.local`, a Tailscale address); anything on the internet needs `https://`.

Notifications, events, the notify target and battery sensors are turned on per server: tap your name at the bottom of the drawer, then the cog next to the server. Settings are in the drawer and on the You page.

## Is it safe to install?

- **Open source.** All of HomeCtrl's code is in this repo, under the GPL-3.0 licence. Anyone can read it.
- **Built by GitHub, not on a personal computer.** Every release on the Releases page is built by [the build workflow](.github/workflows/build.yml) on GitHub Actions, straight from the code in this repo. Each build also runs the unit tests and checks that the app has no Google libraries. The signing key is kept away from the build: one job builds the APK without any secrets, and a separate job that runs no code from this repo signs it and checks the signature against the fingerprint below.
- **Always signed with the same key.** Android refuses to install an update signed with a different key over HomeCtrl, and the CtrlF-Droid repo only accepts APKs signed with this key. The SHA-256 fingerprint of HomeCtrl's signing certificate is:

  ```
  BB:BB:45:C8:1A:6A:29:46:85:F7:8E:98:8E:79:1F:AF:7F:07:F2:74:FD:DB:C8:B5:21:76:7D:13:B8:1A:6B:CC
  ```

  Advanced users can check it with [AppVerifier](https://github.com/soupslurpr/AppVerifier).

**Check a download.** Every release is built and published by GitHub Actions, never on a personal computer:

- The release notes end with the APK's **SHA-256** checksum. Compare it with `sha256sum HomeCtrl-vX.Y.Z.apk` (or `Get-FileHash` on Windows).
- Each release APK has a signed **build provenance attestation**. With the [GitHub CLI](https://cli.github.com/), `gh attestation verify HomeCtrl-vX.Y.Z.apk -R VoidedKN0X/HomeCtrl` proves it was built by this repo's workflow from the tagged commit.
- The signing-certificate fingerprint above stays the same for every release.

**Permissions.** HomeCtrl asks for only these:

| Permission | What HomeCtrl uses it for |
| --- | --- |
| Full network access | Talking to your own Home Assistant servers, and nothing else. |
| View network connections | Reconnecting at once when the phone gets a network back. |
| Show notifications | Home Assistant's notifications, events and messages to this phone, only when you turn them on for a server. Android asks first. |
| Run foreground service (special use) | "Run in the background": keeps the connection to your server open off screen for the notifications and sensors you turned on, with a quiet notification while it runs. |
| Run at startup | Sets those background connections up again after the phone restarts. |
| Use biometric hardware | Optional fingerprint unlock for the app lock. |
| App-internal broadcasts (`com.vknxworks.homectrl.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`) | Added by AndroidX so that only HomeCtrl itself can send to its own internal receivers. It isn't something you grant and gives no access to anything. |
| Hide other apps' floating windows over the PIN screen | While the lock or PIN screen, or a confirmation, is showing, other apps' floating windows are hidden over it, so nothing can cover or imitate it. No prompt; overlays work as usual everywhere else. |

No location, camera, microphone, contacts or storage permission. The battery sensors use Android's battery information, which needs no permission.

See [Privacy](#privacy) for what happens to your data.

## App lock

Turn it on under **Settings > Privacy and security > App lock**. It's off until you turn it on.

- **Its own app PIN** of at least 6 digits, separate from your phone's screen lock. Very obvious PINs such as 111111 or 123456 are refused.
- **Your sign-in is sealed with it:** while locked, HomeCtrl can't read the tokens of servers that have nothing running in the background. Servers with notifications or sensors keep working in the background, with their sign-in sealed by the phone's secure hardware instead.
- **Unlock with fingerprint** (optional) only accepts strong biometrics, checked by the phone's secure hardware. The PIN is still needed after the phone restarts and at least every 72 hours.
- **The PIN is never stored.** It's stretched with 600,000 rounds of PBKDF2 and mixed with a key held in the phone's secure hardware.
- **Wrong PINs:** after 5 tries you wait 30 seconds, doubling up to 15 minutes. Restarting the app or the phone, or changing the clock, doesn't skip the wait.
- **Lock again:** as soon as you leave the app (the default), after 1, 5 or 15 minutes or 1 hour away, or only when the app restarts.
- **Private notifications** (on by default): while the app lock is on, notifications only say that something came in.
- **Forgot your PIN?** It can't be recovered, because it encrypts your sign-in. The lock screen offers to remove your servers and their sign-in from this phone and turn the lock off; nothing changes in Home Assistant. If your phone has a screen lock, it asks for that first.

**Hide in screenshots** and **Hide in recent apps** (both off by default): the first keeps HomeCtrl out of screenshots and screen recordings, the second shows a blank card in the recent-apps view while screenshots still work. With the app lock on, the recent-apps view always shows a blank card.

## Privacy

**Telemetry-free.** HomeCtrl has no analytics, crash reporting, usage stats or tracking of any kind. It connects only to the Home Assistant servers you add (and to 127.0.0.1, on the phone itself, while you sign in through the browser). Pictures on other websites that a dashboard shows are fetched without your sign-in.

- Your access and refresh tokens and this phone's mobile app registration are stored encrypted (AES-256-GCM, with a key protected by the phone's secure hardware, or the app lock's key). The dashboards kept for offline use are encrypted too. Settings are an ordinary file: they hold nothing about your home.
- **Signing out** revokes the sign-in in Home Assistant and removes it from the phone; **Remove server** also forgets its favourites and settings.
- HomeCtrl is left out of Android's cloud backup and its phone-to-phone transfer, so nothing leaves the phone that way. The settings backup file holds no servers, sign-in, PIN or keys.
- Links in dashboards and the Support, Report a bug, Source code and Licence links open in your browser, only when you tap them.

## What HomeCtrl can't do on Android

HomeCtrl draws your dashboards itself, without a web view, so some of Home Assistant's web interface isn't there:

- **Custom cards** (JavaScript add-ons to Home Assistant's web interface, such as Mushroom or button-card) other than the ones listed above show as a card with the entities they use. For those HomeCtrl draws, `card_mod` styles, their editors, the Bambu Lab cards' printer photos, filament-change popups and print history aren't there (the printer is drawn instead).
- **Web pages, maps and themes:** iframe and webpage cards open in the browser, maps list their people and places, and dashboard themes and card-mod styles aren't applied. A few newer card types and tile features show as a list of their entities (the details sheet has every control).
- **Home Assistant's settings pages, add-ons and custom panels** open in the browser; dashboard editing stays in Home Assistant. Energy shows today's totals rather than Home Assistant's energy graphs.
- **Assist** takes typed sentences only. Camera streams use Home Assistant's MJPEG proxy, not WebRTC or HLS.
- **Not (yet) like Home Assistant's companion app:** no home-screen widgets, quick-settings tiles, Android Auto, Wear OS, NFC tags, location tracking or zones, and only the battery sensors; notification commands meant for the companion app (`command_*`, `request_location_update`) are ignored. HomeCtrl for Linux doesn't have these either.

## How HomeCtrl is made

HomeCtrl is a one-person project by VoidedKN0X (VKNXWorks). Much of the code is written with the help of AI (Claude, by Anthropic). I decide what the app does, review the changes and use the app myself. Every change is listed in the [changelog](CHANGELOG.md), and you can read every line of code here.

## Build from source

You need [Android Studio](https://developer.android.com/studio), or JDK 17 and the Android SDK.

1. Clone the repo:
   ```bash
   git clone https://github.com/VoidedKN0X/HomeCtrl.git
   cd HomeCtrl
   ```
2. Build the app and run the unit tests:
   ```bash
   ./gradlew assembleDebug testDebugUnitTest
   ```
   On Windows, use `gradlew.bat assembleDebug`.
3. The APK is in `app/build/outputs/apk/debug/`. Copy it to your phone and install it.

To try it without a Home Assistant server, `python3 scripts/mock-ha.py` starts a small synthetic one on 127.0.0.1:18123 (an Android emulator reaches it at `http://10.0.2.2:18123`, token `test-token`).

**Dependency verification.** Every library and build plugin download is checked against the sha256 checksums in `gradle/verification-metadata.xml`, and the build fails on any mismatch. When you change a dependency, a plugin or the Gradle version, run the **Dependency verification metadata** workflow (Actions tab, *Run workflow*), check the diff of the file it prints and commit it in the same push.

## Support the project

HomeCtrl is free and open source. If it's useful to you, you can support development on [GitHub Sponsors](https://github.com/sponsors/VoidedKN0X). In the app, open the You page: **About** at the bottom has **Support** and **Report a bug**, which opens the [issue tracker](https://github.com/VoidedKN0X/HomeCtrl/issues). Please report bugs and ideas with the [bug report and feature request forms](https://github.com/VoidedKN0X/HomeCtrl/issues/new/choose). Starring the repo helps too.

Found a security problem? Please don't open a public issue; see [SECURITY.md](SECURITY.md).

## The Ctrl series

Native apps for self-hosted services and everyday tools, all with the same design. Most of them exist for Android and for Linux phones (postmarketOS / Phosh). The Android apps install from their Releases page or the [CtrlF-Droid](https://github.com/VoidedKN0X/CtrlF-Droid) F-Droid repo, the Linux apps with apk from the [Ctrl apk repository](https://github.com/VoidedKN0X/ctrl-apk).

| App | What it's for | Android | Linux |
| --- | --- | --- | --- |
| AdCtrl | Control your AdGuard Home DNS server | [AdCtrl](https://github.com/VoidedKN0X/AdCtrl) | [AdCtrl-Linux](https://github.com/VoidedKN0X/AdCtrl-Linux) |
| ArrCtrl | Radarr, Sonarr, Prowlarr, Bazarr, qBittorrent, autobrr and Cleanuparr in one app | [ArrCtrl](https://github.com/VoidedKN0X/ArrCtrl) | [ArrCtrl-Linux](https://github.com/VoidedKN0X/ArrCtrl-Linux) |
| AskCtrl | Chat with Claude, OpenAI and your own AI servers, with your own keys | [AskCtrl](https://github.com/VoidedKN0X/AskCtrl) | [AskCtrl-Linux](https://github.com/VoidedKN0X/AskCtrl-Linux) |
| AuthCtrl | Offline two-factor authenticator with an encrypted vault | [AuthCtrl](https://github.com/VoidedKN0X/AuthCtrl) | [AuthCtrl-Linux](https://github.com/VoidedKN0X/AuthCtrl-Linux) |
| BeamCtrl | TV remote for phones with an IR blaster | [BeamCtrl](https://github.com/VoidedKN0X/BeamCtrl) | – |
| BinCtrl | Waste collection calendar for Belgium, with reminders | [BinCtrl](https://github.com/VoidedKN0X/BinCtrl) | [BinCtrl-Linux](https://github.com/VoidedKN0X/BinCtrl-Linux) |
| CallCtrl | Phone app: dialer, call history and in-call screen | [CallCtrl](https://github.com/VoidedKN0X/CallCtrl) | – |
| CameraCtrl | Private camera with RAW (DNG) on every lens | [CameraCtrl](https://github.com/VoidedKN0X/CameraCtrl) | [CameraCtrl-Linux](https://github.com/VoidedKN0X/CameraCtrl-Linux) |
| ChatCtrl | Matrix chat client for matrix.org and self-hosted Synapse | [ChatCtrl](https://github.com/VoidedKN0X/ChatCtrl) | [ChatCtrl-Linux](https://github.com/VoidedKN0X/ChatCtrl-Linux) |
| ClockCtrl | Alarms, timers, stopwatch and world clock | [ClockCtrl](https://github.com/VoidedKN0X/ClockCtrl) | [ClockCtrl-Linux](https://github.com/VoidedKN0X/ClockCtrl-Linux) |
| ContactCtrl | Contacts: browse, edit, import and export | [ContactCtrl](https://github.com/VoidedKN0X/ContactCtrl) | – |
| CordCtrl | Unofficial, native Discord client | [CordCtrl](https://github.com/VoidedKN0X/CordCtrl) | [CordCtrl-Linux](https://github.com/VoidedKN0X/CordCtrl-Linux) |
| CraftyCtrl | Manage Minecraft servers on Crafty Controller | [CraftyCtrl](https://github.com/VoidedKN0X/CraftyCtrl) | [CraftyCtrl-Linux](https://github.com/VoidedKN0X/CraftyCtrl-Linux) |
| DateCtrl | Calendar for the calendars on your phone and your accounts | [DateCtrl](https://github.com/VoidedKN0X/DateCtrl) | [DateCtrl-Linux](https://github.com/VoidedKN0X/DateCtrl-Linux) |
| DiagCtrl | Offline phone tests and reports | [DiagCtrl](https://github.com/VoidedKN0X/DiagCtrl) | – |
| DocCtrl | Private, offline viewer for PDFs, e-books and comics | [DocCtrl](https://github.com/VoidedKN0X/DocCtrl) | [DocCtrl-Linux](https://github.com/VoidedKN0X/DocCtrl-Linux) |
| FilesCtrl | File manager with NFS, SMB, SFTP, FTP and WebDAV | [FilesCtrl](https://github.com/VoidedKN0X/FilesCtrl) | [FilesCtrl-Linux](https://github.com/VoidedKN0X/FilesCtrl-Linux) |
| FluxCtrl | Native Fluxer chat client with voice and video calls | [FluxCtrl](https://github.com/VoidedKN0X/FluxCtrl) | [FluxCtrl-Linux](https://github.com/VoidedKN0X/FluxCtrl-Linux) |
| FrigateCtrl | Watch and review your Frigate NVR cameras | [FrigateCtrl](https://github.com/VoidedKN0X/FrigateCtrl) | [FrigateCtrl-Linux](https://github.com/VoidedKN0X/FrigateCtrl-Linux) |
| GalleryCtrl | Private, offline gallery with an encrypted vault | [GalleryCtrl](https://github.com/VoidedKN0X/GalleryCtrl) | [GalleryCtrl-Linux](https://github.com/VoidedKN0X/GalleryCtrl-Linux) |
| **HomeCtrl** (this app) | Native app for your Home Assistant | [HomeCtrl](https://github.com/VoidedKN0X/HomeCtrl) | [HomeCtrl-Linux](https://github.com/VoidedKN0X/HomeCtrl-Linux) |
| ImmichCtrl | Photos and backup for your Immich server | [ImmichCtrl](https://github.com/VoidedKN0X/ImmichCtrl) | [ImmichCtrl-Linux](https://github.com/VoidedKN0X/ImmichCtrl-Linux) |
| JellyCtrl | Movies, shows, music and Live TV from Jellyfin | [JellyCtrl](https://github.com/VoidedKN0X/JellyCtrl) | [JellyCtrl-Linux](https://github.com/VoidedKN0X/JellyCtrl-Linux) |
| LijnCtrl | Live De Lijn bus and tram departures | [LijnCtrl](https://github.com/VoidedKN0X/LijnCtrl) | [LijnCtrl-Linux](https://github.com/VoidedKN0X/LijnCtrl-Linux) |
| LinkCtrl | Connect your phone and computer (KDE Connect) | [LinkCtrl](https://github.com/VoidedKN0X/LinkCtrl) | [LinkCtrl-Linux](https://github.com/VoidedKN0X/LinkCtrl-Linux) |
| LumenCtrl | Private, offline photo and video editor | [LumenCtrl](https://github.com/VoidedKN0X/LumenCtrl) | [LumenCtrl-Linux](https://github.com/VoidedKN0X/LumenCtrl-Linux) |
| MailCtrl | Email for Gmail and Proton Mail | [MailCtrl](https://github.com/VoidedKN0X/MailCtrl) | [MailCtrl-Linux](https://github.com/VoidedKN0X/MailCtrl-Linux) |
| MapsCtrl | Private, offline maps and navigation | [MapsCtrl](https://github.com/VoidedKN0X/MapsCtrl) | [MapsCtrl-Linux](https://github.com/VoidedKN0X/MapsCtrl-Linux) |
| MemoCtrl | Notes on your Memos server | [MemoCtrl](https://github.com/VoidedKN0X/MemoCtrl) | [MemoCtrl-Linux](https://github.com/VoidedKN0X/MemoCtrl-Linux) |
| NaviCtrl | Music player for Navidrome servers | [NaviCtrl](https://github.com/VoidedKN0X/NaviCtrl) | [NaviCtrl-Linux](https://github.com/VoidedKN0X/NaviCtrl-Linux) |
| NtfyCtrl | Shared ntfy push service for the Ctrl apps, with topics and history | – | [NtfyCtrl-Linux](https://github.com/VoidedKN0X/NtfyCtrl-Linux) |
| PaperCtrl | Scan and browse documents on Paperless-ngx | [PaperCtrl](https://github.com/VoidedKN0X/PaperCtrl) | [PaperCtrl-Linux](https://github.com/VoidedKN0X/PaperCtrl-Linux) |
| PrintCtrl | Bambu Lab printers through Bambuddy, and Spoolman spools | [PrintCtrl](https://github.com/VoidedKN0X/PrintCtrl) | [PrintCtrl-Linux](https://github.com/VoidedKN0X/PrintCtrl-Linux) |
| ProxCtrl | Manage your Proxmox VE server | [ProxCtrl](https://github.com/VoidedKN0X/ProxCtrl) | [ProxCtrl-Linux](https://github.com/VoidedKN0X/ProxCtrl-Linux) |
| RecorderCtrl | Private, offline voice recorder | [RecorderCtrl](https://github.com/VoidedKN0X/RecorderCtrl) | [RecorderCtrl-Linux](https://github.com/VoidedKN0X/RecorderCtrl-Linux) |
| RedCtrl | Unofficial Reddit client with your own app id: no ads, no trackers | [RedCtrl](https://github.com/VoidedKN0X/RedCtrl) | [RedCtrl-Linux](https://github.com/VoidedKN0X/RedCtrl-Linux) |
| ReelCtrl | Video and music player for the files on your phone and network streams | [ReelCtrl](https://github.com/VoidedKN0X/ReelCtrl) | [ReelCtrl-Linux](https://github.com/VoidedKN0X/ReelCtrl-Linux) |
| RideCtrl | Offline maintenance, fuel and mod log for your vehicles | [RideCtrl](https://github.com/VoidedKN0X/RideCtrl) | [RideCtrl-Linux](https://github.com/VoidedKN0X/RideCtrl-Linux) |
| SeerrCtrl | Request movies and shows on Seerr / Jellyseerr | [SeerrCtrl](https://github.com/VoidedKN0X/SeerrCtrl) | [SeerrCtrl-Linux](https://github.com/VoidedKN0X/SeerrCtrl-Linux) |
| SendCtrl | Send files and text to nearby devices with LocalSend | [SendCtrl](https://github.com/VoidedKN0X/SendCtrl) | [SendCtrl-Linux](https://github.com/VoidedKN0X/SendCtrl-Linux) |
| ShutterCtrl | Remote control and photo transfer for Canon cameras | [ShutterCtrl](https://github.com/VoidedKN0X/ShutterCtrl) | – |
| SkyCtrl | Weather, air quality, pollen and warnings for your places | [SkyCtrl](https://github.com/VoidedKN0X/SkyCtrl) | [SkyCtrl-Linux](https://github.com/VoidedKN0X/SkyCtrl-Linux) |
| SoundCtrl | JBL headphones and speakers, without the account | [SoundCtrl](https://github.com/VoidedKN0X/SoundCtrl) | – |
| SumCtrl | Offline calculator, unit converter and work tools | [SumCtrl](https://github.com/VoidedKN0X/SumCtrl) | [SumCtrl-Linux](https://github.com/VoidedKN0X/SumCtrl-Linux) |
| SynapseCtrl | Administer your Matrix Synapse server | [SynapseCtrl](https://github.com/VoidedKN0X/SynapseCtrl) | [SynapseCtrl-Linux](https://github.com/VoidedKN0X/SynapseCtrl-Linux) |
| TalkCtrl | Cardo intercom settings, radio and updates | [TalkCtrl](https://github.com/VoidedKN0X/TalkCtrl) | – |
| TapoCtrl | Tapo plugs, bulbs and cameras on your home network | [TapoCtrl](https://github.com/VoidedKN0X/TapoCtrl) | [TapoCtrl-Linux](https://github.com/VoidedKN0X/TapoCtrl-Linux) |
| TextCtrl | Private SMS and MMS messaging | [TextCtrl](https://github.com/VoidedKN0X/TextCtrl) | – |
| TrueCtrl | Monitor and manage your TrueNAS server | [TrueCtrl](https://github.com/VoidedKN0X/TrueCtrl) | [TrueCtrl-Linux](https://github.com/VoidedKN0X/TrueCtrl-Linux) |
| TubeCtrl | YouTube without ads, with SponsorBlock, Return YouTube Dislike and DeArrow | [TubeCtrl](https://github.com/VoidedKN0X/TubeCtrl) | [TubeCtrl-Linux](https://github.com/VoidedKN0X/TubeCtrl-Linux) |
| VaultCtrl | Bitwarden and Vaultwarden password manager | [VaultCtrl](https://github.com/VoidedKN0X/VaultCtrl) | [VaultCtrl-Linux](https://github.com/VoidedKN0X/VaultCtrl-Linux) |
| WakeCtrl | Keep the screen awake, per app or while charging | [WakeCtrl](https://github.com/VoidedKN0X/WakeCtrl) | – |
| WrtCtrl | Manage your OpenWrt router | [WrtCtrl](https://github.com/VoidedKN0X/WrtCtrl) | [WrtCtrl-Linux](https://github.com/VoidedKN0X/WrtCtrl-Linux) |

## License

HomeCtrl is licensed under the [GNU General Public License v3.0](LICENSE). © VKNXWorks

HomeCtrl isn't made by or affiliated with Home Assistant or the Open Home Foundation. It bundles a part of the [Material Design Icons](https://pictogrammers.com/library/mdi/) (Pictogrammers, Apache License 2.0), the icons Home Assistant uses, and uses your phone's own fonts.

The custom cards are native reimplementations of the work of their authors, whose designs, options and behaviour they follow: the Bambu Lab cards by Greg Hesp and contributors (greghesp/ha-bambulab-cards, ISC; shipped with ha-bambulab, MIT), the Chromecast with Google TV remote card by schilea (schilea/ccwgtv-remote-card, MIT), the universal remote card by Nerwyn (Nerwyn/android-tv-card, Apache-2.0) and the vacuum map card by Piotr Machowski (PiotrMachowski/lovelace-xiaomi-vacuum-map-card, MIT), whose vacuum platform templates are bundled in `app/src/main/assets/vacuum-platforms.json` (MIT, Copyright (c) 2021 Piotr Machowski).
