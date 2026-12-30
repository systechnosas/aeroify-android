# Device validation checklist

## Status
- Java palette-engine test: passes locally (10 checks, using the JDK compiler module).
- Manifest/resources: XML parsed successfully.
- Embedded image: JPEG decoded and verified.
- Android build / install / device test: pending Android SDK or GitHub Actions. No claim of runtime compatibility until tested.

## Android 13 / Redmi Note 13
- [ ] Install a verified APK without removing or altering the official Spotify app.
- [ ] Open Aeroify without permission. No crash; media controls unavailable, connection explanation visible.
- [ ] Grant notification listener permission. Play a song in Spotify, return to Aeroify.
- [ ] Confirm title, artist, time and artwork (artwork is optional; providers may not expose it).
- [ ] Play/pause/next/previous only when enabled. Test seeking if supported.
- [ ] Stop or close Spotify; check correct unavailable state.
- [ ] Repeat with YouTube Music and Apple Music if installed. Record controls each app exposes.
- [ ] Revoke notification listener access and confirm controls are disabled.
- [ ] Apply Aqua, Lima, Midnight, Sunset; relaunch and check persistence.
- [ ] Import custom wallpaper using the system photo/file chooser. Confirm persistence after relaunch.
- [ ] Edit colors and adjust dim, card opacity, corner radius, neon.
- [ ] Import valid multi-scheme color.ini; select scheme; export and reimport.
- [ ] Import CSS variables; invalid or excessively large text should fail without crashing.
- [ ] Browse catalog and select a palette. Offline/HTTP failure gives a message, not a crash.
- [ ] Check portrait/landscape and larger text in system settings.
- [ ] Verify music keeps playing after Aeroify is closed; the official app owns playback.

## Out of scope for 0.1
Full catalog browser, altering the official app UI, standalone streaming or downloads, direct third-party extension execution, complete theme ZIP export, Play Store release.
