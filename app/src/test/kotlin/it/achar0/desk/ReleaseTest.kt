package it.achar0.desk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseTest {
  private fun json(tag: String, vararg assets: String) =
    """{"tag_name":"$tag","assets":[${assets.joinToString(",") { """{"name":"$it","browser_download_url":"https://x/$it"}""" }}]}"""

  @Test fun newer_release_with_apk() =
    assertEquals(Release(12, "https://x/desk-v12.apk"), newerRelease(json("v12", "notes.txt", "desk-v12.apk"), installed = 11))

  @Test fun same_or_older_is_null() {
    assertNull(newerRelease(json("v12", "desk-v12.apk"), installed = 12))
    assertNull(newerRelease(json("v12", "desk-v12.apk"), installed = 13))
  }

  @Test fun no_apk_or_bad_tag_is_null() {
    assertNull(newerRelease(json("v12", "notes.txt"), installed = 1))
    assertNull(newerRelease(json("latest", "desk.apk"), installed = 1))
    assertNull(newerRelease(json("v12"), installed = 1))
    assertNull(newerRelease("<html>rate limited</html>", installed = 1))
  }

  @Test fun update_due_after_thirty_minutes() {
    val m = 60_000L
    assertFalse(updateDue(lastCheckMs = 600 * m, nowMs = 630 * m - 1))
    assertTrue(updateDue(lastCheckMs = 600 * m, nowMs = 630 * m))
    assertTrue(updateDue(lastCheckMs = 0, nowMs = 30 * m))
  }
}

class AutostartReminderTest {
  @Test fun shown_after_any_install_until_tapped() {
    assertTrue(autostartReminder(seenVersion = 0, installed = 20))    // first run, or the version before this feature
    assertTrue(autostartReminder(seenVersion = 19, installed = 20))   // just updated: HyperOS reset autostart
    assertFalse(autostartReminder(seenVersion = 20, installed = 20))  // tapped for this version
  }
}
