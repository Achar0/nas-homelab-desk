# Swipeable Screens Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Six swipeable screens on the desk display (main, calendar, weather, NAS, network, devices), fed by a new Home endpoint fetched only while a detail screen is shown.

**Architecture:**
- Home (`nas-homelab/stacks/home`) gains `GET /api/desk/details`. The pure parts live in `weather.py` and `desk.py`; the I/O lives in `server.py`, with a 15 s cache.
- The app (`nas-homelab-desk`) wraps the current screen in a `HorizontalPager` with five new pages. The data parsing, formatting and agenda logic are pure, unit-tested Kotlin.

**Tech Stack:**
- Home: Python stdlib with `unittest`.
- App: Kotlin with Jetpack Compose (foundation pager).

**Spec:** `docs/superpowers/specs/2026-12-18-desk-screens-design.md` (this repo)

## Global Constraints

- **Token gate:** the same one as `/api/desk`. 404 when `DESK_TOKEN` is empty, 401 when the token is wrong or when only the admin cookie is sent.
- **Failures:** each section of the details response is `null` when its source fails.
- **Units:** bytes, bits/s, ms, °C, 0–100 % and epoch seconds, exactly as in the spec's JSON.
- **Public repos:** fixtures use invented names and documentation IPs (`192.0.2.x`), and the Home `.env` values are never printed.
- **Language:** the app's copy is Italian, everything else English.
- **Commits:** as `Achar0 <98092805+Achar0@users.noreply.github.com>`, with no Claude attribution.
- **Home work:** on branch `desk-screens` from `origin/main`. Deploy to the NAS, update the README and the map, open a PR.
- **App work:** on `main` of `nas-homelab-desk`. A push means an OTA release.

## Review Focus

1. **AdGuard fails** (down, wrong password, no env): LAN names fall back to IPs and nothing else breaks.
2. **No ARP entries on `eth0`**, or only incomplete ones: `lan` is `[]` and the screen says "nessun dispositivo visto".
3. **Stale details** (NAS unreachable after a successful fetch): the old data stays, with "aggiornato alle HH:mm".
4. **5 minutes idle** on any page: back to page 1. At 06:00 the display starts on page 1.
5. **Two-finger hold on pages 2–6** still opens Settings, and Back still does nothing on the display.

---

### Task 1: Home pure logic (weather details, LAN, Tailscale, sections)

**Files:**
- Modify `stacks/home/weather.py`, `stacks/home/desk.py`.
- Test `stacks/home/tests/test_weather.py`, `stacks/home/tests/test_desk.py`.

**Interfaces (produces):**
- `weather.details(raw, now) -> {"hours": [...], "days": [...]}`
  - `now` is naive local time.
  - Each hour is `{"t": epoch (Europe/Rome), "icon", "temp": int, "rain": int}`. There are 12 of them, starting at the current hour.
  - Each day is `{"date": "YYYY-MM-DD", "icon", "min": int, "max": int, "rain": int}`, for tomorrow and the day after.
    - `min` and `max` are the rounded extremes of the hourly temperatures.
    - `rain` is the highest hourly probability of the day.
    - `icon` is the one for the 12:00 code.
- `desk.lan(arp_text: str, clients: dict | None) -> list[{"name", "ip"}]`
  - From `/proc/net/arp`: keep rows on device `eth0` with flags `0x2`.
  - Name lookup, in order:
    1. a persistent client (`clients["clients"][i]["ids"]`) containing the IP or the MAC (case-insensitive);
    2. `clients["auto_clients"]` matched by IP;
    3. otherwise the IP.
  - Sorted by name, case-insensitive.
- `desk.tailscale(online: dict, seen: dict) -> list[{"name", "online": bool, "seen": int | None}]`. Online devices first, then the rest by most recently seen.
- `desk.storage(prom: dict | None) -> dict | None`
  - Shape: `{"free", "size", "raid": [active, required], "smart_ok", "temps"}`.
  - `size = free_bytes / free_ratio`.
  - `smart_ok`: every value in `smart_status` equals 1.
  - `temps`: sorted by device name, rounded.
  - Returns None when `prom` is None or `free_bytes` is None.
- `desk.network(prom: dict | None, live: dict | None, netwatch: int | None) -> dict | None`
  - Shape: `{"down", "median", "ping", "rx", "tx", "netwatch"}`; any field may be None.
  - Returns None only when all three inputs are None.
