# nas-homelab-desk

Android app that turns a spare phone into a desk display for my homelab: today's plan from the phone's calendar, the weather, the NAS status and a battery reminder. Landscape, black, readable from the chair.

The server side (`GET /api/desk`, `GET /api/desk/details`, `POST /api/desk/battery`, the ntfy reminders) lives in **[Achar0/nas-homelab](https://github.com/Achar0/nas-homelab)**, in the `home` stack (`stacks/home/desk.py`). Design and plans are in that repo under `docs/superpowers/`.

## What it shows

- **Left:** today's calendar, read on the phone from the synced Google account and never sent to the NAS. All-day events (and timed ones of 24 h or more) on top, the block in progress with a progress bar, then the next two (three when nothing is running). When today is over it shows tomorrow's first blocks.
- **Right:** battery, clock, weather with a tip in Italian, and one NAS line: "NAS ✓ tutto ok", the first attention title plus a count, "NAS non raggiungibile" after 3 failed polls, or "Token non valido".
- Long titles wrap to two lines before "…". The layout drifts up to 6 dp once a minute (AMOLED burn-in).

## Screens

Swipe sideways, like the iPhone's StandBy. Dots at the bottom show where you are.

1. **Main:** the screen above.
2. **Calendar:** today and tomorrow side by side, every event with its time range; past ones dimmed, the running one marked "ORA".
3. **Weather:** the next 12 hours (temperature, chance of rain), then tomorrow and the day after (min / max).
4. **NAS:** free space with a fill bar, then RAID, disk temperatures and SMART.
5. **Network:** last speedtest against its usual value, the NAS's traffic right now, Netwatch.
6. **Devices:** Tailscale devices (offline ones with "2 h fa") and the devices the NAS saw on the home network, named by AdGuard or the router.

Screens 3–6 read `GET /api/desk/details` only while one of them is shown: on arrival, then every 30 s. Data older than 2 minutes says "aggiornato alle HH:mm"; a part the NAS could not read shows "—". After 5 minutes without a touch the display goes back to the main screen. The display claims its edges so HyperOS doesn't read a swipe as "back"; Android allows this only for 200 dp per edge, so start a swipe away from the corners if it goes back anyway.

## How it behaves

- Polls Home every 60 s. Reports the battery when the charger is plugged or unplugged, when a threshold is crossed (≤ 25 %, ≥ 80 %), and every 15 min. Home decides whether to send a reminder.
- Screen kept on 06:00–23:00. At 23:00 the normal timeout turns it off; at 06:00 an alarm clock brings it back. Starts by itself after a reboot. Back does nothing on the display.
- **Settings:** hold **two fingers for 2 s**. You set Home's address and the token there; "Prova" tests what is typed without saving it.

## Updates (OTA)

Push to `main`, then one tap on the phone. No laptop or cable needed:

1. GitHub Actions ([`release.yml`](.github/workflows/release.yml)) runs the tests, builds the APK signed with our key, checks the key's fingerprint and publishes the APK as Release `v<N>`. N is the commit count, which is also the app's `versionCode`. If a test fails, no Release is published.
2. The app checks the latest Release at start and every 30 min between 06:00 and 23:00, or right away with **Cerca aggiornamenti** in Settings. Settings also show the installed version and the outcome of the last check, for example "22:19 · non riuscito: HTTP 403"; the details are in `adb logcat -s DeskUpdater`.
3. When a newer version is downloaded, the display shows **"Aggiorna a vN ›"** above the NAS line. Tap it, then tap **Installa** in the system installer. About 45 s later the display comes back by itself, whether the update was installed or cancelled.

4. After every new version the display shows **"Riattiva l'avvio automatico ›"**. Tap it to open HyperOS's autostart list (or the app's info page) and turn Desk back on. HyperOS turns autostart off on every install, over USB too. Without it, the display can't bring itself back: the 06:00 wake-up and the start after a reboot stop working. The app can't read that setting, so the line disappears once tapped.

**Why a tap is needed.** HyperOS refuses to let an app install itself through Android's PackageInstaller. The log says `assertCallerAndPackage … Permission denied`, even after every Google check has allowed the install. The system installer is allowed to do it, but it asks for confirmation.

**Play Protect.** On this phone, "Scan apps with Play Protect" is off (Play Store → Play Protect → ⚙). With it on, the self-updating app is labelled "Harmful app blocked" and the install has no "install anyway" option.

**Signing.** The key is the laptop's debug keystore (`~/.android/debug.keystore`), stored as the repo secret `DEBUG_KEYSTORE_B64` and passed to Gradle as `DESK_KEYSTORE`. If the key is lost, updates stop: Android refuses an APK signed with another key. Then you have to uninstall the app and reinstall it over USB.

**A bad version.** Push a fix. Installing over USB is the last resort.

**Testing an update over USB.** Build with `DESK_VERSION_CODE=<an older number>` and install that build. The app will then offer the latest Release.

## Build

Kotlin + Jetpack Compose, no third-party libraries. minSdk 34, targetSdk 36.

```sh
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ANDROID_HOME=~/.local/share/android-sdk ./gradlew testDebugUnitTest assembleDebug
```

SDK used: command-line tools 17093898, platform 36, build-tools 36.1.0, JDK 21.

## Install (HyperOS)

1. Developer options → turn on "Install via USB" and "USB debugging (Security settings)".
2. `adb install -r app/build/outputs/apk/debug/app-debug.apk`, then tap **Install** in the popup (it defaults to Deny after 10 s).
3. `adb shell pm grant it.achar0.desk android.permission.READ_CALENDAR`
4. `adb shell cmd appops set it.achar0.desk 10008 allow` (HyperOS autostart)
5. `adb shell dumpsys deviceidle whitelist +it.achar0.desk`
6. `adb shell appops set it.achar0.desk REQUEST_INSTALL_PACKAGES allow` (lets it hand updates to the system installer)

## Configure without typing the token

With the app stopped, pipe the NAS's `.env` values into the app's preferences (debug build only; nothing is printed):

```sh
ssh <nas> 'cd /volume1/docker/home && . ./.env && printf "<map><string name=\"url\">https://%s:3443</string><string name=\"token\">%s</string></map>" "$NAS_TS_NAME" "$DESK_TOKEN"' \
  | adb shell "run-as it.achar0.desk sh -c 'mkdir -p shared_prefs && cat > shared_prefs/desk.xml'"
```
