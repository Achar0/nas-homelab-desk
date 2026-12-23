package it.achar0.desk.ui

import android.provider.Settings
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import it.achar0.desk.R

object DeskColors {
  val Label = Color(0xFFFFFFFF).copy(alpha = 0.92f)
  val Secondary = Color(0xFFEBEBF5).copy(alpha = 0.60f)
  val Tertiary = Color(0xFFEBEBF5).copy(alpha = 0.30f)
  val Fill = Color(0xFF1C1C1E)
  val FillPressed = Color(0xFF2C2C2E)
  val Green = Color(0xFF30D158)
  val Orange = Color(0xFFFF9F0A)
  val Red = Color(0xFFFF453A)
  val Blue = Color(0xFF0A84FF)
  val Cyan = Color(0xFF64D2FF)
  val Yellow = Color(0xFFFFD60A)
}

@OptIn(ExperimentalTextApi::class)
private fun interFamily(opsz: Float): FontFamily = FontFamily(
  listOf(
    FontWeight.Light to 300,
    FontWeight.Normal to 400,
    FontWeight.Medium to 500,
    FontWeight.SemiBold to 600,
    FontWeight.Bold to 700,
  ).map { (weight, w) ->
    Font(
      R.font.inter,
      weight,
      variationSettings = FontVariation.Settings(
        FontVariation.weight(w),
        FontVariation.Setting("opsz", opsz),
      ),
    )
  },
)

val Inter: FontFamily = interFamily(14f)
private val InterDisplay: FontFamily = interFamily(32f)

object DeskType {
  val Clock = TextStyle(fontFamily = InterDisplay, fontSize = 88.sp, fontWeight = FontWeight.Light, fontFeatureSettings = "tnum")
  val ClockHuge = TextStyle(fontFamily = InterDisplay, fontSize = 220.sp, fontWeight = FontWeight.Light, fontFeatureSettings = "tnum")
  val Title = TextStyle(fontFamily = InterDisplay, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
  val Body = TextStyle(fontFamily = Inter, fontSize = 22.sp, fontWeight = FontWeight.Normal)
  val Callout = TextStyle(fontFamily = Inter, fontSize = 20.sp, fontWeight = FontWeight.Normal)
  val Caption = TextStyle(fontFamily = Inter, fontSize = 18.sp, fontWeight = FontWeight.Normal)
  val Footnote = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.Normal)
}

object Motion {
  val gentle: SpringSpec<Float> = spring(dampingRatio = 0.85f, stiffness = 300f)
  val snappy: SpringSpec<Float> = spring(dampingRatio = 0.75f, stiffness = 600f)
}

@Composable
fun reducedMotion(): Boolean {
  val context = LocalContext.current
  return Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}
