package it.achar0.desk

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.os.Process
import android.util.Log
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.system.exitProcess

private const val WINDOW_MS = 3600_000L
private const val REOPEN_AFTER_CRASH_MS = 3_000L
private const val SAFE_AFTER = 3   // crashes within WINDOW_MS

class DeskApp : Application() {
  override fun onCreate() {
    super.onCreate()
    Crash.watch(this)
  }
}

/** The crashes of the last hour, the one of `now` included. */
fun recentCrashes(before: List<Long>, now: Long): List<Long> = before.filter { now - it in 0 until WINDOW_MS } + now

/**
 * Android leaves a crashed app closed: the phone would show its home screen until the 06:00 alarm. So every crash opens
 * the display again, and the third within an hour opens SafeActivity, which can still install a version that works.
 */
object Crash {
  private fun prefs(ctx: Context) = ctx.getSharedPreferences("crash", Context.MODE_PRIVATE)

  /** "12:40 · IllegalStateException: …", for Settings and SafeActivity. */
  fun last(ctx: Context): String = prefs(ctx).getString("last", "") ?: ""

  /** Before trying the display again: three more chances. */
  fun forget(ctx: Context) = prefs(ctx).edit().remove("times").apply()

  @SuppressLint("DefaultUncaughtExceptionDelegation")   // on purpose, see below
  fun watch(app: Application) = Thread.setDefaultUncaughtExceptionHandler { _, error ->
    try {
      Log.e("Desk", "crash", error)
      onCrash(app, error)
    } finally {
      // Not left to Android: from the second crash on, it waits for a tap on its "Desk keeps stopping"
      Process.killProcess(Process.myPid())
      exitProcess(10)
    }
  }

  private fun onCrash(ctx: Context, error: Throwable) {
    val now = System.currentTimeMillis()
    val before = prefs(ctx).getString("times", "").orEmpty().split(',').mapNotNull(String::toLongOrNull)
    val times = recentCrashes(before, now)
    prefs(ctx).edit()
      .putString("times", times.joinToString(","))
      .putString("last", "${LocalTime.now().truncatedTo(ChronoUnit.MINUTES)} · ${error.javaClass.simpleName}: ${error.message}".take(200))
      .commit()   // not apply(): the process is about to end
    val screen = if (times.size >= SAFE_AFTER) SafeActivity::class.java else MainActivity::class.java
    Wake.at(ctx, now + REOPEN_AFTER_CRASH_MS, REOPEN_CODE, screen)
  }
}
