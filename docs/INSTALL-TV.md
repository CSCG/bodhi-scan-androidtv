# Install BodhiScan 1.5.1 on Android TV

Use an Android TV or Google TV running Android 7.0 (API 24) or newer. This is an internal debug build. Keep it on a test device. Installing it changes that TV only. The test does not require a Coolify, Hub or Rumor upgrade.

## Get the APK

1. Open [Verify Android TV on main](https://github.com/CSCG/bodhi-scan-androidtv/actions/workflows/android.yml?query=branch%3Amain) while signed in to GitHub. Choose the latest successful **main** run.
2. Under **Artifacts**, download **bodhiscan-androidtv-debug**. Extract the ZIP. The installer is **app-debug.apk**. If using the separately provided **BodhiScan-TV-1.5.1-debug.apk**, you already have the installer.
3. To check the file on Windows, run `Get-FileHash .\app-debug.apk -Algorithm SHA256` in PowerShell. The APK hash appears in the workflow step **Verify the test install and report results**. Each build can have a different hash and debug signing certificate.

## Easiest option with a USB port

Copy the APK to a USB drive. Open it with a trusted file manager on the TV, allow that file manager to install unknown apps when prompted, then choose **Install**. Turn that permission off again after installation. Open **BodhiScan** in Apps. If the TV blocks USB installs, try ADB below.

## Install from Windows using ADB

1. Download [Android SDK Platform Tools](https://developer.android.com/tools/releases/platform-tools) from Google. Extract the folder. Put the APK next to `adb.exe` and name the copy `app-debug.apk`. Open PowerShell in that folder.
2. On the TV open **Settings → System → About** or **Device Preferences → About**. Press **Android TV OS build** seven times, then open **Developer options**. Use a trusted local network shared with the computer.
3. On TVs with **Wireless debugging**, choose **Pair device with pairing code**. Use the temporary pairing port and the code shown on the TV. The connection port is on the main Wireless debugging screen and usually differs from the pairing port. Replace the example IP and both ports below.

```powershell
.\adb.exe pair 192.168.1.42:37123
.\adb.exe connect 192.168.1.42:42531
.\adb.exe devices
```

On older TVs that explicitly offer **Network debugging** with port 5555, skip pairing and use `.\adb.exe connect 192.168.1.42:5555` with the TV's actual address. Approve the prompt on the TV. For a supported USB debugging cable, enable USB debugging and skip network pairing and connection.

4. Check that **devices** shows the TV as `device`. Run these commands when only the intended TV is connected. If multiple devices are listed, add `-s SERIAL` after `adb.exe` using the TV's value from **devices**.

```powershell
.\adb.exe install -r .\app-debug.apk
.\adb.exe shell am start -n com.bodhiscan.tv/.MainActivity
```

5. Disconnect with `.\adb.exe disconnect` and turn off debugging after testing. Never forward debugging ports to the internet.

### If an older install is present

- **App not installed** or **INSTALL_FAILED_UPDATE_INCOMPATIBLE** often means a different signing key. Prefer an APK signed by the existing key. If the old app is a disposable test copy, uninstall **BodhiScan** from TV settings and install again. Uninstalling erases this TV's local history and session. Have the PIN ready. Hub data and stored videos remain intact.
- **INSTALL_FAILED_VERSION_DOWNGRADE** means a newer build is installed. Check the version before replacing it.
- **Unauthorized** means the TV still needs to approve the computer. Check the pairing and connection ports separately.

## Five-minute remote test

1. Choose **Demo Archive** using the keypad screen's lower-left button. No customer PIN is needed. The app may try to fetch an announcement, but the three demo entries use bundled clips. They send no customer playback events and request no ads.
2. Start **Tape 1**. Check the soft tick against the flashing line each second. Pause, press Home, reopen, and confirm it stays paused. Resume. Between 12 and 40 seconds, press Back. The same tape should have focus. Press OK and choose **Resume**. Reopen and try **Play from beginning**.
3. Open **Tape 2**. Choose **Final section** and check the counter jumps to 0:40. Let playback finish. Confirm the grid returns to Tape 2 with a watched label. Next play **Tape 3** without touching the remote and compare the **Last play** counts with Tape 1. See [picture stutter and playback diagnostics](PLAYBACK-DIAGNOSTICS.md). Press Back to leave Demo. Demo positions clear on exit.
4. Use a dedicated streaming test account for signed Bunny video, thumbnails, real chapters and Hub reporting. A real tape selection can advance the shared customer ad counter, even if you press Back while loading. Use house inventory and a test customer only. Confirm ads Off, every 1 and every 3 across TV and web. A chapter menu alone should never advance the counter.
5. On a test stream, disconnect briefly, reconnect and try **Retry** after a failure. For expired signed links, back out to the PIN and sign in again. Test no-fill, seeking around a mid-roll, audio after Home and a longer tape on real hardware before broader rollout.

**Report a problem** with TV model, Android version, build, steps, approximate tape time and expected versus actual behavior. Keep client names, PINs, tokens, signed links and raw device logs out of tickets.
