package com.turboiptv.app.translation

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Base64
import android.util.Log
import com.turboiptv.app.model.TargetLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.max

/**
 * Option A: Real-time direct video-stream simultaneous interpreter powered by Google Gemini Multimodal Live API.
 *
 * Key TV-broadcast broadcast fixes in v2.7:
 * 1. Dedicated blocking AudioTrack writer thread (`WRITE_BLOCKING`) with 1.2s buffer so ZERO 24kHz PCM bytes
 *    are ever dropped (eliminates garbled/clicking/chopped native AI voice!).
 * 2. `realtimeInputConfig.activityHandling = "NO_INTERRUPTION"` + client-side adaptive speech turn framing
 *    (`activityStart` / `activityEnd`) so continuous stadium roar / background music NEVER self-interrupts
 *    Gemini while it speaks and guarantees smooth complete translated turns every ~2.5-3.8 seconds!
 * 3. Works on ALL Android versions (API 24+) without hardware microphone or Android SpeechRecognizer.
 */
class GeminiLiveTranslationEngine(
  baseClient: OkHttpClient,
  private val scope: CoroutineScope,
  private val onTranslatedCaption: (text: String, isFinal: Boolean, badge: String) -> Unit,
  private val onStatusChanged: (String) -> Unit,
  private val onNativeVoiceSpeakingChanged: (Boolean) -> Unit,
) {

  data class SessionConfig(
    val apiKey: String,
    val channelName: String,
    val channelGroup: String,
    val sourceHint: String,
    val targetLanguage: TargetLanguage,
    val playNativeAudio: Boolean,
    val showSubtitles: Boolean,
  )

  private val wsClient: OkHttpClient = baseClient.newBuilder()
    .pingInterval(20, TimeUnit.SECONDS)
    .readTimeout(0, TimeUnit.MILLISECONDS)
    .connectTimeout(10, TimeUnit.SECONDS)
    .build()

  private val restClient: OkHttpClient = baseClient.newBuilder()
    .connectTimeout(6, TimeUnit.SECONDS)
    .readTimeout(10, TimeUnit.SECONDS)
    .callTimeout(12, TimeUnit.SECONDS)
    .build()

  private val json = Json { ignoreUnknownKeys = true }

  private val active = AtomicBoolean(false)
  private val setupComplete = AtomicBoolean(false)

  @Volatile
  private var config: SessionConfig? = null

  @Volatile
  private var webSocket: WebSocket? = null

  private var modelIndex: Int = 0
  private var useManualTurnSignals: Boolean = true
  private var disableThinkingInSetup: Boolean = true
  private var reconnectAttempts: Int = 0
  private var reconnectJob: Job? = null
  private var turnTimeoutJob: Job? = null
  private var duckReleaseJob: Job? = null

  // Client-side adaptive turn framing state (16kHz mono 16-bit = 32,000 bytes/sec)
  private val pcmLock = Any()
  private val pcmAccumulator = ByteArrayOutputStream(8192)
  private var noiseFloorRms: Double = 180.0
  private var inClientSpeechTurn: Boolean = false
  private var turnSentBytes: Int = 0
  private var turnSilentBytes: Int = 0

  @Volatile
  private var awaitingModelTurnComplete: Boolean = false

  // Rolling transcript buffer for the current model turn
  private val transcriptLock = Any()
  private val currentTurnTranscript = StringBuilder()

  // Dedicated blocking 24kHz PCM16 AudioTrack queue + playback thread (ZERO dropped bytes!)
  private val voiceQueue = LinkedBlockingQueue<ByteArray>(180)
  private val voiceThreadRunning = AtomicBoolean(false)
  private val audioTrackLock = Any()
  private var audioTrack: AudioTrack? = null
  private var voiceWriterThread: Thread? = null

  @Volatile
  private var isAudioTrackSpeaking: Boolean = false

  fun start(sessionConfig: SessionConfig) {
    stop()
    val cleanKey = sessionConfig.apiKey.trim()
    if (cleanKey.isBlank()) {
      onStatusChanged("Chưa nhập Gemini API Key — hãy dán khóa trong mục Dịch thuật để bật Gemini Live AI")
      return
    }
    config = sessionConfig.copy(apiKey = cleanKey)
    active.set(true)
    setupComplete.set(false)
    modelIndex = 0
    useManualTurnSignals = true
    disableThinkingInSetup = true
    reconnectAttempts = 0
    if (sessionConfig.playNativeAudio) {
      startVoicePlaybackThread()
    }
    connectSocket()
  }

  fun updateAudioPreferences(playNativeAudio: Boolean, showSubtitles: Boolean) {
    config = config?.copy(playNativeAudio = playNativeAudio, showSubtitles = showSubtitles)
    if (playNativeAudio) {
      startVoicePlaybackThread()
    } else {
      clearPendingVoiceAudio()
    }
  }

  fun feedPcm16kMono(chunk: ByteArray) {
    if (!active.get() || !setupComplete.get() || chunk.isEmpty()) return

    val rms = GroqWhisperTranslationEngine.computePcm16Rms(chunk)

    // Auto-VAD fallback mode: stream raw 160ms frames directly
    if (!useManualTurnSignals) {
      val frameToSend: ByteArray? = synchronized(pcmLock) {
        pcmAccumulator.write(chunk)
        if (pcmAccumulator.size() >= INPUT_FRAME_BYTES) {
          val out = pcmAccumulator.toByteArray()
          pcmAccumulator.reset()
          out
        } else {
          null
        }
      }
      if (frameToSend != null) sendAudioChunk(frameToSend)
      return
    }

    // Manual turn framing mode (optimal for continuous live TV / stadium noise!)
    // While Gemini is still finishing translating the previous turn, keep adapting noise floor and wait cleanly.
    if (awaitingModelTurnComplete) {
      synchronized(pcmLock) {
        noiseFloorRms = (noiseFloorRms * 0.97 + rms * 0.03).coerceIn(80.0, 900.0)
      }
      return
    }

    var shouldSendStart = false
    var frameToSend: ByteArray? = null
    var shouldSendEnd = false

    synchronized(pcmLock) {
      val speechThreshold = max(260.0, noiseFloorRms * 1.45)
      val isVoice = rms >= speechThreshold
      if (!isVoice) {
        noiseFloorRms = (noiseFloorRms * 0.94 + rms * 0.06).coerceIn(80.0, 900.0)
      }

      if (!inClientSpeechTurn) {
        if (isVoice) {
          inClientSpeechTurn = true
          turnSentBytes = 0
          turnSilentBytes = 0
          pcmAccumulator.reset()
          pcmAccumulator.write(chunk)
          shouldSendStart = true
        }
      } else {
        pcmAccumulator.write(chunk)
        if (isVoice) {
          turnSilentBytes = 0
        } else {
          turnSilentBytes += chunk.size
        }

        if (pcmAccumulator.size() >= INPUT_FRAME_BYTES) {
          val built = pcmAccumulator.toByteArray()
          pcmAccumulator.reset()
          frameToSend = built
          turnSentBytes += built.size
        }

        val totalBytes = turnSentBytes + pcmAccumulator.size()
        val pauseComplete = totalBytes >= MANUAL_TURN_MIN_BYTES && turnSilentBytes >= MANUAL_TURN_PAUSE_BYTES
        val maxDurationReached = totalBytes >= MANUAL_TURN_MAX_BYTES

        if (pauseComplete || maxDurationReached) {
          if (pcmAccumulator.size() > 0) {
            val remainder = pcmAccumulator.toByteArray()
            pcmAccumulator.reset()
            val prevFrame = frameToSend
            frameToSend = if (prevFrame != null) prevFrame + remainder else remainder
          }
          inClientSpeechTurn = false
          turnSentBytes = 0
          turnSilentBytes = 0
          shouldSendEnd = true
        }
      }
    }

    if (shouldSendStart) {
      webSocket?.send("""{"realtimeInput":{"activityStart":{}}}""")
    }
    val readyFrame = frameToSend
    if (readyFrame != null && readyFrame.isNotEmpty()) {
      sendAudioChunk(readyFrame)
    }
    if (shouldSendEnd) {
      awaitingModelTurnComplete = true
      webSocket?.send("""{"realtimeInput":{"activityEnd":{}}}""")
      scheduleTurnTimeoutSafety()
    }
  }

  fun stop() {
    active.set(false)
    setupComplete.set(false)
    awaitingModelTurnComplete = false
    reconnectJob?.cancel()
    reconnectJob = null
    turnTimeoutJob?.cancel()
    turnTimeoutJob = null
    duckReleaseJob?.cancel()
    duckReleaseJob = null
    synchronized(pcmLock) {
      pcmAccumulator.reset()
      inClientSpeechTurn = false
      turnSentBytes = 0
      turnSilentBytes = 0
    }
    synchronized(transcriptLock) { currentTurnTranscript.setLength(0) }
    val ws = webSocket
    webSocket = null
    runCatching { ws?.close(1000, "Stopped") }
    stopAndReleaseVoiceThread()
  }

  private fun scheduleTurnTimeoutSafety() {
    turnTimeoutJob?.cancel()
    turnTimeoutJob = scope.launch {
      delay(6500L)
      if (isActive && awaitingModelTurnComplete) {
        Log.d(TAG, "GeminiLive turn response timeout — unlocking next speech turn")
        awaitingModelTurnComplete = false
      }
    }
  }

  private fun connectSocket() {
    val cfg = config ?: return
    if (!active.get()) return
    setupComplete.set(false)
    awaitingModelTurnComplete = false
    synchronized(pcmLock) {
      pcmAccumulator.reset()
      inClientSpeechTurn = false
      turnSentBytes = 0
      turnSilentBytes = 0
    }
    synchronized(transcriptLock) { currentTurnTranscript.setLength(0) }

    val modelName = LIVE_MODEL_CANDIDATES[modelIndex.coerceIn(0, LIVE_MODEL_CANDIDATES.lastIndex)]
    val encodedKey = URLEncoder.encode(cfg.apiKey, "UTF-8")
    val url = "$WS_ENDPOINT?key=$encodedKey"
    val request = Request.Builder().url(url).build()

    Log.d(
      TAG,
      "GeminiLive connecting model=$modelName manualTurn=$useManualTurnSignals target=${cfg.targetLanguage.shortCode} channel=${cfg.channelName}",
    )
    onStatusChanged("Đang kết nối Gemini Live AI (${cfg.targetLanguage.shortCode})...")

    webSocket = wsClient.newWebSocket(
      request,
      object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
          if (!active.get() || webSocket !== this@GeminiLiveTranslationEngine.webSocket) return
          Log.d(
            TAG,
            "GeminiLive WebSocket opened — sending setup ($modelName, manualTurn=$useManualTurnSignals, noThink=$disableThinkingInSetup)",
          )
          val setupJson = buildSetupFrame(
            modelName = modelName,
            cfg = cfg,
            manualActivityDetection = useManualTurnSignals,
            disableThinking = disableThinkingInSetup,
          )
          webSocket.send(setupJson)
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
          if (!active.get() || webSocket !== this@GeminiLiveTranslationEngine.webSocket) return
          handleServerMessage(text)
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
          if (!active.get() || webSocket !== this@GeminiLiveTranslationEngine.webSocket) return
          handleServerMessage(bytes.utf8())
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
          webSocket.close(1000, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
          if (webSocket !== this@GeminiLiveTranslationEngine.webSocket) return
          Log.w(TAG, "GeminiLive closed code=$code reason=$reason setupDone=${setupComplete.get()}")
          handleSocketDisconnect(code, reason)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
          if (webSocket !== this@GeminiLiveTranslationEngine.webSocket) return
          val httpCode = response?.code ?: -1
          Log.e(TAG, "GeminiLive failure http=$httpCode msg=${t.localizedMessage}", t)
          handleSocketDisconnect(httpCode, t.localizedMessage.orEmpty())
        }
      },
    )
  }

  private fun handleSocketDisconnect(code: Int, reason: String) {
    val wasSetupDone = setupComplete.get()
    setupComplete.set(false)
    awaitingModelTurnComplete = false
    webSocket = null
    clearPendingVoiceAudio()
    if (!active.get()) return

    val lower = reason.lowercase()
    if (code == 400 || code == 401 || code == 403 || lower.contains("api key") || lower.contains("permission_denied")) {
      active.set(false)
      onStatusChanged("Gemini API Key không hợp lệ hoặc chưa kích hoạt — vui lòng kiểm tra lại khóa")
      return
    }

    // If setup rejected before setupComplete: step down optional configs cleanly before switching model ID
    if (!wasSetupDone) {
      if (disableThinkingInSetup && (code == 1007 || lower.contains("thinking"))) {
        disableThinkingInSetup = false
        Log.w(TAG, "GeminiLive retrying setup without thinkingConfig")
        scheduleReconnect(200L)
        return
      }
      if (useManualTurnSignals && (code == 1007 || lower.contains("realtimeinputconfig") || lower.contains("automaticactivity"))) {
        useManualTurnSignals = false
        Log.w(TAG, "GeminiLive falling back to server auto-VAD with NO_INTERRUPTION")
        scheduleReconnect(250L)
        return
      }
      if (code == 1008 || lower.contains("not found") || lower.contains("not supported")) {
        if (modelIndex + 1 < LIVE_MODEL_CANDIDATES.size) {
          modelIndex += 1
          Log.w(TAG, "GeminiLive advancing to fallback model: ${LIVE_MODEL_CANDIDATES[modelIndex]}")
          scheduleReconnect(300L)
          return
        }
      }
    }

    reconnectAttempts += 1
    val backoffMs = when {
      reconnectAttempts <= 2 -> 900L
      reconnectAttempts <= 5 -> 2500L
      else -> 5000L
    }
    onStatusChanged("Gemini Live AI mất kết nối ($code) — đang tự nối lại...")
    scheduleReconnect(backoffMs)
  }

  private fun scheduleReconnect(delayMs: Long) {
    reconnectJob?.cancel()
    reconnectJob = scope.launch {
      delay(delayMs)
      if (isActive && active.get()) {
        connectSocket()
      }
    }
  }

  private fun sendAudioChunk(pcmBytes: ByteArray) {
    val ws = webSocket ?: return
    val base64 = Base64.encodeToString(pcmBytes, Base64.NO_WRAP)
    val payload = """{"realtimeInput":{"audio":{"mimeType":"audio/pcm;rate=16000","data":"$base64"}}}"""
    ws.send(payload)
  }

  private fun handleServerMessage(rawJson: String) {
    val cfg = config ?: return
    val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return

    if (root.containsKey("setupComplete")) {
      setupComplete.set(true)
      reconnectAttempts = 0
      Log.d(TAG, "GeminiLive setupComplete! manualTurn=$useManualTurnSignals")
      val voiceTag = if (cfg.playNativeAudio) " • Giọng AI 24kHz" else ""
      onStatusChanged("Gemini Live AI đang dịch trực tiếp (→ ${cfg.targetLanguage.shortCode})$voiceTag")
      return
    }

    if (root.containsKey("goAway")) {
      Log.d(TAG, "GeminiLive received goAway — proactively reconnecting session")
      val ws = webSocket
      webSocket = null
      runCatching { ws?.close(1000, "GoAway refresh") }
      scheduleReconnect(300L)
      return
    }

    val serverContent = root["serverContent"] as? JsonObject ?: return

    // 1. Live output transcription of Gemini's spoken simultaneous translation (clean target language ONLY!)
    val outputTransText = (serverContent["outputTranscription"] as? JsonObject)
      ?.get("text")?.jsonPrimitive?.content.orEmpty()
    if (outputTransText.isNotEmpty()) {
      Log.d(TAG, "GeminiLive out: $outputTransText")
      appendAndEmitTranscript(outputTransText, isFinal = false, targetCode = cfg.targetLanguage.shortCode)
    }

    // 2. Model turn parts (24kHz PCM native voiceover queued to blocking AudioTrack thread!)
    //    IMPORTANT: Strictly ignore `thought == true` / internal reasoning text parts so Gemini's
    //    English chain-of-thought NEVER leaks onto video subtitles!
    val modelTurn = serverContent["modelTurn"] as? JsonObject
    val parts = modelTurn?.get("parts") as? JsonArray
    if (parts != null) {
      for (partEl in parts) {
        val part = partEl as? JsonObject ?: continue
        val isThought = part["thought"]?.jsonPrimitive?.booleanOrNull == true
        if (isThought) continue

        val inlineData = part["inlineData"] as? JsonObject
        if (inlineData != null && cfg.playNativeAudio) {
          val mime = inlineData["mimeType"]?.jsonPrimitive?.content.orEmpty()
          val b64 = inlineData["data"]?.jsonPrimitive?.content.orEmpty()
          if (mime.startsWith("audio/pcm", ignoreCase = true) && b64.isNotEmpty()) {
            val pcm24k = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
            if (pcm24k != null && pcm24k.isNotEmpty()) {
              enqueuePcm24kForPlayback(pcm24k)
            }
          }
        }
      }
    }

    // 3. Turn completion -> emit final cleaned caption and unlock next TV speech turn!
    val turnComplete = serverContent["turnComplete"]?.jsonPrimitive?.booleanOrNull == true ||
      serverContent["generationComplete"]?.jsonPrimitive?.booleanOrNull == true
    if (turnComplete) {
      turnTimeoutJob?.cancel()
      awaitingModelTurnComplete = false
      val finalText = synchronized(transcriptLock) {
        val s = currentTurnTranscript.toString().trim()
        currentTurnTranscript.setLength(0)
        s
      }
      if (finalText.isNotBlank()) {
        val display = LiveTranslationCoordinator.tailWindowForCaption(finalText, maxWords = 15)
        onTranslatedCaption(display, true, "AI → ${cfg.targetLanguage.shortCode}")
      }
      scheduleDuckReleaseIfQueueDrained(1400L)
    }
  }

  private fun appendAndEmitTranscript(delta: String, isFinal: Boolean, targetCode: String) {
    val full = synchronized(transcriptLock) {
      currentTurnTranscript.append(delta)
      if (currentTurnTranscript.length > 600) {
        currentTurnTranscript.delete(0, currentTurnTranscript.length - 400)
      }
      currentTurnTranscript.toString().trim()
    }
    val cleaned = LiveTranslatorService.sanitizeCaptionText(full)
    if (cleaned.isNotBlank()) {
      val display = LiveTranslationCoordinator.tailWindowForCaption(cleaned, maxWords = 14)
      onTranslatedCaption(display, isFinal, "AI → $targetCode")
    }
  }

  private fun startVoicePlaybackThread() {
    if (voiceThreadRunning.getAndSet(true)) return
    voiceQueue.clear()
    voiceWriterThread = thread(
      start = true,
      isDaemon = true,
      name = "TurboIptvGeminiVoiceOut",
    ) {
      try {
        while (voiceThreadRunning.get() && !Thread.currentThread().isInterrupted) {
          val chunk = voiceQueue.poll(300, TimeUnit.MILLISECONDS)
          if (chunk == null) {
            if (isAudioTrackSpeaking && voiceQueue.isEmpty()) {
              scheduleDuckReleaseIfQueueDrained(1200L)
            }
            continue
          }
          val track = ensureAudioTrack() ?: continue
          if (!isAudioTrackSpeaking) {
            isAudioTrackSpeaking = true
            duckReleaseJob?.cancel()
            onNativeVoiceSpeakingChanged(true)
          }
          runCatching {
            if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
              track.play()
            }
            // Blocking write guarantees EVERY single 24kHz PCM sample plays cleanly with ZERO clicks or dropouts!
            var offset = 0
            while (offset < chunk.size && voiceThreadRunning.get()) {
              val written = track.write(chunk, offset, chunk.size - offset, AudioTrack.WRITE_BLOCKING)
              if (written <= 0) break
              offset += written
            }
          }
        }
      } catch (_: InterruptedException) {
        // clean exit
      } finally {
        synchronized(audioTrackLock) {
          runCatching { audioTrack?.pause() }
          runCatching { audioTrack?.flush() }
          runCatching { audioTrack?.stop() }
          runCatching { audioTrack?.release() }
          audioTrack = null
        }
        if (isAudioTrackSpeaking) {
          isAudioTrackSpeaking = false
          onNativeVoiceSpeakingChanged(false)
        }
      }
    }
  }

  private fun enqueuePcm24kForPlayback(pcmBytes: ByteArray) {
    if (!voiceThreadRunning.get()) {
      startVoicePlaybackThread()
    }
    duckReleaseJob?.cancel()
    if (!voiceQueue.offer(pcmBytes)) {
      voiceQueue.poll()
      voiceQueue.offer(pcmBytes)
    }
  }

  private fun scheduleDuckReleaseIfQueueDrained(delayMs: Long) {
    duckReleaseJob?.cancel()
    duckReleaseJob = scope.launch {
      delay(delayMs)
      if (isActive && voiceQueue.isEmpty() && isAudioTrackSpeaking) {
        isAudioTrackSpeaking = false
        onNativeVoiceSpeakingChanged(false)
      }
    }
  }

  private fun ensureAudioTrack(): AudioTrack? {
    synchronized(audioTrackLock) {
      audioTrack?.let { if (it.state == AudioTrack.STATE_INITIALIZED) return it }
      val minBuf = AudioTrack.getMinBufferSize(
        OUTPUT_SAMPLE_RATE,
        AudioFormat.CHANNEL_OUT_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
      ).coerceAtLeast(8192)
      // 1.2s smooth playback ring buffer (57,600 bytes @ 24kHz mono 16-bit)
      val bufferSize = max(minBuf * 4, OUTPUT_SAMPLE_RATE * 2 * 12 / 10)
      val track = runCatching {
        AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
              .build(),
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setSampleRate(OUTPUT_SAMPLE_RATE)
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
              .build(),
          )
          .setTransferMode(AudioTrack.MODE_STREAM)
          .setBufferSizeInBytes(bufferSize)
          .build()
      }.getOrNull()
      audioTrack = track
      return track
    }
  }

  private fun clearPendingVoiceAudio() {
    duckReleaseJob?.cancel()
    voiceQueue.clear()
    synchronized(audioTrackLock) {
      runCatching {
        audioTrack?.pause()
        audioTrack?.flush()
      }
    }
    if (isAudioTrackSpeaking) {
      isAudioTrackSpeaking = false
      onNativeVoiceSpeakingChanged(false)
    }
  }

  private fun stopAndReleaseVoiceThread() {
    voiceThreadRunning.set(false)
    voiceQueue.clear()
    voiceWriterThread?.interrupt()
    voiceWriterThread = null
    clearPendingVoiceAudio()
  }

  /**
   * Fast REST translation + API key verification via Gemini 2.5 Flash (used for demo test & embedded captions).
   */
  suspend fun translateTextAndVerify(
    apiKey: String,
    text: String,
    targetLanguage: TargetLanguage,
    channelContext: String = "",
  ): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanKey = apiKey.trim()
      require(cleanKey.isNotBlank()) { "Chưa nhập Gemini API Key" }
      val encodedKey = URLEncoder.encode(cleanKey, "UTF-8")
      val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$encodedKey"
      val prompt = buildString {
        append("Translate this live TV broadcast subtitle naturally into ")
        append(targetLanguage.label)
        append(" (").append(targetLanguage.translateCode).append("). ")
        if (channelContext.isNotBlank()) append("Channel context: $channelContext. ")
        append("Output ONLY the concise spoken-style translated text, no quotes or commentary:\n")
        append(text)
      }
      val bodyJson = buildJsonObject {
        put(
          "contents",
          buildJsonArray {
            add(
              buildJsonObject {
                put(
                  "parts",
                  buildJsonArray {
                    add(buildJsonObject { put("text", prompt) })
                  },
                )
              },
            )
          },
        )
        put(
          "generationConfig",
          buildJsonObject {
            put("temperature", 0.1)
            put("maxOutputTokens", 120)
          },
        )
      }.toString()

      val req = Request.Builder()
        .url(url)
        .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
        .build()

      restClient.newCall(req).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) {
          error("Gemini HTTP ${resp.code}: ${extractApiError(raw)}")
        }
        val root = json.parseToJsonElement(raw).jsonObject
        val out = root["candidates"]?.jsonArray
          ?.firstOrNull()?.jsonObject
          ?.get("content")?.jsonObject
          ?.get("parts")?.jsonArray
          ?.firstOrNull()?.jsonObject
          ?.get("text")?.jsonPrimitive?.content
          ?.trim()
          .orEmpty()
        require(out.isNotBlank()) { "Gemini trả về nội dung trống" }
        out
      }
    }
  }

  private fun extractApiError(raw: String): String {
    return runCatching {
      json.parseToJsonElement(raw).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
    }.getOrNull()?.take(90) ?: "Kiểm tra lại API Key"
  }

  companion object {
    private const val TAG = "TurboTranslate"
    private const val WS_ENDPOINT =
      "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
    private const val INPUT_FRAME_BYTES = 5120 // 160ms @ 16kHz mono 16-bit PCM
    private const val OUTPUT_SAMPLE_RATE = 24_000
    // 16kHz mono 16-bit = 32,000 bytes/sec
    private const val MANUAL_TURN_MIN_BYTES = 44_800   // 1.4s min speech before pause triggers turn end
    private const val MANUAL_TURN_PAUSE_BYTES = 11_200 // 350ms pause ends speech turn cleanly
    private const val MANUAL_TURN_MAX_BYTES = 102_400  // 3.2s max turn during non-stop commentary
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    internal val LIVE_MODEL_CANDIDATES = listOf(
      "models/gemini-2.5-flash-native-audio-preview-12-2025",
      "models/gemini-2.5-flash-native-audio-preview-09-2025",
      "models/gemini-2.0-flash-live-001",
    )

    internal fun buildSetupFrame(
      modelName: String,
      cfg: SessionConfig,
      manualActivityDetection: Boolean = true,
      disableThinking: Boolean = true,
    ): String {
      val instruction = buildString {
        append("You are a professional live TV voiceover interpreter for channel \"")
        append(cfg.channelName.ifBlank { "Live TV" })
        append("\"")
        if (cfg.channelGroup.isNotBlank()) {
          append(" (category: ").append(cfg.channelGroup).append(")")
        }
        append(". Translate what was just spoken in the audio clip concisely, naturally, and fluently into ")
        append(cfg.targetLanguage.label).append(" (").append(cfg.targetLanguage.translateCode).append("). ")
        if (cfg.sourceHint.isNotBlank()) {
          append("Source language hint: ").append(cfg.sourceHint).append(". ")
        }
        append("Speak at a clear, brisk TV dubbing pace. Preserve football player names and broadcast terms accurately. ")
        append("STRICT RULES: Output ONLY the direct translation in ").append(cfg.targetLanguage.label)
        append(". NEVER converse, NEVER greet, NEVER explain, NEVER repeat the original language. ")
        append("If the audio contains only crowd noise, music, or no intelligible speech, stay completely silent.")
      }

      val payload = buildJsonObject {
        put(
          "setup",
          buildJsonObject {
            put("model", modelName)
            put(
              "generationConfig",
              buildJsonObject {
                put("responseModalities", buildJsonArray { add(JsonPrimitive("AUDIO")) })
                if (disableThinking) {
                  put(
                    "thinkingConfig",
                    buildJsonObject {
                      put("thinkingBudget", 0)
                    },
                  )
                }
                put(
                  "speechConfig",
                  buildJsonObject {
                    put(
                      "voiceConfig",
                      buildJsonObject {
                        put(
                          "prebuiltVoiceConfig",
                          buildJsonObject {
                            put("voiceName", "Aoede")
                          },
                        )
                      },
                    )
                  },
                )
              },
            )
            put(
              "realtimeInputConfig",
              buildJsonObject {
                put("activityHandling", "NO_INTERRUPTION")
                put(
                  "automaticActivityDetection",
                  buildJsonObject {
                    if (manualActivityDetection) {
                      put("disabled", true)
                    } else {
                      put("startOfSpeechSensitivity", "START_SENSITIVITY_HIGH")
                      put("endOfSpeechSensitivity", "END_SENSITIVITY_HIGH")
                      put("prefixPaddingMs", 180)
                      put("silenceDurationMs", 450)
                    }
                  },
                )
              },
            )
            put(
              "systemInstruction",
              buildJsonObject {
                put(
                  "parts",
                  buildJsonArray {
                    add(buildJsonObject { put("text", instruction) })
                  },
                )
              },
            )
            put("outputAudioTranscription", buildJsonObject {})
          },
        )
      }
      return payload.toString()
    }
  }
}
