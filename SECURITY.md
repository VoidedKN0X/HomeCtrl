# Security policy

Thank you for helping keep HomeCtrl and its users safe.

## Reporting a problem

**Please don't report security problems in a public issue.** Report them privately instead:

1. Go to the [Security tab](https://github.com/VoidedKN0X/HomeCtrl/security) of this repo.
2. Click **Report a vulnerability** and describe what you found, how to reproduce it, and which version of HomeCtrl you used.

Only the maintainer can see the report. I'll reply as soon as I can, work on a fix, and credit you in the changelog if you'd like.

## Supported versions

Only the latest release gets security fixes. Please update before reporting, and check the [changelog](CHANGELOG.md) to see whether it's already fixed.

## What counts

HomeCtrl shows Home Assistant's own pages from the servers you add in a web view, and keeps your sign-in encrypted on the phone. These count:

- Any way for HomeCtrl to send your tokens, your data or your phone's sensors anywhere other than your own server, or to follow a redirect to another server with your token
- A page that isn't one of your server's two addresses filling the screen inside HomeCtrl, receiving an access token, or talking to HomeCtrl (the `externalAppV2` bridge); the same for a frame embedded in your server's pages
- A page reading files or other apps' data, or getting the camera, the microphone or the location without Android asking you (the location is always refused)
- Ways around certificate pinning: a self-signed certificate that's trusted without your confirmation, or a changed one that's accepted, in HomeCtrl's own requests or in the web view
- A link, a notification or a message from Home Assistant that makes HomeCtrl run a script of someone else's choosing in the page, open another app without your tap, or crash or hang in a way that could be abused
- Another app on the phone being able to read HomeCtrl's sign-in or data, send it commands through its links or notifications, or catch the sign-in
- What the pages stored for a server still being there after you signed out of it
- Ways around the app lock, or protected screens showing up in screenshots when they shouldn't
- Weaknesses in the app lock PIN or in how the sign-in is sealed

Not a finding: what your own dashboards embed from other websites is loaded by the web view (without your sign-in). The web view itself is Android System WebView, which Android updates; HomeCtrl needs a version with origin-limited message listeners and refuses to show pages without it.

## How releases are protected

Every release is built from this repo by GitHub Actions and signed with the same release key. Its SHA-256 certificate fingerprint is:

```
BB:BB:45:C8:1A:6A:29:46:85:F7:8E:98:8E:79:1F:AF:7F:07:F2:74:FD:DB:C8:B5:21:76:7D:13:B8:1A:6B:CC
```

The key never meets the build: the job that runs Gradle (and with it every plugin and library) has no secrets and produces an unsigned APK. A separate job that checks out nothing and runs no build code signs that APK, then refuses to pass it on unless it is signed by exactly this certificate and its contents are unchanged.

The [CtrlF-Droid repo](https://voidedkn0x.github.io/CtrlF-Droid/) only accepts APKs signed with this key.
