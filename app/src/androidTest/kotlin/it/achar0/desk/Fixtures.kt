package it.achar0.desk

import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.cos
import kotlin.math.sin

/** Synthetic data for the screenshot tests. No personal data: made-up events, hostnames and 10.0.0.x addresses. */
object Fixtures {
  val zone: ZoneId = ZoneId.of("Europe/Rome")
  val day: ZonedDateTime = ZonedDateTime.of(2026, 3, 10, 14, 20, 0, 0, zone)
  val night: ZonedDateTime = ZonedDateTime.of(2026, 3, 10, 22, 40, 0, 0, zone)

  private const val BLUE = 0xFF0A84FF.toInt()
  private const val ORANGE = 0xFFFF9F0A.toInt()
  private const val GREEN = 0xFF30D158.toInt()
  private const val PURPLE = 0xFFBF5AF2.toInt()
  private const val PINK = 0xFFFF375F.toInt()

  private fun at(date: LocalDate, h: Int, m: Int) = date.atTime(h, m).atZone(zone).toInstant().toEpochMilli()

  private fun block(id: Long, title: String, date: LocalDate, from: Pair<Int, Int>, to: Pair<Int, Int>, color: Int) =
    Block(title, at(date, from.first, from.second), at(date, to.first, to.second), color, allDay = false, id = id)

  private fun allDay(id: Long, title: String, date: LocalDate, color: Int) =
    Block(title, at(date, 0, 0), at(date.plusDays(1), 0, 0), color, allDay = true, id = id)

  val blocks: List<Block> = run {
    val today = day.toLocalDate()
    val tomorrow = today.plusDays(1)
    listOf(
      allDay(1, "Consegna progetto", today, PINK),
      block(2, "Analisi 2 · esercizi", today, 8 to 30, 10 to 0, BLUE),
      block(3, "Pranzo", today, 12 to 30, 13 to 15, 0),
      block(4, "Fisica tecnica · ripasso cicli termodinamici, macchine frigorifere e pompe di calore", today, 14 to 0, 16 to 30, ORANGE),
      block(5, "Palestra · trazioni e dip", today, 17 to 0, 18 to 30, GREEN),
      block(6, "Lettura · capitolo 6", today, 21 to 0, 22 to 0, PURPLE),
      block(7, "Chiamata di gruppo", today, 22 to 15, 22 to 45, BLUE),
      allDay(8, "Mercato", tomorrow, GREEN),
      block(9, "Laboratorio", tomorrow, 9 to 0, 12 to 0, BLUE),
      block(10, "Pranzo", tomorrow, 12 to 30, 13 to 30, 0),
      block(11, "Studio di gruppo", tomorrow, 15 to 0, 17 to 0, ORANGE),
      block(12, "Cena", tomorrow, 20 to 0, 22 to 0, PINK),
    )
  }

  private val dayMs = day.toInstant().toEpochMilli()
  val agendaDay: Agenda = agenda(blocks, dayMs, zone)
  val agendaEmpty: Agenda = agenda(emptyList(), dayMs, zone)

  val deskOk = Desk(ok = true, problems = emptyList(), temp = 9, icon = "🌤", tip = "Bella giornata, niente di speciale")
  val deskProblems = Desk(
    ok = false,
    problems = listOf("Backup notturno non riuscito", "Disco 2: settori riallocati"),
    temp = 9, icon = "🌤", tip = "Bella giornata, niente di speciale",
  )

  val trip = Trip(
    leave = at(day.toLocalDate(), 14, 45), arrive = at(day.toLocalDate(), 15, 26), title = "Palestra",
    way = "🚇 M1 14:50 → 🚆 S5 15:02", live = "🚇 M1 14:50 ✓ → 🚆 S5 15:02 (+6)", checked = dayMs, trouble = "",
  )
  val tripCancelled = trip.copy(
    leave = at(day.toLocalDate(), 14, 29), title = "Esercitazione di fisica tecnica", trouble = "cancelled",
    live = "🚌 90 14:33 (+2) → 🚇 M1 14:50 ✓ → 🚆 S5 15:02 ❌ → 🚋 14 15:20 (+3–9) → 🚌 47/ 15:41",
  )
  val tripTomorrow = trip.copy(leave = at(day.toLocalDate().plusDays(1), 8, 10), arrive = at(day.toLocalDate().plusDays(1), 8, 52), title = "Laboratorio",
    way = "🚇 M1 08:15 → 🚆 S5 08:28", live = "")
  val late: ZonedDateTime = day.withHour(23).withMinute(5)

