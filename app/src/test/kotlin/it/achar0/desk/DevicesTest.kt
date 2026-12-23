package it.achar0.desk

import org.junit.Assert.assertEquals
import org.junit.Test

class DevicesTest {
  @Test fun appliance_wins_over_brand() {
    assertEquals(DeviceKind.APPLIANCE, deviceKind("smart-kettle-v2"))
    assertEquals(DeviceKind.APPLIANCE, deviceKind("xiaomi-plug-mini"))
  }

  @Test fun phones() {
    assertEquals(DeviceKind.PHONE, deviceKind("Redmi-Note-12"))
  }

  @Test fun network_gear() {
    assertEquals(DeviceKind.NETWORK, deviceKind("RE650X"))
    assertEquals(DeviceKind.NETWORK, deviceKind("fritz-box"))
  }

  @Test fun computers() {
    assertEquals(DeviceKind.COMPUTER, deviceKind("DESKTOP-ABC123"))
    assertEquals(DeviceKind.COMPUTER, deviceKind("user-cachy"))
  }

  @Test fun tv() {
    assertEquals(DeviceKind.TV, deviceKind("Living-TV"))
  }

  @Test fun other() {
    assertEquals(DeviceKind.OTHER, deviceKind("unknown"))
    assertEquals(DeviceKind.OTHER, deviceKind("10.0.0.40"))
  }

  @Test fun unnamed_when_name_is_an_ip() {
    assertEquals(true, unnamed(LanDevice("10.0.0.40", "10.0.0.40")))
    assertEquals(true, unnamed(LanDevice("10.0.0.7", "10.0.0.8")))
    assertEquals(false, unnamed(LanDevice("smart-kettle-v2", "10.0.0.41")))
  }
}
