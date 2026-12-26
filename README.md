# BodhiScan for Android TV

Watch digitized family tapes with a TV remote. Version **1.5.1** (code 5) supports Android TV and Google TV on Android 7.0 or later.

**[Install and test on your TV](docs/INSTALL-TV.md)** · [Diagnose stutter](docs/PLAYBACK-DIAGNOSTICS.md) · [Latest main builds](https://github.com/CSCG/bodhi-scan-androidtv/actions/workflows/android.yml?query=branch%3Amain) · [Neon handoff](docs/NEON-HANDOFF.md)

Choose the **bodhiscan-androidtv-debug** artifact from a successful main build. The app uses debug signing for internal testing. Older copies of the repository contained a legacy APK at the root.

## Try it with your remote

- **Demo Archive** opens a bundled picture and sound test. Tape 1 starts immediately. Tape 2 has three chapter markers. Tape 3 checks motion at 59.94 fps. Compare its Last play results with the 30 fps Tape 1 control. All three use local media with no login, ad requests or viewing events.
- **Sign in** with a six-digit streaming PIN. The on-screen keypad and remote number keys both work. Back cancels a pending login. Back from the collection clears that login.
- **Browse** with the D-pad. The focused tape shows details and a preview when available. OK plays the tape or opens its resume, restart and chapter options. Opening the options alone does not count as a tape play.
- **Watch** with Media3 playback controls, 10-second skips and a retry option. Back returns focus to the same cassette. Playback pauses on Home and preserves a manual pause. Progress stays local to this TV. Chapters and thumbnails depend on the streaming server's metadata.

## Integration and development

The app uses the existing BodhiScan streaming API, signed HTTPS video URLs, and optional [Rumor sponsorships and video breaks](docs/RUMOR.md). Playback reporting goes to BodhiScan. Rumor receives public placement settings and a random viewing session. No credentials belong in this repository.

Use Java 21, Gradle 9.3.1 and Android SDK and build tools 36. Run `gradle --no-daemon --max-workers=2 testDebugUnitTest assembleDebug lintDebug`. The APK is in `app/build/outputs/apk/debug/`. For a stable local testing key, reuse the same local debug keystore. Keep keystores out of Git. To regenerate the offline fixtures, run `tools/make-tv-check.sh` then `tools/make-motion-check.sh` on Linux with FFmpeg, libx264 and DejaVu fonts.

CI exercises the API contract, D-pad navigation, lifecycle, progress and ad recovery. Before wider distribution, verify physical TV playback, signed Bunny links, real IMA breaks and release signing.
