package it.achar0.desk.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Soft 24 dp fades where content continues past the edge (scrolled under the top, more below), instead of a hard cut. */
internal fun Modifier.fadeEdges(top: Boolean, bottom: Boolean): Modifier = if (!top && !bottom) this else this
  .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
  .drawWithContent {
    drawContent()
    val edge = (24.dp.toPx() / size.height).coerceAtMost(0.5f)
    drawRect(
      Brush.verticalGradient(
        0f to (if (top) Color.Transparent else Color.Black),
        edge to Color.Black,
        1f - edge to Color.Black,
        1f to (if (bottom) Color.Transparent else Color.Black),
      ),
      blendMode = BlendMode.DstIn,
    )
  }

/**
 * A value that fills from 0 to [target] with [Motion.gentle] every time [visible] turns true,
 * then follows [target] when new data arrives. Reduced motion snaps.
 */
@Composable
internal fun arrivalFill(target: Float, visible: Boolean): Float {
  val reduce = reducedMotion()
  val anim = remember { Animatable(if (reduce) target else 0f) }
  val latest by rememberUpdatedState(target)
  LaunchedEffect(visible, reduce) {
    when {
      reduce -> anim.snapTo(latest)
      visible -> { anim.snapTo(0f); anim.animateTo(latest, Motion.gentle) }
      else -> anim.snapTo(0f)
    }
  }
  LaunchedEffect(target) {
    if (reduce) anim.snapTo(target) else if (visible) anim.animateTo(target, Motion.gentle)
  }
  return anim.value
}
