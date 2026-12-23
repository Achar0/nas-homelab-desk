package it.achar0.desk.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

fun Modifier.pressable(onClick: () -> Unit): Modifier = composed {
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val haptics = rememberHaptics()
  val reduce = reducedMotion()
  val scale by animateFloatAsState(
    targetValue = if (pressed) 0.97f else 1f,
    animationSpec = if (reduce) snap() else Motion.snappy,
    label = "pressScale",
  )
  this.graphicsLayer {
    scaleX = scale
    scaleY = scale
  }.clickable(
    interactionSource = interactionSource,
    indication = null,
    onClick = {
      haptics.tick()
      onClick()
    },
  )
}
