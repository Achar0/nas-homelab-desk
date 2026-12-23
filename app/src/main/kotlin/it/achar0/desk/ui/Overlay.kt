package it.achar0.desk.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

private val BLUR_RADIUS = 24.dp
private const val DIM_ALPHA = 0.40f
private val DISMISS_DRAG = 80.dp

@Composable
fun OverlayHost(
  card: (@Composable () -> Unit)?,
  onDismiss: () -> Unit,
  content: @Composable () -> Unit,
) {
  val reduce = reducedMotion()
  val bgProgress by animateFloatAsState(
    targetValue = if (card != null) 1f else 0f,
    animationSpec = if (reduce) snap() else Motion.gentle,
    label = "overlayBg",
  )

  Box(Modifier.fillMaxSize()) {
    val clampedBg = bgProgress.coerceIn(0f, 1f)
    val blurModifier = if (clampedBg > 0f) Modifier.blur(BLUR_RADIUS * clampedBg) else Modifier
    Box(Modifier.fillMaxSize().then(blurModifier)) {
      content()
    }

    if (clampedBg > 0f) {
      Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = DIM_ALPHA * clampedBg)))
    }

    // keep the last card around so it can animate out after `card` turns null
    // (only read while card is null, so updating it never recomposes anything)
    var shown by remember { mutableStateOf(card) }
    SideEffect { if (card != null) shown = card }
    val vis = remember { Animatable(0f) }
    LaunchedEffect(card != null, reduce) {
      val target = if (card != null) 1f else 0f
      if (reduce) vis.snapTo(target) else vis.animateTo(target, Motion.gentle)
      if (card == null) shown = null
    }

    if (card != null) BackHandler(onBack = onDismiss)

    val visible = card ?: shown
    if (visible != null) {
      val thresholdPx = with(LocalDensity.current) { DISMISS_DRAG.toPx() }
      var dragY by remember { mutableFloatStateOf(0f) }
      val dragOffset by animateFloatAsState(
        targetValue = dragY,
        animationSpec = if (reduce) snap() else Motion.snappy,
        label = "overlayDrag",
      )
      // while closing, touches pass through to the page underneath
      val input = if (card == null) Modifier else Modifier
        .pointerInput(onDismiss, thresholdPx) {
          detectVerticalDragGestures(
            onDragStart = { dragY = 0f },
            onVerticalDrag = { _, dragAmount -> dragY = (dragY + dragAmount).coerceAtLeast(0f) },
            onDragEnd = {
              val shouldDismiss = dragY > thresholdPx
              dragY = 0f
              if (shouldDismiss) onDismiss()
            },
            onDragCancel = { dragY = 0f },
          )
        }
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = onDismiss,
        )

      Box(Modifier.fillMaxSize().then(input), contentAlignment = Alignment.Center) {
        Box(
          Modifier.graphicsLayer {
            val p = vis.value
            val s = 0.9f + 0.1f * p
            scaleX = s
            scaleY = s
            alpha = p.coerceIn(0f, 1f)
            translationY = dragOffset
          }.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = {},
          ),
        ) {
          visible()
        }
      }
    }
  }
}
