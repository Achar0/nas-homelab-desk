package it.achar0.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.achar0.desk.ui.DeskColors
import it.achar0.desk.ui.DeskType
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.TextStyle as DateTextStyle
import kotlin.math.roundToInt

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

@Composable
fun CalendarPage(agenda: Agenda?, now: ZonedDateTime, drift: Pair<Dp, Dp>) = Page("Calendario", now, drift, null) {
  if (agenda == null) return@Page Line("Permesso calendario mancante", DeskColors.Orange, DeskType.Body)
  val ms = now.toInstant().toEpochMilli()
  val tomorrow = now.plusDays(1)
  Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
    DayColumn("Oggi", agenda.todayAllDay, agenda.today, ms, now, Modifier.weight(1f))
    val name = tomorrow.dayOfWeek.getDisplayName(DateTextStyle.FULL, IT)
    DayColumn("Domani · $name ${tomorrow.dayOfMonth}", agenda.tomorrowAllDay, agenda.tomorrow, ms, now, Modifier.weight(1f))
  }
}

@Composable
private fun DayColumn(title: String, allDay: List<Block>, blocks: List<Block>, ms: Long, now: ZonedDateTime, modifier: Modifier) {
  Column(modifier.fillMaxHeight().verticalScroll(rememberScrollState())) {
    Text(title, style = DeskType.Body.copy(fontSize = 24.sp, fontWeight = FontWeight.Medium), color = DeskColors.Label)
    Spacer(Modifier.height(10.dp))
    if (allDay.isNotEmpty()) {
      Line(allDay.joinToString(" · ") { it.title }, DeskColors.Secondary, DeskType.Caption)
      Spacer(Modifier.height(12.dp))
    }
    if (blocks.isEmpty()) Line("Niente in programma", DeskColors.Secondary, DeskType.Body)
    blocks.forEach { EventRow(it, ms, now) }
  }
}

@Composable
private fun EventRow(b: Block, ms: Long, now: ZonedDateTime) {
  val running = b.start <= ms && ms < b.end
  val past = b.end <= ms
  Row(Modifier.alpha(if (past) 0.4f else 1f).padding(bottom = 12.dp), verticalAlignment = Alignment.Top) {
    Dot(b.color, 10.dp, Modifier.padding(top = 10.dp))
    Spacer(Modifier.width(14.dp))
    Text(
      if (running) "ORA" else "${hm(b.start, now.zone)}–${hm(b.end, now.zone)}",
      style = DeskType.Callout.copy(
        fontWeight = if (running) FontWeight.SemiBold else FontWeight.Normal,
        fontFeatureSettings = "tnum",
      ),
      color = if (running) DeskColors.Label else DeskColors.Secondary,
      modifier = Modifier.width(130.dp).padding(top = 2.dp),
    )
    Column {
      Line(b.title, DeskColors.Label, if (running) DeskType.Body.copy(fontWeight = FontWeight.Medium) else DeskType.Body)
      if (running) Text("fino alle ${hm(b.end, now.zone)}", style = DeskType.Caption.copy(fontFeatureSettings = "tnum"), color = DeskColors.Secondary)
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
