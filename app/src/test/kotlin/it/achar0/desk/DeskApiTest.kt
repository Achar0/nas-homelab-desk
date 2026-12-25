package it.achar0.desk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeskApiTest {
  @Test fun parse_with_weather() {
    val json = """{"status":{"ok":false,"items":[{"title":"Storage needs a look","level":"normal"}]},
      "weather":{"now":{"temp":7,"icon":"☁️"},"tip":{"it":"Porta l'ombrello"}},"now":1}"""
    assertEquals(Desk(false, listOf("Storage needs a look"), 7, "☁️", "Porta l'ombrello"), parseDesk(json))
  }

  @Test fun parse_without_weather() {
    val json = """{"status":{"ok":true,"items":[]},"weather":null,"now":1}"""
    assertEquals(Desk(true, emptyList(), null, null, null), parseDesk(json))
  }

  private fun withTrip(trip: String) = parseDesk("""{"status":{"ok":true,"items":[]},"weather":null,"trip":$trip,"now":1}""").trip

  @Test fun parse_with_trip() {
    val json = """{"leave":1773132060,"arrive":1773134520,"title":"Analisi","way":"🚇 M1 09:47","live":"🚇 M1 09:47 (+3)",
      "checked":1773131400,"trouble":"missed"}"""
    val trip = Trip(1773132060_000, 1773134520_000, "Analisi", "🚇 M1 09:47", "🚇 M1 09:47 (+3)", 1773131400_000, "missed")
    assertEquals(trip, withTrip(json))
    assertEquals(trip.copy(strike = "ATM di Milano"), withTrip(json.dropLast(1) + ""","strike":"ATM di Milano"}"""))
  }

  @Test fun no_trip_or_a_broken_one_does_not_hide_the_rest() {
    assertNull(withTrip("null"))
    assertNull(withTrip(""""soon""""))
    assertNull(leave(withTrip("{}"), null, 1773131400_000, java.time.ZoneOffset.UTC))
  }
}

class ForDisplayTest {
  private val desk = Desk(true, emptyList(), 7, "☁️", "Porta l'ombrello")

  @Test fun old_weather_is_not_shown() {
    assertEquals(desk, desk.forDisplay(WEATHER_MAX_AGE_MS))
    assertEquals(Desk(true, emptyList(), null, null, null), desk.forDisplay(WEATHER_MAX_AGE_MS + 1))
  }

  @Test fun the_trip_stays_while_the_nas_is_off() {
    val trip = Trip(1, 2, "Analisi", "🚇 M1 09:47", "", 0, "")
    assertEquals(trip, desk.copy(trip = trip).forDisplay(WEATHER_MAX_AGE_MS + 1).trip)
  }
}

class FetchTest {
  @Test fun status_codes() {
    assertEquals(Fetch.Ok(Desk(true, emptyList(), null, null, null)),
      fetchOf(200) { """{"status":{"ok":true,"items":[]},"weather":null,"now":1}""" })
    assertEquals(Fetch.BadToken, fetchOf(401) { "" })
    assertEquals(Fetch.Failed(404), fetchOf(404) { "" })
    assertEquals(Fetch.Failed(502), fetchOf(502) { "" })
  }

  @Test fun broken_json_is_unreachable() = assertEquals(Fetch.Unreachable, fetchOf(200) { "<html>" })

  @Test fun a_non_http_address_does_not_crash() {
    assertEquals(Fetch.Unreachable, DeskApi("file:///nope", "t").get())
    assertEquals(Fetch.Unreachable, DeskApi("nonsense", "t").get())
    assertEquals(false, DeskApi("file:///nope", "t").postBattery(50, false))
  }
}
