package it.achar0.desk

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NightModeTest {
  @Test fun starts_light() {
    val nm = NightMode()
    assertFalse(nm.update(50f, 0L))
    assertFalse(NightMode().update(0f, 0L))
  }

  @Test fun enters_after_20s_dark() {
    val nm = NightMode()
    assertFalse(nm.update(3f, 1_000L))
    assertFalse(nm.update(2f, 20_999L))
    assertTrue(nm.update(3f, 21_000L))
  }

  @Test fun brighter_sample_resets_dark_wait() {
    val nm = NightMode()
    assertFalse(nm.update(1f, 0L))
    assertFalse(nm.update(1f, 15_000L))
    assertFalse(nm.update(4f, 16_000L))
    assertFalse(nm.update(1f, 25_000L))
    assertFalse(nm.update(1f, 44_999L))
    assertTrue(nm.update(1f, 45_000L))
  }

  @Test fun exits_after_5s_light() {
    val nm = NightMode()
    nm.update(0f, 0L)
    assertTrue(nm.update(0f, 20_000L))
    assertTrue(nm.update(10f, 30_000L))
    assertTrue(nm.update(20f, 34_999L))
    assertFalse(nm.update(10f, 35_000L))
  }

  @Test fun dim_sample_resets_light_wait() {
    val nm = NightMode()
    nm.update(0f, 0L)
    assertTrue(nm.update(0f, 20_000L))
    assertTrue(nm.update(12f, 30_000L))
    assertTrue(nm.update(12f, 34_000L))
    assertTrue(nm.update(8f, 34_500L))
    assertTrue(nm.update(12f, 36_000L))
    assertTrue(nm.update(12f, 40_999L))
    assertFalse(nm.update(12f, 41_000L))
  }

  @Test fun in_between_changes_nothing() {
    val light = NightMode()
    assertFalse(light.update(5f, 0L))
    assertFalse(light.update(9.9f, 60_000L))

    val dark = NightMode()
    dark.update(1f, 0L)
    assertTrue(dark.update(1f, 20_000L))
    assertTrue(dark.update(3.1f, 30_000L))
    assertTrue(dark.update(9.9f, 90_000L))
  }
}
