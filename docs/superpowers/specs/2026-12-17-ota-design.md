# Over-the-air updates (approved 2026-12-17)

## Intent

Changing the app must not need the laptop, a USB cable, or an assistant with adb. A push to `main` is enough: the phone on the desk picks up the new version by itself.

## Goals / non-goals

- Goal: push to `main` → tested, signed APK published → the display updates itself and comes back on screen.
- Goal: no tap needed if HyperOS allows it; one tap on the system prompt if it does not.
- Non-goal: rollback. A bad version is fixed by a new push (USB install as a last resort).
- Anti-goal: an update that leaves the display closed, or one that installs an APK not signed with our key (Android refuses those anyway).

## Approaches

- **A. GitHub Actions + Releases (chosen by the user).** Push → CI tests, builds, signs, publishes Release `vN`; the app polls the latest Release. No laptop involved.
- B. Laptop builds, Home on the NAS serves the APK. Everything stays at home, but the laptop is still needed for every update. Rejected: it does not remove the laptop.
- Obtainium (ready-made updater app). Rejected: another app on the debloated phone, needs a reinstall through it, does not reopen the display after an update.

## Decisions

- **Version:** `versionCode` = number of commits on `HEAD` (`git rev-list --count HEAD`), same on the laptop and in CI (full checkout), so laptop and CI builds of one commit match. Release tag `v<versionCode>`.
- **CI:** on push to `main`: unit tests, `assembleDebug`, `gh release create v<N>` with the APK. Tests fail → no Release.
- **Signing:** the laptop's existing debug keystore, stored as the repo secret `DEBUG_KEYSTORE_B64` and written to `~/.android/debug.keystore` in CI. No reinstall, `run-as` configuration and USB installs keep working.
- **App check:** at start and every 6 h, only while awake (06:00–23:00), plus a "Cerca aggiornamenti" button in Settings, which also shows the installed version.
- **Source:** `https://api.github.com/repos/Achar0/nas-homelab-desk/releases/latest` (public, no token; 60 requests/h per IP is plenty). Update when the tag's number > installed `versionCode` and an `.apk` asset exists.
- **Install:** `PackageInstaller` session updating itself, `setRequireUserAction(USER_ACTION_NOT_REQUIRED)`, permissions `REQUEST_INSTALL_PACKAGES` and `UPDATE_PACKAGES_WITHOUT_USER_ACTION`. If the system still answers `STATUS_PENDING_USER_ACTION`, show its prompt.
- **Back on screen:** `MY_PACKAGE_REPLACED` → `Wake.at(now + 5 s)`, the same alarm-clock start used after boot.
- **One-time step:** install the first version with the updater over USB.

## Left to the builder

File layout, names, how the download is stored (app cache), error handling (any failure: try again at the next check).

## Found during the build (2026-12-17)

- **CI signing key.** Writing the keystore to `~/.android` on the runner was not enough: v13 came out signed with a new key. Fix: an explicit `signingConfig` that reads `DESK_KEYSTORE`, plus a CI step that checks the certificate's SHA-256 before publishing.
- **Play Protect** blocked the self-update as "Harmful app blocked", with no way to override it. Its app scanning is now off on this phone.
- **HyperOS** refuses self-installs through PackageInstaller (`assertCallerAndPackage: Permission denied`), whatever the user-action setting. So the design's "one tap" fallback is now the only path: the display shows "Aggiorna a vN ›" and the tap opens the system installer.
- **Reopening the display.** Reinstalling resets HyperOS autostart, so `MY_PACKAGE_REPLACED` is skipped. When the user taps "Aggiorna", the app sets an alarm 45 s ahead that brings the display back.
- **The system installer** (Xiaomi security scan) installs without asking once its scan passes, then shows "Open". So the only tap is "Aggiorna" on the display.
- **Autostart.** Every install resets HyperOS autostart (MIUI op 10008) to "ignore". Without it, the reopen alarm is refused as a background activity launch (`BAL_BLOCK`, `balAllowedByPiCreator: NONE`), and the 06:00 wake-up and the start after boot are probably refused too.
- **Decision (2026-12-18, approved).** After each new version (stored `seenVersion` ≠ installed `versionCode`), the display shows "Riattiva l'avvio automatico ›" in place of "Aggiorna". Tapping it opens HyperOS's autostart list (`com.miui.securitycenter/…AutoStartManagementActivity`, falling back to the app's info page) and marks the version as seen.
