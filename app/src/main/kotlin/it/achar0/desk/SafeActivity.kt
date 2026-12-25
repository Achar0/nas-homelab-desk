package it.achar0.desk

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.time.LocalTime
import kotlin.concurrent.thread

/**
 * Shown instead of the display after three crashes within an hour, until 06:00 or a tap on "Riprova". It looks for a
 * newer version: without it, a version that crashes at the start could only be replaced with a cable. Plain Android
 * views, nothing in common with the screens that may be broken.
 */
class SafeActivity : Activity() {
  private val main = Handler(Looper.getMainLooper())
  private val updater by lazy { Updater(this) }
  private lateinit var status: TextView
  private lateinit var update: Button
  private val check = Runnable { look() }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    fun text(size: Float, words: String = "") = TextView(this).apply {
      text = words
      textSize = size
      setTextColor(Color.GRAY)
      gravity = Gravity.CENTER
      setPadding(0, 0, 0, 40)
    }
    status = text(18f)
    update = Button(this).apply { visibility = Button.GONE }
    val retry = Button(this).apply {
      text = "Riprova"
      setOnClickListener {
        Crash.forget(this@SafeActivity)
        startActivity(Intent(this@SafeActivity, MainActivity::class.java))
        finish()
      }
    }
    setContentView(
      LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(100, 40, 100, 40)
        listOf(text(24f, "Desk continua a chiudersi"), text(14f, Crash.last(this@SafeActivity)), status, update, retry)
          .forEach { addView(it, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)) }
      },
    )
    window.attributes = window.attributes.apply { screenBrightness = 0.1f }   // it may stay on for hours
  }

  override fun onResume() {
    super.onResume()
    look()
  }

  override fun onPause() {
    main.removeCallbacks(check)
    super.onPause()
  }

  private fun look() {
    if (isAwake(LocalTime.now())) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    status.text = "Cerco una versione nuova…"
    thread {
      val found = updater.check()
      runOnUiThread { show(found) }
    }
    main.removeCallbacks(check)
    main.postDelayed(check, UPDATE_EVERY_MS)
  }

  private fun show(found: UpdateResult) {
    status.text = when (found) {
      is UpdateResult.Ready -> "C'è una versione nuova"
      UpdateResult.UpToDate -> "Nessuna versione nuova: ricontrollo ogni mezz'ora"
      UpdateResult.Failed -> "Controllo non riuscito: riprovo fra mezz'ora"
    }
    update.visibility = if (found is UpdateResult.Ready) Button.VISIBLE else Button.GONE
    if (found is UpdateResult.Ready) {
      update.text = "Aggiorna a v${found.version}"
      update.setOnClickListener { if (!updater.install(found.version)) look() }
    }
  }
}
