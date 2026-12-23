package it.achar0.desk

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.achar0.desk.ui.DeskColors
import it.achar0.desk.ui.DeskType
import it.achar0.desk.ui.Motion
import it.achar0.desk.ui.arrivalFill
import it.achar0.desk.ui.reducedMotion
import java.time.ZonedDateTime
import kotlin.math.roundToInt

@Composable
fun NetworkPage(
  v: DetailsView,
  now: ZonedDateTime,
  drift: Pair<Dp, Dp>,
  rx: List<Double>,
  tx: List<Double>,
  visible: Boolean,
) = DetailsPage("Rete", v, now, drift) { d ->
  val n = d.network ?: return@DetailsPage Dash()
  Row(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).fillMaxHeight()) {
      SectionLabel("Internet")
      Spacer(Modifier.height(4.dp))
      val down = n.down
      if (down == null) Dash() else Internet(down, n.median, visible)
      n.ping?.let {
        Spacer(Modifier.height(18.dp))
        Pill(R.drawable.sym_speed, "ping ${it.roundToInt()} ms", DeskColors.Label, DeskColors.Fill, iconTint = DeskColors.Secondary)
      }
      Spacer(Modifier.weight(1f))
      n.netwatch?.let {
        val c = if (it == 0) DeskColors.Green else DeskColors.Orange
        Pill(R.drawable.sym_shield, netwatchText(it), c, c.copy(alpha = 0.15f))
      }
    }
    Spacer(Modifier.width(56.dp))
    Column(Modifier.weight(1.15f).fillMaxHeight()) {
      SectionLabel("NAS adesso")
      Spacer(Modifier.height(10.dp))
      Row(verticalAlignment = Alignment.CenterVertically) {
        Rate(R.drawable.sym_arrow_downward, n.rx, DeskColors.Cyan)
        Spacer(Modifier.width(28.dp))
        Rate(R.drawable.sym_arrow_upward, n.tx, DeskColors.Green)
      }
      Spacer(Modifier.height(18.dp))
      Sparkline(rx, tx, Modifier.fillMaxWidth().height(150.dp))
    }
  }
}

@Composable
private fun SectionLabel(text: String) = Text(text, style = DeskType.Callout, color = DeskColors.Secondary)

/** Last speedtest: big number + unit, a bar to 110 % of the larger of last and usual, the usual as a marker. */
@Composable
private fun Internet(down: Double, median: Double?, visible: Boolean) {
  val (num, unit) = bitsParts(down)
  Row {
    Text(
      num,
      style = DeskType.Clock.copy(fontSize = 72.sp),
      color = DeskColors.Label,
      maxLines = 1,
      modifier = Modifier.alignByBaseline(),
    )
    Spacer(Modifier.width(12.dp))
    Text(
      unit,
      style = DeskType.Title.copy(fontWeight = FontWeight.Normal),
      color = DeskColors.Secondary,
      maxLines = 1,
      modifier = Modifier.alignByBaseline(),
    )
  }
  Spacer(Modifier.height(10.dp))
  val scale = 1.1 * maxOf(down, median ?: down)
  val target = if (scale > 0) (down / scale).toFloat() else 0f
  val slow = median != null && down < median / 2
  val fill = arrivalFill(target, visible)
  val mark = median?.let { if (scale > 0) (it / scale).toFloat().coerceIn(0f, 1f) else 0f }
  Canvas(Modifier.fillMaxWidth().height(18.dp)) {
    val barH = 10.dp.toPx()
    val top = (size.height - barH) / 2
    val r = CornerRadius(barH / 2, barH / 2)
    drawRoundRect(DeskColors.Fill, Offset(0f, top), Size(size.width, barH), r)
    val w = size.width * fill.coerceIn(0f, 1f)
    if (w > 0f) drawRoundRect(if (slow) DeskColors.Orange else DeskColors.Label, Offset(0f, top), Size(w.coerceAtLeast(barH), barH), r)
    mark?.let { m ->
      val tick = 2.dp.toPx()
      val x = (size.width * m).coerceIn(tick, size.width - tick)
      // a thin black gap so the tick reads over the filled part too
      drawRect(Color.Black, Offset(x - tick * 1.5f, top), Size(tick * 3, barH))
      drawRoundRect(DeskColors.Label, Offset(x - tick / 2, 0f), Size(tick, size.height), CornerRadius(tick / 2, tick / 2))
    }
  }
  if (median != null && mark != null) {
    val (mNum, mUnit) = bitsParts(median)
    Spacer(Modifier.height(4.dp))
    Text(
      "di solito $mNum" + if (mUnit != unit) " $mUnit" else "",
      style = DeskType.Footnote.copy(fontFeatureSettings = "tnum"),
      color = DeskColors.Secondary,
      maxLines = 1,
      // centred under the marker, kept inside the column
      modifier = Modifier.layout { measurable, c ->
        val p = measurable.measure(c.copy(minWidth = 0))
        val w = if (c.hasBoundedWidth) c.maxWidth else p.width
        layout(w, p.height) {
          val x = (mark * w - p.width / 2f).roundToInt().coerceIn(0, (w - p.width).coerceAtLeast(0))
          p.place(x, 0)
        }
      },
    )
  }
}

