package it.achar0.desk

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceTextTest {
  private val zone = ZoneId.of("Europe/Rome")

  private fun ms(day: Int, h: Int, m: Int = 0) =
    LocalDateTime.of(2026, 12, day, h, m).atZone(zone).toInstant().toEpochMilli()

  private fun block(title: String, day: Int, h0: Int, m0: Int, h1: Int, m1: Int) =
    Block(title, ms(day, h0, m0), ms(day, h1, m1), 0, false)

  // ---- opensAttention ----

  @Test fun opensAttention_null_is_false() {
    assertFalse(opensAttention(null))
  }

  @Test fun opensAttention_ok_is_false() {
    assertFalse(opensAttention(Desk(ok = true, problems = emptyList(), temp = 18, icon = null, tip = null)))
    assertFalse(opensAttention(Desk(ok = true, problems = listOf("stale"), temp = 18, icon = null, tip = null)))
  }

  @Test fun opensAttention_not_ok_with_problems_is_true() {
    assertTrue(opensAttention(Desk(ok = false, problems = listOf("RAID degradato"), temp = null, icon = null, tip = null)))
  }

  @Test fun opensAttention_not_ok_without_problems_is_false() {
    assertFalse(opensAttention(Desk(ok = false, problems = emptyList(), temp = null, icon = null, tip = null)))
  }

  // ---- duration ----

  @Test fun duration_zero() {
    assertEquals("0 min", duration(0L))
  }

  @Test fun duration_minutes_rounded_down() {
    assertEquals("45 min", duration(45 * 60_000L + 59_999L))
  }

  @Test fun duration_whole_hours() {
    assertEquals("1 h", duration(60 * 60_000L))
    assertEquals("3 h", duration(3 * 60 * 60_000L + 40_000L))
  }

  @Test fun duration_hours_and_minutes() {
    assertEquals("1 h 30 min", duration(90 * 60_000L + 30_000L))
  }

  @Test fun duration_days_rounded_down() {
    assertEquals("1 g", duration(24 * 3600_000L))
    assertEquals("2 g", duration(2 * 24 * 3600_000L + 11 * 3600_000L))
  }

  // ---- headline ----

  @Test fun headline_null_plan_is_null() {
    assertNull(headline(null, ms(23, 10, 0), zone))
  }

  @Test fun headline_current_block() {
    val cur = block("Lab theory", 23, 14, 15, 16, 15)
    val next = block("Lab review", 23, 16, 30, 18, 0)
    val p = Plan(allDay = emptyList(), current = cur, next = listOf(next), tomorrow = false)
    assertEquals("Lab theory · fino alle 16:15", headline(p, ms(23, 15, 0), zone))
  }

  @Test fun headline_next_block_today() {
    val next1 = block("Circuits", 23, 12, 0, 14, 0)
    val next2 = block("Lab theory", 23, 14, 15, 16, 15)
    val p = Plan(allDay = emptyList(), current = null, next = listOf(next1, next2), tomorrow = false)
    assertEquals("12:00 · Circuits", headline(p, ms(23, 11, 30), zone))
  }

  @Test fun headline_next_block_tomorrow() {
    val tom = block("Systems 2", 24, 8, 20, 11, 20)
    val p = Plan(allDay = emptyList(), current = null, next = listOf(tom), tomorrow = true)
    assertEquals("Domani 08:20 · Systems 2", headline(p, ms(23, 19, 0), zone))
  }

  @Test fun headline_empty_plan() {
    val allDayOnly = Block(
      "Festa",
      LocalDate.of(2026, 12, 23).atStartOfDay(zone).toInstant().toEpochMilli(),
      LocalDate.of(2026, 12, 24).atStartOfDay(zone).toInstant().toEpochMilli(),
      0,
      true,
    )
    val p = Plan(allDay = listOf(allDayOnly), current = null, next = emptyList(), tomorrow = true)
    assertEquals("Niente in programma", headline(p, ms(23, 19, 0), zone))
  }
}
