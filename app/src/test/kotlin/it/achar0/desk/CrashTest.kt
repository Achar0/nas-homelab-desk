package it.achar0.desk

import org.junit.Assert.assertEquals
import org.junit.Test

class CrashTest {
  private val minute = 60_000L
  private val noon = 1_000_000 * minute

  @Test fun only_the_last_hour_counts() {
    assertEquals(listOf(noon), recentCrashes(emptyList(), noon))
    assertEquals(listOf(noon - 59 * minute, noon), recentCrashes(listOf(noon - 60 * minute, noon - 59 * minute), noon))
  }

  @Test fun a_clock_moved_back_does_not_count_them_forever() =
    assertEquals(listOf(noon), recentCrashes(listOf(noon + 300 * minute), noon))
}
