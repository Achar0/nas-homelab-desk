package it.achar0.desk

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "DeskUpdater"
const val REOPEN_CODE = 2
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
 *
 * The APK is downloaded once and stays in the cache until its version is installed: the line on the display may wait
 * for days, and the next checks find it there.
 */
class Updater(private val ctx: Context) {
  private val prefs = ctx.getSharedPreferences("desk", Context.MODE_PRIVATE)
  private val dir get() = File(ctx.cacheDir, "updates").apply { mkdirs() }
  private fun apk(version: Int) = File(dir, "desk-v$version.apk")

  fun installed(): Int = ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode.toInt()

  /** What the last check did, for Settings: "22:19 · non riuscito: HTTP 403". */
  var lastStatus: String
    get() = prefs.getString("update_status", "") ?: ""
    private set(v) = prefs.edit().putString("update_status", v).apply()

  @Synchronized   // the half-hourly check and "Cerca aggiornamenti" may meet
  fun check(): UpdateResult {
    val result = try {
      val release = open(ctx.getString(R.string.releases_url)) { newerRelease(it.bufferedReader().readText(), installed()) }
      if (release != null) download(release) else dir.listFiles()?.forEach { it.delete() }
      if (release == null) UpdateResult.UpToDate else UpdateResult.Ready(release.version)
    } catch (e: Exception) {   // network, disk: try again at the next check
      Log.w(TAG, "update check failed", e)
      lastStatus = "${now()} · non riuscito: ${e.message ?: e.javaClass.simpleName}"
      return UpdateResult.Failed
    }
    lastStatus = "${now()} · " + if (result is UpdateResult.Ready) "v${result.version} pronta" else "già aggiornata"
    Log.i(TAG, lastStatus)
    return result
  }

  private fun download(release: Release) {
    if (isWhole(apk(release.version), release.version)) return
    dir.listFiles()?.forEach { it.delete() }   // older versions, half downloads
    val part = File(dir, "part")
    open(release.apkUrl) { from -> part.outputStream().use { from.copyTo(it) } }
    check(isWhole(part, release.version)) { "scarico rovinato" }
    check(part.renameTo(apk(release.version))) { "file non salvato" }
  }

  /** Android can read it, and it is that version of this app. Its signature is checked by the installer. */
  private fun isWhole(file: File, version: Int): Boolean {
    val info = ctx.packageManager.getPackageArchiveInfo(file.path, 0) ?: return false
    return info.packageName == ctx.packageName && info.longVersionCode.toInt() == version
  }

  /**
   * Opens the system installer on the downloaded APK. Android refuses an APK not signed with our key.
   * False when the file is gone (Android may empty the cache): the next check downloads it again.
   */
  fun install(version: Int): Boolean {
    if (!isWhole(apk(version), version)) return false
    Wake.at(ctx, System.currentTimeMillis() + REOPEN_AFTER_MS, REOPEN_CODE)
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", apk(version))
    ctx.startActivity(
      Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    return true
  }

  /** Whether Android lets the display come back by itself at 06:00 and after a crash (see [Wake]). */
  fun mayReopen() = Settings.canDrawOverlays(ctx)

  /** Android's page of that permission, "Display over other apps". */
  fun openReopenSettings() = open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", ctx.packageName, null)))

  /** HyperOS's autostart list; the app's info page (which has the same switch) if that screen is missing. */
  fun openAutostartSettings() {
    val miui = Intent().setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
    open(miui, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)))
  }

  /** The first of these pages that this phone has. */
  private fun open(vararg pages: Intent) {
    for (i in pages) {
      try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (e: Exception) { Log.w(TAG, "cannot open $i", e) }
    }
  }

  private fun <T> open(url: String, read: (InputStream) -> T): T {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 10_000
    c.readTimeout = 30_000
    c.setRequestProperty("Accept", "application/vnd.github+json")
    c.setRequestProperty("User-Agent", "desk-updater")   // GitHub's API refuses requests without one
    try {
      check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
      return c.inputStream.use(read)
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
