package it.achar0.desk

import android.app.Activity
import android.app.ActivityOptions
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.ZonedDateTime

/**
 * Brings the display to the front from the background, through an alarm clock whose PendingIntent is the activity
 * itself: at 06:00, right after boot and after a crash. Android 14+ blocks everything else, and this too unless:
 * - on HyperOS, autostart is on (it goes off at every update);
 * - on any Android, the app may "display over other apps", and says so (ALLOWED).
 */
object Wake {
  private val ALLOWED = ActivityOptions.makeBasic().setPendingIntentCreatorBackgroundActivityStartMode(
    if (Build.VERSION.SDK_INT >= 36) ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS
    else @Suppress("DEPRECATION") ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
  ).toBundle()

  private fun activity(ctx: Context, code: Int, screen: Class<out Activity> = MainActivity::class.java) = PendingIntent.getActivity(
    ctx, code, Intent(ctx, screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT, ALLOWED,
  )

  fun at(ctx: Context, epochMs: Long, code: Int = 6, screen: Class<out Activity> = MainActivity::class.java) {
    val am = ctx.getSystemService(AlarmManager::class.java)
    val pi = activity(ctx, code, screen)
    am.setAlarmClock(AlarmManager.AlarmClockInfo(epochMs, pi), pi)
  }

  fun cancel(ctx: Context, code: Int) = ctx.getSystemService(AlarmManager::class.java).cancel(activity(ctx, code))

  fun nextMorning(ctx: Context) = at(ctx, nextWake(ZonedDateTime.now()).toInstant().toEpochMilli())
}

class BootReceiver : BroadcastReceiver() {
  override fun onReceive(ctx: Context, intent: Intent) {
    if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
    Wake.at(ctx, System.currentTimeMillis() + 5_000, code = 1)   // open the display a few seconds after boot
    Wake.nextMorning(ctx)
  }
}
