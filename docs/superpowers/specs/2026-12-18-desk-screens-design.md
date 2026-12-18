# Swipeable screens (design, 2026-12-18)

## Intent

The display shows one screen today. The owner wants to swipe sideways to more screens, like the iPhone's StandBy, to glance at things they would otherwise check on another device. They named five: detailed calendar, detailed weather, NAS free space, network status, plus Tailscale and the devices on the home network.

## Goals, non-goals, anti-goals

- **Goal:** six screens, switched by swiping. Each one can be read from the chair, like the main one.
- **Goal:** the data on a detail screen is fresh when you look at it, and costs nothing while you don't.
- **Non-goals:** photos; charts and history (Mission Control does that); taps that change anything (no editing events, no kicking devices).
- **Anti-goals:**
  - the main screen stops being the default;
  - the display drains the NAS by polling detail data all day;
  - device names or calendar content end up in the public repos.

## Approaches

- **A. Everything in `/api/desk`:** one poll every 60 s. It is the simplest, but Home queries Prometheus, AdGuard and the neighbour table all day long, and the network data can be a minute old when you swipe to it.
- **B. `GET /api/desk/details`, fetched only while a detail screen is shown (chosen by the owner).** Fresh on arrival, free otherwise. Costs one more endpoint and some app logic.
- **Rejected: the app reads Prometheus and AdGuard directly.** It would put AdGuard's password on the phone and expose more services over Tailscale; today the phone knows only Home and its token.

## Screens (order decided with the owner)

```
 ‹ swipe ›            ● ○ ○ ○ ○ ○   (dots, bottom centre, dim)

 1 Main         today's screen, unchanged
 2 Calendar     today and tomorrow side by side: all-day line, then every event with
                its time range and full title (2 lines max); past events dimmed,
                the running one marked like on the main screen
 3 Weather      next 12 hours in a row (hour · icon · temp · rain %),
                then tomorrow and the day after (icon · min / max · rain %)
 4 NAS          "2,1 TB liberi" large, a fill bar, then one line:
                RAID 2/2 ok · dischi 38° 39° · SMART ok
 5 Network      Internet   930 Mbit/s (di solito 940) · ping 9 ms
                NAS adesso ↓ 12 Mbit/s  ↑ 1 Mbit/s
                Netwatch   nessuna segnalazione / N indirizzi segnalati
 6 Devices      Tailscale (online first, offline with "2 h fa")
                In casa (N): one name per line, two columns if needed
```

## Behaviour (proposed by me, accepted by the owner)

- **Swipe** with a horizontal pager. Screens 2–6 respond to the same two-finger hold for Settings, have the same drift for burn-in and the same black background.
- **Edge swipes:** HyperOS takes edge swipes as "back". The display asks the system to exclude its edges (`systemGestureExclusion`), as far as Android allows (200 dp of height per edge). Otherwise swiping must start away from the edges.
- **Return:** after 5 minutes with no touch the pager goes back to screen 1. At 06:00 the display always starts on screen 1.
- **Refresh:** screens 3–6 fetch `/api/desk/details` as soon as you land on them, then every 30 s while you stay. Screen 2 reads the phone's calendar, like the main screen.
- **Stale or missing data:** a screen shows the last data it got, with "aggiornato alle HH:mm" when the data is older than 2 minutes. With nothing yet, it shows "NAS non raggiungibile" or "Token non valido", the same wording as the main NAS line. A section the NAS could not read shows a dash, not zeros.

## Home: `GET /api/desk/details`

Same token gate as `/api/desk`: 404 when `DESK_TOKEN` is empty, 401 for a wrong token, and the admin cookie gives no access. Response:

```json
{
  "now": 1797600000,
  "weather":   {"hours": [{"t": 1797600000, "icon": "☁️", "temp": 7, "rain": 40}],
                "days":  [{"date": "2026-12-19", "icon": "🌧️", "min": 2, "max": 9, "rain": 80}]},
  "storage":   {"free": 2310000000000, "size": 7800000000000, "raid": [2, 2], "smart_ok": true, "temps": [38, 39]},
  "network":   {"down": 930000000, "median": 940000000, "ping": 9, "rx": 12000000, "tx": 1000000, "netwatch": 0},
  "tailscale": [{"name": "iphone", "online": true, "seen": 1797600000}],
  "lan":       [{"name": "iPhone", "ip": "192.168.1.23"}]
}
```

- **Missing data:** each section is `null` when its source failed. One dead source never blanks the others.
- **Units:**
  - **bytes:** `free`, `size`;
  - **bits/s:** `down`, `median`, `rx`, `tx`;
  - **ms:** `ping`;
  - **°C:** `temps`, `temp`, `min`, `max`;
  - **0–100 %:** `rain`;
  - **epoch seconds:** `t`, `seen`, `now`.
