# Desk redesign: Apple-ish and interactive (design, 2026-12-23)

## Intent

The owner finds the display too plain and wants it more interactive, in the spirit of Apple's StandBy, "the best within this OS's margin". They handed every decision to me ("decidi tutto tu"); the calls below are mine.

- **Goal:** the display feels like a finished Apple-style product: one typeface, calm black, motion that explains where things come from, things that answer a touch.
- **Goal:** every screen still reads from the chair in a second. Touch adds depth, it never hides the glance.
- **Non-goal:** acting on the NAS from the display. The desk token stays read-only (plus the battery report): a phone left on a desk is not where write access should live.
- **Non-goal:** new server endpoints. Everything below uses `/api/desk`, `/api/desk/details` and the phone's own calendar.
- **Anti-goal:** decoration that loops for its own sake, a bright static element that burns into the AMOLED, a screen that needs a tap to be useful.

## Approaches

- **A. Restyle only** (font, colours, spacing): cheap, but it stays a page of text. Doesn't answer "more interactive".
- **B. StandBy-like display with depth (chosen):** a shared design system, clock faces you swipe through vertically, a night mode driven by the light sensor, and each screen gaining one interaction that shows more (event card, chart, ring, device tiles). Stays a display first.
- **C. An app to operate the homelab** (acknowledge alerts, run a speedtest, restart containers): needs write endpoints and a stronger token story on a device that sits unattended. Ruled out by the non-goal above.

## Foundation

- **Typeface:** Inter (variable, SIL OFL 1.1, `res/font/inter.ttf`, licence in `third_party/inter/`), the closest open relative of SF Pro. Numbers use tabular figures (`tnum`) so the clock never jitters. Large sizes use the `opsz` axis set to 32 (display cut), body text 14.
- **Colours (iOS dark system palette):** background pure black; label `#FFFFFF` at 92 %; secondary `#EBEBF5` at 60 %; tertiary `#EBEBF5` at 30 %; fill `#1C1C1E` (cards, sheets), `#2C2C2E` (pressed); green `#30D158`, orange `#FF9F0A`, red `#FF453A`, blue `#0A84FF`, cyan `#64D2FF`, yellow `#FFD60A`.
- **Type scale (sp):** clock 88 (Classico) / 220 (Grande); title 30; body 22; callout 20; caption 18; footnote 15. Weights: 300 for the big clock, 600 for titles, 400 body.
- **Motion:** springs, never fixed durations, except crossfades. `gentle = spring(dampingRatio 0.85, stiffness 300)`, `snappy = spring(0.75, 600)`. When the system's animator duration scale is 0 ("Remove animations"), everything snaps.
- **Press feedback:** anything tappable scales to 0.97 on press with `snappy` and gives a haptic tick.
- **Haptics:** `HapticFeedbackConstants.SEGMENT_TICK` on page settle and face change, `CONFIRM` when a card or sheet opens, via `View.performHapticFeedback`.
- **Icons:** Material Symbols Rounded as vector drawables `sym_*` (Apache 2.0, licence in `third_party/material-symbols/`), tinted with the palette.
- **Shapes:** cards 22 dp corner radius, tiles and pills 14 dp.
- **Burn-in:** the 6 dp drift stays on every screen; page dots fade out 3 s after the last touch; the night mode dims everything.

## Pager

- Six pages as today, same order, same idle return and details fetch.
- **Dots:** inactive 6 dp at 25 % white; the active one stretches into an 18 dp pill at 80 % (spring). They fade in on touch and out 3 s later.
- **Depth:** while swiping, the leaving and arriving pages scale between 1 and 0.92 and fade between 1 and 0.5 with the pager offset.
- **Haptic tick** when the pager settles on a different page.

## Main screen: three clock faces

A vertical swipe on page 1 changes the face, like StandBy's clock styles. Small vertical dots on the right edge show the face while swiping and for 3 s after a touch. The choice is kept in `Prefs.face`.

1. **Classico:** today's layout, restyled. The clock digits roll: each digit that changes slides up and out while the new one rises in (spring, 40 ms stagger). The current block's progress bar animates. Tap targets:
   - the plan column opens the Calendar page (animated scroll);
   - the weather opens the Weather page;
   - the NAS line opens the **attention card** when there are problems (every problem title, from `/api/desk`), otherwise the NAS page.
2. **Grande:** the clock fills the screen (220 sp, weight 300, tabular), the date above it, one line below: the current or next block and the temperature.
3. **Analogico:** a dial on the left at full height: 60 ticks, 12/3/6/9 numerals, hour and minute hands in white, an orange sweeping second hand with a centre dot (Apple Watch). Date, current/next block and weather on the right. The second hand animates only while the screen is on and the page is shown.

## Night mode

- **When:** the ambient light sensor reads ≤ 3 lux for 20 s; it ends when the light is ≥ 10 lux for 5 s (hysteresis, so a passing shadow does nothing). A pure state machine decides this.
- **Look:** like StandBy at night, the whole UI turns monochrome red: a colour matrix on the root layer maps luminance to red only (`R = 0.30 R + 0.59 G + 0.11 B`, G = B = 0), cross-faded over 1.2 s. The window brightness drops to 2 %; leaving night mode gives it back to the system.
- **Setting:** "Modalità notte automatica", on by default. The sensor is listened to only while the activity is resumed.

