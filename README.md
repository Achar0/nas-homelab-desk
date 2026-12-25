# nas-homelab-desk

Android app that turns a spare phone into a desk display for my homelab: today's plan from the phone's calendar, the time to leave home, the weather, the NAS status and a battery reminder. Landscape, black, readable from the chair.

The server side (`GET /api/desk`, `GET /api/desk/details`, `POST /api/desk/battery`, the ntfy reminders) lives in **[Achar0/nas-homelab](https://github.com/Achar0/nas-homelab)**, in the `home` stack (`stacks/home/desk.py`). Design and plans for the server side are in that repo under `docs/superpowers/`; the app's redesign spec and plan are in this repo, same folder.

## What it shows

- **Left:** today's calendar, read on the phone from the synced Google account and never sent to the NAS. All-day events (and timed ones of 24 h or more) on top, the block in progress with a progress bar, then the next two (three when nothing is running). When today is over it shows tomorrow's first blocks.
- **When there is a trip, above the plan:** "Esci tra 25 min · 12:45", what to take with its delays, and when it arrives. Amber in the last ten minutes, on the day of a strike, or when a run is cancelled or a change is at risk: then it says to look at Telegram. It takes the place of one event. See [The time to leave](#the-time-to-leave).
- **Right:** battery, clock, weather with a tip in Italian, and one NAS line: "NAS ✓ tutto ok", the first attention title plus a count, "NAS non raggiungibile" after 3 failed polls, or "Token non valido".
- Long titles wrap to two lines before "…". The layout drifts up to 6 dp once a minute (AMOLED burn-in).

## Screens

Swipe sideways, like the iPhone's StandBy. Dots at the bottom show where you are; they fade out 3 s after the last touch.

1. **Main:** the screen above, in three faces you swipe up and down: **Classico** (as described), **Grande** (a huge clock with one line under it) and **Analogico** (a dial with a sweeping second hand next to the plan). In the two hours before a trip, the last two show the time to leave instead of the next event. Digits roll when they change. Tap the plan to open the calendar, the weather to open the forecast, the NAS line to open the NAS screen, or a card listing the problems when there are any.
2. **Calendar:** today and tomorrow side by side. All-day events as pills, every event with a colour capsule, its title and time range; past ones dimmed, the running one with an "ORA" pill and a progress bar, a red line at the current time. Today's column scrolls itself so that line stays in view. Tap an event for a card with its calendar, duration, place and notes.
3. **Weather:** an animated sky behind the page (sun glow or stars, clouds, fog, rain, storm, snow), the next 12 hours as a smooth temperature curve that draws itself in, with the chance of rain as small bars, then tomorrow and the day after with min / max bars on a shared, colour-coded scale.
4. **NAS:** a ring for the used space (orange under 10 % free) with the free space inside, then RAID, SMART and one coloured pill per disk temperature.
5. **Network:** the last speedtest as a big number, with a bar and a marker for the usual speed (orange under half of it), ping, the NAS's traffic right now as a live chart of the last ~10 minutes, and Netwatch.
6. **Devices:** Tailscale devices with a status dot ("38 g fa" when offline) and the devices the NAS saw on the home network as tiles, with an icon guessed from the name. Tap a tile to flip it and see its IP.

Screens 3–6 read `GET /api/desk/details` only while one of them is shown: on arrival, then every 30 s. Data older than 2 minutes says "aggiornato alle HH:mm"; a part the NAS could not read shows "—". After 5 minutes without a touch the display goes back to the main screen. The display claims its edges so HyperOS doesn't read a swipe as "back"; Android allows this only for 200 dp per edge, so start a swipe away from the corners if it goes back anyway.

## How it behaves

- Polls Home every 60 s. Reports the battery when the charger is plugged or unplugged, when a threshold is crossed (≤ 25 %, ≥ 80 %), and every 15 min. Home decides whether to send a reminder.
- Screen kept on 06:00–23:00. At 23:00 the normal timeout turns it off; at 06:00 an alarm clock brings it back. Starts by itself after a reboot. Back does nothing on the display.
- After an unexpected error it opens again in 3 s. After the third within an hour it shows a plain screen instead, which only looks for a newer version and offers it: so a broken version can still be replaced without a cable. **Riprova**, or 06:00, tries the display again.
- With the NAS off, the weather it had stays for two hours, then goes away: better none than wrong. The time to leave stays too, with the timetable alone: delays are shown for ten minutes after they were read.
- **Settings:** hold **two fingers for 2 s**. You set Home's address and the token there; "Prova" tests what is typed without saving it. The same screen has the night-mode switch, the face picker, the update check and the last unexpected error. Left open for 5 minutes, it closes.

## The time to leave

It comes from my Telegram bot, **[Achar0/quando-esco](https://github.com/Achar0/quando-esco)**: the trip you asked it to follow, or the one it wrote the evening before a day of lessons. The bot keeps it in a small file, Home adds it to `GET /api/desk` as `trip`, and the display asks for that every minute. No bot, or nothing to leave for: `trip` is `null` and the display is as it was.

The display shows it until five minutes after the time to leave, and tomorrow's only when today's plan is over. The words are in [`Trip.kt`](app/src/main/kotlin/it/achar0/desk/Trip.kt).

## Design

Apple-like, within what Android allows:

- **Look:** black background, iOS dark-mode colours and grey levels, cards on `#1C1C1E` with large rounded corners. Text is [Inter](https://rsms.me/inter/) (OFL), with tabular figures for clocks and numbers. The app ships static instances cut from the variable font by `third_party/inter/make_static.py`, because HyperOS ignores font variation settings and drew every weight as Regular. Icons are Material Symbols Rounded.
- **Motion:** springs instead of fixed-length animations, a light tick when a page settles and a firmer one when a card opens. Cards blur the page behind them and close with Back, a tap outside or a swipe down. With animations turned off in Android's developer options (animator scale 0), everything snaps.
- **Night mode:** in a dark room (≤ 3 lux for 20 s) the screen fades to red monochrome at 2 % brightness, like the iPhone's StandBy; it comes back after 5 s at ≥ 10 lux. It can be turned off in Settings.
- **Weather sky:** an AGSL shader at most 30 % strong and 30 fps, running only while the weather screen is shown. The second hand of Analogico moves 30 times a second too, over a dial drawn once.

## Updates (OTA)

Merge into `main`, then one tap on the phone. No laptop or cable needed:

1. GitHub Actions ([`release.yml`](.github/workflows/release.yml)) runs the tests, uses the app on a virtual phone, builds the APK signed with our key, checks the key's fingerprint and publishes the APK (3 MB) as Release `v<N>`. N is the commit count, which is also the app's `versionCode`. If anything fails, no Release is published. Changes to the documentation alone publish nothing.
2. The app checks the latest Release at start and every 30 min between 06:00 and 23:00, or right away with **Cerca aggiornamenti** in Settings. Settings also show the installed version and the outcome of the last check, for example "22:19 · non riuscito: HTTP 403"; the details are in `adb logcat -s DeskUpdater`.
3. A newer version is downloaded once and kept until it is installed: the display shows **"Aggiorna a vN ›"** above the NAS line. Tap it, then tap **Installa** in the system installer. About 45 s later the display comes back by itself, whether the update was installed or cancelled.
4. After every new version the display shows **"Riattiva l'avvio automatico ›"**. Tap it to open HyperOS's autostart list (or the app's info page) and turn Desk back on. HyperOS turns autostart off on every install, over USB too. Without it, the display can't bring itself back: the 06:00 wake-up and the start after a reboot stop working. The app can't read that setting, so the line disappears once tapped.

**Why a tap is needed.** HyperOS refuses to let an app install itself through Android's PackageInstaller. The log says `assertCallerAndPackage … Permission denied`, even after every Google check has allowed the install. The system installer is allowed to do it, but it asks for confirmation.

**Play Protect.** On this phone, "Scan apps with Play Protect" is off (Play Store → Play Protect → ⚙). With it on, the self-updating app is labelled "Harmful app blocked" and the install has no "install anyway" option.

**Signing.** The key is the laptop's debug keystore (`~/.android/debug.keystore`), stored as the repo secret `DEBUG_KEYSTORE_B64` and passed to Gradle as `DESK_KEYSTORE`. If the key is lost, updates stop: Android refuses an APK signed with another key. Then you have to uninstall the app and reinstall it over USB.

**Coming back by itself.** Android stops apps from opening from the background. HyperOS lets this one through when autostart is on; Android itself does when the app may "display over other apps". Settings asks for that permission until it is given, and it stays after an update. On a virtual phone with plain Android 16 it is enough for 06:00, reboots and errors; whether it also spares the autostart step on HyperOS is still to be tried.

**A bad version.** Push a fix: even an app that closes at every start can install it (see [How it behaves](#how-it-behaves)). Installing over USB is the last resort.

**Testing an update over USB.** Build with `DESK_VERSION_CODE=<an older number>` and install that build. The app will then offer the latest Release.

## Build

Kotlin + Jetpack Compose, no third-party libraries (Inter and Material Symbols are bundled assets, licences in `third_party/`). minSdk 34, targetSdk 36.

```sh
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ANDROID_HOME=~/.local/share/android-sdk ./gradlew testDebugUnitTest assembleDebug
```

SDK used: command-line tools 17093898, platform 36, build-tools 36.1.0, JDK 21.

Libraries, a new Android, what to try by hand: [docs/updating.md](docs/updating.md).

## Testing

- **On a virtual phone:** `tools/virtual_phone.py` creates one with Android 16, installs the app and uses it as a person would, with a made-up Home, GitHub and calendar: every screen, a problem of the NAS, night mode, an update from offer to restart, a reboot, 06:00, random touches, three errors in a row. 31 checks, about 3 minutes; CI runs them on every change.

  ```sh
  tools/virtual_phone.py create     # once
  tools/virtual_phone.py start
  tools/virtual_phone.py install
  tools/virtual_phone.py check
  ```

- **Unit tests** (JVM) cover the logic: night-mode thresholds, the night-time rule, the sky picked from the weather icon, chart maths, the sparkline buffer, the device icon guess, text formatting, release checks. `./gradlew testDebugUnitTest`; CI runs them before every release.
- **Screenshots:** `ScreensTest` renders every screen and face with made-up data (rain at night, long names, empty and error states, night mode) and saves PNGs. **Run it on the virtual phone only:**

  ```sh
  ./gradlew assembleScreens assembleScreensAndroidTest
  adb -s emulator-5584 uninstall it.achar0.desk
  adb -s emulator-5584 install app/build/outputs/apk/screens/app-screens.apk
  adb -s emulator-5584 install -r app/build/outputs/apk/androidTest/screens/app-screens-androidTest.apk
  adb -s emulator-5584 shell am instrument -w it.achar0.desk.test/androidx.test.runner.AndroidJUnitRunner
  adb -s emulator-5584 pull /sdcard/Android/data/it.achar0.desk/files/screens screens/
  ```

  Don't use `connectedAndroidTest`: it uninstalls the app afterwards, settings and token included. Never run it on the phone. The tests use a separate `screens` build type so the Compose test activity never ends up in the other APKs.

## Install (HyperOS)

1. Developer options → turn on "Install via USB" and "USB debugging (Security settings)".
2. `adb install -r app/build/outputs/apk/debug/app-debug.apk`, then tap **Install** in the popup (it defaults to Deny after 10 s).
3. `adb shell pm grant it.achar0.desk android.permission.READ_CALENDAR`
4. `adb shell cmd appops set it.achar0.desk 10008 allow` (HyperOS autostart)
5. `adb shell dumpsys deviceidle whitelist +it.achar0.desk`
6. `adb shell appops set it.achar0.desk REQUEST_INSTALL_PACKAGES allow` (lets it hand updates to the system installer)
7. `adb shell appops set it.achar0.desk SYSTEM_ALERT_WINDOW allow` (lets it come back by itself; or Settings → **Consenti a Desk di riaprirsi da sola**)

## Configure without typing the token

With the app stopped, pipe the NAS's `.env` values into the app's preferences (nothing is printed). Only the debug build allows it: install that first, and the updates that follow keep the settings.

```sh
ssh <nas> 'cd /volume1/docker/home && . ./.env && printf "<map><string name=\"url\">https://%s:3443</string><string name=\"token\">%s</string></map>" "$NAS_TS_NAME" "$DESK_TOKEN"' \
  | adb shell "run-as it.achar0.desk sh -c 'mkdir -p shared_prefs && cat > shared_prefs/desk.xml'"
```

## Changelog

**The time to leave (December 2026)**

- When the Telegram bot knows of a trip from home, every face says when to go out, what to take, its delays and when it arrives.

**Harder to break (December 2026)**

- An unexpected error no longer leaves the phone dark until 06:00; three in a row open a screen that can still update the app.
- Updates: 3 MB instead of 29, downloaded once instead of every half hour, checked before being offered.
- The second hand of Analogico moves again: it stopped after the first minute.
- Opens in half the time and uses a third of the memory, being built optimised instead of for debugging.
- Every change is tried on a virtual phone before it is published.

**Redesign (December 2026)**

- Apple-like look: iOS dark colours, Inter, rounded cards, springs and haptics.
- Three main-screen faces (Classico, Grande, Analogico), rolling digits, tap targets that open the matching screen or a problems card.
- Automatic red night mode from the light sensor.
- Calendar with colour capsules, a current-time line that stays in view and event cards with details.
- Weather with an animated sky, a 12-hour temperature curve and min / max bars.
- NAS ring and temperature pills, network speed bar and live traffic chart, device tiles that flip to show the IP.
- Settings redone in iOS style with the night switch and the face picker.
- Updates are checked every 30 min (was 6 h).
