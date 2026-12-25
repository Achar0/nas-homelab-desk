package it.achar0.desk

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.achar0.desk.ui.DeskColors
import it.achar0.desk.ui.DeskType
import it.achar0.desk.ui.Inter
import it.achar0.desk.ui.Motion
import it.achar0.desk.ui.RollingClock
import it.achar0.desk.ui.pressable
import it.achar0.desk.ui.reducedMotion
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

internal val IT = Locale.ITALIAN
internal val HM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private const val SWEEP_MS = 33L   // 30 times a second: the hand moves by less than 2 pixels

private val DialNumerals = listOf(
  "12" to -90.0,
  "3" to 0.0,
  "6" to 90.0,
  "9" to 180.0,
)

/** Everything the screen shows, gathered by MainActivity. */
data class DeskState(
  val now: ZonedDateTime,
  val plan: Plan?,             // null: no calendar permission
  val desk: Desk?,
  val nas: Pair<String, Boolean>,
  val battery: Battery?,
  val driftX: Dp,
  val driftY: Dp,
  val update: Int? = null,     // a downloaded version waiting for a tap
  val onUpdate: () -> Unit = {},
  val autostart: Boolean = false,   // remind to turn HyperOS autostart back on
  val onAutostart: () -> Unit = {},
  val onPlan: () -> Unit = {},
  val onWeather: () -> Unit = {},
  val onNas: () -> Unit = {},
)

private fun actionOf(s: DeskState): Pair<String, () -> Unit>? =
  s.update?.let { "Aggiorna a v$it ›" to s.onUpdate }
    ?: if (s.autostart) "Riattiva l'avvio automatico ›" to s.onAutostart else null

private fun leaveOf(s: DeskState): Leave? = leave(s.desk?.trip, s.plan, s.now.toInstant().toEpochMilli(), s.now.zone)

private fun weatherLabel(icon: String?, temp: Int): String =
  if (icon.isNullOrEmpty()) "$temp°" else "$icon $temp°"

/** Page 0: vertical pager over the three clock faces (Classico, Grande, Analogico) with right-edge dots. */
@Composable
fun DeskFaces(
  s: DeskState,
  face: Int,
  dotsVisible: Boolean,
  pageShown: Boolean,
  onFaceSettled: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val reduce = reducedMotion()
  val vPager = rememberPagerState(initialPage = face.coerceIn(0, 2)) { 3 }

  LaunchedEffect(face) {
    val target = face.coerceIn(0, 2)
    if (vPager.settledPage != target && !vPager.isScrollInProgress) {
      vPager.scrollToPage(target)
    }
  }

  var prevSettled by remember { mutableIntStateOf(vPager.settledPage) }
  LaunchedEffect(vPager.settledPage) {
    if (vPager.settledPage != prevSettled) {
      prevSettled = vPager.settledPage
      onFaceSettled(vPager.settledPage)
    }
  }

  Box(modifier.fillMaxSize().background(Color.Black)) {
    VerticalPager(vPager, Modifier.fillMaxSize()) { i ->
      when (i) {
        0 -> DeskScreen(s)
        1 -> GrandeFace(s)
        else -> AnalogicoFace(s, active = pageShown && vPager.settledPage == 2)
      }
    }

    val dotsAlpha by animateFloatAsState(
      targetValue = if (dotsVisible) 1f else 0f,
      animationSpec = if (reduce) snap() else Motion.gentle,
      label = "faceDotsFade",
    )
    Column(
      Modifier.align(Alignment.CenterEnd)
        .offset(s.driftX, s.driftY)
        .padding(end = 10.dp)
        .graphicsLayer { alpha = dotsAlpha.coerceIn(0f, 1f) },
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      repeat(3) { i ->
        val active = i == vPager.currentPage
        val heightDp by animateFloatAsState(
          targetValue = if (active) 18f else 6f,
          animationSpec = if (reduce) snap() else Motion.snappy,
          label = "faceDotHeight",
        )
        val dotAlpha by animateFloatAsState(
          targetValue = if (active) 0.80f else 0.25f,
          animationSpec = if (reduce) snap() else Motion.snappy,
          label = "faceDotAlpha",
        )
        Box(
          Modifier.width(6.dp)
            .height(heightDp.coerceAtLeast(1f).dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = dotAlpha.coerceIn(0f, 1f))),
        )
      }
    }
  }
}

