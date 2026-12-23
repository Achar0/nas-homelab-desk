package it.achar0.desk

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.achar0.desk.ui.DeskColors
import it.achar0.desk.ui.DeskType
import it.achar0.desk.ui.Motion
import it.achar0.desk.ui.pressable
import it.achar0.desk.ui.reducedMotion
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle as DateTextStyle
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val LAN_ROWS = 10   // names per column on the devices screen before a new column starts

/** The last /api/desk/details answer, when it arrived (epoch ms), and how the last fetch went. */
data class DetailsView(val details: Details?, val at: Long, val last: DetailsFetch?)

/** Black page with the drift, a small title, the clock, and "aggiornato alle" when the data is old. */
@Composable
private fun Page(title: String, now: ZonedDateTime, drift: Pair<Dp, Dp>, stale: String?, content: @Composable ColumnScope.() -> Unit) {
  Box(Modifier.fillMaxSize().background(Color.Black)) {
    Column(Modifier.fillMaxSize().offset(drift.first, drift.second).padding(start = 40.dp, end = 40.dp, top = 24.dp, bottom = 28.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title.uppercase(), style = DeskType.Caption.copy(fontWeight = FontWeight.SemiBold), color = DeskColors.Secondary)
        Spacer(Modifier.weight(1f))
        stale?.let {
          Text(it, style = DeskType.Caption.copy(fontFeatureSettings = "tnum"), color = DeskColors.Orange)
          Spacer(Modifier.width(20.dp))
        }
        Text(now.format(HM), style = DeskType.Caption.copy(fontFeatureSettings = "tnum"), color = DeskColors.Secondary)
      }
      Spacer(Modifier.height(20.dp))
      content()
    }
  }
}

/** A page fed by the details endpoint: empty state until the first answer, then the last data. */
@Composable
private fun DetailsPage(
  title: String, v: DetailsView, now: ZonedDateTime, drift: Pair<Dp, Dp>, content: @Composable ColumnScope.(Details) -> Unit,
) {
  val d = v.details
  val stale = d?.let { staleLabel(v.at, now.toInstant().toEpochMilli(), now.zone) }
  Page(title, now, drift, stale) {
    if (d == null) {
      val error = v.last != null && v.last !is DetailsFetch.Ok
      Text(emptyText(v.last), style = DeskType.Title.copy(fontWeight = FontWeight.Normal), color = if (error) DeskColors.Orange else DeskColors.Secondary)
    } else {
      content(d)
    }
  }
}

/** A section the NAS could not read. */
@Composable
private fun Dash() = Text("—", style = DeskType.Title.copy(fontWeight = FontWeight.Normal), color = DeskColors.Secondary)

// ---- 2 Calendar ----

private fun eventColor(color: Int): Color = if (color == 0) DeskColors.Secondary else Color(color)

