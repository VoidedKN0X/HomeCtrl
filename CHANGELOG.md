# Changelog

What changed in each HomeCtrl release. Every release on the [Releases page](https://github.com/VoidedKN0X/HomeCtrl/releases) also lists the exact changes in that build.

To publish a new version: bump `versionCode` and `versionName` in `app/build.gradle.kts`, add a section here, and push to `main`. Pushes without a version bump only build; they don't make a release.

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