  fun state(desk: Desk, battery: Battery, update: Int? = null, autostart: Boolean = false, now: ZonedDateTime = day) = DeskState(
    now = now, plan = plan(blocks, now.toInstant().toEpochMilli(), zone), desk = desk, nas = nasLine(desk, 0, false), battery = battery,
    driftX = 0.dp, driftY = 0.dp, update = update, autostart = autostart,
  )

  private fun hours(from: ZonedDateTime, icons: List<String>, temps: List<Int>, rain: List<Int>): List<Hour> {
    val start = from.withMinute(0).toEpochSecond()
    return temps.indices.map { i -> Hour(start + i * 3600L, icons[i % icons.size], temps[i], rain[i]) }
  }

  val weatherNightRain = WeatherDetails(
    hours = hours(
      night, listOf("🌧", "🌧", "🌦"),
      temps = listOf(7, 7, 6, 6, 5, 5, 5, 4, 4, 4, 5, 6),
      rain = listOf(80, 70, 60, 55, 40, 30, 25, 20, 20, 30, 40, 50),
    ),
    days = listOf(Day("2026-03-11", "🌧", 4, 9, 70), Day("2026-03-12", "⛅", 3, 12, 20)),
  )
  val weatherDayClear = WeatherDetails(
    hours = hours(
      day, listOf("☀️", "☀️", "🌤"),
      temps = listOf(18, 20, 22, 24, 23, 22, 20, 18, 16, 15, 14, 14),
      rain = List(12) { 0 },
    ),
    days = listOf(Day("2026-03-11", "☀️", 12, 24, 0), Day("2026-03-12", "🌤", 11, 22, 0)),
  )

  private const val TB = 1_000_000_000_000L
  val storageOk = Storage(free = 26 * TB / 10, size = 4 * TB, raid = 2 to 2, smartOk = true, temps = listOf(38, 43, 42))
  val storageDegraded = Storage(free = 3 * TB / 10, size = 4 * TB, raid = 1 to 2, smartOk = false, temps = listOf(47, 58))

  val networkOk = Network(down = 540e6, median = 850e6, ping = 4.0, rx = 2.4e6, tx = 0.6e6, netwatch = 0)
  val networkSlow = Network(down = 120e6, median = 850e6, ping = 18.0, rx = 0.3e6, tx = 0.1e6, netwatch = 3)
  val rx: List<Double> = List(20) { i -> 1.5e6 + 1.2e6 * sin(i / 3.0) + (i % 4) * 0.2e6 }
  val tx: List<Double> = List(20) { i -> 0.4e6 + 0.3e6 * cos(i / 2.5) }

  val tailscale = listOf(
    TsDevice("laptop", online = true, seen = null),
    TsDevice("nas", online = true, seen = null),
    TsDevice("old-tablet", online = false, seen = day.toEpochSecond() - 38 * 86_400L),
  )
  val lan: List<LanDevice> = listOf(
    "DESKTOP-ABC123", "user-laptop", "macbook-air", "Redmi-Note-12", "Pixel-8", "iPhone", "Galaxy-S24",
    "fritz-box", "RE650X", "tp-link-extender", "Living-TV", "chromecast-kitchen", "smart-kettle-v2",
    "living-room-lamp", "robot-vacuum", "printer", "unknown",
    "a-very-long-hostname-for-the-smart-plug-in-the-hallway", "another-extremely-long-device-name-from-the-router",
    "OnePlus-12",
  ).mapIndexed { i, n -> LanDevice(n, "10.0.0.${10 + i}") } +
    (101..106).map { LanDevice("10.0.0.$it", "10.0.0.$it") }

  fun details(
    weather: WeatherDetails? = weatherDayClear,
    storage: Storage? = storageOk,
    network: Network? = networkOk,
    ts: List<TsDevice>? = tailscale,
    lanDevices: List<LanDevice>? = lan,
    now: ZonedDateTime = day,
  ) = DetailsView(
    Details(weather, storage, network, ts, lanDevices, now.toEpochSecond()),
    now.toInstant().toEpochMilli(),
    null,
  )
}