/** Face 0 — Classico. */
@Composable
fun DeskScreen(s: DeskState, modifier: Modifier = Modifier) {
  Box(modifier.fillMaxSize().background(Color.Black)) {
    Row(
      Modifier.fillMaxSize().offset(s.driftX, s.driftY).padding(horizontal = 40.dp, vertical = 24.dp),
      horizontalArrangement = Arrangement.spacedBy(40.dp),
    ) {
      Column(Modifier.weight(1.6f).fillMaxHeight()) {
        Text(dateLine(s.now), style = DeskType.Body, color = DeskColors.Secondary)
        s.battery?.let { b -> banner(b.level, b.charging) }?.let {
          Spacer(Modifier.height(10.dp))
          Text(it, style = DeskType.Callout.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"), color = DeskColors.Orange)
        }
        Spacer(Modifier.height(22.dp))
        Column(Modifier.fillMaxWidth().pressable(s.onPlan)) {
          PlanColumn(s.plan, s.now, leaveOf(s))
        }
      }
      Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.End) {
        BatteryLine(s.battery)
        Spacer(Modifier.weight(1f))
        RollingClock(s.now.format(HM), style = DeskType.Clock, color = DeskColors.Label)
        Spacer(Modifier.height(8.dp))
        WeatherBlock(s.desk, s.onWeather)
        Spacer(Modifier.weight(1f))
        actionOf(s)?.let { (label, onTap) ->
          Text(
            label,
            style = DeskType.Callout.copy(fontFeatureSettings = "tnum"),
            color = DeskColors.Orange,
            textAlign = TextAlign.End,
            modifier = Modifier.pressable(onTap).padding(vertical = 8.dp),
          )
        }
        Text(
          s.nas.first,
          style = DeskType.Callout.copy(fontFeatureSettings = "tnum"),
          color = if (s.nas.second) DeskColors.Orange else DeskColors.Secondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.End,
          modifier = Modifier.pressable(s.onNas),
        )
      }
    }
  }
}

/** Face 1 — Grande. */
@Composable
fun GrandeFace(s: DeskState, modifier: Modifier = Modifier) {
  val leave = leaveOf(s)?.takeIf { it.near }
  val head = leave?.line ?: headline(s.plan, s.now.toInstant().toEpochMilli(), s.now.zone)
  val weather = s.desk?.temp?.let { weatherLabel(s.desk.icon, it) }
  val batBanner = s.battery?.let { banner(it.level, it.charging) }
  val action = actionOf(s)
  val nasWarn = s.nas.takeIf { it.second }?.first

  Box(modifier.fillMaxSize().background(Color.Black)) {
    Column(
      Modifier.fillMaxSize()
        .offset(s.driftX, s.driftY)
        .padding(horizontal = 40.dp, vertical = 18.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(dateLine(s.now), style = DeskType.Caption, color = DeskColors.Secondary, maxLines = 1)
      Spacer(Modifier.weight(1f))
      RollingClock(
        text = s.now.format(HM),
        style = DeskType.ClockHuge.copy(lineHeight = 220.sp),
        color = DeskColors.Label,
      )
      if (head != null || weather != null) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
        ) {
          if (head != null) {
            Text(
              head,
              style = DeskType.Body.copy(fontFeatureSettings = "tnum"),
              color = when {
                leave == null -> DeskColors.Secondary
                leave.warning -> DeskColors.Orange
                else -> DeskColors.Label
              },
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false).pressable(s.onPlan),
            )
          }
          if (head != null && weather != null) {
            Text(" · ", style = DeskType.Body, color = DeskColors.Secondary, maxLines = 1)
          }
          if (weather != null) {
            Text(
              weather,
              style = DeskType.Body.copy(fontFeatureSettings = "tnum"),
              color = DeskColors.Secondary,
              maxLines = 1,
              modifier = Modifier.pressable(s.onWeather),
            )
          }
        }
      }
      Spacer(Modifier.weight(1f))
      if (batBanner != null || action != null || nasWarn != null) {
        Row(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (batBanner != null) {
            Text(
              batBanner,
              style = DeskType.Callout.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
              color = DeskColors.Orange,
              maxLines = 1,
            )
          }
          action?.let { (label, onTap) ->
            Text(
              label,
              style = DeskType.Callout.copy(fontFeatureSettings = "tnum"),
              color = DeskColors.Orange,
              maxLines = 1,
              modifier = Modifier.pressable(onTap).padding(vertical = 4.dp),
            )
          }
          if (nasWarn != null) {
            Text(
              nasWarn,
              style = DeskType.Callout.copy(fontFeatureSettings = "tnum"),
              color = DeskColors.Orange,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false).pressable(s.onNas),
            )
          }
        }
      }
    }
  }
}

