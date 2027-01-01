# Changelog

What changed in each HomeCtrl release. Every release on the [Releases page](https://github.com/VoidedKN0X/HomeCtrl/releases) also lists the exact changes in that build.

To publish a new version: bump `versionCode` and `versionName` in `app/build.gradle.kts`, add a section here, and push to `main`. Pushes without a version bump only build; they don't make a release.

## v0.3.7 (2027-01-01)

Checked before this release was published, with a made-up Home Assistant server, with builds shrunk like the released one, and without a crash. **On a Samsung Galaxy S9:** updated from 0.3.6 with the app lock on, where a wrong PIN was refused and the right one opened the app. Also there: the list "Lock again" of the app lock, in six text sizes on its side and in three upright: opened, an entry tapped, scrolled to its last line and closed with Back. Before and after that update, and after a restart, a small made-up dashboard was signed in and shown. Not tried: a real Home Assistant server and a real fingerprint.

### Fixed
- **A panel that fills almost the whole screen reacts to taps.** In two of the Ctrl apps, such a panel took no tap and didn't close with Back, with the phone on its side or with large text. HomeCtrl has the same kind of panel; a narrow strip above it stays free now.

## v0.3.6 (2026-12-31)

Checked before this release was published, with test copies shrunk like the released one that reach only a made-up server on a computer, and without a crash of HomeCtrl. **On a Samsung Galaxy S9:** updated from 0.3.5 with the app lock on, where the PIN and the sign-in were kept; the app lock turned off and on again, each with a restart; the settings at the largest text upright, and on their side at the largest and at the normal text. **On an Android emulator:** the new sentences in English, Dutch, German and French, on the welcome page and in the settings, at the normal and the largest text. **Not tried:** a real Home Assistant server, its dashboards, and a real finger.

### Changed
- **"Privacy" in the settings also says that what your dashboards show from other websites is loaded from there.** Home Assistant's page does that by itself, for example for a picture or map on a card. HomeCtrl did already let it; the text only named your own servers. The welcome page now says that HomeCtrl itself only talks to your own server.

## v0.3.5 (2026-12-30)

Checked before this release was published, with test copies that reach only a made-up server on a computer, and without a crash of HomeCtrl. **On a Samsung Galaxy S9,** with copies shrunk like the released one: updated from 0.3.4 with the app lock on, where the PIN was kept; the app lock turned off and on again, each with a restart; the lock turned off while the server was answering with a new sign-in, where 0.3.4 lost it and 0.3.5 kept it; the settings at the largest text upright, and on their side at the largest and at the normal text. **On an Android emulator,** with copies that measure every page: German and French at the largest text upright, German on its side at the largest and at the normal text, with the lists and questions open. **Not tried:** a real Home Assistant server, its dashboards, and a real finger.

### Fixed
- **Turning the app lock off could lose a server's sign-in.** If Home Assistant renewed it in the moment the lock went off, the new one was saved with the lock's key, which is deleted right after. At the next start HomeCtrl asked you to sign in again.
- With the phone on its side, or with large text, a question uses more of the screen and scrolls as a whole, so that a long one can be read to its end. Buttons that don't fit beside each other stand under each other.
- With large text, titles, names, settings and buttons get more lines instead of ending in dots.
- The bars at the top and bottom of the screen keep readable icons while a list or menu is open.

## v0.3.4 (2026-12-27)

Checked before this release was published, with made-up Home Assistant servers. On a Samsung Galaxy S9 with a build like the released one: updated from 0.3.3 with the app lock on, the PIN and the sign-in were kept and a wrong PIN was refused; the PIN was changed, with a wrong old PIN, one that is too easy, and Back pressed while it was checked and saved; the lock was turned off and on again, with a restart after each; "Forgot PIN?" removed the server and the lock. A refused token went out once at a new start, and typed in again it connected at once. The favourites widget and a tile for a scene on a normal Wi-Fi: every tap switched once, and with a Home Assistant that didn't answer the widget said "No answer" and the tile turned grey. The PIN keys on their side in German with large text, and the settings page in light and dark, also with large text. In test builds on the S9: the settings saved to a file after Android had ended HomeCtrl behind the page for choosing it; with damaged settings no new file was left, and an earlier good file stayed as it was; a switch that couldn't be saved said so and went back; the keys after a wrong PIN; turning on the fingerprint, with a pretended one. The lock page was also opened on a phone with ColorOS, updated from 0.3.3. On an Android emulator, with a made-up Home Assistant: on a Wi-Fi without internet every tap on the widget switched, 0.3.3 sent nothing there; behind a sign-in page nothing was sent. A page in between that refused, after which HomeCtrl connected by itself; a refusal by Home Assistant with no second sign-in after network changes and unlocks, one more with "Reload page", and signing in again; two addresses; the widget and the tile while a refusal stood; a pretended fingerprint in Android's own prompt; and "Forgot PIN?" with a real screen lock, which removed nothing until the screen lock was given. **Not tried:** a real Home Assistant server, a real proxy or VPN, a real finger, "Forgot PIN?" on a phone with a screen lock, and a phone with full storage. What happens when HomeCtrl locks while your PIN is being checked was tested with unit tests only.

### Changed
- **Turning on fingerprint unlock asks for your PIN first.** That way nobody can add their own finger while the app happens to be open. If it is on already, nothing changes.

### Fixed
- **A tap on the widget or a quick-settings tile after a short pause no longer fails.** Some proxies end a connection after a few seconds without use. A tap there, or a report from this phone to Home Assistant, sent just after that could fail, although Home Assistant was there. These now get their own connection, and still go out only once. Taps inside the app weren't affected.
- **A sign-in that Home Assistant refused is no longer sent again by itself.** Every change of network and every unlock tried it once more, and a long-lived token went out twice each time; a server that blocks an address after a few tries could lock you out. Now HomeCtrl waits until you sign in again, tap "Reload page" or it starts anew. A page from something in between (a proxy, a hotel's network, a VPN) isn't taken for that any more: HomeCtrl says what it got and goes on trying.
- **The widget no longer waits for the internet.** On a Wi-Fi without internet a tap only showed "…", also when Home Assistant was right there at home. While a Wi-Fi still waits for you on its own sign-in page, the widget sends nothing and says "No answer".
- If HomeCtrl locked in the very moment your PIN was being checked to change it or to turn the lock off, the lock page stayed in front, but your saved sign-ins were readable to the app behind it. Found by reading the code. It stays locked now.
- Turning the lock off is refused when the app locks at that same moment, so that nothing it protects can get lost.
- Back and Cancel no longer leave a PIN page while your PIN is being checked or saved. The page says "Saving…" meanwhile.
- The PIN keys no longer move when a longer message comes or goes.
- After a wrong PIN, some of the keys you had pressed lost their background.
- With the phone on its side, the PIN keys were below the edge of the screen. They now stand beside the dots.
- A setting that can't be saved, for example because the phone's storage is full, says so. Before, the switch only jumped back.
- When your settings can't be read, saving them to a file leaves no empty file behind.
- In Settings, the rows with a switch have the same icon tile as the other rows.

## v0.3.3 (2026-12-25)

Checked before this release was published, on a Samsung Galaxy S9 with a made-up Home Assistant server. A build like the released one, updated from 0.3.2 with the app lock on: the PIN and the sign-in were kept, and a wrong PIN was refused; on its own, the lock turned on, off and on again. A test build with a made-up confirmation instead of the phone's screen lock: after signing in on Home Assistant's page, and with access that runs out quickly, HomeCtrl renewed it at each of three restarts and stayed signed in; with a damaged lock file the PIN still worked; while the list of servers couldn't be read, HomeCtrl said so, left the file as it was and refused a new server (it gave full storage as the reason), Try again brought the server back once the file could be read, and Start over kept the unreadable file under another name; a damaged list was put aside, and HomeCtrl said so. "Forgot PIN?" removed the server, the files put aside and the lock. Not tried on a phone: full storage, damaged settings with this version, a change that is sent on to another address, signing out with something that can't be deleted, late answers after signing out, two addresses, notifications, and the fingerprint with this version.

### Fixed
- **A list of servers that can't be read no longer looks like none.** When reading it failed for a moment, HomeCtrl put it aside, showed its first page, and a server you then added took its place. Now it tries again, says that your servers can't be read, writes nothing until they can, and lets you try again or start over. Only a list that was read and is damaged is put aside, and HomeCtrl says so.
- **What can't be saved is said.** With full storage, a new sign-in, a changed address or a switch seemed saved and was gone after a restart. HomeCtrl now says that it wasn't saved, and shows what still counts.
- **A change that Home Assistant's address sends on to another address is no longer taken for done.** HomeCtrl now says that it wasn't carried out.
- An answer that comes in late no longer changes a newer sign-in. When you signed out while HomeCtrl was registering this phone, the registration could be saved after all; after signing out and in again, a late answer could replace the new sign-in with the old one.
- When something of the last sign-in can't be deleted, signing out or removing the server now changes nothing and says so, so you can do it again.
- An unexpected error in HomeCtrl itself now has a name that can be looked up, instead of a shortened one.
- When Android ended HomeCtrl behind its own page for choosing a file, and your settings couldn't be read when it came back, the settings file could hold the standard settings. Now HomeCtrl says so and leaves the file empty (seen only in automatic tests).

### Security
- **The app lock only goes off once that is saved.** On a phone with full storage, turning it off could delete its keys although "off" or the sign-ins behind it weren't saved, and at the next start no PIN opened the lock any more. Now the lock stays on, your PIN keeps working, and HomeCtrl says so.
- With the last sign-in, a damaged list of servers that was put aside is deleted too. "Forgot PIN?" also deletes it.

## v0.3.2 (2026-12-25)

Checked before this release was published, on a Samsung Galaxy S9 with a made-up Home Assistant. A build like the released one, updated from 0.3.1 with a sign-in and the app lock on: both were kept, also after a restart. In test builds: signing in on Home Assistant's own page, staying signed in after a restart, signing out while the server took 8 seconds to answer (the sign-in was off the phone before that), signing in again, and signing out with the server off, which held after a restart. With a damaged lock file the PIN kept working and a wrong one was refused; with both copies damaged the app stayed locked. Damaged settings were said, "Try again" worked once the file was good again, and "Start over" kept the sign-in and the app lock. When the server took a tap on the tile and closed the connection without an answer, 0.3.1 sent the tap again and this version sent it once. Not tried: the same with the favourites widget, which sends its taps the same way, a phone with full storage, a sign-in that can't be deleted ("Forgot PIN?" and signing out then were checked with unit tests only), a real Home Assistant, a real fingerprint, and the new texts in German and French.

### Fixed
- **A tap on the Quick Settings tile switches once.** When the connection ended before Home Assistant's answer, HomeCtrl could send the same tap again by itself, and a lamp went on and off again. The same goes for a script or scene on the favourites widget. After a tap without an answer, both now ask Home Assistant for the state and show that.
- What this phone reports to Home Assistant (its sensors) is no longer sent a second time, or through the cloud address as well, when no answer came.
- **Damaged settings no longer count as none.** When the file with your settings couldn't be read, HomeCtrl started with the standard settings without a word, and the next change replaced your own. Now it says so, changes nothing, and lets you try again or start over. Until then "Hide in screenshots" and "Hide in recent apps" count as on, with several servers the widget switches nothing, and this phone reports none of its sensors. A file that is only unreadable for a moment is tried again by itself.
- Signing out first deletes the sign-in from this phone and then tells Home Assistant, so a server that is off or slow no longer holds it up.
- When a sign-in can't be deleted from the phone, usually because its storage is full, HomeCtrl says so when you sign out. After "Forgot PIN?" the app lock then stays on; before, it went off although the sign-in was still there.

### Security
- **A damaged lock file no longer opens the app.** Android reads such a file as an empty one, so HomeCtrl took it for "no app lock". The lock is now saved in two places with a checksum. If one is damaged, the other counts and your PIN keeps working. If both are, the app stays locked.

## v0.3.1 (2026-12-24)

**If HomeCtrl asked you to sign in again and then said "Network error" every time: this version repairs one cause of that.** Update, sign in again, and the sign-in is saved. It happened on a test phone when the key that protects saved sign-ins was made unusable, as a phone update can do. "Network error" can have other causes too, and HomeCtrl now says more about them.

Checked before this release was published, on a Samsung Galaxy S9 with a made-up Home Assistant. The key failures, silent addresses and network changes were made up in test builds. With the key for saved sign-ins made unusable, 0.3.0 said "Signed out", and signing in again ended in "Network error" every time. This version, installed over it, said that the key is lost and kept the server and settings; signing in again, with an access token and through Home Assistant's own sign-in page, opened the page, and it was still signed in after a restart. Background notifications connected again. With the app lock on, and its keys unusable too, 0.3.0 called the right PIN wrong; this version said that the PIN isn't wrong, and after the reset and a new PIN, signing in again worked and was kept after a restart. A build like the released one, updated from 0.3.0 with the app lock on: the PIN and the sign-in were kept, also after two restarts, and a wrong PIN was refused. Also seen: addresses that never answer, a silent server, a closed connection, a changed certificate, a page that leads to another server, a page that loads although HomeCtrl's own check fails, one new try after a connection that was closed at once, and the background service closing and reopening its connection after a network change and saying when it has none. The sign-in only went to a page of your own server: over https with a certificate that is valid or that you confirmed, over plain http only after Home Assistant had answered HomeCtrl's own check. Not tried: a phone that really lost its key, a real VPN, a real fingerprint, the reset with a real screen lock, a real Home Assistant server, and the new texts in German and French. When the first address accepts the connection but stays silent, the first try can still take about 15 seconds.

### Fixed
- **Signing in again ended in "Network error" when the phone had lost HomeCtrl's key.** A phone update can do that. HomeCtrl then said you were signed out, and signing in again failed every time on any network, because the new sign-in could not be saved. It now makes a new key, and a sign-in is saved again.
- "Network error" is only said when it is one. Anything else that goes wrong says so, with the kind of error.
- **"Network error" although the address opens in a browser.** When a server has several addresses and the first ones lead nowhere, which can happen with a VPN, HomeCtrl tried them one after the other and gave up before it got to the one that answers. It now tries them side by side, as browsers do.
- With one address, a page that loads is no longer taken away because HomeCtrl's own check of the server failed.
- After a network change, also a VPN turned on or off, HomeCtrl no longer uses connections made on the old network.
- An address that accepts the connection and then stays silent is tried last until the network changes.
- The notification of the background service said "Connected to Home Assistant" also without a connection. It now says so when there is none for more than half a minute, and why.
- When the server's page leads to another address, HomeCtrl says so instead of staying on its start screen.
- When the page or the sign-in page loses its connection at once, HomeCtrl tries once more after a second before it says so.
- "Network error" now says what happened, on the sign-in page too: no answer in time, reached but no answer, connection closed, no way to the address, or a network that changed. With a VPN on, it says that the VPN can be the cause. A small line below it gives the technical reason, the time it took and what kind of address the server's name led to (never which), for a screenshot.
- **A saved sign-in that can't be opened is tried again** instead of being taken for signed out, and this phone isn't registered in Home Assistant a second time because of it.
- The app lock only goes off once every sign-in it sealed can be opened without it.
- **"Wrong PIN" for the right PIN after a phone update.** The PIN is checked with a key in the phone's secure hardware, and after a system update some phones can't use that key any more. HomeCtrl now asks the hardware itself. If the key is lost, the lock screen says so, your fingerprint opens it, and you choose a PIN again. Without a fingerprint, the phone's screen lock lets you reset the lock and keep your servers and settings. If the secure storage only didn't answer, it says that instead of counting a wrong try.

### Security
- New keys for the PIN and your sign-ins are no longer made in the separate security chip but in the phone's ordinary secure hardware, and a key that still works moves over by itself. This gives up some protection against someone who takes the phone apart, for keys that survive a phone update.
- Without a key, your sign-ins are not saved, and never saved unencrypted.
- A key is only replaced after the new copy was read back and opened, and nothing is deleted before that.

## v0.3.0 (2026-12-23)

Checked on a test phone (Galaxy S9, Android 16) with test builds and a test Home Assistant with made-up devices: picking favourites; the widget placed on the home screen, made bigger, in dark and light, with large text and in English, German, French and Dutch; a tap switched a lamp off and a fan on, also after Android had ended HomeCtrl; a tap on a door lock opened its page and sent nothing to the lock; a server that doesn't answer; the app lock, with which the widget shows nothing and asks nothing. With HomeCtrl in the background and the widget on the home screen, the server got no requests in three runs of 30 seconds. The update over 0.2.2 keeps the server, the sign-in and the PIN. Not tried: the widget after a restart of the phone, and along with a battery sensor report.

### New
- **A favourites widget for your home screen.** Pick up to 12 things in HomeCtrl (the cog next to your server › Home-screen widget) and place the HomeCtrl widget. It shows their state; a tap switches lights, switches, fans, media players and the like, and runs scenes, scripts and buttons. Sensors, thermostats, covers, locks and alarm panels are only shown: a tap opens them in HomeCtrl, so nothing opens or unlocks from your home screen by accident.
- **No timer behind it.** The widget asks your server when you tap it or tap refresh, when you leave HomeCtrl, after the phone restarts, and along with a battery sensor report while the screen is on if you turned those on. It shows the time it last did, and says so when your server doesn't answer. Without the widget on your home screen none of this runs.
- With the app lock on, the widget shows nothing of your home, and what it kept is deleted.

### Security
- HomeCtrl's web view no longer writes diagnostic lines to the phone's log.

### Fixed
- The sign-in page's timers stop while you are in another app.
- An entity's details opened from a notification, a link or the widget did not appear when one of HomeCtrl's own pages was open in front of Home Assistant. They do now.

## v0.2.2 (2026-12-22)

### Fixed
- **"Can't reach Home Assistant … error (503)" when opening another page.** With a server behind Cloudflare (a Cloudflare Tunnel, for example), touching Energy, Settings or any other entry in Home Assistant's menu replaced the whole screen with HomeCtrl's error page, while the overview itself worked. Cloudflare asks the phone to fetch a page ahead of time as soon as you touch a link to it ("Speed Brain", on by default) and then answers exactly that request with error 503. HomeCtrl took that answer for the page on screen having failed. It now only shows its error page when the page you are looking at really couldn't be loaded, never for something fetched in the background, and it no longer sends those ahead-of-time requests at all.
- **"Network error" while adding a server** that is reached through some proxies, although the address was right: the server's first answer was read in a way Android refuses when it arrives in pieces.

### Changed
- HomeCtrl's error page now shows **which address** was used (the local or the remote one) and the server's error number, and has an **Open in browser** button next to Try again, so you can see what the server itself says there.
- A server that answers with an error at start (502, 503, 504 from a proxy or tunnel whose Home Assistant is down) is reported as that error instead of "it isn't Home Assistant".

## v0.2.1 (2026-12-22)

### New
- **Quick Settings tile.** Add the HomeCtrl tile to Android's quick settings and switch one thing of your choice (a light, a switch, a fan, a scene, a script…) without opening the app. Choose it under HomeCtrl's own screens › the cog next to your server › Quick Settings tile. Locks and alarm panels can't be picked, because a tile is one tap without a question; with the phone locked, Android asks to unlock first. The tile only talks to your server while the quick settings are open or right after you tap it, so it costs no battery otherwise.

## v0.2.0 (2026-12-22)

HomeCtrl is rebuilt. Until now it redrew a part of Home Assistant itself, so whatever it didn't draw was missing: most custom cards, themes, the settings pages, add-ons, energy graphs, dashboard editing. From this version HomeCtrl shows **Home Assistant's own pages**, straight from your server, inside a native app. Everything Home Assistant can do is there, and will be there when Home Assistant gets something new.

**Your servers, sign-in, app lock, notification settings and other settings are kept.** You don't have to sign in again.

### New
- **All of Home Assistant:** every dashboard and card (also custom cards from HACS, `card_mod` and themes), cameras with their live streams, Energy with its graphs, the Map, Assist, and all of Settings: devices, automations, add-ons, backups, users. Dashboards can be edited.
- **It still feels like an app:** no address bar and no login page; a start screen in the colours of your Home Assistant theme instead of a white flash; the status and navigation bars take the page's colours and follow its dark or light theme; Back closes dialogs and goes back through the pages; haptics; no reload when you rotate the phone, unlock HomeCtrl or come back to it.
- **The text of Home Assistant's pages follows the phone's font size setting** (up to 130 %), like HomeCtrl's own screens.
- **Sign in inside HomeCtrl**, on Home Assistant's own sign-in page (also with two-factor codes). The trip to the browser and back is gone. A long-lived access token still works.
- **Downloads** from Home Assistant (backups, logs, snapshots) are saved in the phone's Downloads folder; **uploads** use Android's file picker.
- HomeCtrl's own screens (servers, notifications, app lock, backup) open from **Settings › Companion app** in Home Assistant, from a long-press on HomeCtrl's icon, and from HomeCtrl's page when the server can't be reached.
- When your server can't be reached or your sign-in was revoked, HomeCtrl's own page says so, with Try again and Sign in again.

### Changed
- **Faster away from home:** both addresses of a server are tried at once when HomeCtrl starts. The local one wins when it answers; away from home you no longer wait for it to time out first.
- **Battery:** when HomeCtrl leaves the screen, Home Assistant's page closes its connection and its timers stop a few seconds later. Nothing runs until you come back, unless you turned notifications or sensors on for a server.
- The launcher shortcuts are now Notifications, Home Assistant's settings and HomeCtrl's settings. `homectrl://` links keep working and open Home Assistant's pages.
- Two new permissions, **camera** and **microphone**: only used when a page of your Home Assistant asks (Assist by voice, a camera's two-way audio, a picture to upload), and Android asks you first each time. If you never allow them, nothing else changes.

### Removed
- HomeCtrl's own "by area" layout and its favourites list, the natively drawn dashboards and custom cards, and the separate Assist, Search, Activity, History, Energy, Media, To-do, Calendar and Map screens: Home Assistant's own pages take their place, complete.
- Showing the last dashboards without a connection. HomeCtrl now needs your server to show anything but its own pages.

### Security
- Only your server's two addresses can fill the screen, talk to HomeCtrl or receive an access token. Other websites open in your browser. What your own dashboards embed from elsewhere loads without your sign-in and can't reach HomeCtrl.
- Home Assistant's pages never store your sign-in: HomeCtrl keeps it sealed as before and hands the page a short-lived access token when it asks.
- Pages can't read files or other apps' data, mixed content is blocked, the phone's location is always refused, plain `http://` only loads from addresses on your own network, and a self-signed certificate is accepted in the web view only when it is exactly the one you confirmed.
- Each server's pages keep their cache and settings in a storage area of their own; signing out (also with "Log out" in Home Assistant's profile) deletes it.
- The web view's reporting to Google (usage statistics, Safe Browsing address checks) is turned off.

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
