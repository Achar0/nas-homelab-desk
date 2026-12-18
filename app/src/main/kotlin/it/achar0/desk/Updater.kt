package it.achar0.desk

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val LATEST = "https://api.github.com/repos/Achar0/nas-homelab-desk/releases/latest"
private const val TAG = "DeskUpdater"
private const val REOPEN_CODE = 2
private const val REOPEN_AFTER_MS = 45_000L   // time to tap "Installa"; installed or cancelled, the display comes back

sealed interface UpdateResult {
  data object UpToDate : UpdateResult
  data class Ready(val version: Int) : UpdateResult   // downloaded, waiting for the tap on the display
  data object Failed : UpdateResult
}

/**
 * Updates from the repo's GitHub Releases. HyperOS refuses an app installing itself through
 * PackageInstaller (assertCallerAndPackage: Permission denied), so the downloaded APK goes to the
 * system installer, which asks for one tap. check() is blocking: call it off the main thread. Never throws.
 */
class Updater(private val ctx: Context) {
  private val prefs = ctx.getSharedPreferences("desk", Context.MODE_PRIVATE)
  private val apk get() = File(File(ctx.cacheDir, "updates").apply { mkdirs() }, "desk.apk")

  fun installed(): Int = ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode.toInt()

  /** What the last check did, for Settings: "22:19 · non riuscito: HTTP 403". */
  var lastStatus: String
    get() = prefs.getString("update_status", "") ?: ""
    private set(v) = prefs.edit().putString("update_status", v).apply()

  fun check(): UpdateResult {
    val result = try {
      val release = newerRelease(String(fetch(LATEST)), installed())
      if (release == null) UpdateResult.UpToDate
      else { apk.writeBytes(fetch(release.apkUrl)); UpdateResult.Ready(release.version) }   // ~30 MB, fits in memory
    } catch (e: Exception) {   // network, disk: try again at the next check
      Log.w(TAG, "update check failed", e)
      lastStatus = "${now()} · non riuscito: ${e.message ?: e.javaClass.simpleName}"
      return UpdateResult.Failed
    }
    lastStatus = "${now()} · " + if (result is UpdateResult.Ready) "v${result.version} pronta" else "già aggiornata"
    Log.i(TAG, lastStatus)
    return result
  }

  /** Opens the system installer on the downloaded APK. Android refuses an APK not signed with our key. */
  fun install() {
    Wake.at(ctx, System.currentTimeMillis() + REOPEN_AFTER_MS, REOPEN_CODE)
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", apk)
    ctx.startActivity(
      Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
    )
  }

  /** HyperOS's autostart list; the app's info page (which has the same switch) if that screen is missing. */
  fun openAutostartSettings() {
    val miui = Intent().setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
    val info = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", ctx.packageName, null))
    for (i in listOf(miui, info)) {
      try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (e: Exception) { Log.w(TAG, "cannot open $i", e) }
    }
  }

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

  private fun now() = java.time.LocalTime.now().withNano(0).withSecond(0).toString()
}

/** "We were just replaced" → bring the display back sooner than the alarm, when HyperOS lets it through. */
class UpdateReceiver : BroadcastReceiver() {
  override fun onReceive(ctx: Context, intent: Intent) {
    if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
    Wake.at(ctx, System.currentTimeMillis() + 3_000, REOPEN_CODE)
    Wake.nextMorning(ctx)
  }
}
