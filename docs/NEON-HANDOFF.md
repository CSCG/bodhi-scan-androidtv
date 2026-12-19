# Neon handoff for BodhiScan customer ads

Version 1.4.0 (code 3) reads gallery ads from the signed-in collection. A tap on a tape asks the BodhiScan streaming API for its current policy. The API shares the counter with web, Roku and family links. At every 3 plays, only plays 3, 6, 9 and so on are eligible for pre-roll. Back cancels pending playback. A missing token, old backend, timeout or offline decision starts content without video ads. Backgrounding and recomposition do not allocate another play.

Deploy the matching `CSCG/bodhi-scan-app` API and customer migration first, then rebuild the APK with the existing Verify Android TV workflow. The Hub control ships in `CSCG/bodhi-scan-v1` under Streaming. On a sideloaded device, test Off, every 1, every 3 shared with a web login, and the third-party IMA player on a skipped pre-roll with a configured mid-roll. Media3 accepts a local VMAP document for mid-roll-only tapes. Preserve that behavior when updating IMA. The current Rumor server can serve these clients without a deployment.

## Earlier Rumor integration

Continue from [PR #1](https://github.com/CSCG/bodhi-scan-androidtv/pull/1), branch `feat/rumor-integration`. Version 1.3.0 / code 2 adds optional sponsor images and Media3/IMA video ads. It has not been deployed or submitted to a store.

The complete cross-repository handoff is in [`CSCG/rumor`, docs/NEON-HANDOFF.md](https://github.com/CSCG/rumor/blob/feat/campaign-sales-video/docs/NEON-HANDOFF.md). [RUMOR.md](RUMOR.md) describes the public settings. The shared PHP config comes from [`bodhi-scan-app` PR #2](https://github.com/CSCG/bodhi-scan-app/pull/2); coordinate that backend deployment while keeping ads disabled.

Key adaptation points:

- `ads/RumorConfig.kt` validates the shared `ads` settings and builds VAST/VMAP URLs. Preserve disabled/empty defaults, separate Android placements, and the random viewing-session identifier carried by the view model.
- `ads/RumorPlayback.kt` owns Media3/IMA and PlayerView. `VideoPlayerScreen.kt` replaces the old VideoView. Preserve ad-failure recovery at the original content position, lifecycle/background handling, resource release, and Compose Back handling. Test TV focus, remote controls, and numeric navigation after UI changes.
- `ads/RumorDisplay.kt` records impressions when sponsor images load successfully. There is no native sponsor click-through yet.
- Preserve the build's Media3 1.9.0 and core-library desugaring setup. CI uses JDK 21, Gradle 9.3.1, SDK/build-tools 36 and runs unit tests, debug assembly, and lint. Install its APK artifact for staging; the existing root APK is an older build.
- Keep private tape URLs/PINs/collection identifiers out of Rumor ad requests. Use the public ad-media Bunny zone without changing private tape-zone protection.

CI has passed unit tests, APK assembly, and lint. Still test real Android TV ad loading/no-fill/timeouts, Back/seek/focus, background/resume, content recovery, and the actual Bunny Pull Zone. Start with one house pre-roll and no mid-rolls before enabling paid placements. No store certification or physical-device validation is implied.

The adversarial pass adds regressions for null mid-roll offsets and ad failure after a pause/seek. Fallback must retain `playWhenReady` and the current content position: an IMA callback arriving after ON_STOP must not restart background audio. The screen keys its player lifetime by tape URL so a changed tape cannot retain an old AndroidView player. Late configuration responses apply to the next tape instead of restarting current playback. Robolectric tests exercise the real Media3 player state; IMA network/device behavior still needs physical testing.
