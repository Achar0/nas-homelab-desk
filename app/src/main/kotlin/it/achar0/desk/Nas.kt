package it.achar0.desk

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.achar0.desk.ui.DeskColors
import it.achar0.desk.ui.DeskType
import it.achar0.desk.ui.arrivalFill
import java.time.ZonedDateTime

private val RING = 250.dp
private val RING_STROKE = 28.dp

@Composable
fun NasPage(v: DetailsView, now: ZonedDateTime, drift: Pair<Dp, Dp>, visible: Boolean) =
  DetailsPage("NAS", v, now, drift) { d ->
    val s = d.storage ?: return@DetailsPage Dash()
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
      FreeRing(s, visible)
      Spacer(Modifier.width(72.dp))
      Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
        s.raid?.let { (active, required) ->
          val ok = active >= required
          StatusRow(
            icon = if (ok) R.drawable.sym_check_circle else R.drawable.sym_error,
            tint = if (ok) DeskColors.Green else DeskColors.Orange,
          ) {
            Text(
              "$active/$required dischi attivi" + if (ok) "" else " · degradato",
              style = DeskType.Body.copy(fontFeatureSettings = "tnum"),
              color = if (ok) DeskColors.Label else DeskColors.Orange,
            )
          }
        }
        s.smartOk?.let { ok ->
          StatusRow(R.drawable.sym_hard_drive, if (ok) DeskColors.Secondary else DeskColors.Orange) {
            Text(
              if (ok) "SMART ok" else "SMART: errori",
              style = DeskType.Body,
              color = if (ok) DeskColors.Label else DeskColors.Orange,
            )
          }
        }
        if (s.temps.isNotEmpty()) {
          StatusRow(R.drawable.sym_device_thermostat, DeskColors.Secondary) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { s.temps.forEach { TempPill(it) } }
          }
        }
      }
    }
  }

/** Apple-Watch-style ring of the used share, free space in the middle. Without a size: just the number. */
@Composable
private fun FreeRing(s: Storage, visible: Boolean) {
  val size = s.size
  val label = if (size == null) "liberi" else "liberi su ${bytes(size)}"
  val centre: @Composable () -> Unit = {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        bytes(s.free),
        style = DeskType.Title.copy(fontSize = 44.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
        color = DeskColors.Label,
        maxLines = 1,
      )
      Text(label, style = DeskType.Caption.copy(fontFeatureSettings = "tnum"), color = DeskColors.Secondary, maxLines = 1)
    }
  }
  if (size == null) {
    Box(Modifier.size(RING), contentAlignment = Alignment.Center) { centre() }
    return
  }
  val freeShare = (s.free.toFloat() / size.coerceAtLeast(1)).coerceIn(0f, 1f)
  val used = 1f - freeShare
  val color = if (freeShare < 0.1f) DeskColors.Orange else DeskColors.Green
  val fill = arrivalFill(used, visible)
  Box(Modifier.size(RING), contentAlignment = Alignment.Center) {
    Canvas(Modifier.fillMaxSize()) {
      val stroke = RING_STROKE.toPx()
      val inset = stroke / 2
      val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
      drawArc(DeskColors.Fill, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
      val sweep = 360f * fill.coerceIn(0f, 1f)
      if (sweep > 0f) {
        drawArc(color, -90f, sweep, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
      }
    }
    centre()
  }
}

@Composable
private fun StatusRow(@DrawableRes icon: Int, tint: Color, content: @Composable () -> Unit) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(28.dp))
    Spacer(Modifier.width(14.dp))
    content()
  }
}

private fun diskColor(t: Int): Color = when {
  t < 45 -> DeskColors.Green
  t < 55 -> DeskColors.Orange
  else -> DeskColors.Red
}

@Composable
private fun TempPill(t: Int) {
  val c = diskColor(t)
  Box(Modifier.clip(CircleShape).background(c.copy(alpha = 0.2f)).padding(horizontal = 14.dp, vertical = 4.dp)) {
    Text("$t°", style = DeskType.Body.copy(fontFeatureSettings = "tnum"), color = c)
  }
}
