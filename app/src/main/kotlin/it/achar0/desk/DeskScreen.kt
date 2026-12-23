package it.achar0.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.achar0.desk.ui.DeskColors
import it.achar0.desk.ui.DeskType
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale

internal val IT = Locale.ITALIAN
internal val HM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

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
)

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
        PlanColumn(s.plan, s.now)
      }
      Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.End) {
        BatteryLine(s.battery)
        Spacer(Modifier.weight(1f))
        Text(s.now.format(HM), style = DeskType.Clock, color = DeskColors.Label, maxLines = 1)
        Spacer(Modifier.height(8.dp))
        WeatherBlock(s.desk)
        Spacer(Modifier.weight(1f))
        val action = s.update?.let { "Aggiorna a v$it ›" to s.onUpdate }
          ?: if (s.autostart) "Riattiva l'avvio automatico ›" to s.onAutostart else null
        action?.let { (label, onTap) ->
          Text(
            label,
            style = DeskType.Callout.copy(fontFeatureSettings = "tnum"),
            color = DeskColors.Orange,
            textAlign = TextAlign.End,
            modifier = Modifier.clickable(onClick = onTap).padding(vertical = 8.dp),
          )
        }
        Text(
          s.nas.first,
          style = DeskType.Callout.copy(fontFeatureSettings = "tnum"),
          color = if (s.nas.second) DeskColors.Orange else DeskColors.Secondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.End,
        )
      }
    }
  }
}

private fun dateLine(now: ZonedDateTime): String {
  val day = now.dayOfWeek.getDisplayName(DateTextStyle.FULL, IT).replaceFirstChar { it.uppercase() }
  return "$day ${now.dayOfMonth} ${now.month.getDisplayName(DateTextStyle.FULL, IT)}"
}

internal fun hm(ms: Long, zone: ZoneId) = Instant.ofEpochMilli(ms).atZone(zone).format(HM)

@Composable
private fun PlanColumn(plan: Plan?, now: ZonedDateTime) {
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
  if (cur == null && plan.next.isEmpty()) {
    Line("Niente in programma", DeskColors.Secondary, DeskType.Body.copy(fontSize = 26.sp))
  }
  plan.next.forEach { b ->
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
  val f = ((now - b.start).toFloat() / (b.end - b.start).coerceAtLeast(1)).coerceIn(0f, 1f)
  Box(Modifier.padding(start = 28.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(DeskColors.Fill)) {
    Box(Modifier.fillMaxWidth(f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (b.color == 0) DeskColors.Label else Color(b.color)))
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
private fun WeatherBlock(d: Desk?) {
  if (d?.temp == null) return
  Text("${d.icon ?: ""} ${d.temp}°", style = DeskType.Title.copy(fontSize = 34.sp, fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum"), color = DeskColors.Label)
  d.tip?.let { Line(it, DeskColors.Secondary, DeskType.Callout, align = TextAlign.End) }
}
