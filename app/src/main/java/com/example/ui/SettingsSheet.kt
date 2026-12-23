package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.AppSettings
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.CallEndRed
import com.example.ui.theme.FrostGlassBorder
import com.example.ui.theme.LunarBlue
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.MoonPearl
import com.example.ui.theme.MoonlitSurfaceElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SilverMist
import com.example.ui.theme.SlateDim

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsSheet(
  settings: AppSettings,
  onSave: (AppSettings) -> Unit,
  onClearHistory: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var apiKey by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }
  var showKey by remember { mutableStateOf(false) }
  var chatModel by remember(settings.chatModel) { mutableStateOf(settings.chatModel) }
  var ttsModel by remember(settings.ttsModel) { mutableStateOf(settings.ttsModel) }
  var voiceName by remember(settings.voiceName) { mutableStateOf(settings.voiceName) }
  var useGeminiTts by remember(settings.useGeminiTts) { mutableStateOf(settings.useGeminiTts) }
  var handsFree by remember(settings.handsFreeCall) { mutableStateOf(settings.handsFreeCall) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MidnightIndigo,
    contentColor = MoonPearl,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = "Moon AI Settings",
        style = MaterialTheme.typography.headlineMedium,
        color = MoonPearl,
      )

      OutlinedTextField(
        value = apiKey,
        onValueChange = { apiKey = it },
        label = { Text("Gemini API Key") },
        singleLine = true,
        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
          IconButton(onClick = { showKey = !showKey }) {
            Icon(
              imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
              contentDescription = if (showKey) "Hide key" else "Show key",
              tint = SilverMist,
            )
          }
        },
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = LunarBlue,
          unfocusedBorderColor = FrostGlassBorder,
          focusedTextColor = MoonPearl,
          unfocusedTextColor = MoonPearl,
          focusedLabelColor = LunarBlue,
          unfocusedLabelColor = SilverMist,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("settings_api_key_input"),
      )

      Text("Chat Model ID", style = MaterialTheme.typography.titleMedium, color = MoonPearl)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AppSettings.CHAT_MODEL_OPTIONS.forEach { option ->
          val selected = chatModel == option
          FilterChip(
            selected = selected,
            onClick = { chatModel = option },
            label = { Text(option.removePrefix("gemini-")) },
            colors = FilterChipDefaults.filterChipColors(
              containerColor = MoonlitSurfaceElevated,
              labelColor = SilverMist,
              selectedContainerColor = LunarBlue.copy(alpha = 0.25f),
              selectedLabelColor = MoonPearl,
            ),
            border = FilterChipDefaults.filterChipBorder(
              enabled = true,
              selected = selected,
              borderColor = FrostGlassBorder,
              selectedBorderColor = LunarBlue,
            ),
          )
        }
      }
      OutlinedTextField(
        value = chatModel,
        onValueChange = { chatModel = it },
        label = { Text("Custom Chat Model") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = LunarBlue,
          unfocusedBorderColor = FrostGlassBorder,
          focusedTextColor = MoonPearl,
          unfocusedTextColor = MoonPearl,
          focusedLabelColor = LunarBlue,
          unfocusedLabelColor = SilverMist,
        ),
        modifier = Modifier.fillMaxWidth(),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Use Gemini API Voice", style = MaterialTheme.typography.titleMedium, color = MoonPearl)
          Text(
            "Synthesizes soft voice audio via your Gemini key",
            style = MaterialTheme.typography.labelMedium,
            color = SlateDim,
          )
        }
        Switch(
          checked = useGeminiTts,
          onCheckedChange = { useGeminiTts = it },
          colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = LunarBlue),
        )
      }

      if (useGeminiTts) {
        Text("Voice Model", style = MaterialTheme.typography.labelLarge, color = SilverMist)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AppSettings.TTS_MODEL_OPTIONS.forEach { option ->
            val selected = ttsModel == option
            FilterChip(
              selected = selected,
              onClick = { ttsModel = option },
              label = { Text(option.removePrefix("gemini-")) },
              colors = FilterChipDefaults.filterChipColors(
                containerColor = MoonlitSurfaceElevated,
                labelColor = SilverMist,
                selectedContainerColor = AuroraViolet.copy(alpha = 0.25f),
                selectedLabelColor = MoonPearl,
              ),
              border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = selected,
                borderColor = FrostGlassBorder,
                selectedBorderColor = AuroraViolet,
              ),
            )
          }
        }

        Text("Columbina Voice", style = MaterialTheme.typography.labelLarge, color = SilverMist)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AppSettings.VOICE_OPTIONS.forEach { (name, desc) ->
            val selected = voiceName == name
            FilterChip(
              selected = selected,
              onClick = { voiceName = name },
              label = { Text("$name · $desc") },
              colors = FilterChipDefaults.filterChipColors(
                containerColor = MoonlitSurfaceElevated,
                labelColor = SilverMist,
                selectedContainerColor = AuroraViolet.copy(alpha = 0.25f),
                selectedLabelColor = MoonPearl,
              ),
              border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = selected,
                borderColor = FrostGlassBorder,
                selectedBorderColor = AuroraViolet,
              ),
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Hands-free Live Call", style = MaterialTheme.typography.titleMedium, color = MoonPearl)
          Text(
            "Auto-listen after Columbina finishes speaking",
            style = MaterialTheme.typography.labelMedium,
            color = SlateDim,
          )
        }
        Switch(
          checked = handsFree,
          onCheckedChange = { handsFree = it },
          colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = LunarBlue),
        )
      }

      Button(
        onClick = {
          onSave(
            settings.copy(
              apiKey = apiKey.trim(),
              chatModel = chatModel.trim().ifEmpty { AppSettings.DEFAULT_CHAT_MODEL },
              ttsModel = ttsModel.trim().ifEmpty { AppSettings.DEFAULT_TTS_MODEL },
              voiceName = voiceName.trim().ifEmpty { AppSettings.DEFAULT_VOICE_NAME },
              useGeminiTts = useGeminiTts,
              handsFreeCall = handsFree,
            ),
          )
          onDismiss()
        },
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = LunarBlue, contentColor = ObsidianVoid),
        modifier = Modifier
          .fillMaxWidth()
          .height(50.dp)
          .testTag("save_settings_button"),
      ) {
        Text("Save Settings", style = MaterialTheme.typography.labelLarge)
      }

      OutlinedButton(
        onClick = {
          onClearHistory()
          onDismiss()
        },
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, CallEndRed.copy(alpha = 0.5f)),
        modifier = Modifier
          .fillMaxWidth()
          .height(48.dp)
          .testTag("clear_history_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.DeleteOutline,
          contentDescription = null,
          tint = CallEndRed,
        )
        Spacer(Modifier.height(0.dp))
        Text(
          text = "  Clear Conversation History",
          style = MaterialTheme.typography.labelLarge,
          color = CallEndRed,
        )
      }

      // Required CC-BY-4.0 attribution for the user-provided Columbina 3D model
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MoonlitSurfaceElevated.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, FrostGlassBorder),
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text("3D Model Credit (CC-BY-4.0)", style = MaterialTheme.typography.labelLarge, color = SilverMist)
          Text(
            text = "\"Columbina Genshin Impact\" by ilyakardailskiy (sketchfab.com/ilyakardailskiy), licensed under CC-BY-4.0.",
            style = MaterialTheme.typography.labelSmall,
            color = SlateDim,
          )
        }
      }
    }
  }
}