/** Face 2 — Analogico. Sweeps smoothly only while active (`page 0` settled and `Analogico` settled). */
@Composable
fun AnalogicoFace(
  s: DeskState,
  modifier: Modifier = Modifier,
  active: Boolean = true,
) {
  val reduce = reducedMotion()
  val staticMs = s.now.toInstant().toEpochMilli()
  // Remembered as long as the loop that writes it: with one per minute, the hand stopped after the first minute
  var nowMs by remember(active) { mutableLongStateOf(System.currentTimeMillis()) }

  LaunchedEffect(active, reduce) {
    if (!active) return@LaunchedEffect
    val step = if (reduce) 1_000L else SWEEP_MS
    while (true) {
      val t = System.currentTimeMillis()
      nowMs = t - t % step
      delay(step - t % step)
    }
  }

  val minuteKey by remember(active, staticMs) {
    derivedStateOf { (if (active) nowMs else staticMs) / 60_000L }
  }
  val zdt = remember(minuteKey, s.now.zone) {
    Instant.ofEpochMilli(minuteKey * 60_000L).atZone(s.now.zone)
  }
  val digitalText = remember(minuteKey, s.now.zone) { zdt.format(HM) }
  val head = headline(s.plan, staticMs, s.now.zone)
  val leave = leaveOf(s)?.takeIf { it.near }

  Box(modifier.fillMaxSize().background(Color.Black)) {
    Row(
      Modifier.fillMaxSize()
        .offset(s.driftX, s.driftY)
        .padding(horizontal = 40.dp, vertical = 24.dp),
      horizontalArrangement = Arrangement.spacedBy(44.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      AnalogDial(
        timeMs = { if (active) nowMs else staticMs },
        offsetSeconds = zdt.offset.totalSeconds,
        reduce = reduce,
        // inset so the drift never pushes the dial onto the screen edge
        modifier = Modifier.fillMaxHeight().padding(vertical = 16.dp).aspectRatio(1f, matchHeightConstraintsFirst = true),
      )
      Column(Modifier.weight(1f).fillMaxHeight()) {
        Row(
          Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            dateLine(zdt),
            style = DeskType.Callout,
            color = DeskColors.Secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          BatteryLine(s.battery)
        }
        s.battery?.let { b -> banner(b.level, b.charging) }?.let {
          Spacer(Modifier.height(6.dp))
          Text(
            it,
            style = DeskType.Caption.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
            color = DeskColors.Orange,
          )
        }
        Spacer(Modifier.height(10.dp))
        RollingClock(
          text = digitalText,
          style = DeskType.Title,
          color = DeskColors.Label,
        )
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().pressable(s.onPlan)) {
          if (leave != null) {
            LeaveLines(leave, DeskType.Body)
          } else if (head == null) {
            Line("Permesso calendario mancante", DeskColors.Orange, DeskType.Body)
          } else {
            Line(
              head,
              if (s.plan?.current == null && s.plan?.next.isNullOrEmpty()) DeskColors.Secondary else DeskColors.Label,
              DeskType.Body.copy(fontFeatureSettings = "tnum"),
            )
          }
        }
        if (s.desk?.temp != null) {
          Spacer(Modifier.height(14.dp))
          Column(Modifier.pressable(s.onWeather)) {
            Text(
              weatherLabel(s.desk.icon, s.desk.temp),
              style = DeskType.Body.copy(fontSize = 26.sp, fontFeatureSettings = "tnum"),
              color = DeskColors.Label,
            )
            s.desk.tip?.let {
              Line(it, DeskColors.Secondary, DeskType.Caption)
            }
          }
        }
        Spacer(Modifier.weight(1f))
        actionOf(s)?.let { (label, onTap) ->
          Text(
            label,
            style = DeskType.Callout.copy(fontFeatureSettings = "tnum"),
            color = DeskColors.Orange,
            modifier = Modifier.pressable(onTap).padding(vertical = 6.dp),
          )
        }
        Text(
          s.nas.first,
          style = DeskType.Callout.copy(fontFeatureSettings = "tnum"),
          color = if (s.nas.second) DeskColors.Orange else DeskColors.Secondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.pressable(s.onNas),
        )
      }
    }
  }
}

