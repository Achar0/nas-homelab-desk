package it.achar0.desk

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import it.achar0.desk.ui.DeskColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartsTest {
  @Test fun monotone_curve_sizes() {
    assertEquals(0, monotoneCurve(emptyList()).size)
    assertEquals(0, monotoneCurve(listOf(10f)).size)
    assertEquals(2, monotoneCurve(listOf(10f, 12f)).size)
    assertEquals(22, monotoneCurve(List(12) { it.toFloat() }).size)
  }

  @Test fun monotone_curve_flat_segment_matches_value() {
    val ys = listOf(10f, 15f, 15f, 12f)
    val cp = monotoneCurve(ys)
    assertEquals(15f, cp[2], 1e-5f)
    assertEquals(15f, cp[3], 1e-5f)
  }

  @Test fun monotone_curve_spiky_input_never_overshoots_segment_bounds() {
    val ys = listOf(10f, 20f, 11f, 30f, 29f, 29f, 5f)
    val cp = monotoneCurve(ys)
    assertEquals(2 * (ys.size - 1), cp.size)
    for (i in 0 until ys.size - 1) {
      val lo = minOf(ys[i], ys[i + 1])
      val hi = maxOf(ys[i], ys[i + 1])
      val c1 = cp[2 * i]
      val c2 = cp[2 * i + 1]
      assertTrue("seg $i c1=$c1 outside [$lo, $hi]", c1 in lo..hi)
      assertTrue("seg $i c2=$c2 outside [$lo, $hi]", c2 in lo..hi)
    }
  }

  @Test fun monotone_curve_monotone_input_has_non_decreasing_controls() {
    val ys = listOf(1f, 2f, 4f, 8f, 16f)
    val cp = monotoneCurve(ys)
    for (i in 0 until cp.size - 1) {
      assertTrue("cp[$i]=${cp[i]} > cp[${i + 1}]=${cp[i + 1]}", cp[i] <= cp[i + 1])
    }
  }

  @Test fun range_bar_fractions_and_clamping() {
    assertEquals(0.25f to 0.5f, rangeBar(5, 10, 0, 20))
    assertEquals(0f to 1f, rangeBar(0, 20, 0, 20))
    assertEquals(0f to 1f, rangeBar(3, 3, 3, 3))
    assertEquals(0f to 1f, rangeBar(-5, 30, 0, 20))
  }

  @Test fun temp_color_stops_and_interpolation() {
    val teal = Color(0xFF40C8E0)
    assertEquals(DeskColors.Blue, tempColor(0f))
    assertEquals(DeskColors.Blue, tempColor(5f))
    assertEquals(teal, tempColor(12f))
    assertEquals(DeskColors.Yellow, tempColor(18f))
    assertEquals(DeskColors.Orange, tempColor(25f))
    assertEquals(DeskColors.Orange, tempColor(35f))
    assertEquals(lerp(teal, DeskColors.Yellow, 0.5f), tempColor(15f))
  }

  @Test fun series_keeps_last_cap_values_oldest_first() {
    val s = Series()
    for (i in 1..25) s.add(i.toDouble())
    assertEquals((6..25).map { it.toDouble() }, s.values)
  }

  @Test fun series_below_cap_keeps_all() {
    val s = Series(3)
    s.add(1.0)
    s.add(2.0)
    assertEquals(listOf(1.0, 2.0), s.values)
  }

  @Test fun series_values_is_a_snapshot() {
    val s = Series(3)
    s.add(1.0)
    val snap = s.values
    s.add(2.0)
    s.add(3.0)
    s.add(4.0)
    assertEquals(listOf(1.0), snap)
    assertEquals(listOf(2.0, 3.0, 4.0), s.values)
  }
}
