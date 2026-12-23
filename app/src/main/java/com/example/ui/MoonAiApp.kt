package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.scene3d.MoonSceneSurface
import com.example.ui.theme.FrostGlassBorder
import com.example.ui.theme.LunarBlue
import com.example.ui.theme.MoonPearl
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SilverMist

@Composable
fun MoonAiApp(
  vm: MoonViewModel = viewModel(),
) {
  val state by vm.uiState.collectAsStateWithLifecycle()
  val messages by vm.messages.collectAsStateWithLifecycle()
  val audioLevel by vm.audioLevel.collectAsStateWithLifecycle()
  val context = LocalContext.current

  var sceneReady by remember { mutableStateOf(false) }

  val micPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    // Start the call either way; if denied, user can still talk via Whisper text & hear Columbina
    vm.startVoiceCall()
    if (!granted) {
      vm.openWhisper(true)
    }
  }

  val startCallWithPermission = {
    val hasMic = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED
    if (hasMic) {
      vm.startVoiceCall()
    } else {
      micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
  }

  if (state.isChatOpen && !state.isInCall) {
    BackHandler { vm.openChat(false) }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(ObsidianVoid),
  ) {
    // 1. Live full-bleed 3D Columbina Sanctuary (black starry sky + white frost ground + 4 cute Kuuhenki + mood flowers)
    MoonSceneSurface(
      mood = state.mood,
      speakingLevel = audioLevel,
      cameraPreset = state.cameraPreset,
      isCallMode = state.isInCall,
      resetSignal = state.resetCameraSignal,
      modifier = Modifier.fillMaxSize(),
      onSceneReady = { sceneReady = true },
    )

    // Brief subtle loader only during initial glTF GPU upload
    AnimatedVisibility(
      visible = !sceneReady,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.Center),
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        CircularProgressIndicator(color = LunarBlue, strokeWidth = 2.dp)
        Text(
          text = "Awakening Silvermoon Hall...",
          style = MaterialTheme.typography.labelMedium,
          color = SilverMist,
        )
      }
    }

    // 2. Main Stage HUD (when configured and not in full-screen call)
    AnimatedVisibility(
      visible = !state.needsApiSetup && !state.isInCall,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.fillMaxSize(),
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        // Soft top readability scrim
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.TopCenter)
            .background(
              Brush.verticalGradient(
                listOf(Color(0xA605060D), Color.Transparent),
              ),
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            // Brand + live mood pill
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Image(
                painter = painterResource(id = R.drawable.ic_moon_logo_src_1798010786129),
                contentDescription = stringResource(R.string.cd_moon_logo),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .size(38.dp)
                  .clip(CircleShape),
              )
              Column {
                Text(
                  text = "MOON AI",
                  style = MaterialTheme.typography.titleLarge,
                  color = MoonPearl,
                )
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                  Box(
                    modifier = Modifier
                      .size(7.dp)
                      .clip(CircleShape)
                      .background(state.mood.color),
                  )
                  Text(
                    text = "${state.mood.label}  •  ${state.settings.chatModel.removePrefix("gemini-")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SilverMist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }

            // Minimal quick icon actions
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
              IconButton(
                onClick = vm::resetCamera,
                modifier = Modifier.testTag("reset_camera_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Refresh,
                  contentDescription = stringResource(R.string.cd_reset_camera),
                  tint = MoonPearl.copy(alpha = 0.9f),
                )
              }
              IconButton(
                onClick = { vm.openSettings(true) },
                modifier = Modifier.testTag("open_settings_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Settings,
                  contentDescription = stringResource(R.string.cd_open_settings),
                  tint = MoonPearl.copy(alpha = 0.9f),
                )
              }
            }
          }
        }

        // Bottom floating dock (when chat sheet is closed)
        AnimatedVisibility(
          visible = !state.isChatOpen,
          enter = fadeIn() + slideInVertically { it / 2 },
          exit = fadeOut() + slideOutVertically { it / 2 },
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            // Subtle floating preview quote from Columbina
            Surface(
              onClick = { vm.openChat(true) },
              shape = RoundedCornerShape(18.dp),
              color = Color(0x880B0F1F),
              border = BorderStroke(1.dp, state.mood.color.copy(alpha = 0.28f)),
            ) {
              Text(
                text = state.liveColumbinaCaption,
                style = MaterialTheme.typography.bodyMedium,
                color = MoonPearl.copy(alpha = 0.92f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
              )
            }

            // Primary actions: Chat & Live Voice Call
            Row(
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Surface(
                onClick = { vm.openChat(true) },
                shape = CircleShape,
                color = Color(0xCC111830),
                border = BorderStroke(1.dp, FrostGlassBorder),
                modifier = Modifier.testTag("open_chat_button"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.ChatBubble,
                    contentDescription = stringResource(R.string.cd_toggle_chat),
                    tint = MoonPearl,
                    modifier = Modifier.size(19.dp),
                  )
                  Text(
                    text = "Chat",
                    style = MaterialTheme.typography.labelLarge,
                    color = MoonPearl,
                  )
                }
              }

              Surface(
                onClick = startCallWithPermission,
                shape = CircleShape,
                color = LunarBlue,
                shadowElevation = 8.dp,
                modifier = Modifier.testTag("start_live_call_button"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = stringResource(R.string.cd_start_voice_call),
                    tint = ObsidianVoid,
                    modifier = Modifier.size(20.dp),
                  )
                  Text(
                    text = "Voice Call Live",
                    style = MaterialTheme.typography.labelLarge,
                    color = ObsidianVoid,
                  )
                }
              }
            }
          }
        }

        // Expandable Translucent Chat Sheet
        AnimatedVisibility(
          visible = state.isChatOpen,
          enter = slideInVertically { it } + fadeIn(),
          exit = slideOutVertically { it } + fadeOut(),
          modifier = Modifier.align(Alignment.BottomCenter),
        ) {
          ChatPanel(
            messages = messages,
            mood = state.mood,
            isSending = state.isSending,
            errorText = state.chatError,
            onSend = vm::sendChatMessage,
            onStartVoiceCall = startCallWithPermission,
            onDismissError = vm::clearError,
            onClose = { vm.openChat(false) },
          )
        }
      }
    }

    // 3. Full-Screen Live Video / Voice Call Experience
    AnimatedVisibility(
      visible = state.isInCall,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.fillMaxSize(),
    ) {
      VideoCallOverlay(
        callState = state.callState,
        mood = state.mood,
        cameraPreset = state.cameraPreset,
        isMicMuted = state.isMicMuted,
        callSeconds = state.callSeconds,
        audioLevel = audioLevel,
        userTranscript = state.liveUserTranscript,
        columbinaCaption = state.liveColumbinaCaption,
        voiceSourceLabel = state.activeVoiceSource,
        voiceNotice = state.voiceNotice,
        isWhisperOpen = state.isWhisperOpen,
        onToggleMute = vm::toggleMute,
        onTapListen = vm::triggerManualListen,
        onCycleCamera = vm::cycleCameraPreset,
        onToggleWhisper = { vm.openWhisper(!state.isWhisperOpen) },
        onSendWhisper = vm::sendWhisperInCall,
        onEndCall = vm::endVoiceCall,
      )
    }

    // 4. First-Open Gemini API Key Setup Overlay (floats over the live 3D moonlit sanctuary!)
    AnimatedVisibility(
      visible = state.needsApiSetup,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.fillMaxSize(),
    ) {
      ApiSetupScreen(
        initialSettings = state.settings,
        isVerifying = state.isVerifyingKey,
        errorText = state.setupError,
        onConnect = vm::saveApiSetup,
      )
    }

    // 5. Settings Bottom Sheet
    if (state.isSettingsOpen) {
      SettingsSheet(
        settings = state.settings,
        onSave = vm::updateSettings,
        onClearHistory = vm::clearHistory,
        onDismiss = { vm.openSettings(false) },
      )
    }
  }
}