/** The dial is drawn once, in a layer of its own; only the hands are drawn again as they move. */
@Composable
private fun AnalogDial(
  timeMs: () -> Long,
  offsetSeconds: Int,
  reduce: Boolean,
  modifier: Modifier = Modifier,
) = Box(modifier) {
  val textMeasurer = rememberTextMeasurer()
  val density = LocalDensity.current
  Canvas(Modifier.fillMaxSize().graphicsLayer()) {
    val r = size.minDimension / 2f
    if (r <= 0f) return@Canvas
    val center = Offset(size.width / 2f, size.height / 2f)

    for (i in 0 until 60) {
      val major = i % 5 == 0
      val rad = Math.toRadians((i * 6 - 90).toDouble())
      val cosA = cos(rad).toFloat()
      val sinA = sin(rad).toFloat()
      val rOut = r * 0.98f
      val rIn = if (major) r * 0.87f else r * 0.93f
      drawLine(
        color = if (major) DeskColors.Label else DeskColors.Tertiary,
        start = Offset(center.x + cosA * rIn, center.y + sinA * rIn),
        end = Offset(center.x + cosA * rOut, center.y + sinA * rOut),
        strokeWidth = if (major) r * 0.018f else r * 0.010f,
        cap = StrokeCap.Round,
      )
    }

    val fontSp = with(density) { (r * 0.165f).toSp() }
    val numeralStyle = TextStyle(
      fontFamily = Inter,
      fontWeight = FontWeight.Light,
      fontSize = fontSp,
      color = DeskColors.Secondary,
      fontFeatureSettings = "tnum",
    )
    val rNum = r * 0.71f
    for ((label, deg) in DialNumerals) {
      val layout = textMeasurer.measure(label, numeralStyle)
      val rad = Math.toRadians(deg)
      val nx = center.x + cos(rad).toFloat() * rNum - layout.size.width / 2f
      val ny = center.y + sin(rad).toFloat() * rNum - layout.size.height / 2f
      drawText(layout, topLeft = Offset(nx, ny))
    }
  }
  Canvas(Modifier.fillMaxSize().graphicsLayer()) {
    val r = size.minDimension / 2f
    if (r <= 0f) return@Canvas
    val center = Offset(size.width / 2f, size.height / 2f)
    val ms = timeMs()
    val localDayMs = Math.floorMod(ms + offsetSeconds * 1_000L, 86_400_000L)
    val totalSec = if (reduce) (localDayMs / 1_000L).toFloat() else localDayMs / 1_000f

    val hourRad = Math.toRadians(((totalSec / 3600f) % 12f) * 30.0 - 90.0)
    val minRad = Math.toRadians(((totalSec / 60f) % 60f) * 6.0 - 90.0)
    val secRad = Math.toRadians((totalSec % 60f) * 6.0 - 90.0)

    drawLine(
      color = Color.White,
      start = center,
      end = Offset(center.x + cos(hourRad).toFloat() * (r * 0.50f), center.y + sin(hourRad).toFloat() * (r * 0.50f)),
      strokeWidth = r * 0.044f,
      cap = StrokeCap.Round,
    )
    drawLine(
      color = Color.White,
      start = center,
      end = Offset(center.x + cos(minRad).toFloat() * (r * 0.79f), center.y + sin(minRad).toFloat() * (r * 0.79f)),
      strokeWidth = r * 0.030f,
      cap = StrokeCap.Round,
    )
    val secCos = cos(secRad).toFloat()
    val secSin = sin(secRad).toFloat()
    drawLine(
      color = DeskColors.Orange,
      start = Offset(center.x - secCos * (r * 0.14f), center.y - secSin * (r * 0.14f)),
      end = Offset(center.x + secCos * (r * 0.86f), center.y + secSin * (r * 0.86f)),
      strokeWidth = r * 0.013f,
      cap = StrokeCap.Round,
    )
    drawCircle(color = DeskColors.Orange, radius = r * 0.038f, center = center)
    drawCircle(color = Color.Black, radius = r * 0.016f, center = center)
  }
}

