package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CameraPreset
import com.example.model.ColumbinaMood
import com.example.model.VoiceCallState
import com.example.ui.theme.CallEndRed
import com.example.ui.theme.FrostGlassBorder
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.LunarBlue
import com.example.ui.theme.MoonPearl
import com.example.ui.theme.MoonlitSurface
import com.example.ui.theme.MoonlitSurfaceElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SilverMist
import com.example.ui.theme.SlateDim
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun VideoCallOverlay(
  callState: VoiceCallState,
  mood: ColumbinaMood,
  cameraPreset: CameraPreset,
  isMicMuted: Boolean,
  callSeconds: Long,
  audioLevel: Float,
  userTranscript: String,
  columbinaCaption: String,
  voiceSourceLabel: String,
  voiceNotice: String?,
  isWhisperOpen: Boolean,
  onToggleMute: () -> Unit,
  onTapListen: () -> Unit,
  onCycleCamera: () -> Unit,
  onToggleWhisper: () -> Unit,
  onSendWhisper: (String) -> Unit,
  onEndCall: () -> Unit,
) {
  BackHandler { onEndCall() }

  var whisperText by remember { mutableStateOf("") }
  val formattedTime = remember(callSeconds) {
    val m = callSeconds / 60
    val s = callSeconds % 60
    "%02d:%02d".format(m, s)
  }

  val statusLabel = when (callState) {
    VoiceCallState.LISTENING -> "Listening..."
    VoiceCallState.THINKING -> "Thinking under the moon..."
    VoiceCallState.SPEAKING -> "Speaking"
    VoiceCallState.MUTED -> "Muted"
    VoiceCallState.ERROR -> "Retry voice"
    VoiceCallState.IDLE -> "Tap mic to speak"
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          0f to Color(0x6605070E),
          0.22f to Color.Transparent,
          0.62f to Color.Transparent,
          1f to Color(0xDA05060C),
        ),
      )
      .windowInsetsPadding(WindowInsets.safeDrawing)
      .imePadding(),
  ) {
    // Top Video Call Header + mini self-view PiP
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .align(Alignment.TopCenter),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Top,
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
          shape = CircleShape,
          color = Color(0x990B1020),
          border = BorderStroke(1.dp, FrostGlassBorder),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
          ) {
            Box(
              modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (callState == VoiceCallState.ERROR) CallEndRed else LiveEmerald),
            )
            Text(
              text = "LIVE  •  $formattedTime",
              style = MaterialTheme.typography.labelMedium,
              color = MoonPearl,
            )
          }
        }
        Text(
          text = "Columbina",
          style = MaterialTheme.typography.headlineMedium,
          color = MoonPearl,
          modifier = Modifier.padding(start = 4.dp),
        )
        Row(
          modifier = Modifier.padding(start = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.GraphicEq,
            contentDescription = null,
            tint = mood.color,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = "$statusLabel  •  $voiceSourceLabel",
            style = MaterialTheme.typography.labelMedium,
            color = SilverMist,
          )
        }
      }

      // Authentic video-call PiP corner tile (Traveler / Moon cam toggle)
      Surface(
        onClick = onCycleCamera,
        shape = RoundedCornerShape(18.dp),
        color = Color(0xAA0C1124),
        border = BorderStroke(1.dp, mood.color.copy(alpha = 0.45f)),
        modifier = Modifier
          .size(width = 76.dp, height = 102.dp)
          .testTag("pip_camera_tile"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Image(
            painter = painterResource(id = R.drawable.ic_moon_logo_src_1798010786129),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.25f,
            modifier = Modifier.fillMaxSize(),
          )
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Person,
              contentDescription = null,
              tint = MoonPearl.copy(alpha = 0.85f),
              modifier = Modifier.size(22.dp),
            )
            Text(
              text = "You",
              style = MaterialTheme.typography.labelSmall,
              color = SilverMist,
            )
            Text(
              text = cameraPreset.label,
              style = MaterialTheme.typography.labelSmall,
              color = mood.color,
              textAlign = TextAlign.Center,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }

    // Bottom Call Captions, Audio Waveform & Controls
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 520.dp)
        .align(Alignment.BottomCenter)
        .padding(horizontal = 18.dp, vertical = 14.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Live user transcript pill
      if (userTranscript.isNotBlank()) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = LunarBlue.copy(alpha = 0.18f),
          border = BorderStroke(1.dp, LunarBlue.copy(alpha = 0.35f)),
        ) {
          Text(
            text = "You: $userTranscript",
            style = MaterialTheme.typography.bodyMedium,
            color = MoonPearl,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
          )
        }
      }

      // Live subtitle caption from Columbina
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0x9A0A0F20),
        border = BorderStroke(1.dp, mood.color.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = columbinaCaption,
            style = MaterialTheme.typography.bodyLarge,
            color = MoonPearl,
            textAlign = TextAlign.Center,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
          )
          // Live audio waveform reacting directly to Gemini voice / mic level
          LiveWaveformBar(
            level = if (callState == VoiceCallState.SPEAKING || callState == VoiceCallState.LISTENING) {
              audioLevel.coerceAtLeast(0.18f)
            } else if (callState == VoiceCallState.THINKING) 0.25f else 0.05f,
            tint = if (callState == VoiceCallState.LISTENING) LiveEmerald else mood.color,
          )
        }
      }

      if (!voiceNotice.isNullOrBlank()) {
        Text(
          text = voiceNotice,
          style = MaterialTheme.typography.labelMedium,
          color = Color(0xFFFFD6A8),
          textAlign = TextAlign.Center,
        )
      }

      // Optional whisper text box inside the live call
      AnimatedVisibility(
        visible = isWhisperOpen,
        enter = fadeIn(),
        exit = fadeOut(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = whisperText,
            onValueChange = { whisperText = it },
            placeholder = { Text("Whisper a message...", color = SlateDim) },
            singleLine = true,
            shape = RoundedCornerShape(22.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(
              onSend = {
                if (whisperText.isNotBlank()) {
                  onSendWhisper(whisperText)
                  whisperText = ""
                }
              },
            ),
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = mood.color,
              unfocusedBorderColor = FrostGlassBorder,
              focusedTextColor = MoonPearl,
              unfocusedTextColor = MoonPearl,
              focusedContainerColor = MoonlitSurface.copy(alpha = 0.9f),
              unfocusedContainerColor = MoonlitSurface.copy(alpha = 0.8f),
            ),
            modifier = Modifier
              .weight(1f)
              .testTag("whisper_input"),
          )
          Surface(
            onClick = {
              if (whisperText.isNotBlank()) {
                onSendWhisper(whisperText)
                whisperText = ""
              }
            },
            shape = CircleShape,
            color = LunarBlue,
            modifier = Modifier.size(48.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Send,
                contentDescription = stringResource(R.string.cd_send_message),
                tint = ObsidianVoid,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }

      // Authentic Video-Call Action Bar
      Surface(
        shape = RoundedCornerShape(32.dp),
        color = Color(0xBB0A0E1E),
        border = BorderStroke(1.dp, FrostGlassBorder),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Mute / Unmute
          CallControlButton(
            active = !isMicMuted,
            icon = if (isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
            contentDescription = stringResource(R.string.cd_toggle_mic),
            containerColor = if (isMicMuted) Color(0x44FFFFFF) else MoonlitSurfaceElevated,
            iconTint = if (isMicMuted) CallEndRed else MoonPearl,
            testTag = "call_mute_button",
            onClick = onToggleMute,
          )
          // Tap to talk / interrupt
          CallControlButton(
            active = callState == VoiceCallState.LISTENING,
            icon = Icons.Rounded.GraphicEq,
            contentDescription = "Tap to speak now",
            containerColor = if (callState == VoiceCallState.LISTENING) LiveEmerald else LunarBlue.copy(alpha = 0.25f),
            iconTint = if (callState == VoiceCallState.LISTENING) ObsidianVoid else MoonPearl,
            testTag = "call_speak_button",
            onClick = onTapListen,
          )
          // Camera angle switch
          CallControlButton(
            active = false,
            icon = Icons.Rounded.Cameraswitch,
            contentDescription = stringResource(R.string.cd_toggle_camera),
            containerColor = MoonlitSurfaceElevated,
            iconTint = MoonPearl,
            testTag = "call_camera_button",
            onClick = onCycleCamera,
          )
          // Whisper text
          CallControlButton(
            active = isWhisperOpen,
            icon = Icons.Rounded.ChatBubbleOutline,
            contentDescription = stringResource(R.string.cd_whisper_input),
            containerColor = if (isWhisperOpen) mood.color.copy(alpha = 0.35f) else MoonlitSurfaceElevated,
            iconTint = MoonPearl,
            testTag = "call_whisper_button",
            onClick = onToggleWhisper,
          )
          // End Call
          Surface(
            onClick = onEndCall,
            shape = CircleShape,
            color = CallEndRed,
            modifier = Modifier
              .size(56.dp)
              .testTag("end_call_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.CallEnd,
                contentDescription = stringResource(R.string.cd_end_voice_call),
                tint = Color.White,
                modifier = Modifier.size(26.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CallControlButton(
  active: Boolean,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  contentDescription: String,
  containerColor: Color,
  iconTint: Color,
  testTag: String,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = CircleShape,
    color = containerColor,
    border = if (active) BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)) else null,
    modifier = Modifier
      .size(48.dp)
      .testTag(testTag),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = iconTint,
        modifier = Modifier.size(22.dp),
      )
    }
  }
}

@Composable
private fun LiveWaveformBar(level: Float, tint: Color) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.height(22.dp),
  ) {
    val barCount = 13
    for (i in 0 until barCount) {
      val centerWeight = 1f - abs(i - (barCount - 1) / 2f) / ((barCount - 1) / 2f)
      val wave = 0.55f + 0.45f * sin(i * 1.15f + level * 12f)
      val h = (4f + 16f * level * (0.35f + 0.65f * centerWeight) * wave).coerceIn(4f, 22f)
      Box(
        modifier = Modifier
          .width(3.5.dp)
          .height(h.dp)
          .clip(CircleShape)
          .background(tint.copy(alpha = 0.6f + 0.4f * centerWeight)),
      )
    }
  }
}