@Composable
fun CalendarPage(
  agenda: Agenda?,
  now: ZonedDateTime,
  drift: Pair<Dp, Dp>,
  onEvent: (Block) -> Unit = {},
) = Page("Calendario", now, drift, null) {
  if (agenda == null) return@Page Line("Permesso calendario mancante", DeskColors.Orange, DeskType.Body)
  val ms = now.toInstant().toEpochMilli()
  val tomorrow = now.plusDays(1)
  Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
    DayColumn(
      title = "Oggi",
      allDay = agenda.todayAllDay,
      blocks = agenda.today,
      ms = ms,
      now = now,
      isToday = true,
      onEvent = onEvent,
      modifier = Modifier.weight(1f),
    )
    val name = tomorrow.dayOfWeek.getDisplayName(DateTextStyle.FULL, IT)
    DayColumn(
      title = "Domani · $name ${tomorrow.dayOfMonth}",
      allDay = agenda.tomorrowAllDay,
      blocks = agenda.tomorrow,
      ms = ms,
      now = now,
      isToday = false,
      onEvent = onEvent,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun DayColumn(
  title: String,
  allDay: List<Block>,
  blocks: List<Block>,
  ms: Long,
  now: ZonedDateTime,
  isToday: Boolean,
  onEvent: (Block) -> Unit,
  modifier: Modifier,
) {
  val scroll = rememberScrollState()
  var nowY by remember { mutableStateOf(-1) }
  val reduced = reducedMotion()
  // keep the red now line ~40% down the column: re-checked every minute, so a manual scroll returns by itself
  LaunchedEffect(nowY, now.hour * 60 + now.minute) {
    if (nowY < 0 || scroll.isScrollInProgress) return@LaunchedEffect
    val target = (nowY - scroll.viewportSize * 0.4f).roundToInt().coerceAtLeast(0)
    if (reduced) scroll.scrollTo(target) else scroll.animateScrollTo(target, Motion.gentle)
  }
  // title and all-day pills stay pinned; only the timed events scroll
  Column(modifier.fillMaxHeight()) {
    Text(
      title,
      style = DeskType.Body.copy(fontSize = 24.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
      color = DeskColors.Label,
    )
    Spacer(Modifier.height(12.dp))
    if (allDay.isNotEmpty()) {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        allDay.forEach { b -> AllDayPill(b, onClick = { onEvent(b) }) }
      }
      Spacer(Modifier.height(14.dp))
    }
    Column(Modifier.weight(1f).fadeTop(scroll.value > 0).verticalScroll(scroll)) {
    if (blocks.isEmpty()) {
      Line("Niente in programma", DeskColors.Secondary, DeskType.Body)
    } else if (isToday) {
      val (beforeNow, afterNow) = blocks.partition { it.start <= ms }
      beforeNow.forEach { b -> EventRow(b, ms, now, onClick = { onEvent(b) }) }
      Box(Modifier.onGloballyPositioned { nowY = it.positionInParent().y.roundToInt() }) { NowLine(now) }
      afterNow.forEach { b -> EventRow(b, ms, now, onClick = { onEvent(b) }) }
    } else {
      blocks.forEach { b -> EventRow(b, ms, now, onClick = { onEvent(b) }) }
    }
    }
  }
}

/** Soft 24 dp fade at the top edge once content has scrolled under it, instead of a hard cut. */
private fun Modifier.fadeTop(on: Boolean): Modifier = if (!on) this else this
  .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
  .drawWithContent {
    drawContent()
    drawRect(
      Brush.verticalGradient(0f to Color.Transparent, 24.dp.toPx() / size.height to Color.Black),
      blendMode = BlendMode.DstIn,
    )
  }

@Composable
private fun AllDayPill(b: Block, onClick: () -> Unit) {
  Row(
    Modifier
      .pressable(onClick)
      .clip(RoundedCornerShape(14.dp))
      .background(DeskColors.Fill)
      .padding(horizontal = 12.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Dot(b.color, 8.dp)
    Text(
      b.title,
      style = DeskType.Caption,
      color = DeskColors.Label,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun NowLine(now: ZonedDateTime) {
  Row(
    Modifier.fillMaxWidth().padding(bottom = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      Modifier
        .clip(CircleShape)
        .background(DeskColors.Red)
        .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
      Text(
        now.format(HM),
        style = DeskType.Footnote.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
        color = Color.White,
      )
    }
    Spacer(Modifier.width(6.dp))
    Box(Modifier.size(8.dp).clip(CircleShape).background(DeskColors.Red))
    Box(Modifier.weight(1f).height(1.dp).background(DeskColors.Red))
  }
}

@Composable
private fun EventRow(b: Block, ms: Long, now: ZonedDateTime, onClick: () -> Unit) {
  val running = b.start <= ms && ms < b.end
  val past = b.end <= ms
  val color = eventColor(b.color)
  Row(
    Modifier
      .padding(bottom = 14.dp)
      .fillMaxWidth()
      .pressable(onClick)
      .alpha(if (past) 0.4f else 1f)
      .height(IntrinsicSize.Min),
  ) {
    Box(
      Modifier
        .width(4.dp)
        .fillMaxHeight()
        .clip(RoundedCornerShape(2.dp))
        .background(color),
    )
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) {
      Text(
        b.title,
        style = if (running) DeskType.Body.copy(fontWeight = FontWeight.Medium) else DeskType.Body,
        color = DeskColors.Label,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(Modifier.height(3.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (running) {
          Box(
            Modifier
              .clip(CircleShape)
              .background(color)
              .padding(horizontal = 8.dp, vertical = 2.dp),
          ) {
            Text(
              "ORA",
              style = DeskType.Footnote.copy(fontWeight = FontWeight.SemiBold),
              color = Color.Black,
            )
          }
        }
        Text(
          "${hm(b.start, now.zone)}–${hm(b.end, now.zone)}",
          style = DeskType.Caption.copy(fontFeatureSettings = "tnum"),
          color = DeskColors.Secondary,
        )
      }
      if (running) {
        val reduce = reducedMotion()
        val target = ((ms - b.start).toFloat() / (b.end - b.start).coerceAtLeast(1)).coerceIn(0f, 1f)
        val progress by animateFloatAsState(
          targetValue = target,
          animationSpec = if (reduce) snap() else Motion.gentle,
          label = "calendarProgress",
        )
        Spacer(Modifier.height(8.dp))
        Box(
          Modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(RoundedCornerShape(1.5.dp))
            .background(DeskColors.Fill),
        ) {
          Box(
            Modifier
              .fillMaxWidth(progress.coerceIn(0f, 1f))
              .height(3.dp)
              .clip(RoundedCornerShape(1.5.dp))
              .background(color),
          )
        }
      }
    }
  }
}

/** Modal card showing an event's calendar, title, date/time/duration, location, and cleaned description. */
@Composable
fun EventCard(
  block: Block,
  calendar: CalendarSource,
  zone: ZoneId,
  modifier: Modifier = Modifier,
) {
  var details by remember(block.id) { mutableStateOf<EventDetails?>(null) }
  LaunchedEffect(block.id) {
    details = withContext(Dispatchers.IO) { calendar.details(block.id) }
  }

  val startZdt = remember(block.start, zone) { Instant.ofEpochMilli(block.start).atZone(zone) }
  val dateText = remember(startZdt) {
    val day = startZdt.dayOfWeek.getDisplayName(DateTextStyle.FULL, IT).replaceFirstChar { it.uppercase() }
    "$day ${startZdt.dayOfMonth} ${startZdt.month.getDisplayName(DateTextStyle.FULL, IT)}"
  }
  val timeText = remember(block.start, block.end, block.allDay, zone) {
    if (block.allDay) {
      "Tutto il giorno"
    } else {
      "${hm(block.start, zone)}–${hm(block.end, zone)} · ${duration(block.end - block.start)}"
    }
  }
  val calendarName = details?.calendar?.trim().orEmpty()
  val location = details?.location?.trim().orEmpty()
  val description = remember(details?.description) {
    details?.description?.let { cleanDescription(it) }.orEmpty()
  }

  Column(
    modifier
      .width(560.dp)
      .clip(RoundedCornerShape(22.dp))
      .background(DeskColors.Fill)
      .verticalScroll(rememberScrollState())
      .padding(28.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Dot(block.color, 10.dp)
      Text(
        calendarName,
        style = DeskType.Caption,
        color = DeskColors.Secondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Spacer(Modifier.height(10.dp))
    Text(
      block.title,
      style = DeskType.Title,
      color = DeskColors.Label,
      maxLines = 4,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(14.dp))
    Text(
      dateText,
      style = DeskType.Callout.copy(fontFeatureSettings = "tnum"),
      color = DeskColors.Secondary,
    )
    Spacer(Modifier.height(2.dp))
    Text(
      timeText,
      style = DeskType.Callout.copy(fontFeatureSettings = "tnum"),
      color = DeskColors.Secondary,
    )
    if (location.isNotEmpty()) {
      Spacer(Modifier.height(14.dp))
      Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          painter = painterResource(R.drawable.sym_location_on),
          contentDescription = null,
          tint = DeskColors.Secondary,
          modifier = Modifier.padding(top = 2.dp).size(22.dp),
        )
        Text(
          location,
          style = DeskType.Callout,
          color = DeskColors.Label,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    if (description.isNotEmpty()) {
      Spacer(Modifier.height(16.dp))
      Text(
        description,
        style = DeskType.Callout,
        color = DeskColors.Label.copy(alpha = 0.80f),
      )
    }
  }
}

// ---- 3 Weather ----

@Composable
fun WeatherPage(v: DetailsView, now: ZonedDateTime, drift: Pair<Dp, Dp>) = DetailsPage("Meteo", v, now, drift) { d ->
  val w = d.weather ?: return@DetailsPage Dash()
  Row(Modifier.fillMaxWidth()) {
    w.hours.forEach { h ->
      Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${Instant.ofEpochSecond(h.t).atZone(now.zone).hour}", style = DeskType.Caption.copy(fontFeatureSettings = "tnum"), color = DeskColors.Secondary)
        Text(h.icon, style = DeskType.Body.copy(fontSize = 28.sp))
        Text("${h.temp}°", style = DeskType.Body.copy(fontSize = 24.sp, fontFeatureSettings = "tnum"), color = DeskColors.Label)
        Text(if (h.rain > 0) "${h.rain}%" else " ", style = DeskType.Footnote.copy(fontSize = 16.sp, fontFeatureSettings = "tnum"), color = DeskColors.Cyan)
      }
    }
  }
  Spacer(Modifier.height(32.dp))
  w.days.forEach { day ->
    val date = LocalDate.parse(day.date)
    Row(Modifier.padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
      val name = date.dayOfWeek.getDisplayName(DateTextStyle.FULL, IT).replaceFirstChar { it.uppercase() }
      Text("$name ${date.dayOfMonth}", style = DeskType.Body.copy(fontSize = 26.sp), color = DeskColors.Label, modifier = Modifier.width(230.dp))
      Text(day.icon, style = DeskType.Title.copy(fontWeight = FontWeight.Normal), modifier = Modifier.width(64.dp))
      Text("${day.min}° / ${day.max}°", style = DeskType.Body.copy(fontSize = 26.sp, fontFeatureSettings = "tnum"), color = DeskColors.Label, modifier = Modifier.width(170.dp))
      if (day.rain > 0) Text("pioggia ${day.rain}%", style = DeskType.Body.copy(fontFeatureSettings = "tnum"), color = DeskColors.Cyan)
    }
  }
}

// ---- 4 NAS ----

@Composable
fun NasPage(v: DetailsView, now: ZonedDateTime, drift: Pair<Dp, Dp>) = DetailsPage("NAS", v, now, drift) { d ->
  val s = d.storage ?: return@DetailsPage Dash()
  val freeRatio = s.size?.let { s.free.toFloat() / it.coerceAtLeast(1) }
  val raidOk = s.raid?.let { (active, required) -> active >= required }
  val warn = raidOk == false || s.smartOk == false || (freeRatio != null && freeRatio < 0.1f)
  Spacer(Modifier.weight(1f))
  Row {
    Text(bytes(s.free), style = DeskType.Clock, color = DeskColors.Label, modifier = Modifier.alignByBaseline())
    Spacer(Modifier.width(18.dp))
    Text(
      "liberi" + (s.size?.let { " su ${bytes(it)}" } ?: ""),
      style = DeskType.Title.copy(fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum"),
      color = DeskColors.Secondary,
      modifier = Modifier.alignByBaseline(),
    )
  }
  freeRatio?.let { f ->
    Spacer(Modifier.height(16.dp))
    Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(DeskColors.Fill)) {
      Box(Modifier.fillMaxWidth((1 - f).coerceIn(0f, 1f)).height(10.dp).clip(RoundedCornerShape(5.dp)).background(if (warn) DeskColors.Orange else DeskColors.Label))
    }
  }
  Spacer(Modifier.height(28.dp))
  val parts = listOfNotNull(
    s.raid?.let { (a, r) -> "RAID $a/$r " + if (a >= r) "ok" else "degradato" },
    s.temps.takeIf { it.isNotEmpty() }?.joinToString(" ", prefix = "dischi ") { "$it°" },
    s.smartOk?.let { if (it) "SMART ok" else "SMART: errori" },
  )
  Text(
    parts.joinToString(" · ").ifEmpty { "—" },
    style = DeskType.Body.copy(fontSize = 26.sp, fontFeatureSettings = "tnum"),
    color = if (warn) DeskColors.Orange else DeskColors.Secondary,
  )
  Spacer(Modifier.weight(1f))
}

// ---- 5 Network ----

@Composable
fun NetworkPage(v: DetailsView, now: ZonedDateTime, drift: Pair<Dp, Dp>) = DetailsPage("Rete", v, now, drift) { d ->
  val n = d.network ?: return@DetailsPage Dash()
  Spacer(Modifier.weight(1f))
  val internet = (n.down?.let(::bits) ?: "—") +
    (n.median?.let { " (di solito ${bits(it)})" } ?: "") +
    (n.ping?.let { " · ping ${it.roundToInt()} ms" } ?: "")
  NetRow("Internet", internet)
  NetRow("NAS adesso", if (n.rx == null && n.tx == null) "—" else "↓ ${n.rx?.let(::bits) ?: "—"}   ↑ ${n.tx?.let(::bits) ?: "—"}")
  NetRow("Netwatch", n.netwatch?.let(::netwatchText) ?: "—", warn = (n.netwatch ?: 0) > 0)
  Spacer(Modifier.weight(1f))
}

@Composable
private fun NetRow(label: String, value: String, warn: Boolean = false) {
  Row(Modifier.padding(bottom = 26.dp), verticalAlignment = Alignment.Top) {
    Text(label, style = DeskType.Body, color = DeskColors.Secondary, modifier = Modifier.width(190.dp).padding(top = 4.dp))
    Text(
      value,
      style = DeskType.Body.copy(fontSize = 28.sp, fontFeatureSettings = "tnum"),
      color = if (warn) DeskColors.Orange else DeskColors.Label,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

// ---- 6 Devices ----

@Composable
fun DevicesPage(v: DetailsView, now: ZonedDateTime, drift: Pair<Dp, Dp>) = DetailsPage("Dispositivi", v, now, drift) { d ->
  Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
    Column(Modifier.weight(1f)) {
      Text("Tailscale", style = DeskType.Body.copy(fontSize = 24.sp, fontWeight = FontWeight.Medium), color = DeskColors.Label)
      Spacer(Modifier.height(10.dp))
      val ts = d.tailscale
      when {
        ts == null -> Dash()
        ts.isEmpty() -> Line("nessun dispositivo", DeskColors.Secondary, DeskType.Callout)
        else -> ts.forEach { t ->
          Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(10.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(if (t.online) DeskColors.Green else DeskColors.Fill))
            Spacer(Modifier.width(12.dp))
            Text(
              t.name,
              style = DeskType.Callout,
              color = if (t.online) DeskColors.Label else DeskColors.Secondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            if (!t.online) t.seen?.let { Text("  " + ago(it, d.now), style = DeskType.Caption.copy(fontFeatureSettings = "tnum"), color = DeskColors.Secondary) }
          }
        }
      }
    }
    Column(Modifier.weight(2f)) {
      val lan = d.lan
      Text(
        "In casa" + (lan?.let { " (${it.size})" } ?: ""),
        style = DeskType.Body.copy(fontSize = 24.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
        color = DeskColors.Label,
      )
      Spacer(Modifier.height(10.dp))
      when {
        lan == null -> Dash()
        lan.isEmpty() -> Line("nessun dispositivo visto", DeskColors.Secondary, DeskType.Callout)
        else -> Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
          lan.chunked(LAN_ROWS).forEach { col ->
            Column(Modifier.weight(1f)) {
              col.forEach {
                Text(
                  it.name,
                  style = DeskType.Caption,
                  color = DeskColors.Label,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.padding(bottom = 4.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}
