package it.achar0.desk

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.achar0.desk.ui.DeskColors
import it.achar0.desk.ui.DeskType
import it.achar0.desk.ui.SkyBackground
import it.achar0.desk.ui.reducedMotion
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.TextStyle as DateTextStyle

@Composable
fun WeatherPage(
  v: DetailsView,
  now: ZonedDateTime,
  drift: Pair<Dp, Dp>,
  visible: Boolean,
) {
  val firstHour = v.details?.weather?.hours?.firstOrNull()
  DetailsPage(
    title = "Meteo",
    v = v,
    now = now,
    drift = drift,
    background = {
      if (firstHour != null) {
        val zdt = Instant.ofEpochSecond(firstHour.t).atZone(now.zone)
        SkyBackground(
          sky = skyOf(firstHour.icon),
          night = isNight(zdt.hour, zdt.monthValue),
          visible = visible,
        )
      }
    },
  ) { d ->
    val w = d.weather ?: return@DetailsPage Dash()
    val hours = w.hours.take(12)
    if (hours.isEmpty() && w.days.isEmpty()) return@DetailsPage Dash()

    Column(Modifier.fillMaxSize()) {
      if (hours.isNotEmpty()) {
        HourlyChart(
          hours = hours,
          now = now,
          visible = visible,
          modifier = Modifier.fillMaxWidth().weight(1f),
        )
      } else {
        Spacer(Modifier.weight(1f))
      }
      if (w.days.isNotEmpty()) {
        Spacer(Modifier.height(18.dp))
        DaysForecast(days = w.days, tomorrow = now.toLocalDate().plusDays(1))
      }
    }
  }
}

