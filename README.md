# HomeCtrl

**Your whole Home Assistant, in a native app.**

[![Latest release](https://img.shields.io/github/v/release/VoidedKN0X/HomeCtrl?label=download)](https://github.com/VoidedKN0X/HomeCtrl/releases/latest) ![Android 15+](https://img.shields.io/badge/Android-15%2B-3DDC84?logo=android&logoColor=white) [![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE) ![Telemetry-free](https://img.shields.io/badge/telemetry-none-brightgreen) ![Google-free](https://img.shields.io/badge/Google-free-brightgreen) [![Sponsor](https://img.shields.io/badge/sponsor-GitHub-ea4aaa?logo=githubsponsors&logoColor=white)](https://github.com/sponsors/VoidedKN0X)

HomeCtrl shows your Home Assistant exactly as it is (every dashboard and card, settings, add-ons, automations, energy, the lot) inside an app that keeps your sign-in encrypted, locks with a PIN and brings Home Assistant's notifications to your phone, without Google services.

Since 0.2 HomeCtrl no longer redraws a part of Home Assistant itself: it shows Home Assistant's own pages, straight from your server, in a hardened web view inside a native shell. That is how everything Home Assistant can do is there, and stays there when Home Assistant gets new features.

Part of the [Ctrl series](#the-ctrl-series) by VKNXWorks. It's the Android version of [HomeCtrl for Linux phones](https://github.com/VoidedKN0X/HomeCtrl-Linux), with the same features where Android allows.

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/VoidedKN0X/HomeCtrl"><img src=".github/assets/badge_obtainium.png" alt="Get it on Obtainium" height="80"></a> <a href="https://voidedkn0x.github.io/CtrlF-Droid/"><img src=".github/assets/badge_ctrlf-droid.png" alt="Get it from our F-Droid repo" height="80"></a>

## Screenshots

<p>
<img src=".github/assets/screenshots/1-dashboard.png" width="200" alt="Dashboard">
<img src=".github/assets/screenshots/2-menu.png" width="200" alt="Menu">
<img src=".github/assets/screenshots/3-welcome.png" width="200" alt="Welcome">
<img src=".github/assets/screenshots/4-dashboard-light.png" width="200" alt="Dashboard light">
</p>

## Features

- **All of Home Assistant:** your dashboards with every card (also custom cards from HACS such as Mushroom, button-card or the Bambu Lab cards, `card_mod` styles and themes), the details of every entity, cameras with their live streams, Energy with its graphs, the Map, Activity, History, Media, To-do lists, Calendar, Assist, and all of Settings: devices, automations, scripts, add-ons, backups, users, developer tools. Editing dashboards works too
- **Feels like an app, not a browser:** no address bar, no login page after the first sign-in, a start screen in your Home Assistant theme's colours instead of a white flash, the status and navigation bars in the page's colours (dark or light, following Home Assistant's theme), Back closes dialogs and goes back through Home Assistant's pages, haptics where Home Assistant asks for them, no reload when you rotate the phone, unlock HomeCtrl or come back to it
- **Sign in once**, on Home Assistant's own sign-in page inside HomeCtrl (password, two-factor codes), or with a **long-lived access token**. HomeCtrl keeps the sign-in encrypted with a key in the phone's secure hardware, refreshes it by itself and hands Home Assistant's pages a short-lived access token when they ask. The pages never store your sign-in
- **Several servers**, each with a **local and a remote address**: both are tried when HomeCtrl starts, the local one wins when it answers, and HomeCtrl moves to the other one when you leave or come home. Every server has its own separate storage for its pages
- **Self-signed certificates** are trusted only after you confirm their SHA-256 fingerprint, and only for that server; a changed certificate is refused, also inside the web view
- **Locked down:** only your server's two addresses can fill the screen, talk to HomeCtrl or get your sign-in. Links to other websites open in your browser. What your own dashboards embed from elsewhere (a picture, a web page card, a custom card's files) loads without your sign-in and without access to HomeCtrl. Pages can't read files or other apps' data, mixed content is blocked, plain `http://` only works for addresses on your own network
- **Files:** downloads from Home Assistant (backups, logs, camera snapshots) are saved in the phone's Downloads folder; uploads use Android's file picker. The camera and the microphone are only asked for when a page of your Home Assistant wants them (Assist's microphone, a camera's two-way audio), and Android asks you first
- **In the background**, opt-in per server: Home Assistant's notifications as phone notifications (dismissed from the notification too), **events** of the types you choose, **this phone as a notify target** (`notify.mobile_app_<name>` reaches it through Home Assistant's WebSocket push channel, with action buttons, `clear_notification` and tags; no Google services), and **battery sensors** (level, state, charging, temperature) every few minutes and when they change. A tap on a notification opens what it is about in Home Assistant's page
- **Easy on the battery:** when HomeCtrl leaves the screen, Home Assistant's page closes its connection and all its timers stop a few seconds later; nothing runs until you come back, unless you turned notifications or sensors on for a server
- **Quick Settings tile:** one entity of your choice (a light, a switch, a scene, a script…) switched from Android's quick settings without opening the app. Pick it in the server's settings in HomeCtrl. Locks and alarm panels can't be picked, and with the phone locked Android asks to unlock first. The tile only talks to your server while the quick settings are open or right after a tap
- **Favourites widget** for the home screen: up to 12 entities you pick in the server's settings, with their state. A tap switches lights, switches, fans, media players, humidifiers, sirens and automations, and runs scenes, scripts and buttons; everything else (sensors, thermostats, covers, locks, alarm panels) is only shown, and a tap opens it in HomeCtrl. **What it costs:** there is no timer. The widget asks your server for those few states (one small request each) when you place it, tap it or tap refresh, when you leave HomeCtrl, after the phone restarts, and along with a battery sensor report while the screen is on, if you turned those on; it shows the time it last did, so it can be out of date. Without the widget on your home screen none of this runs. With the app lock on it shows nothing of your home and keeps nothing on the phone
- **Launcher shortcuts** (long-press the icon): Notifications, Home Assistant's settings, HomeCtrl's own settings; and `homectrl://` links (`homectrl://entity/light.kitchen`, `homectrl://dashboard/lovelace/1`)
- **App lock** with a PIN and optional fingerprint, private notifications, settings backup, and **English, Dutch, French and German** for HomeCtrl's own screens (Home Assistant's pages use the language of your Home Assistant profile)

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
2. Tap **Sign in** and sign in on Home Assistant's page. Or tap **Use an access token instead** and paste a long-lived access token (your Home Assistant profile › Security).
3. Your Home Assistant shows, as you know it.

HomeCtrl's own screens (servers, notifications, app lock, backup) are behind **Settings › Companion app** in Home Assistant's pages, and behind a long-press on HomeCtrl's icon. When Home Assistant can't be reached, HomeCtrl's own page says why and has a button to them.

**A tip for safety:** sign in with a Home Assistant user that isn't an administrator (Settings › People › Users in Home Assistant, **Administrator** off) unless you need the admin pages on your phone. A lost or stolen sign-in can then switch your lights, but not change your Home Assistant's settings, users or add-ons. An address over plain `http://` is only accepted for your own network (192.168…, `homeassistant.local`, a Tailscale address); anything on the internet needs `https://`.

Notifications, events, the notify target and battery sensors are turned on per server: open HomeCtrl's own screens as above, then tap the cog next to the server.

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
| Full network access | Talking to your own Home Assistant servers. What your own dashboards embed from other websites is fetched by the web view, without your sign-in. |
| View network connections | Reconnecting at once when the phone gets a network back. |
| Show notifications | Home Assistant's notifications, events and messages to this phone, only when you turn them on for a server. Android asks first. |
| Run foreground service (special use) | "Run in the background": keeps the connection to your server open off screen for the notifications and sensors you turned on, with a quiet notification while it runs. |
| Run at startup | Sets those background connections up again after the phone restarts. |
| Camera | Only when a page of your Home Assistant asks for it (for example to scan a code or take a picture to upload). Android asks you first; never used otherwise. |
| Record audio, change audio settings | Only when a page of your Home Assistant asks for the microphone (Assist by voice, a camera's two-way audio). Android asks you first; never used otherwise. |
| Use biometric hardware | Optional fingerprint unlock for the app lock. |
| App-internal broadcasts (`com.vknxworks.homectrl.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`) | Added by AndroidX so that only HomeCtrl itself can send to its own internal receivers. It isn't something you grant and gives no access to anything. |
| Hide other apps' floating windows over the PIN screen | While the lock or PIN screen, or a confirmation, is showing, other apps' floating windows are hidden over it, so nothing can cover or imitate it. No prompt; overlays work as usual everywhere else. |

No location, contacts or storage permission; pages are always refused the phone's location. Downloads go to the Downloads folder through Android's media store, which needs no permission. The battery sensors use Android's battery information, which needs no permission.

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

**Telemetry-free.** HomeCtrl has no analytics, crash reporting, usage stats or tracking of any kind, and the web view's own reporting to Google (usage statistics, Safe Browsing address checks) is turned off.

**What the web view may load.** The page that fills the screen is always your own server, on one of the two addresses you gave. Only those pages can talk to HomeCtrl and only they are handed an access token. Anything else that tries to fill the screen opens in your browser instead. Your dashboards may embed things from other places (a picture from the internet, a web page card, the files of a custom card, map tiles on the Map page): the web view fetches those as any browser would, without your sign-in, without cookies of other sites being kept across sites, and they can't reach HomeCtrl. If you don't want any outside request, don't use cards that embed outside content.

- Your access and refresh tokens and this phone's mobile app registration are stored encrypted (AES-256-GCM, with a key protected by the phone's secure hardware, or the app lock's key). Home Assistant's pages get a short-lived access token in memory and store no sign-in. Settings are an ordinary file: they hold nothing about your home.
- What Home Assistant's pages keep on the phone (their cache, your sidebar and theme choices) sits in a storage area of its own per server, inside HomeCtrl's private folder. **Signing out** revokes the sign-in in Home Assistant, removes it from the phone and deletes that storage area; **Remove server** also forgets the server's settings. "Log out" in Home Assistant's profile page does the same as Sign out.
- HomeCtrl is left out of Android's cloud backup and its phone-to-phone transfer, so nothing leaves the phone that way. The settings backup file holds no servers, sign-in, PIN or keys.
- Links in dashboards and the Support, Report a bug, Source code and Licence links open in your browser, only when you tap them.

## Security

Found a security problem? Please don't open a public issue: [report it privately](https://github.com/VoidedKN0X/HomeCtrl/security/advisories/new). [SECURITY.md](SECURITY.md) says what counts, which versions get fixes and how releases are built and protected.

## What HomeCtrl can't do on Android

- **It needs your server.** HomeCtrl shows Home Assistant's own pages, so without a connection there is nothing to show but HomeCtrl's own "can't reach" page. (HomeCtrl 0.1 could show the last dashboards offline; it couldn't control anything then either.)
- **What 0.1 had and 0.2 doesn't:** HomeCtrl's own "by area" layout with its favourites list, the natively drawn dashboards and custom cards, and the separate typed Assist screen. Home Assistant's own Overview, favourites and Assist take their place.
- **Assist by voice and two-way camera audio** need a secure page: they work over `https://`, not over a plain `http://` address (a rule of every web view and browser).
- **Opening the first time takes a moment longer than a fully native app**: Home Assistant's pages are large. They are cached on the phone, and coming back to HomeCtrl is instant.
- **Not (yet) like Home Assistant's companion app:** one home-screen widget and one Quick Settings tile; no Android Auto, Wear OS, NFC tags, Matter or Thread set-up, barcode scanning, location tracking or zones, and only the battery sensors; notification commands meant for the companion app (`command_*`, `request_location_update`) are ignored.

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
