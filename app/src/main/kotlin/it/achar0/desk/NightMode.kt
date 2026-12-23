package it.achar0.desk

/** Hysteresis state machine for ambient-light night mode. */
class NightMode(
  val darkLux: Float = 3f,
  val lightLux: Float = 10f,
  val darkMs: Long = 20_000L,
  val lightMs: Long = 5_000L,
) {
  private var dark = false
  private var since: Long? = null

  fun update(lux: Float, now: Long): Boolean {
    if (!dark) {
      if (lux <= darkLux) {
        val start = since ?: now.also { since = it }
        if (now - start >= darkMs) {
          dark = true
          since = null
        }
      } else {
        since = null
      }
    } else {
      if (lux >= lightLux) {
        val start = since ?: now.also { since = it }
        if (now - start >= lightMs) {
          dark = false
          since = null
        }
      } else {
        since = null
      }
    }
    return dark
  }
}
