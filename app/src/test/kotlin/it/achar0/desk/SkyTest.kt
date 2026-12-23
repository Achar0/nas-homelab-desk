package it.achar0.desk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyTest {
  @Test fun clear_emojis_with_and_without_variation_selector() {
    for (raw in listOf("☀", "☀️", " ☀️ ", "🌤", "🌤️")) {
      assertEquals("for <$raw>", Sky.CLEAR, skyOf(raw))
    }
  }

  @Test fun clouds_emojis_and_fallbacks() {
    for (raw in listOf("⛅", "⛅️", "☁", "☁️", "🌡", "🌡️", "", "   ", "?")) {
      assertEquals("for <$raw>", Sky.CLOUDS, skyOf(raw))
    }
    assertEquals(Sky.CLOUDS, skyOf(null))
  }

  @Test fun fog_rain_snow_thunder_with_and_without_variation_selector() {
    for (raw in listOf("🌫", "🌫️")) {
      assertEquals("for <$raw>", Sky.FOG, skyOf(raw))
    }
    for (raw in listOf("🌦", "🌦️", "🌧", "🌧️")) {
      assertEquals("for <$raw>", Sky.RAIN, skyOf(raw))
    }
    for (raw in listOf("🌨", "🌨️", "❄", "❄️")) {
      assertEquals("for <$raw>", Sky.SNOW, skyOf(raw))
    }
    for (raw in listOf("⛈", "⛈️")) {
      assertEquals("for <$raw>", Sky.THUNDER, skyOf(raw))
    }
  }

  @Test fun night_boundaries_winter_and_summer() {
    assertTrue(isNight(18, 12))
    assertFalse(isNight(17, 12))
    assertTrue(isNight(6, 1))
    assertFalse(isNight(7, 1))
    assertTrue(isNight(21, 7))
    assertFalse(isNight(20, 7))
    assertTrue(isNight(5, 7))
    assertFalse(isNight(6, 7))
    assertTrue(isNight(19, 3))
    assertFalse(isNight(19, 4))
    assertTrue(isNight(19, 10))
    assertFalse(isNight(19, 9))
  }
}
