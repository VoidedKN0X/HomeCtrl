# Changelog

What changed in each HomeCtrl release. Every release on the [Releases page](https://github.com/VoidedKN0X/HomeCtrl/releases) also lists the exact changes in that build.

To publish a new version: bump `versionCode` and `versionName` in `app/build.gradle.kts`, add a section here, and push to `main`. Pushes without a version bump only build; they don't make a release.

## v0.1.5 (2026-12-17)

### Fixed
- **HomeCtrl no longer keeps hidden connections to your server in the background.** Every time you left the app, its closed connection opened itself again a good minute later and stayed, one more for each visit: a needless drain on the battery and your server. Now nothing stays open unless you turned on notifications.
- A switch's explanation is never cut short; tiles next to each other are the same height; a long German word breaks with a hyphen; single-line texts end in an ellipsis or shrink instead of being cut off.

### Security
- **Plain `http://` only works for addresses on your own network** (192.168…, homeassistant.local, a Tailscale address). A new address on the internet needs `https://`. A server you already use that way keeps working, with a warning on its settings page.
- An address typed without http:// or https:// but with a port uses HTTPS when it's on the internet, and plain HTTP on your own network as before.
- The sign-in screen never shows in screenshots or screen recordings.
- The keyboard is asked not to learn from what you type in HomeCtrl. Words it already knows are still suggested.
- The README advises signing in with a Home Assistant user that isn't an administrator.
- Releases are signed with APK Signature Scheme v3 as well as v2, with the same key: updates install as before.

## v0.1.4 (2026-12-16)

### Fixed
- With large text or display size, card titles that don't fit end in "…" instead of being cut off mid-word ("Maintenan").

## v0.1.3 (2026-12-15)

### Fixed
- **Icons that showed as an empty circle are drawn now**: the YouTube TV and TV keys on remote cards, "Return to base" and the cleaning options on vacuum cards, and 100 more icons dashboards often use (appliances, pets, garden, energy, rooms). HomeCtrl bundles them from the Material Design Icons Home Assistant uses.

## v0.1.2 (2026-12-15)

### Fixed
- **Opening HomeCtrl right after an update no longer shows "Add Home Assistant server"** for a server that is there: the screen joins its connection again when the background side let go of it at the same moment.
- **Notifications and links opened while Android had closed HomeCtrl in the background now open what they point at** (HomeCtrl used to come back on its last screen).
- With large text or display size, dashboard tiles grow instead of cutting off their second line.
- **Sideways**, the screens keep clear of the navigation buttons and the camera cutout (the camera view stays full screen).
- The explanations under switches in Settings are shown whole ("Run in the background" and others were cut off).
- A quick double tap on Back (or Back while a screen is still closing) no longer leaves an empty screen.

## v0.1.1 (2026-12-15)

### Fixed
- **Signing in with the browser** no longer ends in "Can't find the server" on Android 15 and newer. The browser hands the sign-in back while HomeCtrl is still behind it, and Android blocks the network of apps that aren't in front; HomeCtrl now keeps the sign-in code until it is in front again and only then finishes signing in (once more if the network wasn't ready yet). "Back to HomeCtrl" on the browser page brings HomeCtrl to the front, and the page tries to do so by itself.
- When Android blocks HomeCtrl's network, the error now says so, and how to allow background data for HomeCtrl, instead of "Can't find the server".
- Without "Run in the background": connections that dropped while HomeCtrl was behind other apps reconnect as soon as it is in front again, battery reports wait for the network instead of being lost, and the buttons on notifications are sent once Android allows it.

## v0.1.0 (2026-12-15)

The first Android version of HomeCtrl, the Ctrl series' native Home Assistant app (until now only on Linux phones).

### New
- **Sign in** to one or several Home Assistant servers with a local and a remote address (the local one first), through the browser (also with two-factor codes) or with a long-lived access token. Self-signed certificates are trusted only after you confirm their SHA-256 fingerprint.
- **Live** states over Home Assistant's WebSocket API, with areas, devices and the entity registry; reconnects by itself and shows a banner when it can't.
- **Home Assistant's layout:** the navigation drawer with your sidebar (its order and hidden pages), the top bar with the dashboard's view tabs, subviews with a back arrow, and the ⋮ menu with Search, Assist, Refresh and All entities.
- **Your dashboards drawn natively:** sections views in Home Assistant's 12-column grid, masonry and panel views, badges, visibility rules, and tile, entities, button, glance, heading, entity, sensor, gauge, history and statistics graphs, thermostat, humidifier, light, media control, weather forecast, alarm panel, area, picture cards, markdown with live templates, logbook, to-do list, calendar, grid, stacks, conditional and entity filter cards. Taps, holds and double taps as configured.
- **Custom cards drawn natively:** the Bambu Lab cards (print status in three styles, print control with skip objects, the AMS, spool, error and filament inventory cards), the Chromecast with Google TV remote, the universal / Android TV remote and the vacuum map card with rooms, zones, points and paths.
- **The Overview** Home Assistant generates (summaries, floors and areas, a page per area and per kind), and the generated dashboard on older servers.
- **Details** for every entity as a bottom sheet: the tall brightness slider and switch, the circular thermostat, colour and colour temperature, covers, media, locks (asking first), alarm panels with their code, vacuums, helpers, cameras with their live stream, weather forecasts, history graphs, attributes and the logbook.
- **HomeCtrl's own layout** by area, with favourites; **Search Home Assistant**, **Assist**, **Activity**, **History**, **Energy**, **Media**, **To-do lists**, **Calendar**, **Map** and **Notifications**.
- **In the background**, per server: Home Assistant's notifications, events, this phone as a notify target (Home Assistant's WebSocket push channel, no Google services) and battery sensors.
- **Launcher shortcuts** (Assist, Search, Favourites, Notifications) and `homectrl://` links.
- **App lock** with PIN and fingerprint (your sign-in sealed with it), private notifications, hide in screenshots and recent apps, and settings backup.
- **English, Dutch, French and German.**
