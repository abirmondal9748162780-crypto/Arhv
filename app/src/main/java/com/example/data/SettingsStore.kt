package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.AppSettings

class SettingsStore(context: Context) {
  private val prefs: SharedPreferences =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun load(): AppSettings = AppSettings(
    apiKey = prefs.getString(KEY_API_KEY, "").orEmpty(),
    chatModel = prefs.getString(KEY_CHAT_MODEL, AppSettings.DEFAULT_CHAT_MODEL)
      .takeUnless { it.isNullOrBlank() } ?: AppSettings.DEFAULT_CHAT_MODEL,
    ttsModel = prefs.getString(KEY_TTS_MODEL, AppSettings.DEFAULT_TTS_MODEL)
      .takeUnless { it.isNullOrBlank() } ?: AppSettings.DEFAULT_TTS_MODEL,
    voiceName = prefs.getString(KEY_VOICE_NAME, AppSettings.DEFAULT_VOICE_NAME)
      .takeUnless { it.isNullOrBlank() } ?: AppSettings.DEFAULT_VOICE_NAME,
    useGeminiTts = prefs.getBoolean(KEY_USE_GEMINI_TTS, true),
    handsFreeCall = prefs.getBoolean(KEY_HANDS_FREE_CALL, true),
  )

  fun save(settings: AppSettings) {
    prefs.edit()
      .putString(KEY_API_KEY, settings.apiKey.trim())
      .putString(KEY_CHAT_MODEL, settings.chatModel.trim().ifEmpty { AppSettings.DEFAULT_CHAT_MODEL })
      .putString(KEY_TTS_MODEL, settings.ttsModel.trim().ifEmpty { AppSettings.DEFAULT_TTS_MODEL })
      .putString(KEY_VOICE_NAME, settings.voiceName.trim().ifEmpty { AppSettings.DEFAULT_VOICE_NAME })
      .putBoolean(KEY_USE_GEMINI_TTS, settings.useGeminiTts)
      .putBoolean(KEY_HANDS_FREE_CALL, settings.handsFreeCall)
      .apply()
  }

  fun clearApiKey() {
    prefs.edit().remove(KEY_API_KEY).apply()
  }

  private companion object {
    const val PREFS_NAME = "moon_ai_settings"
    const val KEY_API_KEY = "gemini_api_key"
    const val KEY_CHAT_MODEL = "chat_model"
    const val KEY_TTS_MODEL = "tts_model"
    const val KEY_VOICE_NAME = "voice_name"
    const val KEY_USE_GEMINI_TTS = "use_gemini_tts"
    const val KEY_HANDS_FREE_CALL = "hands_free_call"
  }
}
