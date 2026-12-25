# Changing the app

A change goes in a branch and a pull request. GitHub builds it, runs the tests and uses it on a virtual phone; once merged, the desk phone offers it within half an hour. The same check on the PC:

```sh
tools/virtual_phone.py create     # once: downloads Android 16, about 6 GB on disk
tools/virtual_phone.py start
tools/virtual_phone.py install    # after every change
tools/virtual_phone.py check
tools/virtual_phone.py stop
```

When something fails, `tools/virtual_phone.py shot screen.png` shows the screen, and `adb -s emulator-5584 logcat -s Desk DeskUpdater` the app's log. On GitHub both are in the run's `virtual-phone` file. A new feature gets its line in `check()`.

## Libraries

Dependabot opens one pull request a month with all of them. Green: merge it. Red: the log names the library; the usual reasons are

- *compile against version N.M of the Android APIs*: raise `compileSdk` in `app/build.gradle.kts`, N in `release()` and M in `minorApiLevel` (not `targetSdk`, see below);
- *requires Android Gradle plugin X* or *Gradle Y*: update that one first, in the same branch;
- a crash only on the virtual phone: the optimiser removed something used by name. Add a `-keep` line for it in `app/proguard-rules.pro`.

## A new Android

`targetSdk` turns on the new restrictions, and the ones that hurt here are about opening from the background: at 06:00, after a reboot, after an error. So raise it alone, change `IMAGE` in `tools/virtual_phone.py` to the same version, and read the lines *it opens when the phone turns on* and *it opens at 06:00* of the check. `adb logcat | grep "activity launch blocked"` says why Android refused.

When the phone itself gets a new Android, nothing has to change here, but try the list below.

## Only on the real phone

HyperOS is not on the virtual one. After a change that touches these, or a new HyperOS:

- the update: tap **Aggiorna a vN**, then **Installa**; the display comes back within a minute;
- autostart, back on after the update; then the next 06:00;
- night mode, with the light off;
- the weight of the texts (HyperOS ignores the settings of variable fonts: that is why the font is cut in static files);
- the swipes from the edges, which HyperOS reads as "back".

## The signing key

Updates work only while the APK is signed with the same key: `~/.android/debug.keystore` on the PC, with a copy in the repo secret `DEBUG_KEYSTORE_B64`. Keep it in the PC's backup. A secret can't be read back: with both the PC and its backup gone, the app has to be uninstalled and set up again.