- **Weather:** built from the same Open-Meteo response the main screen uses. `weather_tick` keeps what `details` needs, plus daily min/max derived from the hourly data that is already fetched (3 days). `days` are tomorrow and the day after. `hours` covers the next 12. The icons and the code → icon mapping are those of `weather.py`.
- **Storage:** `LATEST["inputs"]["prom"]` from the attention loop (`free_bytes`, `free_ratio` → `size`, `md_active` / `md_required`, `smart_status`, `drive_temp`). There are no new queries for this section.
- **Network:**
  - **Speedtest:** `speed_last` and `speed_median` come from the same cache.
  - **Fresh queries:**
    - `ping`: `mc_speedtest_ping_ms`;
    - `rx`: `rate(node_network_receive_bytes_total{device="eth0"}[1m]) * 8`;
    - `tx`: `rate(node_network_transmit_bytes_total{device="eth0"}[1m]) * 8`.
  - **`netwatch`:** the count of unresolved Netwatch attention items.
- **Tailscale:** Prometheus `mc_tailscale_peer_online` and `mc_tailscale_peer_last_seen_seconds` by `name`. These are the hostnames Tailscale reports, collected by Mission Control. Online devices come first, then the rest by most recently seen.
- **LAN:**
  - **Who is online:** Home runs with host networking, so `/proc/net/arp` is the NAS's neighbour table. It keeps complete entries (flags `0x2`) on `eth0`. Every device uses AdGuard on the NAS for DNS, so this is close to "who is online now".
  - **Names:** from AdGuard's `GET /control/clients`, in this order: persistent clients (names the owner set, matched by IP or MAC), then `auto_clients` (rDNS / DHCP names), otherwise the IP.
  - **AdGuard access:** `ADGUARD_URL` (default `http://127.0.0.1:8080`), `ADGUARD_USER`, `ADGUARD_PASS` in `home/.env`. On the NAS they are copied from `mission-control/.env`, never printed. Without them, names are IPs.
  - **Order:** sorted by name.
- **Cost:**
  - **Pure logic:** goes in `desk.py` (details shape, LAN merge, ordering) and `weather.py` (hours/days), so it can be tested without I/O.
  - **Cache:** results are cached for 15 s, so two quick swipes don't query twice.
- **Public repo:** fixtures use invented names and documentation IPs. No real device name, tailnet name or MAC is ever committed.

## App

- **Data:** a `Details` data class and `parseDetails(json)`, with every section nullable, plus `DeskApi.details(): Fetch`-style results (Ok / BadToken / Failed / Unreachable, as for `/api/desk`).
- **Pure helpers, unit-tested:**
  - formatting: bytes as "2,1 TB", bits/s as "930 Mbit/s", "2 h fa", hours "14";
  - `agenda(blocks, now, zone)` for screen 2.
- **Pager:** Compose `HorizontalPager` (androidx foundation, already a dependency), with page dots. It keeps the two-finger hold and `BackHandler` around the whole pager.
- **Idle:** the last touch time resets on any pointer event. A check in the minute tick sends the pager back to page 1 after 5 minutes. The 06:00 resume also sends it back.
- **Data reach:** calendar data on screen 2 covers today and tomorrow (the source already reads −1 to +2 days).

## Delivery

- **Home:** a branch in `nas-homelab`; tests first; deploy to the NAS. Update the README (desk endpoints, `.env` keys) and the map (`desk` needs nothing new; AdGuard becomes a soft dependency of `home`).
- **App:** commits to `main` in `nas-homelab-desk`. That makes it an OTA release, the first real use of the update flow, including the "Riattiva l'avvio automatico" line.
- **Verification on the phone:** a screenshot of each screen with real data, edge swipes, the 5-minute return, and stale data when the NAS is unreachable (wrong URL in Settings).

## Left to the builder

- Exact layout sizes, within the main screen's type scale.
- How the pager's state survives a config change.
- The text for an empty LAN list ("nessun dispositivo visto").
- Whether `hours` are aligned to the hour.

## Found during the build (2026-12-18)

- **AdGuard can't tell LAN devices apart.** It runs on Docker's bridge network, so every query reaches it from the bridge gateway, and its automatic clients are only 172.17.x, localhost and IPv6 entries.
- **Names therefore come from the router.** Home asks the router directly for each device's reverse-DNS (PTR) name: a stdlib UDP query, all questions at once, a 1.5 s wait, cached 10 min.
  - Order: persistent AdGuard clients, then router names, then the IP. At deploy time, 14 of 22 devices had a router name.
- **The `ADGUARD_*` values** are single-quoted in `home/.env`, because the password broke `set -a; . ./.env` in the shell.
