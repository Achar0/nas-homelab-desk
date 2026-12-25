package it.achar0.desk

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import it.achar0.desk.ui.Motion
import it.achar0.desk.ui.OverlayHost
import it.achar0.desk.ui.nightFilter
import it.achar0.desk.ui.reducedMotion
import it.achar0.desk.ui.rememberHaptics
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val POLL_MS = 60_000L
private const val DRIFT_DP = 6f      // burn-in care: the whole layout moves a little once a minute
private const val DETAILS_MS = 30_000L   // detail screens refresh this often while shown
private const val PAGES = 6
private const val HOLD_MS = 2_000L   // Settings: two fingers held this long (one finger opened them by accident)
private const val DOTS_HIDE_MS = 3_000L

private sealed interface Card {
  data object Attention : Card
  data class Event(val block: Block) : Card
}

/** Calls `onHold` when two fingers stay down for HOLD_MS; lifting either one first cancels. */
private suspend fun PointerInputScope.twoFingerHold(onHold: () -> Unit) = awaitEachGesture {
  awaitFirstDown(requireUnconsumed = false)
  // Wait for the second finger; the gesture ends here if the first one lifts alone.
  var down = 1
  while (down == 1) down = awaitPointerEvent().changes.count { it.pressed }
  if (down < 2) return@awaitEachGesture
  // AwaitPointerEventScope.withTimeoutOrNull: null means two fingers were still down at HOLD_MS.
  val lifted = withTimeoutOrNull(HOLD_MS) {
    while (awaitPointerEvent().changes.count { it.pressed } >= 2) Unit
  }
  if (lifted == null) onHold()
}

class MainActivity : ComponentActivity() {
  private lateinit var prefs: Prefs
  private lateinit var calendar: CalendarSource

  private var now by mutableStateOf(ZonedDateTime.now())
  private var plan by mutableStateOf<Plan?>(null)
  private var agenda by mutableStateOf<Agenda?>(null)
  private var details by mutableStateOf(DetailsView(null, 0L, null))
  private val rxSeries = Series()
  private val txSeries = Series()
  private var samples by mutableStateOf(emptyList<Double>() to emptyList<Double>())   // NAS ↓/↑ for the live chart
  private var home by mutableIntStateOf(0)   // bumped to send the pager back to the main screen
  private var page = 0                     // the settled page, read by the minute tick
  private var lastTouch = System.currentTimeMillis()
  private var desk by mutableStateOf<Desk?>(null)
  private var deskAt = 0L   // when `desk` arrived
  private var failures by mutableIntStateOf(0)
  private var badToken by mutableStateOf(false)
  private var battery by mutableStateOf<Battery?>(null)
  private var drift by mutableStateOf(0f to 0f)
  private var face by mutableIntStateOf(0)
  private var settings by mutableStateOf(false)
  private var night by mutableStateOf(false)
  private var nightMode = NightMode()
  private var sensorManager: SensorManager? = null
  private var lightSensor: Sensor? = null
  private var resumed = false
  private var lastLux: Float? = null   // light sensors report only on change: a steady dark room sends one value
  private var autostart by mutableStateOf(false)   // "Riattiva l'avvio automatico" after a new version
  private var update by mutableStateOf<Int?>(null)   // downloaded version, shown as "Aggiorna a vN"

  private lateinit var updater: Updater
  private var updateCheckedAt = 0L   // 0: check right after start

  private var reported: Battery? = null
  private var reportedAt = 0L

