package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppSettings
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.CallEndRed
import com.example.ui.theme.FrostGlassBorder
import com.example.ui.theme.FrostGlassFill
import com.example.ui.theme.LunarBlue
import com.example.ui.theme.MoonPearl
import com.example.ui.theme.MoonlitSurfaceElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SilverMist
import com.example.ui.theme.SlateDim

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ApiSetupScreen(
  initialSettings: AppSettings,
  isVerifying: Boolean,
  errorText: String?,
  onConnect: (apiKey: String, chatModel: String, ttsModel: String, voiceName: String, verifyFirst: Boolean) -> Unit,
) {
  var apiKey by remember(initialSettings.apiKey) { mutableStateOf(initialSettings.apiKey) }
  var showKey by remember { mutableStateOf(false) }
  var selectedChatModel by remember(initialSettings.chatModel) { mutableStateOf(initialSettings.chatModel) }
  var selectedTtsModel by remember(initialSettings.ttsModel) { mutableStateOf(initialSettings.ttsModel) }
  var selectedVoice by remember(initialSettings.voiceName) { mutableStateOf(initialSettings.voiceName) }
  var showCustomModel by remember { mutableStateOf(false) }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          colors = listOf(
            Color(0xD804060E),
            Color(0xEA080B18),
            Color(0xF505060C),
          ),
        ),
      )
      .windowInsetsPadding(WindowInsets.safeDrawing)
      .imePadding(),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 480.dp)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Glowing Moon AI Emblem
      Box(
        modifier = Modifier
          .size(88.dp)
          .clip(CircleShape)
          .background(
            Brush.radialGradient(
              colors = listOf(LunarBlue.copy(alpha = 0.28f), Color.Transparent),
            ),
          ),
        contentAlignment = Alignment.Center,
      ) {
        Image(
          painter = painterResource(id = R.drawable.ic_moon_logo_src_1798010786129),
          contentDescription = stringResource(R.string.cd_moon_logo),
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .size(72.dp)
            .clip(CircleShape),
        )
      }

      Spacer(Modifier.height(14.dp))

      Text(
        text = "MOON AI",
        style = MaterialTheme.typography.displaySmall,
        color = MoonPearl,
      )
      Spacer(Modifier.height(6.dp))
      Text(
        text = "Enter your Gemini API key to awaken Columbina Hyposelenia in the Silvermoon Hall.",
        style = MaterialTheme.typography.bodyMedium,
        color = SilverMist,
        textAlign = TextAlign.Center,
      )

      Spacer(Modifier.height(22.dp))

      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = FrostGlassFill,
        border = BorderStroke(1.dp, FrostGlassBorder),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          // API Key Input
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Key,
              contentDescription = null,
              tint = LunarBlue,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "Gemini API Key",
              style = MaterialTheme.typography.titleMedium,
              color = MoonPearl,
            )
          }

          OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            placeholder = {
              Text("AIzaSy...", color = SlateDim)
            },
            singleLine = true,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              IconButton(
                onClick = { showKey = !showKey },
                modifier = Modifier.testTag("toggle_key_visibility"),
              ) {
                Icon(
                  imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                  contentDescription = if (showKey) "Hide API key" else "Show API key",
                  tint = SilverMist,
                )
              }
            },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = LunarBlue,
              unfocusedBorderColor = FrostGlassBorder,
              focusedTextColor = MoonPearl,
              unfocusedTextColor = MoonPearl,
              cursorColor = LunarBlue,
              focusedContainerColor = ObsidianVoid.copy(alpha = 0.55f),
              unfocusedContainerColor = ObsidianVoid.copy(alpha = 0.4f),
            ),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("api_key_input"),
          )

          Text(
            text = "Stored only on your device. Used for both chat and live Gemini voice.",
            style = MaterialTheme.typography.labelMedium,
            color = SlateDim,
          )

          // Chat Model Picker
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = AuroraViolet,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "Chat Model",
                style = MaterialTheme.typography.titleMedium,
                color = MoonPearl,
              )
            }
            Text(
              text = if (showCustomModel) "Presets" else "Custom",
              style = MaterialTheme.typography.labelMedium,
              color = LunarBlue,
              modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { showCustomModel = !showCustomModel }
                .padding(horizontal = 8.dp, vertical = 6.dp),
            )
          }

          if (showCustomModel) {
            OutlinedTextField(
              value = selectedChatModel,
              onValueChange = { selectedChatModel = it },
              singleLine = true,
              label = { Text("Model ID") },
              placeholder = { Text("gemini-3.5-flash-lite") },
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
          } else {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              AppSettings.CHAT_MODEL_OPTIONS.forEach { model ->
                val selected = selectedChatModel == model
                FilterChip(
                  selected = selected,
                  onClick = { selectedChatModel = model },
                  label = {
                    Text(
                      text = model.removePrefix("gemini-"),
                      style = MaterialTheme.typography.labelMedium,
                    )
                  },
                  colors = FilterChipDefaults.filterChipColors(
                    containerColor = MoonlitSurfaceElevated.copy(alpha = 0.7f),
                    labelColor = SilverMist,
                    selectedContainerColor = LunarBlue.copy(alpha = 0.24f),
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
          }

          // Gemini Voice Picker
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.GraphicEq,
              contentDescription = null,
              tint = LunarBlue,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "Live Call Voice (${selectedTtsModel.removePrefix("gemini-")})",
              style = MaterialTheme.typography.titleMedium,
              color = MoonPearl,
            )
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AppSettings.VOICE_OPTIONS.forEach { (voice, _) ->
              val selected = selectedVoice == voice
              FilterChip(
                selected = selected,
                onClick = { selectedVoice = voice },
                label = {
                  Text(voice, style = MaterialTheme.typography.labelMedium)
                },
                colors = FilterChipDefaults.filterChipColors(
                  containerColor = MoonlitSurfaceElevated.copy(alpha = 0.7f),
                  labelColor = SilverMist,
                  selectedContainerColor = AuroraViolet.copy(alpha = 0.24f),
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

          if (!errorText.isNullOrBlank()) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = CallEndRed.copy(alpha = 0.16f),
              border = BorderStroke(1.dp, CallEndRed.copy(alpha = 0.45f)),
            ) {
              Text(
                text = errorText,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFFFC1CC),
                modifier = Modifier.padding(12.dp),
              )
            }
          }

          Button(
            onClick = {
              onConnect(apiKey, selectedChatModel, selectedTtsModel, selectedVoice, true)
            },
            enabled = !isVerifying,
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = LunarBlue,
              contentColor = ObsidianVoid,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .height(52.dp)
              .testTag("connect_api_button"),
          ) {
            if (isVerifying) {
              CircularProgressIndicator(
                color = ObsidianVoid,
                strokeWidth = 2.dp,
                modifier = Modifier.size(20.dp),
              )
            } else {
              Text(
                text = "Enter the Silvermoon Hall",
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }

          TextButton(
            onClick = {
              onConnect(apiKey, selectedChatModel, selectedTtsModel, selectedVoice, false)
            },
            enabled = !isVerifying && apiKey.isNotBlank(),
            modifier = Modifier
              .align(Alignment.CenterHorizontally)
              .testTag("skip_verify_button"),
          ) {
            Text(
              text = "Save & continue without check",
              style = MaterialTheme.typography.labelMedium,
              color = SilverMist,
            )
          }
        }
      }
    }
  }
}
