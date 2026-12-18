package it.achar0.desk

import java.util.Locale
import kotlin.math.round

/** Value + unit, Italian style: one decimal below 10 ("2,3 TB"), none above ("512 GB"). */
private fun scaled(v: Double, units: List<String>): String {
  var x = v
  var i = 0
  while (x >= 999.5 && i < units.lastIndex) { x /= 1000; i++ }
  val r = round(x * 10) / 10
  val n = if (r < 10 && i > 0) String.format(Locale.ITALY, "%.1f", r) else round(x).toLong().toString()
  return "$n ${units[i]}"
}

fun bytes(b: Long): String = scaled(b.toDouble(), listOf("B", "kB", "MB", "GB", "TB", "PB"))

fun bits(bps: Double): String = scaled(bps, listOf("bit/s", "kbit/s", "Mbit/s", "Gbit/s"))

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
