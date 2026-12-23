package it.achar0.desk

import org.json.JSONObject

/** A published version: tag `v<versionCode>` with the signed APK attached. */
data class Release(val version: Int, val apkUrl: String)

const val UPDATE_EVERY_MS = 30 * 60_000L   // a push shows up within ~30 min; 2 GitHub API calls/h, limit is 60

/** GitHub's "latest release" JSON → the release to install, or null when there is nothing newer to install. */
fun newerRelease(json: String, installed: Int): Release? = try {
  val o = JSONObject(json)
  val version = o.getString("tag_name").removePrefix("v").toIntOrNull()
  val assets = o.getJSONArray("assets")
  val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.getString("name").endsWith(".apk") }
  if (version == null || apk == null || version <= installed) null
  else Release(version, apk.getString("browser_download_url"))
} catch (e: Exception) { null }   // rate limit page, outage, a release without assets: just no update

fun updateDue(lastCheckMs: Long, nowMs: Long) = nowMs - lastCheckMs >= UPDATE_EVERY_MS

/** HyperOS turns autostart off on every install, which also blocks the 06:00 wake-up and the start after
 *  boot. The app cannot read that setting, so it reminds after each new version until the line is tapped. */
fun autostartReminder(seenVersion: Int, installed: Int) = seenVersion != installed
