# Rumor integration — Android TV 1.5.0

The collection screen can show a Rumor sponsor image, and the player now uses Media3/IMA for VAST pre-roll pods or VMAP schedules. The gallery uses settings returned by `api/auth.php`. Each tape start uses the current customer decision from `api/play_ads.php`. Missing or invalid policy skips video ads. No administrator or storage credentials belong in the app.

The shared streaming backend in `CSCG/bodhi-scan-app` publishes these public settings from `private/rumor_ads.php`:

```php
<?php
return [
    'enabled' => false,
    'server_url' => 'https://YOUR-RUMOR-HOST',
    'android_display_placement' => '',
    'android_video_placement' => '',
    'pod_size' => 1,
    'midroll_seconds' => [],
];
```

Create app-property placements in Rumor, deploy the backend configuration update, and install this client build before enabling them. Use a public ad-media Pull Zone; retain signed URL protection on private tape storage.

The viewing session ID is a random UUID, unrelated to customer PINs or tape identifiers. Rumor ad requests do not include the signed content URL. IMA handles VAST tracking and standard ad controls. A watchdog yields to content if ads cannot load or stop making progress. Leaving the screen releases IMA/player resources; backgrounding pauses playback. The display slot records an impression only after Coil loads its image. Native display click-through interaction is not implemented.

Run `gradle --no-daemon testDebugUnitTest assembleDebug lintDebug` with Gradle 9.3.1, Java 21 and Android SDK 36. GitHub Actions runs these checks and attaches a debug APK. Use the [installation guide](INSTALL-TV.md) to test the CI artifact or rebuild from source. Production signing remains your normal release process.

Physical TV acceptance is still required: D-pad/player controls, Back during loading and playback, no fill, offline recovery, seeking over mid-roll offsets, background/resume, pods with multiple ads and long content. CI build/unit/lint success is not device or store certification. Set `enabled=false` and pause the Rumor campaign to stop integrations; updated clients refresh gallery settings on sign-in and video policy at each tape start.

### Browser casting

The streaming portal preserves its Chromecast, AirPlay, and W3C Remote Playback support. Moving playback to a receiver cancels any local Rumor video ad; selecting tapes while casting does not start local ad breaks. The default Chromecast receiver and AirPlay/Remote Playback content stream do not yet insert Rumor video ads. Receiver-side ad delivery needs a separate integration and physical-device validation. Native Roku and Android TV apps use their own ad integrations.

The authenticated gallery settings and the per-tape policy are documented in [the Neon handoff](NEON-HANDOFF.md).