/** Modal card listing every active Home problem when tapping a warning NAS line. */
@Composable
fun AttentionCard(problems: List<String>, modifier: Modifier = Modifier) {
  Column(
    modifier
      .width(560.dp)
      .clip(RoundedCornerShape(22.dp))
      .background(DeskColors.Fill)
      .padding(28.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        painter = painterResource(R.drawable.sym_error),
        contentDescription = null,
        tint = DeskColors.Orange,
        modifier = Modifier.size(32.dp),
      )
      Text("Attenzione", style = DeskType.Title, color = DeskColors.Label)
    }
    Spacer(Modifier.height(20.dp))
    Column(
      Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      problems.forEach { title ->
        Row(
          verticalAlignment = Alignment.Top,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            Modifier.padding(top = 10.dp)
              .size(8.dp)
              .clip(CircleShape)
              .background(DeskColors.Orange),
          )
          Text(
            title,
            style = DeskType.Body,
            color = DeskColors.Label,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
    Spacer(Modifier.height(20.dp))
    Text("Dettagli su Home", style = DeskType.Footnote, color = DeskColors.Secondary)
  }
}

private fun dateLine(now: ZonedDateTime): String {
  val day = now.dayOfWeek.getDisplayName(DateTextStyle.FULL, IT).replaceFirstChar { it.uppercase() }
  return "$day ${now.dayOfMonth} ${now.month.getDisplayName(DateTextStyle.FULL, IT)}"
}

internal fun hm(ms: Long, zone: ZoneId) = Instant.ofEpochMilli(ms).atZone(zone).format(HM)

/** When to leave home, what to take and when it arrives. */
@Composable
private fun LeaveLines(l: Leave, headStyle: TextStyle) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
  val small = DeskType.Caption.copy(fontFeatureSettings = "tnum")
  Line(l.head, if (l.warning) DeskColors.Orange else DeskColors.Label, headStyle.copy(fontFeatureSettings = "tnum"))
  Line(unbroken(l.way), DeskColors.Secondary, small)
  Line(l.note, if (l.alert) DeskColors.Orange else DeskColors.Secondary, small)
}

@Composable
private fun PlanColumn(plan: Plan?, now: ZonedDateTime, leave: Leave?) {
  if (leave != null) {
    LeaveLines(leave, DeskType.Title)
    Spacer(Modifier.height(22.dp))
  }
  if (plan == null) return Line("Permesso calendario mancante", DeskColors.Orange, DeskType.Body)
  plan.allDay.firstOrNull()?.let {
    Line(plan.allDay.joinToString(" · ") { b -> b.title }, DeskColors.Secondary, DeskType.Caption)
    Spacer(Modifier.height(14.dp))
  }
  val cur = plan.current
  if (cur != null) {
    Row(verticalAlignment = Alignment.Top) {
      Dot(cur.color, 14.dp, Modifier.padding(top = 12.dp))
      Spacer(Modifier.width(14.dp))
      Text("ORA", style = DeskType.Caption.copy(fontWeight = FontWeight.SemiBold), color = DeskColors.Secondary, modifier = Modifier.padding(top = 8.dp))
      Spacer(Modifier.width(12.dp))
      Line(cur.title, DeskColors.Label, DeskType.Title)
    }
    Spacer(Modifier.height(12.dp))
    Progress(cur, now.toInstant().toEpochMilli())
    Spacer(Modifier.height(6.dp))
    Text("fino alle ${hm(cur.end, now.zone)}", style = DeskType.Caption.copy(fontFeatureSettings = "tnum"), color = DeskColors.Secondary, modifier = Modifier.padding(start = 28.dp))
    Spacer(Modifier.height(24.dp))
  }
  if (plan.tomorrow && plan.next.isNotEmpty()) {
    Text("DOMANI", style = DeskType.Footnote.copy(fontWeight = FontWeight.SemiBold), color = DeskColors.Secondary)
    Spacer(Modifier.height(10.dp))
  }
  if (cur == null && plan.next.isEmpty() && leave == null) {
    Line("Niente in programma", DeskColors.Secondary, DeskType.Body.copy(fontSize = 26.sp))
  }
  (if (leave == null) plan.next else plan.nextBelowLeave()).forEach { b ->
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(bottom = 14.dp)) {
      Dot(b.color, 10.dp, Modifier.padding(top = 10.dp))
      Spacer(Modifier.width(16.dp))
      Text(hm(b.start, now.zone), style = DeskType.Body.copy(fontFeatureSettings = "tnum"), color = DeskColors.Secondary)
      Spacer(Modifier.width(14.dp))
      Line(b.title, DeskColors.Label, DeskType.Body)
    }
  }
}

