package com.example.network

import android.util.Base64
import com.example.data.ColumbinaPersona
import com.example.model.AppSettings
import com.example.model.ChatMessage
import com.example.model.ColumbinaReply
import com.example.model.MessageRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AudioSynthesisResult(
  val pcmBytes: ByteArray,
  val sampleRateHz: Int,
)

class GeminiService {

  private val client = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(45, TimeUnit.SECONDS)
    .writeTimeout(15, TimeUnit.SECONDS)
    .build()

  private val jsonMedia = "application/json; charset=utf-8".toMediaType()

  suspend fun verifyApiKey(apiKey: String, model: String): Result<String> =
    withContext(Dispatchers.IO) {
      val cleanKey = apiKey.trim()
      val cleanModel = model.trim().ifEmpty { AppSettings.DEFAULT_CHAT_MODEL }
      if (cleanKey.isEmpty()) {
        return@withContext Result.failure(IllegalArgumentException("Please enter your Gemini API key."))
      }
      runCatching {
        val body = JSONObject().apply {
          put(
            "contents",
            JSONArray().put(
              JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", "Say hello in one short dreamy sentence as Columbina.")))
              },
            ),
          )
          put("generationConfig", JSONObject().put("maxOutputTokens", 48))
        }
        val req = Request.Builder()
          .url("https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent")
          .addHeader("x-goog-api-key", cleanKey)
          .post(body.toString().toRequestBody(jsonMedia))
          .build()

        client.newCall(req).execute().use { resp ->
          val raw = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            throw RuntimeException(extractErrorMessage(resp.code, raw, cleanModel))
          }
          extractCandidateText(raw).ifEmpty { "Connected to $cleanModel" }
        }
      }
    }

  suspend fun generateReply(
    settings: AppSettings,
    history: List<ChatMessage>,
    userMessage: String,
    isVoiceCall: Boolean,
  ): Result<ColumbinaReply> = withContext(Dispatchers.IO) {
    val cleanKey = settings.apiKey.trim()
    val model = settings.chatModel.trim().ifEmpty { AppSettings.DEFAULT_CHAT_MODEL }
    if (cleanKey.isEmpty()) {
      return@withContext Result.failure(IllegalStateException("Gemini API key is missing. Open Settings to add it."))
    }

    runCatching {
      val contents = JSONArray()
      // Keep the most recent 24 turns so replies stay fast and coherent
      val recent = history.takeLast(24)
      for (msg in recent) {
        contents.put(
          JSONObject().apply {
            put("role", if (msg.role == MessageRole.USER) "user" else "model")
            put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
          },
        )
      }
      contents.put(
        JSONObject().apply {
          put("role", "user")
          put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
        },
      )

      val payload = JSONObject().apply {
        put(
          "system_instruction",
          JSONObject().put(
            "parts",
            JSONArray().put(JSONObject().put("text", ColumbinaPersona.buildSystemPrompt(isVoiceCall))),
          ),
        )
        put("contents", contents)
        put(
          "generationConfig",
          JSONObject().apply {
            put("temperature", if (isVoiceCall) 0.92 else 0.88)
            put("topP", 0.95)
            put("maxOutputTokens", if (isVoiceCall) 160 else 360)
          },
        )
      }

      val req = Request.Builder()
        .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
        .addHeader("x-goog-api-key", cleanKey)
        .post(payload.toString().toRequestBody(jsonMedia))
        .build()

      client.newCall(req).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) {
          throw RuntimeException(extractErrorMessage(resp.code, raw, model))
        }
        val text = extractCandidateText(raw)
        if (text.isBlank()) {
          throw RuntimeException("No reply returned by $model. Please try again.")
        }
        ColumbinaPersona.parseReply(text)
      }
    }
  }

  /**
   * Uses the user's Gemini API key with a Gemini TTS model (default: gemini-3.8-flash-lite-tts)
   * to synthesize Columbina's soft spoken voice directly from text.
   */
  suspend fun synthesizeVoice(
    settings: AppSettings,
    text: String,
  ): Result<AudioSynthesisResult> = withContext(Dispatchers.IO) {
    val cleanKey = settings.apiKey.trim()
    val ttsModel = settings.ttsModel.trim().ifEmpty { AppSettings.DEFAULT_TTS_MODEL }
    if (cleanKey.isEmpty()) {
      return@withContext Result.failure(IllegalStateException("Gemini API key is missing."))
    }

    runCatching {
      val prompt = "Read aloud in a very soft, silky, airy, delicate young woman's voice—slightly high and gentle, calm, unhurried, breathy, crystal clear, with quiet ethereal warmth and tender melodic poise, never loud or energetic. Speak intimately as Columbina: $text"
      val payload = JSONObject().apply {
        put(
          "contents",
          JSONArray().put(
            JSONObject().apply {
              put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            },
          ),
        )
        put(
          "generationConfig",
          JSONObject().apply {
            put("responseModalities", JSONArray().put("AUDIO"))
            put(
              "speechConfig",
              JSONObject().put(
                "voiceConfig",
                JSONObject().put(
                  "prebuiltVoiceConfig",
                  JSONObject().put("voiceName", settings.voiceName.ifBlank { AppSettings.DEFAULT_VOICE_NAME }),
                ),
              ),
            )
          },
        )
      }

      val req = Request.Builder()
        .url("https://generativelanguage.googleapis.com/v1beta/models/$ttsModel:generateContent")
        .addHeader("x-goog-api-key", cleanKey)
        .post(payload.toString().toRequestBody(jsonMedia))
        .build()

      client.newCall(req).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) {
          throw RuntimeException(extractErrorMessage(resp.code, raw, ttsModel))
        }
        val json = JSONObject(raw)
        val parts = json.optJSONArray("candidates")
          ?.optJSONObject(0)
          ?.optJSONObject("content")
          ?.optJSONArray("parts")
          ?: throw RuntimeException("No audio returned by $ttsModel.")

        for (i in 0 until parts.length()) {
          val inline = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
          val b64 = inline.optString("data", "")
          val mime = inline.optString("mimeType", "audio/L16;rate=24000")
          if (b64.isNotEmpty()) {
            val rate = parseSampleRate(mime)
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            return@runCatching AudioSynthesisResult(pcmBytes = bytes, sampleRateHz = rate)
          }
        }
        throw RuntimeException("Gemini TTS response contained no PCM audio.")
      }
    }
  }

  private fun parseSampleRate(mimeType: String): Int {
    val match = Regex("""rate=(\d+)""").find(mimeType)
    return match?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(8000, 48000) ?: 24000
  }

  private fun extractCandidateText(rawJson: String): String {
    val json = JSONObject(rawJson)
    val parts = json.optJSONArray("candidates")
      ?.optJSONObject(0)
      ?.optJSONObject("content")
      ?.optJSONArray("parts") ?: return ""
    val sb = StringBuilder()
    for (i in 0 until parts.length()) {
      val t = parts.optJSONObject(i)?.optString("text").orEmpty()
      if (t.isNotEmpty()) sb.append(t)
    }
    return sb.toString().trim()
  }

  private fun extractErrorMessage(code: Int, raw: String, model: String): String {
    val apiMsg = runCatching {
      JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
    }.getOrDefault("")
    return when {
      code == 400 && apiMsg.contains("API key", ignoreCase = true) ->
        "Invalid Gemini API key. Check your key in Settings."
      code == 403 ->
        "Gemini API access denied ($code). Check key restrictions."
      code == 404 ->
        "Model '$model' was not found. Pick another Flash-Lite model in Settings."
      code == 429 ->
        "Rate limit reached on '$model'. Please wait a moment and try again."
      apiMsg.isNotBlank() -> apiMsg
      else -> "Gemini API error ($code) on $model."
    }
  }
}