- `desk.details(weather, storage, network, tailscale, lan, now) -> dict` with exactly the spec's keys.

- [ ] Step 1: tests.
  - `Details` class in `test_weather.py`, using a fixture built in-test (2 days of hourly data):
    - `test_twelve_hours_from_now`: first `t` = the current hour's epoch, 12 entries;
    - `test_days_are_tomorrow_and_after` (min, max, rain);
    - `test_unknown_code_icon`.
  - In `test_desk.py`:
    - `test_lan_names_persistent_then_auto_then_ip`;
    - `test_lan_skips_incomplete_and_other_interfaces`;
    - `test_lan_without_adguard_uses_ips`;
    - `test_tailscale_online_first_then_recent`;
    - `test_storage_shape_and_none`;
    - `test_network_partial`;
    - `test_details_keys`.
- [ ] Step 2: `uv run -q --no-project --python 3.12 --with cryptography==50.0.2 python -m unittest discover -s tests` from `stacks/home` → the new tests error with AttributeError.
- [ ] Step 3: implement.
- [ ] Step 4: whole suite OK.
- [ ] Step 5: commit "Desk details: weather hours/days, LAN, Tailscale, storage, network (pure)".

### Task 2: Home endpoint, deploy, docs

**Files:**
- Modify `stacks/home/server.py`, `stacks/home/.env.example`, `README.md`, `site/js/data.js`.
- Test `stacks/home/tests/test_routes.py` (class `Desk`).

**Interfaces:**
- Consumes the Task 1 functions.
- Produces the route `GET /api/desk/details`.

- [ ] Step 1: tests in `Desk`, with the readers stubbed:
  - `test_details_gate`: 404 without env; 401 with no token, a wrong token, or the cookie;
  - `test_details_shape`: 200 with the spec's keys;
  - `test_details_dead_source_is_null`: the `read_lan` stub raises → `lan` is null and the rest is present;
  - `test_details_cached`: two calls within 15 s → the readers are called once.
- [ ] Step 2: the tests fail (404 for the unknown route).
- [ ] Step 3: implement.
  - `weather_tick` also stores `LATEST["weather_details"] = {**weather.details(raw, now), "fetched": t}`.
  - New readers, each wrapped so that an exception gives None:
    - `read_live()`: Prometheus `ping`, `rx`, `tx`, as in the spec;
    - `read_tailscale()`: `prom_by` online and seen;
    - `read_lan()`: `/proc/net/arp` plus AdGuard `/control/clients` with Basic auth from `ADGUARD_URL` (default `http://127.0.0.1:8080`), `ADGUARD_USER`, `ADGUARD_PASS`. With no user set, AdGuard is skipped (`clients=None`).
  - Netwatch count: the unresolved attention items with app `netwatch`.
  - Storage, speedtest and median come from `LATEST["inputs"]["prom"]`.
  - Cache: `LATEST["details"]` for 15 s. The route sits next to `/api/desk`.
- [ ] Step 4: whole suite OK.
- [ ] Step 5: `.env.example` gains `ADGUARD_URL` / `ADGUARD_USER` / `ADGUARD_PASS` with a comment. README: the Desk display section (endpoint, sources, env) and a changelog line. Map: `home` gets `soft: adguard`.
- [ ] Step 6: deploy.
  - Copy `server.py`, `desk.py` and `weather.py` to the NAS.
  - Append the `ADGUARD_*` values from `mission-control/.env` to `home/.env`, without printing them.
  - Rebuild Home, then `curl` the endpoint with the token: 200, sections non-null, `lan` with names. Only the keys and counts are printed, never names.
- [ ] Step 7: run `scripts/sync-from-nas.sh` and check that only the intended files changed. Commit "Desk details endpoint", push, open the PR.

### Task 3: App data, formatting, agenda (pure)

**Files:**
- Create `app/src/main/kotlin/it/achar0/desk/Details.kt` and `Format.kt`.
- Modify `Planning.kt`, `DeskApi.kt`.
- Tests: `DetailsTest.kt`, `FormatTest.kt`, `PlanningTest.kt`.

