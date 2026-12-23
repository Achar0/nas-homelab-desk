package it.achar0.desk.ui

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

class Haptics(private val view: View) {
  fun tick() {
    view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
  }

  fun confirm() {
    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
  }
}

@Composable
fun rememberHaptics(): Haptics {
  val view = LocalView.current
  return remember(view) { Haptics(view) }
}
