package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.sqrt

class VoiceEngine(private val context: Context) {

  private val mainHandler = Handler(Looper.getMainLooper())
  private var speechRecognizer: SpeechRecognizer? = null
  private var localTts: TextToSpeech? = null
  private var ttsReady = false

  @Volatile private var activeTrack: AudioTrack? = null
  @Volatile private var stopPlaybackFlag = false

  private val _audioLevel = MutableStateFlow(0f)
  val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

  init {
    localTts = TextToSpeech(context.applicationContext) { status ->
      if (status == TextToSpeech.SUCCESS) {
        localTts?.language = Locale.US
        // Prefer a clear, soft female voice if present on device
        runCatching {
          val voices = localTts?.voices.orEmpty()
          val softFemale = voices.firstOrNull { v ->
            v.locale.language == "en" && !v.isNetworkConnectionRequired &&
              (v.name.contains("sfg", ignoreCase = true) ||
                v.name.contains("female", ignoreCase = true) ||
                v.name.contains("aria", ignoreCase = true) ||
                v.name.contains("samantha", ignoreCase = true) ||
                v.name.contains("tpf", ignoreCase = true))
          }
          if (softFemale != null) localTts?.voice = softFemale
        }
        localTts?.setPitch(1.14f)
        localTts?.setSpeechRate(0.88f)
        ttsReady = true
      }
    }
  }

  /** Plays raw 16-bit mono PCM bytes from Gemini TTS while updating live RMS amplitude for the 3D scene & visualizer. */
  suspend fun playPcmAudio(pcmBytes: ByteArray, sampleRateHz: Int = 24000) = withContext(Dispatchers.IO) {
    stopPlaybackFlag = false
    val minBuf = AudioTrack.getMinBufferSize(
      sampleRateHz,
      AudioFormat.CHANNEL_OUT_MONO,
      AudioFormat.ENCODING_PCM_16BIT,
    ).coerceAtLeast(4096)

    // Strip WAV header if Gemini returned audio/wav instead of raw L16
    val offset = if (
      pcmBytes.size > 44 &&
      pcmBytes[0] == 'R'.code.toByte() &&
      pcmBytes[1] == 'I'.code.toByte() &&
      pcmBytes[2] == 'F'.code.toByte() &&
      pcmBytes[3] == 'F'.code.toByte()
    ) 44 else 0

    val track = AudioTrack.Builder()
      .setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .build(),
      )
      .setAudioFormat(
        AudioFormat.Builder()
          .setSampleRate(sampleRateHz)
          .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
          .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
          .build(),
      )
      .setBufferSizeInBytes(minBuf)
      .setTransferMode(AudioTrack.MODE_STREAM)
      .build()

    activeTrack = track
    try {
      track.play()
      val chunkSize = 2048
      var pos = offset
      while (pos < pcmBytes.size && !stopPlaybackFlag) {
        val len = minOf(chunkSize, pcmBytes.size - pos)
        val written = track.write(pcmBytes, pos, len)
        if (written <= 0) break

        // Compute normalized RMS level for live waveform & 3D moon aura pulse
        var sumSq = 0.0
        var samples = 0
        var i = pos
        while (i + 1 < pos + len) {
          val lo = pcmBytes[i].toInt() and 0xFF
          val hi = pcmBytes[i + 1].toInt()
          val sample = (hi shl 8) or lo
          val norm = sample / 32768.0
          sumSq += norm * norm
          samples++
          i += 2
        }
        val rms = if (samples > 0) sqrt(sumSq / samples).toFloat() else 0f
        _audioLevel.value = (rms * 4.2f).coerceIn(0f, 1f)
        pos += len
      }
      // Wait briefly for buffered tail to play out smoothly
      if (!stopPlaybackFlag) {
        val tailMs = (minBuf.toLong() * 1000L) / (sampleRateHz * 2L)
        Thread.sleep(tailMs.coerceIn(60L, 260L))
      }
    } catch (ce: CancellationException) {
      throw ce
    } catch (_: Throwable) {
      // Ignore audio hardware release races
    } finally {
      _audioLevel.value = 0f
      runCatching {
        track.stop()
        track.release()
      }
      if (activeTrack === track) activeTrack = null
    }
  }

  /** Softly tuned device TextToSpeech fallback when Gemini TTS is unavailable or disabled. */
  suspend fun speakWithDeviceTts(text: String) {
    val tts = localTts ?: return
    if (!ttsReady) return
    suspendCancellableCoroutine { cont ->
      val uttId = "moon_${System.nanoTime()}"
      tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
          _audioLevel.value = 0.55f
        }

        override fun onDone(utteranceId: String?) {
          _audioLevel.value = 0f
          if (cont.isActive) cont.resume(Unit)
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
          _audioLevel.value = 0f
          if (cont.isActive) cont.resume(Unit)
        }

        override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
          _audioLevel.value = 0.42f + ((start % 7) / 14f)
        }
      })
      val params = Bundle()
      tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, uttId)
      cont.invokeOnCancellation {
        _audioLevel.value = 0f
        tts.stop()
      }
    }
  }

  fun stopSpeaking() {
    stopPlaybackFlag = true
    _audioLevel.value = 0f
    runCatching {
      activeTrack?.pause()
      activeTrack?.flush()
    }
    runCatching { localTts?.stop() }
  }

  fun startListening(
    onPartial: (String) -> Unit,
    onFinal: (String) -> Unit,
    onError: (String) -> Unit,
  ) {
    mainHandler.post {
      stopListeningInternal()
      if (!SpeechRecognizer.isRecognitionAvailable(context)) {
        onError("Speech recognition isn't available on this device. Use the whisper text button.")
        return@post
      }

      val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
      speechRecognizer = recognizer
      recognizer.setRecognitionListener(object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) {
          val level = (abs(rmsdB + 2f) / 12f).coerceIn(0f, 1f)
          _audioLevel.value = level
        }
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() {
          _audioLevel.value = 0f
        }
        override fun onError(error: Int) {
          _audioLevel.value = 0f
          val msg = when (error) {
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
            -> "I didn't quite catch that..."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
              "Microphone permission is needed for live voice."
            SpeechRecognizer.ERROR_AUDIO -> "Audio input error. Try again."
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            -> "Network hiccup during speech listening."
            else -> "Listening paused. Tap the mic to speak."
          }
          onError(msg)
        }

        override fun onResults(results: Bundle?) {
          _audioLevel.value = 0f
          val spoken = results
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.trim()
            .orEmpty()
          if (spoken.isNotEmpty()) {
            onFinal(spoken)
          } else {
            onError("I didn't quite catch that...")
          }
        }

        override fun onPartialResults(partialResults: Bundle?) {
          val spoken = partialResults
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.trim()
            .orEmpty()
          if (spoken.isNotEmpty()) onPartial(spoken)
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
      })

      val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.US.toLanguageTag())
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
      }
      runCatching { recognizer.startListening(intent) }.onFailure {
        onError("Couldn't start microphone listening.")
      }
    }
  }

  fun stopListening() {
    mainHandler.post { stopListeningInternal() }
  }

  private fun stopListeningInternal() {
    _audioLevel.value = 0f
    runCatching {
      speechRecognizer?.cancel()
      speechRecognizer?.destroy()
    }
    speechRecognizer = null
  }

  fun release() {
    stopSpeaking()
    stopListening()
    runCatching {
      localTts?.stop()
      localTts?.shutdown()
    }
    localTts = null
  }
}
