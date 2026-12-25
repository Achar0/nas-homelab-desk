package it.achar0.desk

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.platform.app.InstrumentationRegistry
import it.achar0.desk.Fixtures.day
import it.achar0.desk.Fixtures.details
import it.achar0.desk.Fixtures.night
import it.achar0.desk.ui.OverlayHost
import it.achar0.desk.ui.nightFilter
import java.io.File
import org.junit.Rule
import org.junit.Test

/**
 * Renders every screen with synthetic data and saves PNGs to the app's external files dir (screens/).
 * Emulator only, through `am instrument` (see README → Testing): connectedAndroidTest would uninstall the app.
 */
class ScreensTest {
  @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

  private val noDrift = 0.dp to 0.dp

  private fun shot(name: String, content: @Composable () -> Unit) {
    rule.runOnUiThread {   // full screen, like the display
      val w = rule.activity.window
      WindowCompat.getInsetsController(w, w.decorView).hide(WindowInsetsCompat.Type.systemBars())
    }
    rule.mainClock.autoAdvance = false   // the sky, the second hand and the draw-ins run frame loops that never idle
    rule.setContent { Box(Modifier.fillMaxSize().background(Color.Black)) { content() } }
    rule.mainClock.advanceTimeBy(2_500)   // arrival animations done
    val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
    val dir = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir("screens")!!
    File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  // ---- main screen faces ----

  @Test fun face_classico() = shot("face_classico") { DeskScreen(Fixtures.state(Fixtures.deskOk, Battery(64, false))) }

  @Test fun face_grande() = shot("face_grande") { GrandeFace(Fixtures.state(Fixtures.deskOk, Battery(64, false))) }

  @Test fun face_analogico() = shot("face_analogico") {
    AnalogicoFace(Fixtures.state(Fixtures.deskOk, Battery(64, false)), active = false)
  }

  @Test fun face_attention() = shot("face_attention") {
    DeskScreen(Fixtures.state(Fixtures.deskProblems, Battery(96, true), update = 99, autostart = true))
  }

  // ---- the time to leave ----

  private val leaving = Fixtures.state(Fixtures.deskOk.copy(trip = Fixtures.trip), Battery(64, false))

  @Test fun leave_classico() = shot("leave_classico") { DeskScreen(leaving) }

  @Test fun leave_grande() = shot("leave_grande") { GrandeFace(leaving) }

  @Test fun leave_analogico() = shot("leave_analogico") { AnalogicoFace(leaving, active = false) }

  @Test fun leave_tomorrow() = shot("leave_tomorrow") {
    DeskScreen(Fixtures.state(Fixtures.deskOk.copy(trip = Fixtures.tripTomorrow), Battery(64, false), now = Fixtures.late))
  }

  @Test fun leave_strike() = shot("leave_strike") {
    DeskScreen(Fixtures.state(Fixtures.deskOk.copy(trip = Fixtures.trip.copy(strike = "ATM di Milano, Trenord")), Battery(64, false)))
  }

  // everything at its longest
  private val cancelled = Fixtures.state(Fixtures.deskProblems.copy(trip = Fixtures.tripCancelled), Battery(12, false), update = 99)

  @Test fun leave_cancelled_classico() = shot("leave_cancelled_classico") { DeskScreen(cancelled) }

  @Test fun leave_cancelled_grande() = shot("leave_cancelled_grande") { GrandeFace(cancelled) }

  @Test fun leave_cancelled_analogico() = shot("leave_cancelled_analogico") { AnalogicoFace(cancelled, active = false) }

  @Test fun attention_card() = shot("attention_card") {
    val s = Fixtures.state(Fixtures.deskProblems, Battery(64, false))
    OverlayHost(card = { AttentionCard(Fixtures.deskProblems.problems) }, onDismiss = {}) { DeskScreen(s) }
  }

  // ---- calendar ----

  @Test fun calendar() = shot("calendar") { CalendarPage(Fixtures.agendaDay, day, noDrift) }

  @Test fun calendar_empty() = shot("calendar_empty") { CalendarPage(Fixtures.agendaEmpty, day, noDrift) }

  @Test fun calendar_no_permission() = shot("calendar_no_permission") { CalendarPage(null, day, noDrift) }

  @Test fun night_calendar() = shot("night_calendar") {
    Box(Modifier.fillMaxSize().nightFilter(1f)) { CalendarPage(Fixtures.agendaDay, day, noDrift) }
  }

  // ---- weather ----

  @Test fun weather_night_rain() = shot("weather_night_rain") {
    WeatherPage(details(weather = Fixtures.weatherNightRain, now = night), night, noDrift, visible = true)
  }

  @Test fun weather_day_clear() = shot("weather_day_clear") { WeatherPage(details(), day, noDrift, visible = true) }

  @Test fun weather_missing() = shot("weather_missing") { WeatherPage(details(weather = null), day, noDrift, visible = true) }

  // ---- NAS ----

  @Test fun nas_ok() = shot("nas_ok") { NasPage(details(), day, noDrift, visible = true) }

  @Test fun nas_degraded() = shot("nas_degraded") {
    NasPage(details(storage = Fixtures.storageDegraded), day, noDrift, visible = true)
  }

  // ---- network ----

  @Test fun network() = shot("network") { NetworkPage(details(), day, noDrift, Fixtures.rx, Fixtures.tx, visible = true) }

  @Test fun network_slow() = shot("network_slow") {
    NetworkPage(details(network = Fixtures.networkSlow), day, noDrift, Fixtures.rx, Fixtures.tx, visible = true)
  }

  @Test fun network_collecting() = shot("network_collecting") {
    NetworkPage(details(), day, noDrift, Fixtures.rx.take(1), Fixtures.tx.take(1), visible = true)
  }

  // ---- devices ----

  @Test fun devices() = shot("devices") { DevicesPage(details(), day, noDrift) }

  @Test fun devices_empty() = shot("devices_empty") {
    DevicesPage(details(ts = emptyList(), lanDevices = emptyList()), day, noDrift)
  }
}
