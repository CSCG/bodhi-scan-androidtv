# Picture stutter on Android TV

This guide covers the 1.5.1 test APK, version code 5. Start with [installation](INSTALL-TV.md). Version 1.5.0 already has the new player. The 1.5.1 changes measure how it behaves. There is no new buffering strategy, decoder override or change to customer encodes.

## Compare three runs on the same TV

Keep the same HDMI input, picture mode, output refresh rate and audio route. Use the same TV or streaming box that showed the problem. Start each run from the beginning and leave the remote alone during the measurement.

1. Open **Demo Archive → Tape 1**. Watch the 30 fps counter and listen for the tick each second. Let it finish. Read **Last play** under the tape title in the grid.
2. Play **Tape 3** for a minute. Watch the moving marker and frame number at 59.94 fps. Note any freeze while the ticks continue. Compare both results. Neither clip requires an account, contacts Bunny, requests ads or sends playback reports to Sentry.
3. Use a test login and the previously affected MP4 if available. Play at least two minutes with ads disabled. Press Back and record the counts. Repeat the same section once. A login or play on a live account can appear in Hub statistics. A real tape selection can advance the customer ad counter.

**Last play** shows the most recent selection's frame rate when available, sampled dropped frames and buffering pauses. It appears for the focused tape in debug builds and for Demo in any build. A missing counter is shown as unavailable. It clears on the next selection or sign-out. No computer is required.

| What you observe | Where to look next |
| --- | --- |
| Tape 1 is smooth, Tape 3 drops frames with no buffering | The TV's higher frame rate decode and display path. Check which decoder is active and whether the HDMI output is running at 50 or 60 Hz. |
| Both offline clips stutter | Device decoder, power saving, TV motion processing, HDMI mode or the display. Compare a second Android TV device if possible. |
| Offline clips are smooth, the stream has buffering pauses | Start with delivery and connectivity. Compare Ethernet to Wi-Fi and watch for decoder or load failures. A rebuffer alone does not identify a CDN fault. |
| Only the stream drops frames, audio continues and the buffer stays healthy | Compare that MP4's frame timestamps, H.264 profile, frame rate and bitrate peaks. The offline test pattern has much lower complexity than VHS. |
| Stutter repeats at the exact same tape timestamp on multiple devices | Check that part of the source and encode, including repeated source frames and timestamp gaps. |
| The picture stutters but all counts are zero | The player cannot see every frame missed by the display compositor, TV postprocessing or a duplicated frame in the underlying recording. |

Record the TV or box model, Android version, test time with time zone, which run stuttered, the two counts and whether audio continued. A photo cropped to just the diagnostic line is enough. Keep customer names, access codes, tape titles, signed links and full logcat dumps private.

## What changed since the first build

- The [September 1.2.2 source](https://github.com/CSCG/bodhi-scan-androidtv/blob/0cacf80/app/src/main/java/com/bodhiscan/tv/ui/screens/VideoPlayerScreen.kt#L87-L149) handed an MP4 URI to Android VideoView and MediaPlayer once. It polled playback position and duration from the UI every 500 ms, even after the controls hid. The 4.5-second timer hid the overlay once per interaction. Ten-second seeks required remote input. There was no recurring 6–10 second seek, reload, ad or analytics job. Its fatal error listener could not report ordinary dropped frames.
- [The November player replacement](https://github.com/CSCG/bodhi-scan-androidtv/commit/4e68379) brought in Media3 ExoPlayer. It handles frame release and buffering differently and may use the same Android hardware codec. The [1.5.0 player](https://github.com/CSCG/bodhi-scan-androidtv/blob/20a1562/app/src/main/java/com/bodhiscan/tv/ads/RumorPlayback.kt) checks normal content progress every five seconds and checkpoints local watch position roughly every ten seconds. Its eight-second watchdog is for a stalled ad. These routines were absent from 1.2.2.
- Roku and web use the same portal video URL through their own players. Smooth playback there and continuous audio on Android favor a video timing or decoding issue. Neither observation proves the cause. No old device trace or failing MP4 was available.
- Tape 3 uses a synthetic 960×720 H.264 High@4.1 test pattern at 60000/1001 fps with 120-frame GOPs and the same AAC ticks as Tape 1. These settings follow the [current BodhiStream template](https://github.com/CSCG/VirtualDubBIGIA/blob/d2dc376/staxrip-templates/README-V15_5070.md). Older tapes may differ. A simple 59.94 versus 60 Hz mismatch accumulates one frame in about 16.7 seconds and does not by itself explain a 6–10 second stall.

## Reading Sentry and local results

Use the **existing TV/Roku project**. Filter for `surface:android-tv release:bodhiscan-androidtv@1.5.1 environment:development` for this debug APK. Release builds use `production`. The logger is `android_tv_app`. The TV client sends a warning for meaningful symptoms. A healthy run or a single isolated dropped frame can leave Sentry empty.

| Issue | Trigger |
| --- | --- |
| `VIDEO_DROPS` | At least five dropped buffers in one sample, three samples with drops, or a drop to a keyframe. |
| `REBUFFER` | A completed content buffering pause lasting at least one second, or at least two lasting 250 ms or more. Initial load, seeks, ads, manual pauses and background time are excluded. |
| `AUDIO_UNDERRUN` | Media3 reports an audio underrun during content. |
| `VIDEO_CODEC_ERROR` / `PLAYBACK_ERROR` | Codec exception or content failure. The latter includes the numeric Media3 error code. |
| `POLICY_UNAVAILABLE` / `AD_TIMEOUT` | The playback policy could not be read or the ad watchdog fell back to content. A normal disabled decision is quiet. |
| `AUTH_NETWORK` / `AUTH_FORMAT` / `CONFIG_FORMAT` | Request or parsing failure. An invalid PIN response is a normal login outcome. |
| `UNCAUGHT` | An uncaught JVM exception. One sanitized crash is held in the app's private no-backup directory and attempted once on next launch, with a 14-day expiry. Native crashes, app kills and ANRs are outside this handler. |

Drop, rebuffer and audio summaries are checked on Home or player exit. Other errors are reported when they occur. Samples use existing Media3 decoder counters about once per second during active content. They exclude deliberate skips. `gaps6To10Seconds` counts intervals between samples containing drops within the same continuous play segment, rounded to the nearest second. `bufferedMsAtDrop` is the smallest buffered duration observed in those samples. Both are approximations. Decoder counters measure buffers, not physical screen refreshes. The player may already have recovered when sampled.

For a local debug build with ADB connected, use `adb logcat -s BodhiScanTV:I` and exit playback. The summary includes the decoder when recognized, frame and refresh rates when available, and aggregate counts. Debug output for the app's diagnostic tag excludes URLs and customer data. Check [the Neon handoff](NEON-HANDOFF.md) for configuration and transport testing.
