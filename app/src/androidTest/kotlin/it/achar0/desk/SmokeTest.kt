package it.achar0.desk

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test

class SmokeTest {
  @get:Rule val rule = createComposeRule()

  @Test fun renders() {
    rule.setContent { Text("ok") }
    rule.onNodeWithText("ok").assertExists()
  }
}
