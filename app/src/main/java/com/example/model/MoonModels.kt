package com.example.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.MoodCalm
import com.example.ui.theme.MoodHappy
import com.example.ui.theme.MoodHumming
import com.example.ui.theme.MoodSnarky
import com.example.ui.theme.MoodWeak

enum class ColumbinaMood(
  val label: String,
  val tag: String,
  val color: Color,
  val r: Float,
  val g: Float,
  val b: Float,
) {
  CALM("Serene", "CALM", MoodCalm, 0.75f, 0.85f, 1.0f),
  HUMMING("Humming", "HUMMING", MoodHumming, 0.76f, 0.65f, 1.0f),
  HAPPY("Fond", "HAPPY", MoodHappy, 0.56f, 0.92f, 1.0f),
  SNARKY("Playful Snark", "SNARKY", MoodSnarky, 1.0f, 0.43f, 0.54f),
  WEAK("Drowsy", "WEAK", MoodWeak, 0.93f, 0.95f, 0.98f);

  companion object {
    fun fromTag(raw: String): ColumbinaMood =
      entries.firstOrNull { it.tag.equals(raw.trim(), ignoreCase = true) } ?: CALM
  }
}

enum class MessageRole {
  USER,
  MODEL,
}

data class ChatMessage(
  val id: Long = 0L,
  val role: MessageRole,
  val text: String,
  val mood: ColumbinaMood = ColumbinaMood.CALM,
  val timestampMs: Long = System.currentTimeMillis(),
)

enum class CameraPreset(val label: String) {
  FULL_SCENE("Full Hall"),
  PORTRAIT("Call Portrait"),
  CLOSE_UP("Close-up"),
}

enum class VoiceCallState {
  IDLE,
  LISTENING,
  THINKING,
  SPEAKING,
  MUTED,
  ERROR,
}

data class AppSettings(
  val apiKey: String = "",
  val chatModel: String = DEFAULT_CHAT_MODEL,
  val ttsModel: String = DEFAULT_TTS_MODEL,
  val voiceName: String = DEFAULT_VOICE_NAME,
  val useGeminiTts: Boolean = true,
  val handsFreeCall: Boolean = true,
) {
  val hasApiKey: Boolean get() = apiKey.trim().isNotEmpty()

  companion object {
    const val DEFAULT_CHAT_MODEL = "gemini-3.5-flash-lite"
    const val DEFAULT_TTS_MODEL = "gemini-3.8-flash-lite-tts"
    const val DEFAULT_VOICE_NAME = "Leda"

    val CHAT_MODEL_OPTIONS = listOf(
      "gemini-3.5-flash-lite",
      "gemini-3.1-flash-lite",
      "gemini-2.5-flash-lite",
    )

    val TTS_MODEL_OPTIONS = listOf(
      "gemini-3.8-flash-lite-tts",
      "gemini-3.8-flash-tts",
      "gemini-3.1-flash-tts-preview",
    )

    val VOICE_OPTIONS = listOf(
      "Leda" to "Soft & airy (closest)",
      "Aoede" to "Gentle & melodic",
      "Despina" to "Silky & dreamy",
      "Zephyr" to "Light & breezy",
      "Kore" to "Calm & poised",
    )
  }
}

data class ColumbinaReply(
  val text: String,
  val mood: ColumbinaMood,
)
