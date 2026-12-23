package it.achar0.desk

import org.junit.Assert.assertEquals
import org.junit.Test

class DescriptionTest {
  @Test fun html_paragraphs_become_lines() {
    val html = "<p>Primo</p><div>Secondo<br>Terzo<br />Quarto</div><ul><li><b>Quinto</b> e <a href=\"x\">link</a></li></ul>"
    assertEquals("Primo\nSecondo\nTerzo\nQuarto\nQuinto e link", cleanDescription(html))
  }

  @Test fun entities_decoded() {
    val raw = "A &amp; B &lt; C &gt; D &quot;E&quot; &#39;F&#39;&nbsp;G &amp;lt;"
    assertEquals("A & B < C > D \"E\" 'F' G &lt;", cleanDescription(raw))
  }

  @Test fun blank_lines_collapsed() {
    val raw = "  \n\n  Prima riga  \n   \n<p> &nbsp; </p>\n\n  Seconda riga \n\n  Terza  \n  "
    assertEquals("Prima riga\nSeconda riga\nTerza", cleanDescription(raw))
  }

  @Test fun cut_to_six_lines_with_ellipsis() {
    val eight = (1..8).joinToString("\n") { "Riga $it" }
    assertEquals("Riga 1\nRiga 2\nRiga 3\nRiga 4\nRiga 5\nRiga 6…", cleanDescription(eight))
    val six = (1..6).joinToString("\n") { "Riga $it" }
    assertEquals(six, cleanDescription(six))
  }

  @Test fun plain_text_unchanged() {
    assertEquals("Aula 3B\nPortare il badge", cleanDescription("Aula 3B\nPortare il badge"))
  }

  @Test fun empty_stays_empty() {
    assertEquals("", cleanDescription(""))
    assertEquals("", cleanDescription("   \n <p>&nbsp;</p> <br> "))
  }
}

class CalendarLabelTest {
  @Test fun named_calendar_is_kept() {
    assertEquals("Studio", calendarLabel("  Studio "))
  }

  @Test fun account_email_or_blank_becomes_generic() {
    assertEquals("Calendario", calendarLabel("someone@example.com"))
    assertEquals("Calendario", calendarLabel(""))
    assertEquals("Calendario", calendarLabel(null))
  }
}
