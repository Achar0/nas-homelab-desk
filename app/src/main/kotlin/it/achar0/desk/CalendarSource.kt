package it.achar0.desk

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances

data class EventDetails(val calendar: String, val location: String, val description: String)

/** The phone's own calendars (the synced Google account). */
class CalendarSource(private val ctx: Context) {
  /** Null without permission. Throws when the calendar app can't answer. */
  fun blocks(from: Long, to: Long): List<Block>? {
    if (ctx.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return null
    val uri = Instances.CONTENT_URI.buildUpon().also {
      ContentUris.appendId(it, from)
      ContentUris.appendId(it, to)
    }.build()
    val cols = arrayOf(
      Instances.TITLE,
      Instances.BEGIN,
      Instances.END,
      Instances.DISPLAY_COLOR,
      Instances.ALL_DAY,
      Instances.EVENT_ID,
    )
    val out = mutableListOf<Block>()
    ctx.contentResolver.query(uri, cols, "${Instances.VISIBLE} = 1", null, "${Instances.BEGIN} ASC")?.use { c ->
      while (c.moveToNext()) {
        val allDay = c.getInt(4) == 1
        // all-day instances are stored in UTC midnights: move them to local midnights
        val (start, end) = if (allDay) utcDayToLocal(c.getLong(1)) to utcDayToLocal(c.getLong(2)) else c.getLong(1) to c.getLong(2)
        out += Block(c.getString(0) ?: "", start, end, c.getInt(3), allDay, c.getLong(5))
      }
    }
    return out
  }

  /** Null when there is nothing to add to the card, or it can't be read. */
  fun details(id: Long): EventDetails? = try { read(id) } catch (e: RuntimeException) { null }

  private fun read(id: Long): EventDetails? {
    if (id <= 0L) return null
    if (ctx.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return null
    val cols = arrayOf(Events.CALENDAR_DISPLAY_NAME, Events.EVENT_LOCATION, Events.DESCRIPTION)
    ctx.contentResolver.query(Events.CONTENT_URI, cols, "${Events._ID} = ?", arrayOf(id.toString()), null)?.use { c ->
      if (c.moveToFirst()) {
        return EventDetails(
          calendar = c.getString(0).orEmpty(),
          location = c.getString(1).orEmpty(),
          description = c.getString(2).orEmpty(),
        )
      }
    }
    return null
  }

  private fun utcDayToLocal(ms: Long): Long {
    val day = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate()
    return day.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
  }
}
