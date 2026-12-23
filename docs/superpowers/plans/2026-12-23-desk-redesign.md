# Desk redesign implementation plan

**Goal:** the Apple-ish, interactive display described in the spec.

**Architecture:** a small design system under `ui/` (tokens, press feedback, haptics, overlay card) used by every screen; pure logic in plain Kotlin files with JVM tests; screens stay Compose functions fed by `MainActivity`. Executed through `agy` (Architect/Executor), one task per run, each verified by the Architect (build, unit tests, lint, emulator screenshots) before the next.

**Tech stack:** Kotlin 2.3, Compose BOM 2026.03, minSdk 34 (AGSL `RuntimeShader`, `RenderEffect` available), JUnit 4, Compose UI test for screenshots.

**Spec:** `docs/superpowers/specs/2026-12-23-desk-redesign-design.md`

## Global constraints

- No new runtime dependencies. Test-only: `androidx.compose.ui:ui-test-junit4`, `androidx.test:runner`, `androidx.test.ext:junit` (androidTest).
- Assets already in the repo: `res/font/inter.ttf`, `res/drawable/sym_*.xml` (17 icons). Don't download anything.
- Behaviour that must not change: OTA update flow and its two amber lines, two-finger hold for Settings, Back closes Settings only, 06:00 wake, keep-screen-on hours, details fetch only on pages 3–6, idle return after 5 min, battery reports.
- Italian UI copy, exactly as in the spec.
- Every screen keeps the drift (`DeskState.driftX/Y` or the `drift` pair).
- `./gradlew testDebugUnitTest assembleDebug lintDebug` passes with 0 lint errors after every task.
- Commit as `Achar0 <98092805+Achar0@users.noreply.github.com>`, no co-author lines. Never push.

## Shared interfaces (exact names)

- `ui/Theme.kt`:
  - `object DeskColors { Label, Secondary, Tertiary, Fill, FillPressed, Green, Orange, Red, Blue, Cyan, Yellow }` (`Color`);
  - `val Inter: FontFamily` (variable weights 300/400/500/600/700, `opsz` set per style);
  - `object DeskType { Clock, ClockHuge, Title, Body, Callout, Caption, Footnote }` (`TextStyle`, tabular figures on Clock/ClockHuge and on numbers);
  - `object Motion { val gentle: SpringSpec<Float>; val snappy: SpringSpec<Float> }` and `@Composable fun reducedMotion(): Boolean`.
- `ui/Haptics.kt`: `@Composable fun rememberHaptics(): Haptics` with `tick()` and `confirm()`.
- `ui/Press.kt`: `fun Modifier.pressable(onClick: () -> Unit): Modifier` (scale 0.97 with `snappy`, haptic tick, no ripple).
- `ui/Overlay.kt`: `@Composable fun OverlayHost(card: (@Composable () -> Unit)?, onDismiss: () -> Unit, content: @Composable () -> Unit)`; blurs and dims `content` while `card` is non-null; the card springs in; tap outside, Back or swipe down calls `onDismiss`.
- `NightMode.kt`: `class NightMode(darkLux = 3f, lightLux = 10f, darkMs = 20_000L, lightMs = 5_000L) { fun update(lux: Float, now: Long): Boolean }`.
- `Prefs`: `var face: Int` (0 Classico, 1 Grande, 2 Analogico; default 0), `var nightAuto: Boolean` (default true).
- `Block(title, start, end, color, allDay, id: Long = 0)`.
- `Format.kt`: `fun duration(ms: Long): String` ("45 min", "1 h", "1 h 30 min", "2 g"), `fun cleanDescription(text: String, maxLines: Int = 6): String`, `fun opensAttention(desk: Desk?): Boolean`.
- `Sky.kt`: `enum class Sky { CLEAR, CLOUDS, FOG, RAIN, THUNDER, SNOW }`, `fun skyOf(icon: String?): Sky`, `fun isNight(hour: Int, month: Int): Boolean`.
- `Charts.kt`: `fun monotoneCurve(ys: List<Float>): List<Float>` (control points, see task), `fun rangeBar(min: Int, max: Int, lo: Int, hi: Int): Pair<Float, Float>`, `fun tempColor(t: Float): Color`, `class Series(val cap: Int = 20) { fun add(v: Double); val values: List<Double> }`.
- `Devices.kt`: `enum class DeviceKind { APPLIANCE, NETWORK, TV, COMPUTER, PHONE, OTHER }`, `fun deviceKind(name: String): DeviceKind`.

## Tasks

1. **Foundation and pager** — Theme, Haptics, pressable, OverlayHost; migrate every existing screen from the old colour constants to `DeskColors`/`DeskType`; page dots (pill, fade after 3 s), depth while swiping, tick on settle. Tests: none new beyond the suite staying green.
2. **Night mode and Settings** — `NightMode` (tests first: enters after 20 s ≤ 3 lux, a brighter sample resets the timer, exits after 5 s ≥ 10 lux, values in between change nothing), light-sensor listener in `MainActivity` (resumed only), red colour matrix on the root with a 1.2 s crossfade, window brightness 2 %; `Prefs.face`/`nightAuto`; Settings in iOS grouped style with the switch and the segmented control.
3. **Main screen faces** — VerticalPager with Classico/Grande/Analogico, vertical dots, rolling digits, animated progress, tap targets and the attention card. Tests first: `opensAttention` (null, ok, problems), `duration`.
4. **Calendar** — `Block.id` from `Instances.EVENT_ID`, capsules, ORA pill, now line, event card with details from `CalendarContract.Events`. Tests first: `cleanDescription` (HTML tags and entities removed, blank lines collapsed, cut to 6 lines with "…").
5. **Weather** — `Sky`, `isNight`, AGSL sky, 12-hour chart, range bars. Tests first: `skyOf` for every icon `weather.py` emits, `isNight` boundaries, `monotoneCurve` never leaves `[min, max]` of its inputs, `rangeBar` positions, `tempColor` stops.
6. **NAS, Network, Devices** — ring, status rows and pills; speed bar, sparkline (`Series`), netwatch pill; device tiles with icons and flip. Tests first: `Series` keeps the last 20, `deviceKind` for the spec's examples (synthetic names: `smart-kettle-v2` → APPLIANCE (appliance wins over a brand), `Redmi-Note-12` → PHONE, `RE650X` → NETWORK, `fritz-box` → NETWORK, `DESKTOP-ABC123` → COMPUTER, `user-cachy` → COMPUTER, `Living-TV` → TV, `unknown` → OTHER).
7. **Screenshot harness and docs** — `androidTest` rendering each page and face with synthetic fixtures (night rain, long names, empty/error states, night mode) to PNGs in the app's external files dir; README "Design" section; changelog note.
