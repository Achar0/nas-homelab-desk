package it.achar0.desk

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val LATEST = "https://api.github.com/repos/Achar0/nas-homelab-desk/releases/latest"
private const val TAG = "DeskUpdater"
private const val REOPEN_CODE = 2
private const val REOPEN_AFTER_MS = 45_000L   // an install takes ~5 s; the alarm must not fire before it ends

sealed interface UpdateResult {
  data object UpToDate : UpdateResult
  data class Installing(val version: Int) : UpdateResult
  data object Failed : UpdateResult
}

/** Self-update from the repo's GitHub Releases. Blocking: call it off the main thread. Never throws. */
class Updater(private val ctx: Context) {
  fun installed(): Int = ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode.toInt()

  /** What the last check did, for Settings: "22:19 · non riuscito: HTTP 403". */
  var lastStatus: String
    get() = prefs.getString("update_status", "") ?: ""
    private set(v) = prefs.edit().putString("update_status", v).apply()
  private val prefs = ctx.getSharedPreferences("desk", Context.MODE_PRIVATE)

  fun check(): UpdateResult {
    val result = try {
      val release = newerRelease(String(fetch(LATEST)), installed())
      if (release == null) UpdateResult.UpToDate
      else { install(download(release.apkUrl)); UpdateResult.Installing(release.version) }
    } catch (e: Exception) {   // network, disk, installer: try again at the next check
      Log.w(TAG, "update check failed", e)
      lastStatus = "${now()} · non riuscito: ${e.message ?: e.javaClass.simpleName}"
      return UpdateResult.Failed
    }
    lastStatus = "${now()} · " + when (result) {
      is UpdateResult.Installing -> "installo v${result.version}"
      else -> "già aggiornata"
    }
    Log.i(TAG, lastStatus)
    return result
  }

  private fun now() = java.time.LocalTime.now().withNano(0).withSecond(0).toString()

  private fun fetch(url: String): ByteArray {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 10_000
    c.readTimeout = 30_000
    c.setRequestProperty("Accept", "application/vnd.github+json")
    c.setRequestProperty("User-Agent", "desk-updater")   // GitHub's API refuses requests without one
    try {
      check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
      return c.inputStream.use { it.readBytes() }
    } finally { c.disconnect() }
  }

  private fun download(url: String): File =
    File(ctx.cacheDir, "update.apk").also { it.writeBytes(fetch(url)) }   // ~10 MB, fits in memory

  /** The app replaces itself. With USER_ACTION_NOT_REQUIRED Android may skip the "Install?" prompt;
   *  if it still wants one, UpdateReceiver shows it. Android refuses an APK not signed with our key. */
  private fun install(apk: File) {
    val installer = ctx.packageManager.packageInstaller
    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
      setAppPackageName(ctx.packageName)
      setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
      setSize(apk.length())
    }
    val id = installer.createSession(params)
    try {
      installer.openSession(id).use { s ->
        apk.inputStream().use { input ->
          s.openWrite("desk.apk", 0, apk.length()).use { out -> input.copyTo(out); s.fsync(out) }
        }
        val status = PendingIntent.getBroadcast(
          ctx, 0, Intent(ctx, UpdateReceiver::class.java),
          PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,   // the installer adds the status extras
        )
        // Reopen the display after the update with an alarm set now: alarms survive the replace, while
        // HyperOS skips MY_PACKAGE_REPLACED when it has reset the app's autostart permission.
        Wake.at(ctx, System.currentTimeMillis() + REOPEN_AFTER_MS, REOPEN_CODE)
        s.commit(status.intentSender)
      }
    } catch (e: Exception) {
      installer.abandonSession(id)
      throw e
    }
  }
}

/** Install status, and "we were just replaced" → bring the display back. */
class UpdateReceiver : BroadcastReceiver() {
  override fun onReceive(ctx: Context, intent: Intent) {
    if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
      Wake.at(ctx, System.currentTimeMillis() + 5_000, REOPEN_CODE)   // sooner than the pre-set alarm, when allowed
      Wake.nextMorning(ctx)
      return
    }
    val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
    Log.i(TAG, "install status $status: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
    if (status != PackageInstaller.STATUS_PENDING_USER_ACTION && status != PackageInstaller.STATUS_SUCCESS) {
      Wake.cancel(ctx, REOPEN_CODE)   // failed: the display is still running, nothing to reopen
    }
    if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
      Wake.cancel(ctx, REOPEN_CODE)   // the alarm would cover the prompt; after the tap it reopens via the broadcast or by hand
      intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        ?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }   // the system's "Install?" prompt
    }
  }
}
