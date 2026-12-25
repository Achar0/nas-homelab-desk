# Working on the desk display

- README.md is the source of truth; docs/updating.md says how to change things and what each check covers.
- **A merge into `main` reaches the phone on the desk**: it publishes a Release, which the app offers to install. Work in a branch, open a pull request, merge only when *Build and unit tests* and *On a virtual phone* are green.
- Build with `JAVA_HOME=/usr/lib/jvm/java-21-openjdk ANDROID_HOME=~/.local/share/android-sdk`. Stop Gradle (`./gradlew --stop`) and the virtual phone at the end.
- Try every change with `tools/virtual_phone.py install` and `check`; a new feature gets its line in `check()`. Never run tests on the real phone: they would erase its settings.
- An error must not leave the display dark: `Crash.kt` opens it again, `SafeActivity` stays free of Compose and of the other screens.
- The screen is on all day: nothing draws faster than 30 times a second, and nothing at all while its page is hidden.
- Text on the display is in Italian, code and documentation in English.
- **This repo is public.** Fixtures and screenshots only with made-up names, addresses (`10.0.0.x`) and events. Never the Home address, the token or the calendar.
