package it.achar0.desk

import android.content.Context

/** Home's address and the token, typed once in Settings. Private to the app, never in the APK. */
class Prefs(ctx: Context) {
  private val sp = ctx.getSharedPreferences("desk", Context.MODE_PRIVATE)
  var url: String
    get() = sp.getString("url", "") ?: ""
    set(v) = sp.edit().putString("url", v.trim()).apply()
  var token: String
    get() = sp.getString("token", "") ?: ""
    set(v) = sp.edit().putString("token", v.trim()).apply()
  /** The version whose autostart reminder was tapped. */
  var seenVersion: Int
    get() = sp.getInt("seen_version", 0)
    set(v) = sp.edit().putInt("seen_version", v).apply()
  var face: Int
    get() = sp.getInt("face", 0)
    set(v) = sp.edit().putInt("face", v).apply()
  var nightAuto: Boolean
    get() = sp.getBoolean("night_auto", true)
    set(v) = sp.edit().putBoolean("night_auto", v).apply()
  val configured: Boolean get() = url.isNotEmpty() && token.isNotEmpty()
}
