package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChatRepository
import com.example.data.ColumbinaPersona
import com.example.data.MoonDatabase
import com.example.data.SettingsStore
import com.example.model.AppSettings
import com.example.model.CameraPreset
import com.example.model.ChatMessage
import com.example.model.ColumbinaMood
import com.example.model.MessageRole
import com.example.model.VoiceCallState
import com.example.network.GeminiService
import com.example.voice.VoiceEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class MoonUiState(
  val settings: AppSettings = AppSettings(),
  val needsApiSetup: Boolean = true,
  val isVerifyingKey: Boolean = false,
  val setupError: String? = null,
  val isChatOpen: Boolean = false,
  val isSettingsOpen: Boolean = false,
  val isSending: Boolean = false,
  val chatError: String? = null,
  val mood: ColumbinaMood = ColumbinaMood.CALM,
  val cameraPreset: CameraPreset = CameraPreset.FULL_SCENE,
  val resetCameraSignal: Int = 0,
  // Live Video / Voice Call state
  val isInCall: Boolean = false,
  val callState: VoiceCallState = VoiceCallState.IDLE,
  val isMicMuted: Boolean = false,
  val callSeconds: Long = 0L,
  val liveUserTranscript: String = "",
  val liveColumbinaCaption: String = "",
  val voiceNotice: String? = null,
  val activeVoiceSource: String = "Gemini Voice",
  val isWhisperOpen: Boolean = false,
)

class MoonViewModel(application: Application) : AndroidViewModel(application) {

  private val settingsStore = SettingsStore(application)
  private val chatRepo = ChatRepository(MoonDatabase.get(application).chatDao())
  private val geminiService = GeminiService()
  private val voiceEngine = VoiceEngine(application)

  private val initialSettings = settingsStore.load()

  private val _uiState = MutableStateFlow(
    MoonUiState(
      settings = initialSettings,
      needsApiSetup = !initialSettings.hasApiKey,
      liveColumbinaCaption = ColumbinaPersona.WELCOME_GREETING,
    ),
  )
  val uiState: StateFlow<MoonUiState> = _uiState.asStateFlow()

  val messages: StateFlow<List<ChatMessage>> = chatRepo.messages
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val audioLevel: StateFlow<Float> = voiceEngine.audioLevel

  private var callTimerJob: Job? = null
  private var activeVoiceTurnJob: Job? = null

  init {
    viewModelScope.launch {
      // Seed Columbina's opening greeting if the chat history is completely empty
      delay(250)
      if (messages.value.isEmpty()) {
        chatRepo.addMessage(
          role = MessageRole.MODEL,
          text = ColumbinaPersona.WELCOME_GREETING,
          mood = ColumbinaMood.CALM,
        )
      }
    }
  }

  fun saveApiSetup(
    apiKey: String,
    chatModel: String,
    ttsModel: String,
    voiceName: String,
    verifyFirst: Boolean,
  ) {
    val cleanKey = apiKey.trim()
    if (cleanKey.isEmpty()) {
      _uiState.update { it.copy(setupError = "Please paste your Gemini API key to enter the hall.") }
      return
    }
    val nextSettings = _uiState.value.settings.copy(
      apiKey = cleanKey,
      chatModel = chatModel.trim().ifEmpty { AppSettings.DEFAULT_CHAT_MODEL },
      ttsModel = ttsModel.trim().ifEmpty { AppSettings.DEFAULT_TTS_MODEL },
      voiceName = voiceName.trim().ifEmpty { AppSettings.DEFAULT_VOICE_NAME },
    )

    if (!verifyFirst) {
      settingsStore.save(nextSettings)
      _uiState.update {
        it.copy(
          settings = nextSettings,
          needsApiSetup = false,
          isVerifyingKey = false,
          setupError = null,
          chatError = null,
        )
      }
      return
    }

    viewModelScope.launch {
      _uiState.update { it.copy(isVerifyingKey = true, setupError = null) }
      val result = geminiService.verifyApiKey(cleanKey, nextSettings.chatModel)
      result.fold(
        onSuccess = {
          settingsStore.save(nextSettings)
          _uiState.update {
            it.copy(
              settings = nextSettings,
              needsApiSetup = false,
              isVerifyingKey = false,
              setupError = null,
              chatError = null,
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              isVerifyingKey = false,
              setupError = err.message ?: "Could not verify key. Check your internet or try Skip Check.",
            )
          }
        },
      )
    }
  }

  fun updateSettings(next: AppSettings) {
    settingsStore.save(next)
    _uiState.update {
      it.copy(
        settings = next,
        needsApiSetup = !next.hasApiKey,
        chatError = null,
        activeVoiceSource = if (next.useGeminiTts) "Gemini Voice" else "Device Voice",
      )
    }
  }

  fun openChat(open: Boolean) {
    _uiState.update { it.copy(isChatOpen = open) }
  }

