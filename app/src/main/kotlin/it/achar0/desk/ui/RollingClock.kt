package it.achar0.desk.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay

private const val DIGIT_STAGGER_MS = 40L

private val offsetGentle = spring(
  dampingRatio = 0.85f,
  stiffness = 300f,
  visibilityThreshold = IntOffset.VisibilityThreshold,
)

@Composable
fun RollingClock(
  text: String,
  style: TextStyle,
  color: Color,
  modifier: Modifier = Modifier,
) {
  val reduce = reducedMotion()
  val tabularStyle = if (style.fontFeatureSettings == null) {
    style.copy(fontFeatureSettings = "tnum")
  } else {
    style
  }
  Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    for (i in text.indices) {
      val ch = text[i]
      val digitsToRight = (i + 1 until text.length).count { text[it].isDigit() }
      val delayMs = digitsToRight * DIGIT_STAGGER_MS
      key(i) {
        var shown by remember { mutableStateOf(ch) }
        LaunchedEffect(ch, reduce) {
          if (shown != ch) {
            if (!reduce && delayMs > 0L) delay(delayMs)
            shown = ch
          }
        }
        AnimatedContent(
          targetState = shown,
          modifier = Modifier.clipToBounds(),
          transitionSpec = {
            if (reduce) {
              EnterTransition.None togetherWith ExitTransition.None
            } else {
              (slideInVertically(offsetGentle) { fullHeight -> fullHeight } + fadeIn(Motion.gentle))
                .togetherWith(slideOutVertically(offsetGentle) { fullHeight -> -fullHeight } + fadeOut(Motion.gentle))
                .using(SizeTransform(clip = true))
            }
          },
          label = "clockChar$i",
        ) { targetChar ->
          Text(
            text = targetChar.toString(),
            style = tabularStyle,
            color = color,
            maxLines = 1,
            softWrap = false,
          )
        }
      }
    }
  }
}