@Composable
private fun Pill(@DrawableRes icon: Int, text: String, color: Color, bg: Color, iconTint: Color = color) {
  Row(
    Modifier.clip(CircleShape).background(bg).padding(horizontal = 14.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(painterResource(icon), null, tint = iconTint, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text(text, style = DeskType.Caption.copy(fontFeatureSettings = "tnum"), color = color, maxLines = 1)
  }
}

@Composable
private fun Rate(@DrawableRes icon: Int, bps: Double?, color: Color) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(painterResource(icon), null, tint = color, modifier = Modifier.size(22.dp))
    Spacer(Modifier.width(6.dp))
    Text(bps?.let(::bits) ?: "—", style = DeskType.Body.copy(fontFeatureSettings = "tnum"), color = color, maxLines = 1)
  }
}

/** Live ↓/↑ lines, newest sample at the right edge; slides left by one step when a sample arrives. */
@Composable
private fun Sparkline(rx: List<Double>, tx: List<Double>, modifier: Modifier) {
  if (rx.size < 2 && tx.size < 2) {
    Box(modifier, contentAlignment = Alignment.CenterStart) {
      Text("in raccolta…", style = DeskType.Footnote, color = DeskColors.Secondary)
    }
    return
  }
  val reduce = reducedMotion()
  val shift = remember { Animatable(0f) }   // in steps: 1 = one sample to the right
  val first = remember { booleanArrayOf(true) }
  LaunchedEffect(rx.size, rx.lastOrNull(), tx.size, tx.lastOrNull()) {
    if (first[0]) { first[0] = false; return@LaunchedEffect }
    if (reduce) { shift.snapTo(0f); return@LaunchedEffect }
    shift.snapTo(1f)
    shift.animateTo(0f, Motion.gentle)
  }
  Canvas(modifier) {
    val stroke = 3.dp.toPx()
    val top = stroke
    val bottom = size.height - stroke / 2
    val peak = 1.15 * maxOf(rx.maxOrNull() ?: 0.0, tx.maxOrNull() ?: 0.0)
    val max = if (peak > 0) peak else 1.0
    val step = size.width / (SERIES_CAP - 1)
    val off = shift.value * step
    clipRect {
      if (rx.size >= 2) {
        val line = sparkPath(rx, step, off, max, top, bottom)
        val area = Path().apply {
          addPath(line)
          lineTo(size.width + off, size.height)
          lineTo(size.width + off - (rx.size - 1) * step, size.height)
          close()
        }
        drawPath(area, Brush.verticalGradient(listOf(DeskColors.Cyan.copy(alpha = 0.15f), Color.Transparent), top, size.height))
        drawPath(line, DeskColors.Cyan, style = Stroke(stroke, cap = StrokeCap.Round))
      }
      if (tx.size >= 2) drawPath(sparkPath(tx, step, off, max, top, bottom), DeskColors.Green, style = Stroke(stroke, cap = StrokeCap.Round))
    }
  }
}

private fun DrawScope.sparkPath(values: List<Double>, step: Float, off: Float, max: Double, top: Float, bottom: Float): Path {
  val n = values.size
  val xs = FloatArray(n) { i -> size.width + off - (n - 1 - i) * step }
  val ys = List(n) { i -> (bottom - (values[i] / max).toFloat() * (bottom - top)).coerceIn(top, bottom) }
  val cp = monotoneCurve(ys)
  return Path().apply {
    moveTo(xs[0], ys[0])
    for (i in 0 until n - 1) {
      cubicTo(xs[i] + step / 3f, cp[2 * i], xs[i + 1] - step / 3f, cp[2 * i + 1], xs[i + 1], ys[i + 1])
    }
  }
}