  fun openSettings(open: Boolean) {
    _uiState.update { it.copy(isSettingsOpen = open) }
  }

  fun openWhisper(open: Boolean) {
    _uiState.update { it.copy(isWhisperOpen = open) }
  }

  fun clearError() {
    _uiState.update { it.copy(chatError = null, voiceNotice = null, setupError = null) }
  }

  fun resetCamera() {
    _uiState.update { it.copy(resetCameraSignal = it.resetCameraSignal + 1) }
  }

  fun cycleCameraPreset() {
    val next = when (_uiState.value.cameraPreset) {
      CameraPreset.PORTRAIT -> CameraPreset.CLOSE_UP
      CameraPreset.CLOSE_UP -> CameraPreset.FULL_SCENE
      CameraPreset.FULL_SCENE -> CameraPreset.PORTRAIT
    }
    _uiState.update { it.copy(cameraPreset = next) }
  }

  fun clearHistory() {
    viewModelScope.launch {
      chatRepo.clearAll()
      chatRepo.addMessage(
        role = MessageRole.MODEL,
        text = ColumbinaPersona.WELCOME_GREETING,
        mood = ColumbinaMood.CALM,
      )
      _uiState.update {
        it.copy(
          mood = ColumbinaMood.CALM,
          liveColumbinaCaption = ColumbinaPersona.WELCOME_GREETING,
        )
      }
    }
  }

  fun sendChatMessage(text: String) {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || _uiState.value.isSending) return
    val settings = _uiState.value.settings
    if (!settings.hasApiKey) {
      _uiState.update { it.copy(needsApiSetup = true) }
      return
    }