## Calendar page

- Two columns, today and tomorrow, as today. Each event has a 4 dp capsule in its calendar colour on the left (iOS Calendar), title 22 sp, time below in caption. Past events at 40 %.
- The running event gets an "ORA" pill (filled with its colour, black text) and its progress bar.
- Today's column has a thin red **now line** with a dot, drawn between the last past event and the next one.
- **Event card:** tapping an event opens a card (560 dp wide, `#1C1C1E`, 22 dp corners) centred over the page; the page behind blurs (24 dp) and dims. The card springs from 0.9 to 1 and fades in. It shows the calendar's colour and name, the full title (up to 4 lines), the date, time range and duration ("1 h 30 min"), the location if any, and the first 6 lines of the description with HTML stripped. Closed by a tap outside, Back, or a swipe down.
- **Data:** `Block` gains `id` (the instance's event id). The card reads calendar name, location and description from `CalendarContract.Events` by id when it opens. Nothing leaves the phone.

## Weather page

- **Sky:** an AGSL shader behind everything at ≤ 30 % strength, picked from the first hour's icon: clear → a soft glow (day) or slowly twinkling stars (night); partly cloudy / cloudy → drifting clouds; fog → slow haze; rain, drizzle, showers → falling streaks; thunder → rain with a rare dim flash; snow → falling flakes. Night is 18:00–07:00 from October to March and 21:00–06:00 otherwise (no coordinates on the phone, so an approximation). It runs at most 30 fps and only while the page is shown.
- **Next 12 hours as a chart:** a smooth temperature curve (monotone cubic, so it never overshoots) across the width, a dot and the temperature on each hour, the icon above, the hour below, and the chance of rain as small cyan bars along the bottom (the percentage written when ≥ 30). The curve draws itself in on arrival.
- **Tomorrow and the day after:** name, icon, min, a capsule range bar on a scale shared by both days with a gradient by temperature (blue under 5°, teal, yellow, orange over 25°), max, rain chance.

## NAS page

- **Ring** (Apple Watch style, 28 dp stroke, round caps) showing the used share, filling with a spring on arrival; orange when less than 10 % is free. Inside: free space large and "liberi su 4,0 TB".
- **Right:** three rows with icons: RAID (`2/2 dischi attivi`, green check or orange warning), SMART, and disk temperatures as pills coloured by value (< 45° green, < 55° orange, else red).

## Network page

- **Internet:** the last speedtest as a big number ("306" + "Mbit/s"), a bar from 0 to 110 % of the larger of last and usual, filled to the last value, with a marker labelled "di solito 891"; ping as a pill. Orange when the last result is under half the usual.
- **NAS adesso:** a live sparkline for ↓ and ↑. The app keeps the last 20 samples in memory (one per details fetch, so about 10 minutes) and the line slides when a sample arrives. Current values as labels.
- **Netwatch:** a pill, green "nessuna segnalazione" or orange "N indirizzi segnalati".

## Devices page

- **Tailscale:** rows with a status dot (green with a soft glow when online), name, and "32 g fa" when offline.
- **In casa:** a grid of tiles (`#1C1C1E`, 14 dp corners) with an icon guessed from the name and the name on one line; unnamed devices show the IP in secondary colour. Tapping a tile flips it to show the IP.
- **Icon guess** (pure, case-insensitive, first match wins): appliance (`kettle|plug|lamp|bulb|vacuum|purifier|fridge|washer`) → kettle; network (`router|gateway|modem|vodafone|fritz|tp-?link|netgear|linksys|repeater|extender|mesh|^re\d`) → router; TV (`tv|bravia|chromecast|firetv`) → tv; computer (`desktop|laptop|macbook|imac|thinkpad|cachy|arch|ubuntu|\bpc\b`) → computer; phone (`iphone|phone|oppo|vivo|xiaomi|redmi|huawei|pixel|galaxy|samsung|oneplus`) → smartphone; otherwise devices.

## Settings

iOS grouped style: sections on `#1C1C1E` with 14 dp corners. "Home" (address, token, Prova, Salva), "Display" (Modalità notte automatica switch; Quadrante as a three-way segmented control), "Aggiornamenti" (version, Cerca aggiornamenti, last check). "Fine" in blue top right closes. Behaviour of Prova, Salva and the update check is unchanged.

## Testing

- **JVM unit tests** for every pure piece: night-mode hysteresis, night-time rule, sky scene from icon, temperature range positions and gradient stops, monotone curve (no overshoot), sparkline buffer, device icon guess, duration text, description cleanup, tap-target routing, digit changes for the rolling clock.
- **Instrumented screenshot tests** (`androidTest`, run on the emulator) render each screen and face with synthetic fixtures (rain at night, long names, empty and error states, night mode) and save PNGs for review. Fixtures carry no personal data.
- **On real data:** the emulator configured against Home the way the README describes; then the phone itself for haptics, the light sensor and HyperOS.

## Left to the builder

Exact paddings and sizes within the scale above, shader maths, how the sheet/card is composed, file layout under `ui/`.
