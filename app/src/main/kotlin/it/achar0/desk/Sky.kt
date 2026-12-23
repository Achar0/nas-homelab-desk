package it.achar0.desk

enum class Sky { CLEAR, CLOUDS, FOG, RAIN, THUNDER, SNOW }

fun skyOf(icon: String?): Sky {
  val key = icon?.replace("\uFE0F", "")?.trim() ?: return Sky.CLOUDS
  return when (key) {
    "☀", "🌤" -> Sky.CLEAR
    "⛅", "☁" -> Sky.CLOUDS
    "🌫" -> Sky.FOG
    "🌦", "🌧" -> Sky.RAIN
    "🌨", "❄" -> Sky.SNOW
    "⛈" -> Sky.THUNDER
    else -> Sky.CLOUDS
  }
}

fun isNight(hour: Int, month: Int): Boolean =
  if (month in 10..12 || month in 1..3) hour >= 18 || hour < 7
  else hour >= 21 || hour < 6
