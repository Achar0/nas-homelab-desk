package it.achar0.desk

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import it.achar0.desk.ui.DeskColors
import it.achar0.desk.ui.DeskType
import it.achar0.desk.ui.Motion
import it.achar0.desk.ui.pressable
import it.achar0.desk.ui.reducedMotion
import it.achar0.desk.ui.rememberHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SegmentThumbColor = Color(0xFF636366)

/** Home's address, token, display options and updates. Opened on first run and by a two-finger hold. */
@Composable
fun SettingsScreen(
  prefs: Prefs,
  updater: Updater,
  onReady: (Int) -> Unit,
  onNightAutoChange: (Boolean) -> Unit = { prefs.nightAuto = it },
  onFaceChange: (Int) -> Unit = { prefs.face = it },
  lastCrash: String = "",
  drift: Pair<Dp, Dp> = 0.dp to 0.dp,
  onDone: () -> Unit,
) {
  var url by remember { mutableStateOf(prefs.url) }
  var token by remember { mutableStateOf(prefs.token) }
  var result by remember { mutableStateOf("") }
  var update by remember { mutableStateOf("") }
  var lastStatus by remember { mutableStateOf(updater.lastStatus) }
  var nightAuto by remember { mutableStateOf(prefs.nightAuto) }
  var face by remember { mutableIntStateOf(prefs.face.coerceIn(0, 2)) }
  val scope = rememberCoroutineScope()

  Box(Modifier.fillMaxSize().background(Color.Black)) {
    Column(
      Modifier.fillMaxSize()
        .offset(drift.first, drift.second)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 40.dp, vertical = 24.dp),
    ) {
      Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Impostazioni", style = DeskType.Title, color = DeskColors.Label)
        Spacer(Modifier.weight(1f))
        Text(
          "Fine",
          style = DeskType.Callout,
          color = DeskColors.Blue,
          modifier = Modifier.pressable(onDone).padding(vertical = 4.dp),
        )
      }
      Spacer(Modifier.height(18.dp))
      Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.Top,
      ) {
        // Left column: Home
        Column(Modifier.weight(1f)) {
          GroupedSection("Home") {
            FieldRow(
              label = "Indirizzo",
              value = url,
              onValueChange = { url = it },
              placeholder = "https://…:3443",
              keyboardType = KeyboardType.Uri,
            )
            Hairline()
            FieldRow(
              label = "Token",
              value = token,
              onValueChange = { token = it },
              placeholder = "Token",
              keyboardType = KeyboardType.Password,
              visualTransformation = PasswordVisualTransformation(),
            )
            Hairline()
            // Prova tests what is typed without saving it: Fine still discards unsaved address/token edits
            Row(
              Modifier.fillMaxWidth()
                .pressable {
                  scope.launch {
                    result = when (val r = withContext(Dispatchers.IO) { DeskApi(url, token).get() }) {
                      is Fetch.Ok -> "Ok"
                      Fetch.BadToken -> "Token sbagliato"
                      is Fetch.Failed -> if (r.code == 404) "404: desk spento su Home o indirizzo sbagliato" else "Errore HTTP ${r.code}"
                      Fetch.Unreachable -> "Non raggiungibile"
                    }
                  }
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text("Prova", style = DeskType.Callout, color = DeskColors.Blue)
              if (result.isNotEmpty()) {
                Text(
                  result,
                  style = DeskType.Caption,
                  color = if (result == "Ok") DeskColors.Green else DeskColors.Secondary,
                  modifier = Modifier.weight(1f),
                )
              }
            }
            Hairline()
            Box(
              Modifier.fillMaxWidth()
                .pressable {
                  prefs.url = url
                  prefs.token = token
                  onDone()
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
              Text(
                "Salva",
                style = DeskType.Callout.copy(fontWeight = FontWeight.SemiBold),
                color = DeskColors.Blue,
              )
            }
          }
        }

        // Right column: Display, then Aggiornamenti
        Column(
          Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
          GroupedSection("Display") {
            Row(
              Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(
                "Modalità notte automatica",
                style = DeskType.Callout,
                color = DeskColors.Label,
                modifier = Modifier.weight(1f),
              )
              IosSwitch(
                checked = nightAuto,
                onCheckedChange = {
                  nightAuto = it
                  onNightAutoChange(it)
                },
              )
            }
            Hairline()
            Column(
              Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text("Quadrante", style = DeskType.Callout, color = DeskColors.Label)
              SegmentedControl(
                options = listOf("Classico", "Grande", "Analogico"),
                selected = face,
                onSelect = {
                  face = it
                  onFaceChange(it)
                },
              )
            }
          }

          if (!updater.mayReopen()) {
            GroupedSection("Riapertura") {
              Column(
                Modifier.fillMaxWidth()
                  .pressable { updater.openReopenSettings() }
                  .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text("Consenti a Desk di riaprirsi da sola", style = DeskType.Callout, color = DeskColors.Blue)
                Text(
                  "Nella pagina che si apre, attiva «Mostra sopra altre app»",
                  style = DeskType.Caption,
                  color = DeskColors.Secondary,
                )
              }
            }
          }

          GroupedSection("Aggiornamenti") {
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
              Text(
                "Versione v${updater.installed()}",
                style = DeskType.Callout.copy(fontFeatureSettings = "tnum"),
                color = DeskColors.Label,
              )
            }
            Hairline()
            Column(
              Modifier.fillMaxWidth()
                .pressable {
                  update = "Controllo…"
                  scope.launch {
                    val r = withContext(Dispatchers.IO) { updater.check() }
                    lastStatus = updater.lastStatus
                    update = when (r) {
                      UpdateResult.UpToDate -> "Già aggiornata"
                      is UpdateResult.Ready -> {
                        onReady(r.version)
                        "v${r.version} pronta: tocca «Aggiorna» sul display"
                      }
                      UpdateResult.Failed -> "Controllo non riuscito"
                    }
                  }
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text("Cerca aggiornamenti", style = DeskType.Callout, color = DeskColors.Blue)
              if (update.isNotEmpty()) {
                Text(update, style = DeskType.Caption, color = DeskColors.Secondary)
              }
            }
            if (lastStatus.isNotEmpty()) {
              Hairline()
              Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(
                  "Ultimo controllo: $lastStatus",
                  style = DeskType.Footnote,
                  color = DeskColors.Secondary,
                )
              }
            }
            if (lastCrash.isNotEmpty()) {
              Hairline()
              Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(
                  "Ultima chiusura imprevista: $lastCrash",
                  style = DeskType.Footnote,
                  color = DeskColors.Secondary,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun GroupedSection(title: String, content: @Composable ColumnScope.() -> Unit) {
  Column(Modifier.fillMaxWidth()) {
    Text(
      title.uppercase(IT),
      style = DeskType.Footnote.copy(fontWeight = FontWeight.Medium),
      color = DeskColors.Secondary,
      modifier = Modifier.padding(start = 16.dp, bottom = 6.dp),
    )
    Column(
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(DeskColors.Fill),
      content = content,
    )
  }
}

@Composable
private fun Hairline() {
  Box(
    Modifier.padding(start = 16.dp)
      .fillMaxWidth()
      .height(0.5.dp)
      .background(DeskColors.Tertiary),
  )
}

@Composable
private fun FieldRow(
  label: String,
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  keyboardType: KeyboardType = KeyboardType.Text,
  visualTransformation: VisualTransformation = VisualTransformation.None,
) {
  Row(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      label,
      style = DeskType.Callout,
      color = DeskColors.Label,
      modifier = Modifier.width(96.dp),
    )
    BasicTextField(
      value = value,
      onValueChange = onValueChange,
      singleLine = true,
      textStyle = DeskType.Callout.copy(color = DeskColors.Label),
      cursorBrush = SolidColor(DeskColors.Blue),
      keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
      visualTransformation = visualTransformation,
      modifier = Modifier.weight(1f),
      decorationBox = { innerTextField ->
        Box(contentAlignment = Alignment.CenterStart) {
          if (value.isEmpty()) {
            Text(placeholder, style = DeskType.Callout, color = DeskColors.Tertiary, maxLines = 1)
          }
          innerTextField()
        }
      },
    )
  }
}

@Composable
private fun IosSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
  val haptics = rememberHaptics()
  val reduce = reducedMotion()
  val progress by animateFloatAsState(
    targetValue = if (checked) 1f else 0f,
    animationSpec = if (reduce) snap() else Motion.snappy,
    label = "iosSwitch",
  )
  val trackColor = lerp(DeskColors.Tertiary, DeskColors.Green, progress.coerceIn(0f, 1f))
  Box(
    Modifier.width(51.dp)
      .height(31.dp)
      .clip(CircleShape)
      .background(trackColor)
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
      ) {
        haptics.tick()
        onCheckedChange(!checked)
      }
      .padding(2.dp),
    contentAlignment = Alignment.CenterStart,
  ) {
    Box(
      Modifier.size(27.dp)
        .graphicsLayer { translationX = 20.dp.toPx() * progress }
        .background(Color.White, CircleShape),
    )
  }
}

@Composable
private fun SegmentedControl(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
  val haptics = rememberHaptics()
  val reduce = reducedMotion()
  val pos by animateFloatAsState(
    targetValue = selected.toFloat(),
    animationSpec = if (reduce) snap() else Motion.snappy,
    label = "segmentThumb",
  )
  Box(
    Modifier.fillMaxWidth()
      .height(34.dp)
      .clip(RoundedCornerShape(9.dp))
      .background(DeskColors.FillPressed)
      .padding(2.dp),
  ) {
    Box(
      Modifier.fillMaxWidth(1f / options.size)
        .fillMaxHeight()
        .graphicsLayer { translationX = size.width * pos }
        .background(SegmentThumbColor, RoundedCornerShape(7.dp)),
    )
    Row(Modifier.fillMaxSize()) {
      options.forEachIndexed { index, label ->
        Box(
          Modifier.weight(1f)
            .fillMaxHeight()
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
            ) {
              if (selected != index) {
                haptics.tick()
                onSelect(index)
              }
            },
          contentAlignment = Alignment.Center,
        ) {
          Text(
            label,
            style = DeskType.Footnote.copy(
              fontWeight = if (selected == index) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = DeskColors.Label,
            maxLines = 1,
          )
        }
      }
    }
  }
}