  private val lightListener = object : SensorEventListener {
    override fun onSensorChanged(event: SensorEvent) {
      if (event.values.isNotEmpty()) {
        lastLux = event.values[0]
        night = nightMode.update(event.values[0], System.currentTimeMillis())
      }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
  }

  private val batteryReceiver = object : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) { intent.toBattery()?.let(::onBattery) }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    prefs = Prefs(this)
    face = prefs.face.coerceIn(0, 2)
    calendar = CalendarSource(this)
    updater = Updater(this)
    sensorManager = getSystemService(SensorManager::class.java)
    lightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)
    autostart = autostartReminder(prefs.seenVersion, updater.installed())
    settings = !prefs.configured
    fullscreen()
    if (checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
      requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), 1)
    }
    registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    Wake.nextMorning(this)

    lifecycleScope.launch { minuteLoop() }
    lifecycleScope.launch { pollLoop() }
    lifecycleScope.launch { nightLoop() }

    setContent {
      // Back closes Settings; on the display it does nothing, so a stray swipe can't leave it
      BackHandler { if (settings) settings = false }
      LaunchedEffect(night) {
        val lp = window.attributes
        lp.screenBrightness = if (night) 0.02f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
      }
      val reduce = reducedMotion()
      val nightProgress by animateFloatAsState(
        targetValue = if (night) 1f else 0f,
        animationSpec = if (reduce) snap() else tween(durationMillis = 1200, easing = LinearOutSlowInEasing),
        label = "nightMode",
      )
      Box(Modifier.fillMaxSize().background(Color.Black).nightFilter(nightProgress)) {
        if (settings) {
          SettingsScreen(
            prefs = prefs,
            updater = updater,
            onReady = { update = it },
            onNightAutoChange = { enabled ->
              prefs.nightAuto = enabled
              if (!enabled) {
                sensorManager?.unregisterListener(lightListener)
                nightMode = NightMode()
                night = false
              } else if (resumed) {
                registerLightSensor()
              }
            },
            onFaceChange = {
              face = it
              prefs.face = it
            },
            lastCrash = Crash.last(this@MainActivity),
            drift = drift.first.dp to drift.second.dp,
          ) { settings = false; lifecycleScope.launch { poll() } }
        } else {
          Pages()
        }
      }
    }
  }

  @Composable
  private fun Pages() {
    val pager = rememberPagerState { PAGES }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val reduce = reducedMotion()
    val d = drift.first.dp to drift.second.dp
    var dotsVisible by remember { mutableStateOf(false) }
    var card by remember { mutableStateOf<Card?>(null) }
    val lastPointerEvent = remember { longArrayOf(0L) }

    LaunchedEffect(home) {
      if (home > 0) {
        card = null
        pager.scrollToPage(0)
      }
    }

    LaunchedEffect(desk) {
      if (card is Card.Attention && !opensAttention(desk)) card = null
    }

    var prevSettled by remember { mutableIntStateOf(pager.settledPage) }
    LaunchedEffect(pager.settledPage) {
      page = pager.settledPage
      if (pager.settledPage != prevSettled) {
        prevSettled = pager.settledPage
        // only a swipe ticks: the idle return to page 0 must not buzz an untouched phone
        if (System.currentTimeMillis() - lastTouch < 2_000L) haptics.tick()
      }
    }

    LaunchedEffect(dotsVisible) {
      while (dotsVisible) {
        val rem = DOTS_HIDE_MS - (System.currentTimeMillis() - lastPointerEvent[0])
        if (rem <= 0L) dotsVisible = false else delay(rem)
      }
    }

    // Screens 3-6 read the details endpoint: now, then every 30 s while one of them is shown
    LaunchedEffect(pager.settledPage in 2 until PAGES) {
      while (pager.settledPage in 2 until PAGES) {
        if (prefs.configured) fetchDetails()
        delay(DETAILS_MS)
      }
    }

    fun goToPage(target: Int) {
      scope.launch {
        if (reduce) pager.scrollToPage(target)
        else pager.animateScrollToPage(target, animationSpec = Motion.gentle)
      }
    }

    val activeCard = card
    OverlayHost(
      card = when {
        activeCard is Card.Attention && opensAttention(desk) -> {
          { AttentionCard(desk?.problems.orEmpty()) }
        }
        activeCard is Card.Event -> {
          { EventCard(activeCard.block, calendar, now.zone) }
        }
        else -> null
      },
      onDismiss = { card = null },
    ) {
      Box(
        Modifier.fillMaxSize().background(Color.Black)
          .pointerInput(Unit) {   // every touch postpones the return to the main screen and shows dots; nothing is consumed
            awaitPointerEventScope {
              while (true) {
                awaitPointerEvent(PointerEventPass.Initial)
                val t = System.currentTimeMillis()
                lastTouch = t
                lastPointerEvent[0] = t
                if (!dotsVisible) dotsVisible = true
              }
            }
          }
          .pointerInput(Unit) { twoFingerHold { settings = true } },
      ) {
        // HyperOS reads edge swipes as "back": claim the edges for the pager (Android allows 200 dp per edge)
        HorizontalPager(pager, Modifier.fillMaxSize().systemGestureExclusion()) { i ->
          Box(
            Modifier.fillMaxSize().graphicsLayer {
              val dist = abs((pager.currentPage + pager.currentPageOffsetFraction) - i).coerceIn(0f, 1f)
              val s = 1f - 0.08f * dist
              scaleX = s
              scaleY = s
              alpha = 1f - 0.5f * dist
            },
          ) {
            when (i) {
              0 -> DeskFaces(
                s = DeskState(
                  now, plan, desk?.forDisplay(now.toInstant().toEpochMilli() - deskAt), nasLine(desk, failures, badToken), battery,
                  d.first, d.second,
                  update, onUpdate = {
                    val ready = update
                    if (ready != null && !updater.install(ready)) {   // no longer in the cache: download it again
                      update = null
                      updateCheckedAt = 0L
                    }
                  },
                  autostart, onAutostart = { prefs.seenVersion = updater.installed(); autostart = false; updater.openAutostartSettings() },
                  onPlan = { goToPage(1) },
                  onWeather = { goToPage(2) },
                  onNas = {
                    if (opensAttention(desk)) {
                      haptics.confirm()
                      card = Card.Attention
                    } else {
                      goToPage(3)
                    }
                  },
                ),
                face = face,
                dotsVisible = dotsVisible,
                pageShown = pager.settledPage == 0,
                onFaceSettled = { newFace ->
                  if (newFace != face) {
                    face = newFace
                    prefs.face = newFace
                    if (System.currentTimeMillis() - lastTouch < 2_000L) haptics.tick()
                  }
                },
              )
              1 -> CalendarPage(
                agenda = agenda,
                now = now,
                drift = d,
                onEvent = { block ->
                  haptics.confirm()
                  card = Card.Event(block)
                },
              )
              2 -> WeatherPage(details, now, d, visible = pager.currentPage == 2)
              3 -> NasPage(details, now, d, visible = pager.currentPage == 3)
              4 -> NetworkPage(details, now, d, samples.first, samples.second, visible = pager.currentPage == 4)
              else -> DevicesPage(details, now, d)
            }
          }
        }

        val dotsAlpha by animateFloatAsState(
          targetValue = if (dotsVisible) 1f else 0f,
          animationSpec = if (reduce) snap() else Motion.gentle,
          label = "dotsFade",
        )
        Row(
          Modifier.align(Alignment.BottomCenter)
            .offset(d.first, d.second)
            .padding(bottom = 10.dp)
            .graphicsLayer { alpha = dotsAlpha.coerceIn(0f, 1f) },
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          repeat(PAGES) { i ->
            val active = i == pager.currentPage
            val widthDp by animateFloatAsState(
              targetValue = if (active) 18f else 6f,
              animationSpec = if (reduce) snap() else Motion.snappy,
              label = "dotWidth",
            )
            val dotAlpha by animateFloatAsState(
              targetValue = if (active) 0.80f else 0.25f,
              animationSpec = if (reduce) snap() else Motion.snappy,
              label = "dotAlpha",
            )
            Box(
              Modifier.width(widthDp.coerceAtLeast(1f).dp)
                .height(6.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = dotAlpha.coerceIn(0f, 1f))),
            )
          }
        }
      }
    }
  }

  private suspend fun fetchDetails() {
    val r = withContext(Dispatchers.IO) { DeskApi(prefs).details() }
    details = if (r is DetailsFetch.Ok) DetailsView(r.details, System.currentTimeMillis(), r) else details.copy(last = r)
    if (r is DetailsFetch.Ok) {
      r.details.network?.let { n ->
        n.rx?.let(rxSeries::add)
        n.tx?.let(txSeries::add)
      }
      samples = rxSeries.values to txSeries.values
    }
  }

  /** Back to the main screen once nobody has touched the display for 5 minutes (and so at 06:00). */
  private fun maybeGoHome(t: Long) {
    if (!idleReturn(lastTouch, t)) return
    if (prefs.configured) settings = false   // left open by mistake
    if (page != 0) home += 1
  }

  override fun onUserInteraction() {
    super.onUserInteraction()
    lastTouch = System.currentTimeMillis()
  }

  /** Re-reads the last light value every 2 s, so a room that stays dark still reaches the 20 s threshold. */
  private suspend fun nightLoop() {
    while (true) {
      delay(2_000L)
      val lux = lastLux
      if (resumed && prefs.nightAuto && lux != null) night = nightMode.update(lux, System.currentTimeMillis())
    }
  }

  private fun registerLightSensor() {
    val sm = sensorManager ?: return
    val sensor = lightSensor ?: return
    sm.unregisterListener(lightListener)
    if (prefs.nightAuto) {
      if (!night) { nightMode = NightMode(); lastLux = null }
      sm.registerListener(lightListener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    }
  }

  override fun onResume() {
    super.onResume()
    resumed = true
    if (!prefs.nightAuto) {
      nightMode = NightMode()
      night = false
    } else {
      registerLightSensor()
    }
    // The 06:00 alarm resumes this same instance (singleTask), so re-arm tomorrow's here. Not in the
    // minute tick: at 06:00:00 it could replace today's alarm before it fires.
    Wake.nextMorning(this)
    fullscreen()
    val t = System.currentTimeMillis()
    maybeGoHome(t)
    tick()
    // at 06:00 the last answer is from 23:00: don't show it until the next turn of pollLoop
    if (deskAt != 0L && t - deskAt > 2 * POLL_MS) lifecycleScope.launch { poll() }
  }

  override fun onPause() {
    resumed = false
    sensorManager?.unregisterListener(lightListener)
    super.onPause()
  }

  override fun onDestroy() {
    unregisterReceiver(batteryReceiver)
    super.onDestroy()
  }

  private fun fullscreen() {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    WindowInsetsControllerCompat(window, window.decorView).run {
      hide(WindowInsetsCompat.Type.systemBars())
      systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
  }

  /** Once a minute: clock, plan, drift, and whether the screen may sleep. */
  private fun tick() {
    now = ZonedDateTime.now()
    val ms = now.toInstant().toEpochMilli()
    val day = 24 * 3600_000L
    lifecycleScope.launch {   // the calendar provider is a disk query: keep it off the main thread
      val blocks = try {
        withContext(Dispatchers.IO) { calendar.blocks(ms - day, ms + 2 * day) }
      } catch (e: RuntimeException) {   // the calendar app is being updated, or its database is busy
        Log.w("Desk", "calendar not read", e)
        return@launch   // the plan of a minute ago
      }
      plan = blocks?.let { plan(it, ms, ZoneId.systemDefault()) }
      agenda = blocks?.let { agenda(it, ms, ZoneId.systemDefault()) }
    }
    maybeGoHome(ms)
    drift = Random.nextFloat() * 2 * DRIFT_DP - DRIFT_DP to Random.nextFloat() * 2 * DRIFT_DP - DRIFT_DP
    if (isAwake(now.toLocalTime())) {
      window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
      window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)   // the normal timeout turns it off
    }
  }

  private suspend fun minuteLoop() {
    while (true) {
      tick()
      delay(60_000L - System.currentTimeMillis() % 60_000L)   // on the minute, so the clock never lags
    }
  }

  private suspend fun pollLoop() {
    while (true) {
      val awake = isAwake(ZonedDateTime.now().toLocalTime())
      if (prefs.configured && awake) poll()
      val t = System.currentTimeMillis()
      if (awake && updateDue(updateCheckedAt, t)) {   // never at night: the screen is off, a prompt would wait unseen
        updateCheckedAt = t
        val r = withContext(Dispatchers.IO) { updater.check() }
        if (r != UpdateResult.Failed) update = (r as? UpdateResult.Ready)?.version
      }
      delay(POLL_MS)
    }
  }

  private suspend fun poll() {
    when (val r = withContext(Dispatchers.IO) { DeskApi(prefs).get() }) {
      is Fetch.Ok -> { desk = r.desk; deskAt = System.currentTimeMillis(); failures = 0; badToken = false }
      Fetch.BadToken -> badToken = true
      is Fetch.Failed, Fetch.Unreachable -> { failures += 1; badToken = false }
    }
  }

  private fun onBattery(b: Battery) {
    battery = b
    val t = System.currentTimeMillis()
    if (!prefs.configured || !shouldReport(reported, b, reportedAt, t)) return
    reported = b
    reportedAt = t
    lifecycleScope.launch(Dispatchers.IO) {
      if (!DeskApi(prefs).postBattery(b.level, b.charging)) reportedAt = 0L   // retry on the next change
    }
  }
}