@Composable
private fun HourlyChart(
  hours: List<Hour>,
  now: ZonedDateTime,
  visible: Boolean,
  modifier: Modifier = Modifier,
) {
  val reduce = reducedMotion()
  val progress = remember { Animatable(if (reduce) 1f else 0f) }

  LaunchedEffect(visible, reduce) {
    if (reduce) {
      progress.snapTo(1f)
    } else if (visible) {
      progress.snapTo(0f)
      progress.animateTo(1f, tween(durationMillis = 900, easing = FastOutSlowInEasing))
    } else {
      progress.snapTo(0f)
    }
  }

  val textMeasurer = rememberTextMeasurer()
  val tempLabelStyle = remember {
    DeskType.Callout.copy(color = DeskColors.Label, fontFeatureSettings = "tnum")
  }
  val rainLabelStyle = remember {
    DeskType.Footnote.copy(color = DeskColors.Cyan, fontFeatureSettings = "tnum")
  }

  Column(modifier) {
    Row(Modifier.fillMaxWidth()) {
      hours.forEach { h ->
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
          Text(h.icon, style = DeskType.Body.copy(fontSize = 26.sp), maxLines = 1)
        }
      }
    }
    Spacer(Modifier.height(2.dp))
    Canvas(Modifier.fillMaxWidth().weight(1f)) {
      val n = hours.size
      if (n == 0 || size.width <= 0f || size.height <= 0f) return@Canvas
      val p = if (reduce) 1f else progress.value.coerceIn(0f, 1f)
      val dx = size.width / n
      val xs = FloatArray(n) { i -> (i + 0.5f) * dx }

      val sampleTempH = textMeasurer.measure("00°", tempLabelStyle).size.height
      val sampleRainH = textMeasurer.measure("100%", rainLabelStyle).size.height
      val dotRadius = 3.5.dp.toPx()
      val barW = 10.dp.toPx()
      val maxBarH = 26.dp.toPx()

      val maxRainLabelledBarH = hours
        .filter { it.rain >= 30 }
        .maxOfOrNull { (it.rain.coerceIn(0, 100) / 100f * maxBarH).coerceAtLeast(3.dp.toPx()) }
        ?: 0f
      val neededBottom = if (maxRainLabelledBarH > 0f) {
        maxRainLabelledBarH + sampleRainH + 8.dp.toPx()
      } else {
        34.dp.toPx()
      }

      val topPad = maxOf(28.dp.toPx(), sampleTempH + dotRadius + 4.dp.toPx())
        .coerceAtMost(size.height * 0.42f)
      val bottomPad = maxOf(34.dp.toPx(), neededBottom)
        .coerceAtMost(size.height * 0.45f)

      val plotTop = topPad
      val plotBottom = (size.height - bottomPad).coerceAtLeast(plotTop + 1f)
      val plotHeight = plotBottom - plotTop

      val minTemp = hours.minOf { it.temp }.toFloat()
      val maxTemp = hours.maxOf { it.temp }.toFloat()
      val ys = FloatArray(n) { i ->
        if (maxTemp == minTemp) {
          plotTop + plotHeight * 0.5f
        } else {
          plotBottom - ((hours[i].temp - minTemp) / (maxTemp - minTemp)) * plotHeight
        }
      }

      if (n >= 2) {
        val cpY = monotoneCurve(ys.toList())
        val curvePath = Path().apply {
          moveTo(xs[0], ys[0])
          for (i in 0 until n - 1) {
            cubicTo(
              xs[i] + dx / 3f,
              cpY[2 * i],
              xs[i + 1] - dx / 3f,
              cpY[2 * i + 1],
              xs[i + 1],
              ys[i + 1],
            )
          }
        }
        val fillPath = Path().apply {
          addPath(curvePath)
          lineTo(xs[n - 1], size.height)
          lineTo(xs[0], size.height)
          close()
        }
        val pointColors = hours.map { tempColor(it.temp.toFloat()) }
        val strokeBrush = Brush.horizontalGradient(
          colors = pointColors,
          startX = xs.first(),
          endX = xs.last(),
        )
        val fillBrush = Brush.horizontalGradient(
          colors = pointColors.map { it.copy(alpha = 0.18f) },
          startX = xs.first(),
          endX = xs.last(),
        )
        val minCurveY = (ys.minOrNull() ?: 0f).coerceAtLeast(0f)

        clipRect(right = p * size.width) {
          drawContext.canvas.saveLayer(Rect(0f, 0f, size.width, size.height), Paint())
          drawPath(path = fillPath, brush = fillBrush)
          drawRect(
            brush = Brush.verticalGradient(
              colors = listOf(Color.Black, Color.Transparent),
              startY = minCurveY,
              endY = size.height.coerceAtLeast(minCurveY + 1f),
            ),
            blendMode = BlendMode.DstIn,
          )
          drawContext.canvas.restore()

          drawPath(
            path = curvePath,
            brush = strokeBrush,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
          )
        }
      }

      for (i in 0 until n) {
        val rain = hours[i].rain
        if (rain > 0) {
          val barH = (rain.coerceIn(0, 100) / 100f * maxBarH).coerceAtLeast(3.dp.toPx())
          val r = minOf(barW, barH) * 0.5f
          drawRoundRect(
            color = DeskColors.Cyan,
            topLeft = Offset(xs[i] - barW * 0.5f, size.height - barH),
            size = Size(barW, barH),
            cornerRadius = CornerRadius(r, r),
          )
          if (rain >= 30) {
            val rainLayout = textMeasurer.measure("$rain%", rainLabelStyle)
            val rx = (xs[i] - rainLayout.size.width * 0.5f)
              .coerceIn(0f, (size.width - rainLayout.size.width).coerceAtLeast(0f))
            val ry = (size.height - barH - rainLayout.size.height - 2.dp.toPx()).coerceAtLeast(0f)
            drawText(rainLayout, topLeft = Offset(rx, ry))
          }
        }
      }

      for (i in 0 until n) {
        val dotAlpha = if (p >= 1f) 1f else ((p * size.width - xs[i]) / (dx * 0.5f)).coerceIn(0f, 1f)
        if (dotAlpha > 0f) {
          drawCircle(
            color = DeskColors.Label.copy(alpha = DeskColors.Label.alpha * dotAlpha),
            radius = dotRadius,
            center = Offset(xs[i], ys[i]),
          )
          val tempLayout = textMeasurer.measure("${hours[i].temp}°", tempLabelStyle)
          val tx = (xs[i] - tempLayout.size.width * 0.5f)
            .coerceIn(0f, (size.width - tempLayout.size.width).coerceAtLeast(0f))
          val ty = (ys[i] - dotRadius - 3.dp.toPx() - tempLayout.size.height).coerceAtLeast(0f)
          drawText(tempLayout, topLeft = Offset(tx, ty), alpha = dotAlpha)
        }
      }
    }
    Spacer(Modifier.height(4.dp))
    val currentDate = now.toLocalDate()
    val currentHour = now.hour
    Row(Modifier.fillMaxWidth()) {
      hours.forEachIndexed { idx, h ->
        val zdt = Instant.ofEpochSecond(h.t).atZone(now.zone)
        val label = if (idx == 0 && zdt.toLocalDate() == currentDate && zdt.hour == currentHour) {
          "Ora"
        } else {
          String.format(IT, "%02d", zdt.hour)
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
          Text(
            label,
            style = DeskType.Caption.copy(fontFeatureSettings = "tnum"),
            color = DeskColors.Secondary,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun DaysForecast(days: List<Day>, tomorrow: LocalDate) {
  val lo = days.minOf { it.min }
  val hi = days.maxOf { it.max }
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    days.forEachIndexed { idx, day ->
      val date = LocalDate.parse(day.date)
      val name = if (idx == 0 && date == tomorrow) {
        "Domani"
      } else {
        val wd = date.dayOfWeek.getDisplayName(DateTextStyle.FULL, IT).replaceFirstChar { it.uppercase() }
        "$wd ${date.dayOfMonth}"
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          name,
          style = DeskType.Body.copy(fontFeatureSettings = "tnum"),
          color = DeskColors.Label,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.width(195.dp),
        )
        Text(
          day.icon,
          style = DeskType.Body.copy(fontSize = 26.sp),
          textAlign = TextAlign.Center,
          maxLines = 1,
          modifier = Modifier.width(52.dp),
        )
        Text(
          "${day.min}°",
          style = DeskType.Body.copy(fontFeatureSettings = "tnum"),
          color = DeskColors.Secondary,
          textAlign = TextAlign.End,
          maxLines = 1,
          modifier = Modifier.width(58.dp),
        )
        Spacer(Modifier.width(14.dp))
        TempRangeBar(
          min = day.min,
          max = day.max,
          lo = lo,
          hi = hi,
          modifier = Modifier.width(300.dp).height(8.dp),
        )
        Spacer(Modifier.width(14.dp))
        Text(
          "${day.max}°",
          style = DeskType.Body.copy(fontFeatureSettings = "tnum"),
          color = DeskColors.Label,
          maxLines = 1,
          modifier = Modifier.width(58.dp),
        )
        if (day.rain > 0) {
          Spacer(Modifier.width(12.dp))
          Text(
            "${day.rain}%",
            style = DeskType.Body.copy(fontFeatureSettings = "tnum"),
            color = DeskColors.Cyan,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun TempRangeBar(
  min: Int,
  max: Int,
  lo: Int,
  hi: Int,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier) {
    val trackWidth = size.width
    val trackHeight = size.height
    if (trackWidth <= 0f || trackHeight <= 0f) return@Canvas
    val r = trackHeight * 0.5f
    drawRoundRect(
      color = DeskColors.Fill,
      cornerRadius = CornerRadius(r, r),
    )
    val (startFrac, endFrac) = rangeBar(min, max, lo, hi)
    val minSegW = trackHeight.coerceAtMost(trackWidth)
    var left = startFrac * trackWidth
    var right = endFrac * trackWidth
    if (right - left < minSegW) {
      val mid = (left + right) * 0.5f
      left = (mid - minSegW * 0.5f).coerceIn(0f, trackWidth - minSegW)
      right = left + minSegW
    }
    val segBrush = Brush.horizontalGradient(
      colors = listOf(
        tempColor(lo.toFloat()),
        tempColor((lo + hi) / 2f),
        tempColor(hi.toFloat()),
      ),
      startX = 0f,
      endX = trackWidth,
    )
    drawRoundRect(
      brush = segBrush,
      topLeft = Offset(left, 0f),
      size = Size(right - left, trackHeight),
      cornerRadius = CornerRadius(r, r),
    )
  }
}