@Composable
internal fun Line(
  text: String,
  color: Color,
  style: TextStyle = DeskType.Body,
  align: TextAlign? = null,
) = Text(text, style = style, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = align)

@Composable
internal fun Dot(color: Int, size: Dp, modifier: Modifier = Modifier) =
  Box(modifier.size(size).clip(CircleShape).background(if (color == 0) DeskColors.Secondary else Color(color)))

@Composable
private fun Progress(b: Block, now: Long) {
  val reduce = reducedMotion()
  val target = ((now - b.start).toFloat() / (b.end - b.start).coerceAtLeast(1)).coerceIn(0f, 1f)
  val f by animateFloatAsState(
    targetValue = target,
    animationSpec = if (reduce) snap() else Motion.gentle,
    label = "blockProgress",
  )
  Box(Modifier.padding(start = 28.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(DeskColors.Fill)) {
    Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (b.color == 0) DeskColors.Label else Color(b.color)))
  }
}

@Composable
private fun BatteryLine(b: Battery?) {
  if (b == null) return
  val color = when {
    b.level <= LOW && !b.charging -> DeskColors.Red
    b.charging -> DeskColors.Green
    else -> DeskColors.Secondary
  }
  Text((if (b.charging) "⚡ " else "") + "${b.level}%", style = DeskType.Callout.copy(fontFeatureSettings = "tnum"), color = color)
}

@Composable
private fun WeatherBlock(d: Desk?, onClick: () -> Unit) {
  if (d?.temp == null) return
  Column(Modifier.pressable(onClick), horizontalAlignment = Alignment.End) {
    Text(weatherLabel(d.icon, d.temp), style = DeskType.Title.copy(fontSize = 34.sp, fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum"), color = DeskColors.Label)
    d.tip?.let { Line(it, DeskColors.Secondary, DeskType.Callout, align = TextAlign.End) }
  }
}