**Interfaces (produces):**
- Data types:
  - `data class Details(val weather: WeatherDetails?, val storage: Storage?, val network: Network?, val tailscale: List<TsDevice>?, val lan: List<LanDevice>?, val now: Long)`
  - `WeatherDetails(hours: List<Hour>, days: List<Day>)`
  - `Hour(t: Long, icon: String, temp: Int, rain: Int)`
  - `Day(date: String, icon: String, min: Int, max: Int, rain: Int)`
  - `Storage(free: Long, size: Long, raid: Pair<Int, Int>?, smartOk: Boolean?, temps: List<Int>)`
  - `Network(down: Double?, median: Double?, ping: Double?, rx: Double?, tx: Double?, netwatch: Int?)`
  - `TsDevice(name: String, online: Boolean, seen: Long?)`
  - `LanDevice(name: String, ip: String)`
- `fun parseDetails(json: String): Details`, where a `null` section becomes null.
- `DeskApi.details(): DetailsFetch` with the variants `Ok(Details)`, `BadToken`, `Failed(code)` and `Unreachable`, mirroring `fetchOf`.
- Formatting: `fun bytes(b: Long): String`, `fun bits(bps: Double): String`, `fun ago(seen: Long, now: Long): String`.
- Agenda:
  - `data class Agenda(val today: List<Block>, val todayAllDay: List<Block>, val tomorrow: List<Block>, val tomorrowAllDay: List<Block>)`
  - `fun agenda(blocks: List<Block>, now: Long, zone: ZoneId): Agenda`. Timed events are sorted by start; timed blocks of 24 h or more count as all-day, as in `plan()`.

- [ ] Step 1: tests.
  - `parse_full_and_nulls`.
  - Formatting:
    - `bytes(2_310_000_000_000) == "2,3 TB"`, `bytes(512_000_000_000) == "512 GB"`;
    - `bits(930e6) == "930 Mbit/s"`, `bits(1.2e9) == "1,2 Gbit/s"`, `bits(800e3) == "800 kbit/s"`;
    - `ago(now - 90, now) == "1 min fa"`, `ago(now - 7200, now) == "2 h fa"`, `ago(now - 3 * 86400, now) == "3 g fa"`.
  - `agenda_splits_today_and_tomorrow`.
  - `agenda_long_timed_is_all_day`.
- [ ] Step 2: the tests fail with unresolved references.
- [ ] Step 3: implement. Use the Italian decimal comma; below 10 show one decimal, otherwise none.
- [ ] Step 4: all tests pass.
- [ ] Step 5: commit "Details: parsing, formatting, agenda".

### Task 4: Pager and screens

**Files:**
- Create `app/src/main/kotlin/it/achar0/desk/Screens.kt`.
- Modify `MainActivity.kt`, `DeskScreen.kt` (the drift / Box wrapper is shared).

- [ ] Step 1: MainActivity.
  - `HorizontalPager` with 6 pages and page dots at the bottom centre (dim grey, the current one white).
  - Two-finger hold and `BackHandler` around the pager.
  - `Modifier.systemGestureExclusion()` on the pager.
  - Idle tracking:
    - record `lastTouchMs` on every pointer event, in a `PointerEventPass.Initial` observer that does not consume events;
    - the minute tick scrolls to page 0 when `now - lastTouchMs >= 5 min`;
    - `onResume` at the wake hour scrolls to page 0.
- [ ] Step 2: details loop.
  - While `pagerState.settledPage in 2..5`: fetch immediately, then every 30 s.
  - Keep the last `Details` with its fetch time, plus the last failure kind for the empty state.
- [ ] Step 3: screens in `Screens.kt`, following the spec's layout and the main screen's type scale (titles 18 sp SECONDARY uppercase, body 24–30 sp, key number 88 sp).
  - Calendar uses `agenda()`.
  - The other four use `Details`, with "aggiornato alle HH:mm" when the data is more than 2 min old, and a dash for a null section.
  - Empty states: "nessun dispositivo visto", "NAS non raggiungibile", "Token non valido".
- [ ] Step 4: `./gradlew testDebugUnitTest assembleDebug lintDebug` → no errors.
- [ ] Step 5: on the phone, if it is connected (otherwise via OTA, and ask the owner for photos):
  - a screenshot of each page;
  - edge swipe;
  - the 5-minute return (shortened through `adb shell` time is not possible, so check by waiting);
  - stale data, with a wrong URL in Settings.
- [ ] Step 6: README, with a "Screens" section. Commit "Six swipeable screens: calendar, weather, NAS, network, devices" and push (OTA release).
