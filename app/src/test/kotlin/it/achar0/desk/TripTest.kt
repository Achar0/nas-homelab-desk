package it.achar0.desk

import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripTest {
  private val zone = ZoneId.of("Europe/Rome")

  private fun ms(day: Int, h: Int, m: Int, s: Int = 0) =
    LocalDateTime.of(2026, 3, day, h, m, s).atZone(zone).toInstant().toEpochMilli()

  private val trip = Trip(
    leave = ms(10, 9, 41), arrive = ms(10, 10, 22), title = "Analisi",
    way = "🚇 M1 09:47 → 🚆 S5 09:58", live = "🚇 M1 09:47 ✓ → 🚆 S5 09:58 (+6)", checked = ms(10, 9, 30), trouble = "",
  )
  private val busy = Plan(emptyList(), null, listOf(Block("Cena", ms(10, 20, 30), ms(10, 22, 0), 0, false)), tomorrow = false)
  private val over = Plan(emptyList(), null, emptyList(), tomorrow = true)

  private fun at(h: Int, m: Int, s: Int = 0, t: Trip = trip, plan: Plan? = busy, day: Int = 10) = leave(t, plan, ms(day, h, m, s), zone)

  // ---- when ----

  @Test fun nothing_to_leave_for() = assertNull(leave(null, busy, ms(10, 9, 0), zone))

  @Test fun the_hour_first_then_the_minutes() {
    assertEquals("Esci alle 09:41", at(8, 41)?.head)
    assertEquals("Esci tra 59 min · 09:41", at(8, 42)?.head)
    assertEquals("Esci tra 1 min · 09:41", at(9, 40)?.head)
  }

  @Test fun minutes_agree_with_the_clock_whatever_the_seconds() {
    assertEquals("Esci tra 11 min · 09:41", at(9, 30, 0)?.head)
    assertEquals("Esci tra 11 min · 09:41", at(9, 30, 59)?.head)
  }

  @Test fun it_goes_away_five_minutes_after_the_time_to_leave() {
    assertEquals("Esci ora", at(9, 41)?.head)
    assertEquals("Esci ora", at(9, 45, 59)?.head)
    assertNull(at(9, 46))
  }

  @Test fun tomorrow_only_when_today_is_over() {
    val next = trip.copy(leave = ms(11, 7, 41))
    assertNull(at(20, 0, t = next))
    assertEquals("Domani esci alle 07:41", at(20, 0, t = next, plan = over)?.head)
    assertEquals("Domani esci alle 07:41", at(20, 0, t = next, plan = null)?.head)   // no calendar permission
    assertNull(at(20, 0, t = trip.copy(leave = ms(12, 7, 41)), plan = over))
  }

  @Test fun after_midnight_is_still_tonight() {
    val late = trip.copy(leave = ms(11, 0, 40))
    assertEquals("Esci alle 00:40", at(23, 0, t = late)?.head)
    assertEquals("Esci tra 50 min · 00:40", at(23, 50, t = late)?.head)
  }

  @Test fun near_within_two_hours() {
    assertFalse(at(7, 40)!!.near)
    assertTrue(at(7, 41)!!.near)
    assertTrue(at(9, 43)!!.near)
  }

  // ---- how ----

  @Test fun delays_only_while_they_are_fresh() {
    assertEquals(trip.live, at(9, 40)?.way)
    assertEquals(trip.way, at(9, 40, 1)?.way)
    assertEquals(trip.way, at(9, 30, t = trip.copy(live = "", checked = 0))?.way)
  }

  @Test fun where_and_when_it_arrives() {
    assertEquals("Analisi · arrivi alle 10:22", at(9, 0)?.note)
    assertEquals("Arrivi alle 10:22", at(9, 0, t = trip.copy(title = ""))?.note)
  }

  @Test fun amber_in_the_last_ten_minutes() {
    assertFalse(at(9, 30)!!.warning)
    assertTrue(at(9, 31)!!.warning)
    assertTrue(at(9, 42)!!.warning)
  }

  @Test fun a_trouble_takes_the_place_of_the_arrival_even_when_its_news_is_old() {
    for ((trouble, says) in mapOf("cancelled" to "Una corsa è cancellata", "missed" to "Cambio a rischio", "doubt" to "Forse una corsa è cancellata")) {
      val l = at(9, 0, t = trip.copy(trouble = trouble, checked = ms(10, 8, 0)))!!
      assertEquals("$says: guarda Telegram", l.note)
      assertTrue(l.alert)
      assertTrue(l.warning)
    }
    assertFalse(at(9, 0)!!.alert)
    assertFalse(at(9, 0, t = trip.copy(trouble = "something new"))!!.alert)
  }

  @Test fun a_strike_is_said_in_amber_but_a_trouble_comes_first() {
    val l = at(9, 0, t = trip.copy(strike = "ATM di Milano", live = ""))!!
    assertEquals("Arrivi alle 10:22 · sciopero: ATM di Milano", l.note)
    assertEquals("Esci tra 41 min · 09:41 · ${trip.way} · sciopero", l.line)
    assertTrue(l.alert && l.warning)
    assertEquals("Cambio a rischio: guarda Telegram", at(9, 0, t = trip.copy(strike = "ATM di Milano", trouble = "missed"))?.note)
  }

  @Test fun all_on_one_line() {
    assertEquals("Esci tra 11 min · 09:41 · ${trip.live}", at(9, 30)?.line)
    assertEquals("Esci tra 11 min · 09:41 · Una corsa è cancellata: guarda Telegram", at(9, 30, t = trip.copy(trouble = "cancelled"))?.line)
  }

  @Test fun a_ride_is_never_split_in_two_lines() {
    assertEquals("🚇\u00A0M1\u00A009:47\u00A0✓ → 🚆\u00A0S5\u00A009:58\u00A0(+6)", unbroken(trip.live))
  }

  // ---- the plan under it ----

  @Test fun it_takes_the_place_of_one_event() {
    val blocks = List(5) { Block("$it", ms(10, 10 + 2 * it, 0), ms(10, 11 + 2 * it, 0), 0, false) }
    assertEquals(listOf("0", "1"), plan(blocks, ms(10, 9, 0), zone).nextBelowLeave().map { it.title })
    assertEquals(listOf("1"), plan(blocks, ms(10, 10, 30), zone).nextBelowLeave().map { it.title })
    assertEquals(listOf("4"), plan(blocks, ms(10, 17, 30), zone).nextBelowLeave().map { it.title })   // the only one stays
  }
}
