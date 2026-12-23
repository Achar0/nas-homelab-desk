package it.achar0.desk

import java.time.ZoneId
import java.util.Locale
import kotlin.math.floor

/** Value + unit, Italian style: one decimal below 10 ("2,3 TB"), none above ("512 GB"). */
private fun scaledParts(v: Double, units: List<String>): Pair<String, String> {
  var x = v
  var i = 0
  while (x >= 999.5 && i < units.lastIndex) { x /= 1000; i++ }
  // half-up, as people read numbers ("1,25" shows as "1,3"); kotlin.math.round would round half to even
  val r = floor(x * 10 + 0.5) / 10
  val n = if (r < 10 && i > 0) String.format(Locale.ITALY, "%.1f", r) else floor(x + 0.5).toLong().toString()
  return n to units[i]
}

private fun scaled(v: Double, units: List<String>): String = scaledParts(v, units).let { (n, u) -> "$n $u" }

private val BYTE_UNITS = listOf("B", "kB", "MB", "GB", "TB", "PB")
private val BIT_UNITS = listOf("bit/s", "kbit/s", "Mbit/s", "Gbit/s")

fun bytes(b: Long): String = scaled(b.toDouble(), BYTE_UNITS)

/** [bits] split into number and unit ("306" to "Mbit/s"), for a big number with a smaller unit next to it. */
fun bitsParts(bps: Double): Pair<String, String> = scaledParts(bps, BIT_UNITS)

fun bits(bps: Double): String = scaled(bps, BIT_UNITS)

/** "ora", "5 min fa", "2 h fa", "3 g fa". Times in epoch seconds. */
fun ago(seen: Long, now: Long): String {
  val s = (now - seen).coerceAtLeast(0)
  return when {
    s < 60 -> "ora"
    s < 3600 -> "${s / 60} min fa"
    s < 86400 -> "${s / 3600} h fa"
    else -> "${s / 86400} g fa"
  }
}

const val STALE_MS = 2 * 60_000L
const val IDLE_MS = 5 * 60_000L

/** "aggiornato alle HH:mm" once data is older than 2 minutes; null while it is fresh. */
fun staleLabel(at: Long, now: Long, zone: java.time.ZoneId): String? =
  if (now - at <= STALE_MS) null
  else "aggiornato alle " + java.time.Instant.ofEpochMilli(at).atZone(zone).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))

fun netwatchText(n: Int): String = when (n) {
  0 -> "nessuna segnalazione"
  1 -> "1 indirizzo segnalato"
  else -> "$n indirizzi segnalati"
}

/** A detail screen with no data yet: same words as the main NAS line. null = the first fetch is running. */
fun emptyText(last: DetailsFetch?): String = when (last) {
  null, is DetailsFetch.Ok -> "…"
  DetailsFetch.BadToken -> "Token non valido"
  is DetailsFetch.Failed, DetailsFetch.Unreachable -> "NAS non raggiungibile"
}

/** Back to the main screen after 5 minutes without a touch. */
fun idleReturn(lastTouch: Long, now: Long): Boolean = now - lastTouch >= IDLE_MS

fun opensAttention(desk: Desk?): Boolean = desk != null && !desk.ok && desk.problems.isNotEmpty()

/** "45 min", "1 h", "1 h 30 min", "2 g". Minutes/days rounded down. */
fun duration(ms: Long): String {
  val m = (ms / 60_000L).coerceAtLeast(0)
  return when {
    m >= 24 * 60 -> "${m / (24 * 60)} g"
    m >= 60 -> {
      val h = m / 60
      val rem = m % 60
      if (rem == 0L) "$h h" else "$h h $rem min"
    }
    else -> "$m min"
  }
}

/** One-line summary of the plan for the Grande and Analogico faces; null when calendar permission is missing. */
fun headline(plan: Plan?, now: Long, zone: ZoneId): String? {
  if (plan == null) return null
  plan.current?.let { return "${it.title} · fino alle ${hm(it.end, zone)}" }
  plan.next.firstOrNull()?.let {
    val prefix = if (plan.tomorrow) "Domani " else ""
    return "$prefix${hm(it.start, zone)} · ${it.title}"
  }
  return "Niente in programma"
}

private val HtmlBreak = Regex("<(?:br|/p|/div|/li)\\b[^>]*>", RegexOption.IGNORE_CASE)
private val HtmlTag = Regex("<[^>]+>")
private val HtmlEntity = Regex("&(?:amp|lt|gt|quot|#39|nbsp);", RegexOption.IGNORE_CASE)

/** Strips HTML from an event description, drops blank lines, and caps at [maxLines] with an ellipsis. */
fun cleanDescription(text: String, maxLines: Int = 6): String {
  if (text.isEmpty() || maxLines <= 0) return ""
  val lines = text
    .replace(HtmlBreak, "\n")
    .replace(HtmlTag, "")
    .replace(HtmlEntity) { m ->
      when (m.value.lowercase(Locale.ROOT)) {
        "&amp;" -> "&"
        "&lt;" -> "<"
        "&gt;" -> ">"
        "&quot;" -> "\""
        "&#39;" -> "'"
        "&nbsp;" -> " "
        else -> m.value
      }
    }
    .lines()
    .map { it.trim() }
    .filter { it.isNotEmpty() }
  if (lines.isEmpty()) return ""
  if (lines.size <= maxLines) return lines.joinToString("\n")
  val kept = lines.take(maxLines).toMutableList()
  kept[kept.lastIndex] = kept.last() + "…"
  return kept.joinToString("\n")
}

/** The event card's calendar line. A Google account's main calendar is named after its email: show a generic word instead. */
fun calendarLabel(name: String?): String =
  name?.trim()?.takeIf { it.isNotEmpty() && '@' !in it } ?: "Calendario"
