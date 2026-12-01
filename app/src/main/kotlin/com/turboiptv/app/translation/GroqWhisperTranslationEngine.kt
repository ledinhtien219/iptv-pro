package com.turboiptv.app.translation

import android.util.Log
import com.turboiptv.app.model.TargetLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

/**
 * Option B: High-accuracy, ultra-fast direct video-stream AI translator powered by
 * Groq Whisper Large V3 Turbo (speech recognition) + Groq Llama 3.1 8B Instant (context-aware translation).
 *
 * Streams raw 16kHz mono PCM16 directly from ExoPlayer, applies lightweight VAD + adaptive 1.2–2.4s chunking,
 * auto-detects spoken languages, corrects sports/broadcast terminology from rolling context, and works on
 * EVERY Android device (API 24+) without hardware microphone or Android SpeechRecognizer!
 */
class GroqWhisperTranslationEngine(
  baseClient: OkHttpClient,
  private val fallbackTranslator: LiveTranslatorService,
  private val scope: CoroutineScope,
  private val onTranslatedResult: (original: String, translated: String, badge: String) -> Unit,
  private val onStatusChanged: (String) -> Unit,
) {

  data class SessionConfig(
    val apiKey: String,
    val channelName: String,
    val channelGroup: String,
    val explicitSourceLangCode: String?, // null -> auto-detect all languages in Whisper
    val targetLanguage: TargetLanguage,
  )

  private val client: OkHttpClient = baseClient.newBuilder()
    .connectionPool(ConnectionPool(4, 5, TimeUnit.MINUTES))
    .connectTimeout(5, TimeUnit.SECONDS)
    .readTimeout(10, TimeUnit.SECONDS)
    .callTimeout(12, TimeUnit.SECONDS)
    .build()

  private val json = Json { ignoreUnknownKeys = true }

  private val active = AtomicBoolean(false)

  @Volatile
  private var config: SessionConfig? = null

  // Speech-aware PCM16 accumulator (16kHz mono 16-bit = 32,000 bytes/sec)
  private val bufferLock = Any()
  private val speechBuffer = ByteArrayOutputStream(131_072)
  private var noiseFloorRms: Double = 180.0
  private var hasVoiceInBuffer: Boolean = false
  private var consecutiveSilentBytes: Int = 0
  private var tailOverlapPcm: ByteArray = ByteArray(0)

  // Latest-wins conflated processing queue so live TV never accumulates delay
  @Volatile
  private var processingInFlight: Boolean = false

  @Volatile
  private var pendingAudioBuffer: ByteArray? = null

  private var workerJob: Job? = null

  // Short rolling memory of recent translations & raw transcripts for context + overlap deduplication
  private val recentContextLock = Any()
  private val recentTranslatedLines = ArrayDeque<String>(3)
  private var lastTranscriptHint: String = ""
  private var lastRawTranscript: String = ""

  fun start(sessionConfig: SessionConfig) {
    stop()
    val cleanKey = sessionConfig.apiKey.trim()
    if (cleanKey.isBlank()) {
      onStatusChanged("Chưa nhập Groq API Key — hãy dán khóa trong mục Dịch thuật để bật Groq Whisper AI")
      return
    }
    config = sessionConfig.copy(apiKey = cleanKey)
    active.set(true)
    val srcBadge = sessionConfig.explicitSourceLangCode?.uppercase() ?: "AUTO"
    Log.d(TAG, "GroqWhisper started src=$srcBadge target=${sessionConfig.targetLanguage.shortCode} channel=${sessionConfig.channelName}")
    onStatusChanged("Groq AI đang lắng nghe luồng video ($srcBadge → ${sessionConfig.targetLanguage.shortCode}) • Không dùng Micro")
  }

  fun feedPcm16kMono(chunk: ByteArray) {
    if (!active.get() || chunk.isEmpty()) return
    val rms = computePcm16Rms(chunk)

    val readyToProcess: ByteArray? = synchronized(bufferLock) {
      // Adaptive noise floor rejects constant stadium roar & background music cleanly
      val dynamicThreshold = kotlin.math.max(VAD_MIN_RMS_THRESHOLD, noiseFloorRms * 1.5)
      val isVoice = rms >= dynamicThreshold
      if (!isVoice) {
        noiseFloorRms = (noiseFloorRms * 0.94 + rms * 0.06).coerceIn(80.0, 900.0)
      }

      if (isVoice) {
        if (!hasVoiceInBuffer && tailOverlapPcm.isNotEmpty()) {
          speechBuffer.write(tailOverlapPcm)
        }
        hasVoiceInBuffer = true
        consecutiveSilentBytes = 0
        speechBuffer.write(chunk)
      } else if (hasVoiceInBuffer) {
        speechBuffer.write(chunk)
        consecutiveSilentBytes += chunk.size
      } else {
        tailOverlapPcm = if (chunk.size > PRE_ROLL_BYTES) {
          chunk.copyOfRange(chunk.size - PRE_ROLL_BYTES, chunk.size)
        } else {
          chunk.copyOf()
        }
      }

      val bufferedBytes = speechBuffer.size()
      val pauseTriggered = hasVoiceInBuffer && bufferedBytes >= MIN_FLUSH_BYTES && consecutiveSilentBytes >= PAUSE_SILENCE_BYTES
      val maxDurationTriggered = hasVoiceInBuffer && bufferedBytes >= MAX_FLUSH_BYTES

      if (pauseTriggered || maxDurationTriggered) {
        val out = speechBuffer.toByteArray()
        speechBuffer.reset()
        hasVoiceInBuffer = false
        consecutiveSilentBytes = 0
        tailOverlapPcm = if (maxDurationTriggered && out.size > OVERLAP_BYTES) {
          out.copyOfRange(out.size - OVERLAP_BYTES, out.size)
        } else {
          ByteArray(0)
        }
        out
      } else {
        null
      }
    }

    if (readyToProcess != null) {
      enqueueAudioChunk(readyToProcess)
    }
  }

  fun stop() {
    active.set(false)
    workerJob?.cancel()
    workerJob = null
    processingInFlight = false
    pendingAudioBuffer = null
    synchronized(bufferLock) {
      speechBuffer.reset()
      noiseFloorRms = 180.0
      hasVoiceInBuffer = false
      consecutiveSilentBytes = 0
      tailOverlapPcm = ByteArray(0)
    }
    synchronized(recentContextLock) {
      recentTranslatedLines.clear()
      lastTranscriptHint = ""
      lastRawTranscript = ""
    }
  }

  private fun enqueueAudioChunk(pcmBytes: ByteArray) {
    if (!active.get()) return
    if (!processingInFlight) {
      launchAudioJob(pcmBytes)
    } else {
      // Latest-wins: drop stale mid-flight backlog so subtitles stay synced with live broadcast
      pendingAudioBuffer = pcmBytes
    }
  }

  private fun launchAudioJob(pcmBytes: ByteArray) {
    val cfg = config ?: return
    processingInFlight = true
    workerJob = scope.launch {
      try {
        processChunkPipeline(pcmBytes, cfg)
      } finally {
        processingInFlight = false
        val next = pendingAudioBuffer
        pendingAudioBuffer = null
        if (next != null && active.get() && isActive) {
          launchAudioJob(next)
        }
      }
    }
  }

  private suspend fun processChunkPipeline(pcmBytes: ByteArray, cfg: SessionConfig) = withContext(Dispatchers.IO) {
    val wavBytes = wrapPcm16kMonoAsWav(pcmBytes)
    val sttResult = transcribeWithGroqWhisper(wavBytes, cfg)
    sttResult.onFailure { err ->
      val msg = err.localizedMessage.orEmpty()
      Log.w(TAG, "GroqWhisper STT error: $msg")
      if (msg.contains("401") || msg.contains("403") || msg.contains("invalid_api_key", ignoreCase = true)) {
        active.set(false)
        onStatusChanged("Groq API Key không hợp lệ — vui lòng kiểm tra lại khóa trong Cài đặt Dịch")
      } else if (msg.contains("429")) {
        onStatusChanged("Groq AI chạm giới hạn tạm thời (429) — đang tự điều tiết...")
      }
      return@withContext
    }

    val transcription = sttResult.getOrNull() ?: return@withContext
    val rawTranscriptFull = LiveTranslatorService.sanitizeCaptionText(transcription.text)
    if (rawTranscriptFull.length < 3 || isLikelyWhisperHallucination(rawTranscriptFull)) {
      return@withContext
    }

    // Remove boundary words duplicated from the 220ms overlap with the previous chunk
    val rawTranscript = synchronized(recentContextLock) {
      val deduped = dedupeOverlapWords(lastRawTranscript, rawTranscriptFull)
      lastRawTranscript = rawTranscriptFull
      deduped
    }
    if (rawTranscript.length < 3) return@withContext

    Log.d(TAG, "GroqWhisper (${transcription.detectedLanguage}): $rawTranscript")
    lastTranscriptHint = rawTranscriptFull.takeLast(140)

    // Short-circuit if Whisper detected the target language directly (no translation needed)
    val targetBase = cfg.targetLanguage.translateCode.substringBefore('-')
    if (transcription.detectedLanguage.equals(targetBase, ignoreCase = true) &&
      cfg.explicitSourceLangCode == null
    ) {
      val display = LiveTranslationCoordinator.tailWindowForCaption(rawTranscript, maxWords = 15)
      onTranslatedResult(rawTranscript, display, "GROQ ${transcription.detectedLanguage.uppercase()}")
      return@withContext
    }

    val recentCtx = synchronized(recentContextLock) { recentTranslatedLines.joinToString(" | ") }
    val translated = translateTextWithContext(
      apiKey = cfg.apiKey,
      text = rawTranscript,
      targetLanguage = cfg.targetLanguage,
      channelName = cfg.channelName,
      channelGroup = cfg.channelGroup,
      recentContext = recentCtx,
    ).getOrElse {
      // Seamless zero-drop fallback to ultra-fast Google GTX if Groq Chat hits 429
      fallbackTranslator.translate(
        text = rawTranscript,
        sourceLangCode = cfg.explicitSourceLangCode ?: "auto",
        targetLangCode = cfg.targetLanguage.translateCode,
      ).getOrNull()?.translatedText.orEmpty()
    }.trim()

    if (translated.isNotBlank()) {
      synchronized(recentContextLock) {
        if (recentTranslatedLines.size >= 3) recentTranslatedLines.removeFirst()
        recentTranslatedLines.addLast(translated.take(120))
      }
      val display = LiveTranslationCoordinator.tailWindowForCaption(translated, maxWords = 15)
      val srcCode = transcription.detectedLanguage.ifBlank { cfg.explicitSourceLangCode ?: "AUTO" }.uppercase()
      onTranslatedResult(rawTranscript, display, "GROQ $srcCode → ${cfg.targetLanguage.shortCode}")
    }
  }

  private data class WhisperResult(
    val text: String,
    val detectedLanguage: String,
  )

  private fun transcribeWithGroqWhisper(
    wavBytes: ByteArray,
    cfg: SessionConfig,
  ): Result<WhisperResult> = runCatching {
    val promptHint = buildString {
      if (cfg.channelName.isNotBlank()) append("TV channel ${cfg.channelName}")
      if (cfg.channelGroup.isNotBlank()) append(" (${cfg.channelGroup})")
      if (lastTranscriptHint.isNotBlank()) append(". $lastTranscriptHint")
    }.take(200)

    val multipartBuilder = MultipartBody.Builder()
      .setType(MultipartBody.FORM)
      .addFormDataPart("file", "chunk.wav", wavBytes.toRequestBody(WAV_MEDIA_TYPE))
      .addFormDataPart("model", WHISPER_MODEL)
      .addFormDataPart("response_format", "verbose_json")
      .addFormDataPart("temperature", "0")

    if (!cfg.explicitSourceLangCode.isNullOrBlank()) {
      multipartBuilder.addFormDataPart("language", cfg.explicitSourceLangCode)
    }
    if (promptHint.isNotBlank()) {
      multipartBuilder.addFormDataPart("prompt", promptHint)
    }

    val req = Request.Builder()
      .url(TRANSCRIPTIONS_URL)
      .header("Authorization", "Bearer ${cfg.apiKey}")
      .post(multipartBuilder.build())
      .build()

    client.newCall(req).execute().use { resp ->
      val body = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) {
        error("HTTP ${resp.code}: ${extractGroqError(body)}")
      }
      val root = json.parseToJsonElement(body).jsonObject
      val text = root["text"]?.jsonPrimitive?.content?.trim().orEmpty()
      val rawLang = root["language"]?.jsonPrimitive?.content?.trim().orEmpty()

      // Reject pure music/noise segments where Whisper itself reports high no_speech_prob
      val segments = root["segments"]?.jsonArray
      if (segments != null && segments.isNotEmpty()) {
        val allNoSpeech = segments.all { seg ->
          val prob = seg.jsonObject["no_speech_prob"]?.jsonPrimitive?.doubleOrNull ?: 0.0
          prob > 0.72
        }
        if (allNoSpeech) {
          return@use WhisperResult("", normalizeWhisperLanguageCode(rawLang))
        }
      }
      WhisperResult(text = text, detectedLanguage = normalizeWhisperLanguageCode(rawLang))
    }
  }

  /**
   * Context-aware broadcast subtitle translation using Groq Llama 3.1 8B Instant.
   * Also used for embedded captions and the "Thử dịch & đọc mẫu" AI connectivity check.
   */
  suspend fun translateTextWithContext(
    apiKey: String,
    text: String,
    targetLanguage: TargetLanguage,
    channelName: String = "",
    channelGroup: String = "",
    recentContext: String = "",
  ): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanKey = apiKey.trim()
      require(cleanKey.isNotBlank()) { "Chưa nhập Groq API Key" }

      val systemPrompt = buildString {
        append("You are an ultra-fast live TV subtitle translator")
        if (channelName.isNotBlank()) {
          append(" for channel \"").append(channelName).append("\"")
          if (channelGroup.isNotBlank()) append(" (").append(channelGroup).append(")")
        }
        append(". Translate the speech transcript naturally and accurately into ")
        append(targetLanguage.label).append(" (").append(targetLanguage.translateCode).append("). ")
        append("Correct obvious speech-recognition homophones using sports/news context. ")
        append("Output ONLY the final translated subtitle line — no quotes, no prefix, no explanation.")
      }

      val userPrompt = if (recentContext.isNotBlank()) {
        "Previous context: $recentContext\nTranslate now: $text"
      } else {
        text
      }

      val payload = buildJsonObject {
        put("model", CHAT_MODEL)
        put("temperature", 0.1)
        put("max_tokens", 120)
        put(
          "messages",
          buildJsonArray {
            add(
              buildJsonObject {
                put("role", "system")
                put("content", systemPrompt)
              },
            )
            add(
              buildJsonObject {
                put("role", "user")
                put("content", userPrompt)
              },
            )
          },
        )
      }.toString()

      val req = Request.Builder()
        .url(CHAT_COMPLETIONS_URL)
        .header("Authorization", "Bearer $cleanKey")
        .post(payload.toRequestBody(JSON_MEDIA_TYPE))
        .build()

      client.newCall(req).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) {
          error("Groq HTTP ${resp.code}: ${extractGroqError(raw)}")
        }
        val root = json.parseToJsonElement(raw).jsonObject
        val out = root["choices"]?.jsonArray
          ?.firstOrNull()?.jsonObject
          ?.get("message")?.jsonObject
          ?.get("content")?.jsonPrimitive?.content
          ?.trim()
          ?.removeSurrounding("\"")
          .orEmpty()
        require(out.isNotBlank()) { "Groq trả về kết quả trống" }
        out
      }
    }
  }

  private fun extractGroqError(raw: String): String {
    return runCatching {
      json.parseToJsonElement(raw).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
    }.getOrNull()?.take(90) ?: "Kiểm tra lại API Key"
  }

  companion object {
    private const val TAG = "TurboTranslate"
    private const val TRANSCRIPTIONS_URL = "https://api.groq.com/openai/v1/audio/transcriptions"
    private const val CHAT_COMPLETIONS_URL = "https://api.groq.com/openai/v1/chat/completions"
    private const val WHISPER_MODEL = "whisper-large-v3-turbo"
    private const val CHAT_MODEL = "llama-3.1-8b-instant"

    private val WAV_MEDIA_TYPE = "audio/wav".toMediaType()
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    // 16kHz mono 16-bit PCM = 32,000 bytes/sec
    private const val BYTES_PER_SEC = 32_000
    private const val PRE_ROLL_BYTES = (BYTES_PER_SEC * 180) / 1000       // 180ms pre-roll
    private const val OVERLAP_BYTES = (BYTES_PER_SEC * 220) / 1000        // 220ms continuous overlap
    private const val MIN_FLUSH_BYTES = (BYTES_PER_SEC * 1700) / 1000     // 1.7s coherent clause before pause-flush
    private const val PAUSE_SILENCE_BYTES = (BYTES_PER_SEC * 380) / 1000  // 380ms pause triggers clean clause flush
    private const val MAX_FLUSH_BYTES = (BYTES_PER_SEC * 3600) / 1000     // 3.6s full-sentence ceiling during continuous speech
    private const val VAD_MIN_RMS_THRESHOLD = 300.0

    internal fun dedupeOverlapWords(previous: String, current: String): String {
      if (previous.isBlank() || current.isBlank()) return current
      val prevWords = previous.trim().split(Regex("\\s+"))
      val curWords = current.trim().split(Regex("\\s+"))
      val maxOverlap = minOf(5, prevWords.size, curWords.size)
      for (len in maxOverlap downTo 1) {
        val prevTail = prevWords.takeLast(len).map { it.lowercase().trim(',', '.', '!', '?', ';', ':') }
        val curHead = curWords.take(len).map { it.lowercase().trim(',', '.', '!', '?', ';', ':') }
        if (prevTail == curHead) {
          return curWords.drop(len).joinToString(" ").trim()
        }
      }
      return current
    }

    private val WHISPER_HALLUCINATIONS = setOf(
      "thank you", "thank you.", "thank you for watching", "thank you for watching.",
      "thanks for watching", "thanks for watching.", "you", "you.", "bye", "bye.",
      "subscribe", "subtitles by", "cảm ơn các bạn đã theo dõi", "hẹn gặp lại các bạn",
    )

    internal fun isLikelyWhisperHallucination(text: String): Boolean {
      val norm = text.trim().lowercase()
      return norm in WHISPER_HALLUCINATIONS || norm.startsWith("subtitles by ")
    }

    internal fun computePcm16Rms(pcmBytes: ByteArray): Double {
      val samples = pcmBytes.size / 2
      if (samples <= 0) return 0.0
      var sumSq = 0.0
      var i = 0
      while (i + 1 < pcmBytes.size) {
        val lo = pcmBytes[i].toInt() and 0xFF
        val hi = pcmBytes[i + 1].toInt()
        val sample = (hi shl 8) or lo
        sumSq += sample.toDouble() * sample.toDouble()
        i += 2
      }
      return sqrt(sumSq / samples)
    }

    /**
     * Wraps raw 16kHz mono 16-bit little-endian PCM bytes with a standard 44-byte RIFF/WAVE header.
     */
    internal fun wrapPcm16kMonoAsWav(pcmBytes: ByteArray): ByteArray {
      val sampleRate = StreamPcmAudioTapProcessor.TARGET_SAMPLE_RATE
      val channels = StreamPcmAudioTapProcessor.TARGET_CHANNEL_COUNT
      val bitsPerSample = 16
      val byteRate = sampleRate * channels * (bitsPerSample / 8)
      val blockAlign = channels * (bitsPerSample / 8)
      val dataSize = pcmBytes.size
      val riffSize = 36 + dataSize

      val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray(Charsets.US_ASCII))
        putInt(riffSize)
        put("WAVE".toByteArray(Charsets.US_ASCII))
        put("fmt ".toByteArray(Charsets.US_ASCII))
        putInt(16) // PCM fmt chunk size
        putShort(1.toShort()) // AudioFormat = 1 (PCM)
        putShort(channels.toShort())
        putInt(sampleRate)
        putInt(byteRate)
        putShort(blockAlign.toShort())
        putShort(bitsPerSample.toShort())
        put("data".toByteArray(Charsets.US_ASCII))
        putInt(dataSize)
      }.array()

      val out = ByteArray(44 + dataSize)
      System.arraycopy(header, 0, out, 0, 44)
      System.arraycopy(pcmBytes, 0, out, 44, dataSize)
      return out
    }

    internal fun normalizeWhisperLanguageCode(raw: String): String {
      return when (raw.trim().lowercase()) {
        "english", "en" -> "en"
        "vietnamese", "vi" -> "vi"
        "spanish", "es" -> "es"
        "french", "fr" -> "fr"
        "german", "de" -> "de"
        "italian", "it" -> "it"
        "portuguese", "pt" -> "pt"
        "chinese", "zh", "mandarin" -> "zh"
        "korean", "ko" -> "ko"
        "japanese", "ja" -> "ja"
        "thai", "th" -> "th"
        "turkish", "tr" -> "tr"
        "arabic", "ar" -> "ar"
        "russian", "ru" -> "ru"
        else -> raw.trim().take(2).lowercase()
      }
    }
  }
}
