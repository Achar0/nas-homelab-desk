# nas-homelab-desk

Android app that turns a spare phone into a desk display for my homelab: today's plan from the phone's calendar, the weather, the NAS status and a battery reminder. Landscape, black, readable from the chair.

The server side (`GET /api/desk`, `POST /api/desk/battery`, the ntfy reminders) lives in **[Achar0/nas-homelab](https://github.com/Achar0/nas-homelab)**, in the `home` stack (`stacks/home/desk.py`). Design and plans are in that repo under `docs/superpowers/`.

## What it shows

- **Left:** today's calendar, read on the phone from the synced Google account and never sent to the NAS. All-day events (and timed ones of 24 h or more) on top, the block in progress with a progress bar, then the next two (three when nothing is running). When today is over it shows tomorrow's first blocks.
- **Right:** battery, clock, weather with a tip in Italian, and one NAS line: "NAS ✓ tutto ok", the first attention title plus a count, "NAS non raggiungibile" after 3 failed polls, or "Token non valido".
- Long titles wrap to two lines before "…". The layout drifts up to 6 dp once a minute (AMOLED burn-in).

## How it behaves

- Polls Home every 60 s. Reports the battery when the charger is plugged or unplugged, when a threshold is crossed (≤ 25 %, ≥ 80 %), and every 15 min. Home decides whether to send a reminder.
- Screen kept on 06:00–23:00. At 23:00 the normal timeout turns it off; at 06:00 an alarm clock brings it back. Starts by itself after a reboot. Back does nothing on the display.
- **Settings:** hold **two fingers for 2 s**. You set Home's address and the token there; "Prova" tests what is typed without saving it.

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

## Configure without typing the token

With the app stopped, pipe the NAS's `.env` values into the app's preferences (debug build only; nothing is printed):

```sh
ssh <nas> 'cd /volume1/docker/home && . ./.env && printf "<map><string name=\"url\">https://%s:3443</string><string name=\"token\">%s</string></map>" "$NAS_TS_NAME" "$DESK_TOKEN"' \
  | adb shell "run-as it.achar0.desk sh -c 'mkdir -p shared_prefs && cat > shared_prefs/desk.xml'"
```