    viewModelScope.launch {
      val historySnapshot = messages.value
      chatRepo.addMessage(MessageRole.USER, trimmed, _uiState.value.mood)
      _uiState.update { it.copy(isSending = true, chatError = null) }

      val result = geminiService.generateReply(
        settings = settings,
        history = historySnapshot,
        userMessage = trimmed,
        isVoiceCall = false,
      )
      result.fold(
        onSuccess = { reply ->
          chatRepo.addMessage(MessageRole.MODEL, reply.text, reply.mood)
          _uiState.update {
            it.copy(
              isSending = false,
              mood = reply.mood,
              liveColumbinaCaption = reply.text,
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              isSending = false,
              chatError = err.message ?: "Unable to reach Gemini right now.",
            )
          }
        },
      )
    }
  }

  // ---- LIVE VIDEO / VOICE CALL ----

  fun startVoiceCall() {
    val settings = _uiState.value.settings
    if (!settings.hasApiKey) {
      _uiState.update { it.copy(needsApiSetup = true) }
      return
    }
    voiceEngine.stopSpeaking()
    _uiState.update {
      it.copy(
        isInCall = true,
        isChatOpen = false,
        isWhisperOpen = false,
        cameraPreset = CameraPreset.PORTRAIT,
        callState = VoiceCallState.SPEAKING,
        isMicMuted = false,
        callSeconds = 0L,
        liveUserTranscript = "",
        voiceNotice = null,
        activeVoiceSource = if (settings.useGeminiTts) "Gemini Voice" else "Device Voice",
      )
    }
    startCallTimer()

    // Speak a soft opening line right when the call connects
    val opening = "Hmm... you called me? I was just humming with the Kuuhenki... tell me, how is your night?"
    _uiState.update { it.copy(liveColumbinaCaption = opening, mood = ColumbinaMood.HUMMING) }
    speakAndMaybeListen(opening)
  }

  fun endVoiceCall() {
    activeVoiceTurnJob?.cancel()
    callTimerJob?.cancel()
    voiceEngine.stopSpeaking()
    voiceEngine.stopListening()
    _uiState.update {
      it.copy(
        isInCall = false,
        callState = VoiceCallState.IDLE,
        cameraPreset = CameraPreset.FULL_SCENE,
        isWhisperOpen = false,
        liveUserTranscript = "",
        voiceNotice = null,
      )
    }
  }

  fun toggleMute() {
    val nextMuted = !_uiState.value.isMicMuted
    _uiState.update { it.copy(isMicMuted = nextMuted) }
    if (nextMuted) {
      voiceEngine.stopListening()
      if (_uiState.value.callState == VoiceCallState.LISTENING) {
        _uiState.update { it.copy(callState = VoiceCallState.MUTED) }
      }
    } else if (_uiState.value.callState == VoiceCallState.MUTED || _uiState.value.callState == VoiceCallState.IDLE) {
      beginListeningTurn()
    }
  }

  fun triggerManualListen() {
    if (!_uiState.value.isInCall) return
    if (_uiState.value.callState == VoiceCallState.SPEAKING) {
      // Allow interrupting Columbina gracefully
      activeVoiceTurnJob?.cancel()
      voiceEngine.stopSpeaking()
    }
    if (_uiState.value.isMicMuted) {
      _uiState.update { it.copy(isMicMuted = false) }
    }
    beginListeningTurn()
  }

  fun sendWhisperInCall(text: String) {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return
    _uiState.update { it.copy(isWhisperOpen = false) }
    voiceEngine.stopListening()
    activeVoiceTurnJob?.cancel()
    voiceEngine.stopSpeaking()
    handleUserVoiceInput(trimmed)
  }

  private fun beginListeningTurn() {
    if (!_uiState.value.isInCall || _uiState.value.isMicMuted) {
      if (_uiState.value.isMicMuted) {
        _uiState.update { it.copy(callState = VoiceCallState.MUTED) }
      }
      return
    }
    _uiState.update {
      it.copy(
        callState = VoiceCallState.LISTENING,
        liveUserTranscript = "",
        voiceNotice = null,
      )
    }
    voiceEngine.startListening(
      onPartial = { partial ->
        _uiState.update { it.copy(liveUserTranscript = partial) }
      },
      onFinal = { finalText ->
        _uiState.update { it.copy(liveUserTranscript = finalText) }
        handleUserVoiceInput(finalText)
      },
      onError = { msg ->
        if (!_uiState.value.isInCall) return@startListening
        _uiState.update {
          it.copy(
            callState = if (it.isMicMuted) VoiceCallState.MUTED else VoiceCallState.IDLE,
            voiceNotice = msg,
          )
        }
      },
    )
  }

  private fun handleUserVoiceInput(spokenText: String) {
    if (!_uiState.value.isInCall) return
    activeVoiceTurnJob?.cancel()
    activeVoiceTurnJob = viewModelScope.launch {
      val settings = _uiState.value.settings
      val historySnapshot = messages.value
      chatRepo.addMessage(MessageRole.USER, spokenText, _uiState.value.mood)
      _uiState.update {
        it.copy(
          callState = VoiceCallState.THINKING,
          liveUserTranscript = spokenText,
          voiceNotice = null,
        )
      }

      val replyResult = geminiService.generateReply(
        settings = settings,
        history = historySnapshot,
        userMessage = spokenText,
        isVoiceCall = true,
      )
      replyResult.fold(
        onSuccess = { reply ->
          chatRepo.addMessage(MessageRole.MODEL, reply.text, reply.mood)
          _uiState.update {
            it.copy(
              mood = reply.mood,
              liveColumbinaCaption = reply.text,
            )
          }
          speakLineAndContinue(reply.text)
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              callState = VoiceCallState.ERROR,
              voiceNotice = err.message ?: "Gemini could not respond right now.",
            )
          }
        },
      )
    }
  }

  private fun speakAndMaybeListen(line: String) {
    activeVoiceTurnJob?.cancel()
    activeVoiceTurnJob = viewModelScope.launch {
      speakLineAndContinue(line)
    }
  }

  private suspend fun speakLineAndContinue(line: String) {
    if (!_uiState.value.isInCall) return
    val settings = _uiState.value.settings
    _uiState.update { it.copy(callState = VoiceCallState.SPEAKING) }

    var usedFallback = false
    if (settings.useGeminiTts) {
      val ttsRes = geminiService.synthesizeVoice(settings, line)
      ttsRes.fold(
        onSuccess = { audio ->
          _uiState.update { it.copy(activeVoiceSource = "Gemini Voice") }
          voiceEngine.playPcmAudio(audio.pcmBytes, audio.sampleRateHz)
        },
        onFailure = { err ->
          usedFallback = true
          _uiState.update {
            it.copy(
              activeVoiceSource = "Device Voice",
              voiceNotice = "Gemini TTS fallback: ${err.message ?: "using soft device voice"}",
            )
          }
          voiceEngine.speakWithDeviceTts(line)
        },
      )
    } else {
      _uiState.update { it.copy(activeVoiceSource = "Device Voice") }
      voiceEngine.speakWithDeviceTts(line)
    }

    if (!_uiState.value.isInCall) return
    if (usedFallback) delay(250)
    if (settings.handsFreeCall && !_uiState.value.isMicMuted) {
      delay(280)
      beginListeningTurn()
    } else {
      _uiState.update {
        it.copy(callState = if (it.isMicMuted) VoiceCallState.MUTED else VoiceCallState.IDLE)
      }
    }
  }

  private fun startCallTimer() {
    callTimerJob?.cancel()
    callTimerJob = viewModelScope.launch {
      while (isActive && _uiState.value.isInCall) {
        delay(1000)
        _uiState.update { it.copy(callSeconds = it.callSeconds + 1) }
      }
    }
  }

  override fun onCleared() {
    super.onCleared()
    callTimerJob?.cancel()
    activeVoiceTurnJob?.cancel()
    voiceEngine.release()
  }
}
