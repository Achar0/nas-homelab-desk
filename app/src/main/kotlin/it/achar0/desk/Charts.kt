package it.achar0.desk

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import it.achar0.desk.ui.DeskColors
import kotlin.math.sqrt

private val TempTeal = Color(0xFF40C8E0)

/** Fritsch–Carlson monotone cubic Bézier control-point Y values (two per segment, flat) for equally spaced X (dx = 1). */
fun monotoneCurve(ys: List<Float>): List<Float> {
  val n = ys.size
  if (n < 2) return emptyList()
  val d = FloatArray(n - 1) { i -> ys[i + 1] - ys[i] }
  val m = FloatArray(n)
  m[0] = d[0]
  m[n - 1] = d[n - 2]
  for (i in 1 until n - 1) {
    val prev = d[i - 1]
    val next = d[i]
    m[i] = if (prev == 0f || next == 0f || prev * next <= 0f) 0f else (prev + next) * 0.5f
  }
  for (i in 0 until n - 1) {
    val delta = d[i]
    if (delta == 0f) {
      m[i] = 0f
      m[i + 1] = 0f
    } else {
      val a = m[i] / delta
      val b = m[i + 1] / delta
      val normSq = a * a + b * b
      if (normSq > 9f) {
        val tau = 3f / sqrt(normSq)
        m[i] = tau * a * delta
        m[i + 1] = tau * b * delta
      }
    }
  }
  val out = ArrayList<Float>(2 * (n - 1))
  for (i in 0 until n - 1) {
    val lo = minOf(ys[i], ys[i + 1])
    val hi = maxOf(ys[i], ys[i + 1])
    out.add((ys[i] + m[i] / 3f).coerceIn(lo, hi))
    out.add((ys[i + 1] - m[i + 1] / 3f).coerceIn(lo, hi))
  }
  return out
}

/** Clamped `(start, end)` fractions in `0f..1f` for `[min, max]` on shared scale `[lo, hi]`. */
fun rangeBar(min: Int, max: Int, lo: Int, hi: Int): Pair<Float, Float> {
  if (hi <= lo) return 0f to 1f
  val span = (hi - lo).toFloat()
  val start = ((min - lo) / span).coerceIn(0f, 1f)
  val end = ((max - lo) / span).coerceIn(start, 1f)
  return start to end
}

/** Temperature colour gradient: ≤ 5° Blue, 12° teal, 18° Yellow, ≥ 25° Orange. */
fun tempColor(t: Float): Color = when {
  t <= 5f -> DeskColors.Blue
  t < 12f -> lerp(DeskColors.Blue, TempTeal, (t - 5f) / 7f)
  t == 12f -> TempTeal
  t < 18f -> lerp(TempTeal, DeskColors.Yellow, (t - 12f) / 6f)
  t == 18f -> DeskColors.Yellow
  t < 25f -> lerp(DeskColors.Yellow, DeskColors.Orange, (t - 18f) / 7f)
  else -> DeskColors.Orange
}

/** Samples kept for the live network chart: one per details fetch, so about 10 minutes. */
const val SERIES_CAP = 20

/** The last [cap] samples, oldest first. Plain class: callers publish [values] snapshots into Compose state. */
class Series(val cap: Int = SERIES_CAP) {
  private val buf = ArrayDeque<Double>(cap)

  fun add(v: Double) {
    buf.addLast(v)
    while (buf.size > cap) buf.removeFirst()
  }

  val values: List<Double> get() = buf.toList()
}
