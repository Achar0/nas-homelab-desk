package it.achar0.desk.ui

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer

/** Night mode look: fades everything towards red monochrome (R = 0.30 R + 0.59 G + 0.11 B, G = B = 0).
 *  `progress` 0 = off (no render effect at all), 1 = full red. */
fun Modifier.nightFilter(progress: Float): Modifier = graphicsLayer {
  val p = progress.coerceIn(0f, 1f)
  renderEffect = if (p == 0f) {
    null
  } else {
    val q = 1f - p
    val m = ColorMatrix(
      floatArrayOf(
        1f - 0.70f * p, 0.59f * p, 0.11f * p, 0f, 0f,
        0f, q, 0f, 0f, 0f,
        0f, 0f, q, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
      ),
    )
    RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(m)).asComposeRenderEffect()
  }
}
