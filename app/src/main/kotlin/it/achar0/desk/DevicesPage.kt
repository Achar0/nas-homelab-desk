package it.achar0.desk

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.achar0.desk.ui.DeskColors
import it.achar0.desk.ui.DeskType
import it.achar0.desk.ui.Motion
import it.achar0.desk.ui.fadeEdges
import it.achar0.desk.ui.pressable
import it.achar0.desk.ui.reducedMotion
import java.time.ZonedDateTime
import kotlinx.coroutines.delay

private const val FLIP_BACK_MS = 4_000L
private val SectionStyle = DeskType.Body.copy(fontSize = 24.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
private val TileText = DeskType.Footnote.copy(fontSize = 16.sp)

@Composable
fun DevicesPage(v: DetailsView, now: ZonedDateTime, drift: Pair<Dp, Dp>) = DetailsPage("Dispositivi", v, now, drift) { d ->
  Row(Modifier.fillMaxSize()) {
    Column(Modifier.width(260.dp).fillMaxHeight()) {
      Text("Tailscale", style = SectionStyle, color = DeskColors.Label)
      Spacer(Modifier.height(10.dp))
      val ts = d.tailscale
      when {
        ts == null -> Dash()
        ts.isEmpty() -> Line("nessun dispositivo", DeskColors.Secondary, DeskType.Callout)
        else -> ts.forEach { TailscaleRow(it, d.now) }
      }
    }
    Spacer(Modifier.width(36.dp))
    Column(Modifier.weight(1f).fillMaxHeight()) {
      val lan = d.lan
      Text("In casa" + (lan?.let { " (${it.size})" } ?: ""), style = SectionStyle, color = DeskColors.Label)
      Spacer(Modifier.height(10.dp))
      when {
        lan == null -> Dash()
        lan.isEmpty() -> Line("nessun dispositivo visto", DeskColors.Secondary, DeskType.Callout)
        else -> LanGrid(lan)
      }
    }
  }
}

@Composable
private fun TailscaleRow(t: TsDevice, now: Long) {
  Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
      if (t.online) Box(Modifier.size(22.dp).clip(CircleShape).background(DeskColors.Green.copy(alpha = 0.25f)))
      Box(Modifier.size(10.dp).clip(CircleShape).background(if (t.online) DeskColors.Green else DeskColors.Tertiary))
    }
    Spacer(Modifier.width(8.dp))
    Text(
      t.name,
      style = DeskType.Callout,
      color = if (t.online) DeskColors.Label else DeskColors.Secondary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f, fill = false),
    )
    if (!t.online) t.seen?.let {
      Text("  " + ago(it, now), style = DeskType.Caption.copy(fontFeatureSettings = "tnum"), color = DeskColors.Secondary, maxLines = 1)
    }
  }
}

@Composable
private fun LanGrid(lan: List<LanDevice>) {
  val state = rememberLazyGridState()
  val keys = lan.map { "${it.ip}|${it.name}" }
  val unique = keys.toSet().size == keys.size   // stable keys keep a flipped tile on its device across refreshes
  LazyVerticalGrid(
    columns = GridCells.Adaptive(150.dp),
    state = state,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier.fillMaxSize().fadeEdges(state.canScrollBackward, state.canScrollForward),
  ) {
    itemsIndexed(lan, key = if (unique) { i, _ -> keys[i] } else null) { _, dev -> LanTile(dev) }
  }
}

/** Name and guessed icon; a tap flips it around Y to the IP, and it flips back by itself after 4 s. */
@Composable
private fun LanTile(dev: LanDevice) {
  val reduce = reducedMotion()
  var flipped by remember { mutableStateOf(false) }
  val rotation = remember { Animatable(0f) }
  LaunchedEffect(flipped, reduce) {
    val target = if (flipped) 180f else 0f
    if (reduce) rotation.snapTo(target) else rotation.animateTo(target, Motion.gentle)
  }
  LaunchedEffect(flipped) {
    if (flipped) {
      delay(FLIP_BACK_MS)
      flipped = false
    }
  }
  val back by remember(reduce) { derivedStateOf { if (reduce) flipped else rotation.value > 90f } }
  Box(
    Modifier
      .fillMaxWidth()
      .height(40.dp)
      .pressable { flipped = !flipped }
      .graphicsLayer {
        rotationY = if (reduce) 0f else rotation.value
        cameraDistance = 12f * density
      }
      .clip(RoundedCornerShape(14.dp))
      .background(DeskColors.Fill)
      .padding(horizontal = 12.dp),
    contentAlignment = Alignment.CenterStart,
  ) {
    if (back) {
      // counter-rotated so the back face doesn't read mirrored
      Box(Modifier.fillMaxSize().graphicsLayer { rotationY = if (reduce) 0f else 180f }, contentAlignment = Alignment.Center) {
        Text(
          dev.ip,
          style = TileText.copy(fontFeatureSettings = "tnum"),
          color = DeskColors.Label,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    } else {
      val noName = unnamed(dev)
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          painterResource(if (noName) R.drawable.sym_devices else deviceKind(dev.name).icon()),
          null,
          tint = DeskColors.Secondary,
          modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
          if (noName) dev.ip else dev.name,
          style = if (noName) TileText.copy(fontFeatureSettings = "tnum") else TileText,
          color = if (noName) DeskColors.Secondary else DeskColors.Label,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
