package it.achar0.desk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DetailsTest {
  @Test fun parse_full_and_nulls() {
    val json = """{"now": 100,
      "weather": {"hours": [{"t": 3600, "icon": "☁️", "temp": 7, "rain": 40}],
                  "days": [{"date": "2026-12-19", "icon": "🌧", "min": 2, "max": 9, "rain": 80}]},
      "storage": {"free": 2310000000000, "size": 7800000000000, "raid": [2, 2], "smart_ok": true, "temps": [38, 39]},
      "network": {"down": 930000000.0, "median": null, "ping": 9.5, "rx": 12000000.0, "tx": 1000000.0, "netwatch": 0},
      "tailscale": [{"name": "nas", "online": true, "seen": null}, {"name": "laptop", "online": false, "seen": 50}],
      "lan": null}"""
    val d = parseDetails(json)
    assertEquals(100L, d.now)
    assertEquals(Hour(3600, "☁️", 7, 40), d.weather!!.hours[0])
    assertEquals(Day("2026-12-19", "🌧", 2, 9, 80), d.weather!!.days[0])
    assertEquals(Storage(2310000000000, 7800000000000, 2 to 2, true, listOf(38, 39)), d.storage)
    assertEquals(Network(930e6, null, 9.5, 12e6, 1e6, 0), d.network)
    assertEquals(listOf(TsDevice("nas", true, null), TsDevice("laptop", false, 50)), d.tailscale)
    assertNull(d.lan)
  }

  @Test fun parse_all_sections_null() {
    val d = parseDetails("""{"now": 1, "weather": null, "storage": null, "network": null, "tailscale": null, "lan": []}""")
    assertNull(d.weather); assertNull(d.storage); assertNull(d.network); assertNull(d.tailscale)
    assertEquals(emptyList<LanDevice>(), d.lan)
  }

  @Test fun storage_without_size_or_raid() {
    val d = parseDetails("""{"now": 1, "storage": {"free": 5, "size": null, "raid": null, "smart_ok": null, "temps": []},
      "weather": null, "network": null, "tailscale": null, "lan": [{"name": "tv", "ip": "192.168.1.30"}]}""")
    assertEquals(Storage(5, null, null, null, emptyList()), d.storage)
    assertEquals(listOf(LanDevice("tv", "192.168.1.30")), d.lan)
  }

  @Test fun details_fetch_by_status() {
    assertEquals(DetailsFetch.BadToken, detailsOf(401) { "" })
    assertEquals(DetailsFetch.Failed(404), detailsOf(404) { "" })
    assertEquals(DetailsFetch.Unreachable, detailsOf(200) { "<html>" })
    assertEquals(1L, (detailsOf(200) { """{"now": 1}""" } as DetailsFetch.Ok).details.now)
  }

  @Test fun bad_date_is_unreachable_not_a_crash() {
    val json = """{"now": 1, "weather": {"hours": [], "days": [{"date": "domani", "icon": "x", "min": 1, "max": 2, "rain": 0}]}}"""
    assertEquals(DetailsFetch.Unreachable, detailsOf(200) { json })
  }
}

class FormatTest {
  @Test fun bytes_decimal_units() {
    assertEquals("2,3 TB", bytes(2_310_000_000_000))
    assertEquals("512 GB", bytes(512_000_000_000))
    assertEquals("12 TB", bytes(12_000_000_000_000))
  }

  @Test fun bits_per_second() {
    assertEquals("930 Mbit/s", bits(930e6))
    assertEquals("1,2 Gbit/s", bits(1.2e9))
    assertEquals("800 kbit/s", bits(800e3))
    assertEquals("4,5 Mbit/s", bits(4.5e6))
  }

  @Test fun bits_parts_split_number_and_unit() {
    assertEquals("306" to "Mbit/s", bitsParts(306e6))
    assertEquals("1,3" to "Gbit/s", bitsParts(1.25e9))
  }

  @Test fun bits_is_the_joined_parts() {
    for (v in listOf(0.0, 950.0, 306e6, 1.25e9)) {
      val (n, u) = bitsParts(v)
      assertEquals("$n $u", bits(v))
    }
  }

  @Test fun ago_in_italian() {
    val now = 1_000_000L
    assertEquals("ora", ago(now - 30, now))
    assertEquals("1 min fa", ago(now - 90, now))
    assertEquals("2 h fa", ago(now - 7200, now))
    assertEquals("3 g fa", ago(now - 3 * 86400, now))
  }
}

class ScreenTextTest {
  private val zone = java.time.ZoneId.of("Europe/Rome")
  private val at = java.time.LocalDateTime.of(2026, 12, 18, 14, 5).atZone(zone).toInstant().toEpochMilli()

  @Test fun stale_after_two_minutes() {
    assertNull(staleLabel(at, at + 119_000, zone))
    assertEquals("aggiornato alle 14:05", staleLabel(at, at + 121_000, zone))
  }

  @Test fun netwatch_wording() {
    assertEquals("nessuna segnalazione", netwatchText(0))
    assertEquals("1 indirizzo segnalato", netwatchText(1))
    assertEquals("3 indirizzi segnalati", netwatchText(3))
  }

  @Test fun empty_state_like_the_nas_line() {
    assertEquals("Token non valido", emptyText(DetailsFetch.BadToken))
    assertEquals("NAS non raggiungibile", emptyText(DetailsFetch.Unreachable))
    assertEquals("NAS non raggiungibile", emptyText(DetailsFetch.Failed(404)))
    assertEquals("…", emptyText(null))   // first fetch still running
  }

  @Test fun idle_return_after_five_minutes() {
    assertEquals(false, idleReturn(0, 299_999))
    assertEquals(true, idleReturn(0, 300_000))
  }
}
