package it.achar0.desk

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * The next time to leave home, as the Telegram bot quando-esco writes it and Home passes it on. Times in epoch ms.
 * [way] is the timetable; [live] is the same with the delays read at [checked], or empty.
 */
data class Trip(
  val leave: Long, val arrive: Long, val title: String,
  val way: String, val live: String, val checked: Long, val trouble: String,
  val strike: String = "",   // who is on strike that day, among those of this trip
)

/** What the display says about it. [note]: when it arrives, or what is wrong ([alert]). [line]: all in one, for Grande. */
data class Leave(val head: String, val way: String, val note: String, val line: String, val near: Boolean, val warning: Boolean, val alert: Boolean)

private const val LATE_MIN = 5      // the bot takes it away then; here it matters when the NAS is off
private const val HURRY_MIN = 10
private const val NEAR_MIN = 120    // from here on it is worth the only line of Grande and Analogico
private const val LIVE_MS = 10 * 60_000L   // a delay older than this may not be true any more

private val Troubles = mapOf(
  "cancelled" to "Una corsa è cancellata: guarda Telegram",
  "missed" to "Cambio a rischio: guarda Telegram",
  "doubt" to "Forse una corsa è cancellata: guarda Telegram",
)

/** null: nothing to leave for, or not worth saying yet. Like the plan, it speaks of tomorrow only when today is over. */
fun leave(trip: Trip?, plan: Plan?, now: Long, zone: ZoneId): Leave? {
  if (trip == null) return null
  fun day(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
  val minutes = trip.leave / 60_000L - now / 60_000L   // as the clocks read, whatever the seconds
  val days = ChronoUnit.DAYS.between(day(now), day(trip.leave))
  val near = minutes <= NEAR_MIN
  val tomorrow = days == 1L && plan?.tomorrow != false
  if (minutes <= -LATE_MIN || !(near || days == 0L || tomorrow)) return null

  val at = hm(trip.leave, zone)
  val there = hm(trip.arrive, zone)
  val head = when {
    minutes <= 0 -> "Esci ora"
    minutes < 60 -> "Esci tra $minutes min · $at"
    near || days == 0L -> "Esci alle $at"
    else -> "Domani esci alle $at"
  }
  val way = if (trip.live.isNotEmpty() && now - trip.checked <= LIVE_MS) trip.live else trip.way
  val trouble = Troubles[trip.trouble]   // kept even when old: a train doesn't come back
  val strike = trip.strike.isNotEmpty()
  return Leave(
    head = head,
    way = way,
    note = when {
      trouble != null -> trouble
      strike -> "Arrivi alle $there · sciopero: ${trip.strike}"
      trip.title.isNotEmpty() -> "${trip.title} · arrivi alle $there"
      else -> "Arrivi alle $there"
    },
    line = "$head · ${trouble ?: if (strike) "$way · sciopero" else way}",
    near = near,
    warning = minutes <= HURRY_MIN || trouble != null || strike,
    alert = trouble != null || strike,
  )
}

/** On two lines a trip breaks between one ride and the next, never between a line and its time. */
fun unbroken(way: String): String = way.split(" → ").joinToString(" → ") { it.replace(' ', '\u00A0') }
