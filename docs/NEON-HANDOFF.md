# Neon handoff for BodhiScan Android TV

## 1.5.1 · version code 5

[Run the picture stutter comparison and read Sentry](PLAYBACK-DIAGNOSTICS.md). Install only the Android TV APK. Hub, PHP streaming, Rumor, capture presets, Roku and Bunny need no changes.

- Android TV keeps the existing public TV/Roku ingest destination. It uses the [Hub PHP reporter](https://github.com/CSCG/bodhi-scan-v1/blob/60d1ac5/dreamhost/private/sentry.php) and [portal reporter](https://github.com/CSCG/bodhi-scan-app/blob/16044cf/streaming-portal/api/sentry.php) conventions for Sentry Store JSON, public-key header, release, environment, surface and short HTTP timeouts. The [portal frontend](https://github.com/CSCG/bodhi-scan-app/blob/16044cf/streaming-portal/app.js) also suppresses duplicate events. [BIGIA Capture](https://github.com/CSCG/VirtualDubBIGIA/blob/d2dc376/bigia-capture/src/sentry.rs) provides the precedent for a 60-second dedupe window, 25 asynchronous events per process and bounded pending crash storage.
- The build reads the Gradle property or build environment variable `BODHI_SENTRY_DSN` in that order. Unset uses the existing public default. Set it to `off` to disable uploads and the crash hook. A custom destination must be an HTTPS public DSN such as `https://PUBLIC_KEY@sentry.example/123`. Rebuild to apply. Never put a Sentry account token or private key into the APK.
- Android uses OkHttp on an IO dispatcher with a two-second connect timeout, a three-second total deadline, no redirect and no network retry. Playback quality issues report at most once per selection per category. Healthy sessions and Demo generate no playback uploads. No Sentry SDK, session replay, network breadcrumbs or customer identifiers are needed.
- The payload contains app version, build, API level, manufacturer and model, fixed categories and numeric playback stats with recognized decoder names. The JVM crash handler records only class and method symbols and line numbers. It always delegates to Android's previous handler. Keep PINs, session tokens, client names, URLs, media titles, response bodies, exception messages and device identifiers out of reports.
- CI disables automatic transport. Tests use fake HTTP responses, a simulated player and real Media3 counter types. Live Sentry acceptance, decoder performance, actual frame presentation and the affected customer MP4 require device checks. Do not deliberately crash customer devices or send production test issues.
- Regenerate the 59.94 fps check with `tools/make-motion-check.sh`. It reuses the original 30 fps test's audio track. Keep a smooth motion reference alongside real streaming tests.

## 1.5.0 · version code 4

[Install guide and device checklist](INSTALL-TV.md) · [GitHub builds](https://github.com/CSCG/bodhi-scan-androidtv/actions/workflows/android.yml?query=branch%3Amain)

This client uses the streaming portal's existing contracts. No new Hub, Rumor, customer database or storage migration is required. The comparison baseline is `CSCG/bodhi-scan-app` at [16044cf](https://github.com/CSCG/bodhi-scan-app/commit/16044cf). Confirm the deployed API supports JSON POST login and returns HTTPS video URLs before rolling out to real customers.

- Login sends `code` and `client=android` in the POST body. Error reporting accepts a small set of fixed categories. Do not add raw responses, requests, exceptions or URLs to telemetry. Earlier builds could include sensitive material in failure reports. Check historical access and retention privately.
- The PIN `000000` is a possible customer code. A denial stays on the keypad. Use the dedicated Demo Archive button for the local test instead. Leaving the collection clears its PIN, token, signed URLs and in-memory state.
- The parser preserves signed URLs, accepts optional relative thumbnail paths belonging to the returned video, and consumes up to 50 chapter entries with `t` in seconds and `title`. No thumbnail or chapter data is required. Only fetch a preview after focus settles. A malformed optional field should leave playable tapes available.
- The APK stores only video ID and position in app-private preferences. Video IDs are globally unique in the portal. Positive values are milliseconds, zero clears a record and -1 indicates watched. Loading filters by the currently authenticated collection. No history sync or saved PIN. Demo positions are in memory only.
- `play_ads.php` is called once per confirmed tape selection with an event token and positive video ID. Opening the options, retry, app foregrounding and ad recovery do not submit another decision. A timeout skips video ads for that selection and keeps the last gallery config. An explicit disabled response turns off the gallery too. Back cancels network work but cannot undo a counter update already committed by the server.
- `event.php` receives play, progress, completion and playback errors as `android` via the signed-in streaming API. The content clock excludes ad time. First playback, recovery and progress are tested separately. `TapeSession` survives a player re-creation in the same view model. Positions are saved about every ten seconds during playback and on exit or pause. A failed reporting request cannot block the player.
- The offline fixture is generated by `tools/make-tv-check.sh`. CI verifies the Android TV launcher, APK signature, tests, lint and assembly. A release for customers requires a stable private signing key and device validation. Do not commit keystores, Gradle cache files or APKs. The historical root APK is available in [the old source tree](https://github.com/CSCG/bodhi-scan-androidtv/tree/430a0f1) for reference.

## Customer ad controls in 1.4.0

Version 1.4.0 (code 3) reads gallery ads from the signed-in collection. A tap on a tape asks the BodhiScan streaming API for its current policy. The API shares the counter with web, Roku and family links. At every 3 plays, only plays 3, 6, 9 and so on are eligible for pre-roll. Back cancels pending playback. A missing token, old backend, timeout or offline decision starts content without video ads. Backgrounding and recomposition do not allocate another play.

Deploy the matching `CSCG/bodhi-scan-app` API and customer migration first, then rebuild the APK with the existing Verify Android TV workflow. The Hub control ships in `CSCG/bodhi-scan-v1` under Streaming. On a sideloaded device, test Off, every 1, every 3 shared with a web login, and the third-party IMA player on a skipped pre-roll with a configured mid-roll. Media3 accepts a local VMAP document for mid-roll-only tapes. Preserve that behavior when updating IMA. The current Rumor server can serve these clients without a deployment.

## Earlier Rumor integration

Original advertising integration from [PR #1](https://github.com/CSCG/bodhi-scan-androidtv/pull/1), branch `feat/rumor-integration`. Version 1.3.0 / code 2 adds optional sponsor images and Media3/IMA video ads. It has not been deployed or submitted to a store.

The complete cross-repository handoff is in [`CSCG/rumor`, docs/NEON-HANDOFF.md](https://github.com/CSCG/rumor/blob/feat/campaign-sales-video/docs/NEON-HANDOFF.md). [RUMOR.md](RUMOR.md) describes the public settings. The shared PHP config comes from [`bodhi-scan-app` PR #2](https://github.com/CSCG/bodhi-scan-app/pull/2); coordinate that backend deployment while keeping ads disabled.

Key adaptation points:

- `ads/RumorConfig.kt` validates the shared `ads` settings and builds VAST/VMAP URLs. Preserve disabled/empty defaults, separate Android placements, and the random viewing-session identifier carried by the view model.
- `ads/RumorPlayback.kt` owns Media3/IMA and PlayerView. `VideoPlayerScreen.kt` replaces the old VideoView. Preserve ad-failure recovery at the original content position, lifecycle/background handling, resource release, and Compose Back handling. Test TV focus, remote controls, and numeric navigation after UI changes.
- `ads/RumorDisplay.kt` records impressions when sponsor images load successfully. There is no native sponsor click-through yet.
- Preserve the build's Media3 1.9.0 and core-library desugaring setup. CI uses JDK 21, Gradle 9.3.1, SDK/build-tools 36 and runs unit tests, debug assembly, and lint. Install its APK artifact for staging; the historical root APK is an older build.
- Keep private tape URLs/PINs/collection identifiers out of Rumor ad requests. Use the public ad-media Bunny zone without changing private tape-zone protection.

CI has passed unit tests, APK assembly, and lint. Still test real Android TV ad loading/no-fill/timeouts, Back/seek/focus, background/resume, content recovery, and the actual Bunny Pull Zone. Start with one house pre-roll and no mid-rolls before enabling paid placements. No store certification or physical-device validation is implied.

The adversarial pass adds regressions for null mid-roll offsets and ad failure after a pause/seek. Fallback must retain `playWhenReady` and the current content position: an IMA callback arriving after ON_STOP must not restart background audio. The screen keys its player lifetime by tape URL so a changed tape cannot retain an old AndroidView player. Late configuration responses apply to the next tape instead of restarting current playback. Robolectric tests exercise the real Media3 player state; IMA network/device behavior still needs physical testing.
