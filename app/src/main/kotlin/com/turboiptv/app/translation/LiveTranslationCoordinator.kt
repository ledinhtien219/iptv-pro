package com.turboiptv.app.translation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import com.turboiptv.app.data.IptvRepository
import com.turboiptv.app.data.M3uParser
import com.turboiptv.app.model.LiveTranslationState
import com.turboiptv.app.model.SourceLanguage
import com.turboiptv.app.model.TargetLanguage
import com.turboiptv.app.model.TranslationEngine
import com.turboiptv.app.model.TranslationInputMode
import com.turboiptv.app.model.TranslationSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.Locale
import java.util.UUID

/**
 * Coordinates real-time IPTV translation 100% directly from the playing video stream (ZERO microphone!):
 * 1. Taps decoded PCM audio directly from ExoPlayer's DefaultAudioSink (16kHz mono PCM16 pipe into
 *    Android 13+ EXTRA_AUDIO_SOURCE) — works identically with headphones, muted speakers, and Android TV!
 * 2. Also translates embedded stream subtitles (CC / WebVTT / DVB) via ExoPlayer onCues on all Android versions.
 * 3. Displays clean frameless translated subtitles and/or live TTS voiceover with automatic audio ducking.
 */
class LiveTranslationCoordinator(
  private val context: Context,
  private val okHttpClientProvider: () -> OkHttpClient,
  private val audioTapProcessor: StreamPcmAudioTapProcessor,
  private val scope: CoroutineScope,
  private val onDuckAudio: (Boolean) -> Unit,
) {

  private val mainHandler = Handler(Looper.getMainLooper())

  // Lazy engine creation guarantees ZERO OkHttp / SSL / engine allocation cost during Android TV cold start!
  private val translatorLazy = lazy { LiveTranslatorService(okHttpClientProvider()) }
  private val translator: LiveTranslatorService by translatorLazy

  private val onlineTtsLazy = lazy { OnlineNeuralTtsPlayer(context, okHttpClientProvider(), scope) }
  private val onlineTts: OnlineNeuralTtsPlayer by onlineTtsLazy

  private val geminiLiveLazy = lazy {
    GeminiLiveTranslationEngine(
      baseClient = okHttpClientProvider(),
      scope = scope,
      onTranslatedCaption = { translatedText, isFinal, badge ->
        if (isReleased || !currentSettings.enabled || currentSettings.engine != TranslationEngine.GEMINI_LIVE) return@GeminiLiveTranslationEngine
        if (currentSettings.showTranslatedSubtitles && translatedText.isNotBlank()) {
          _state.update {
            it.copy(
              isActive = true,
              translatedText = translatedText,
              detectedSourceLabel = badge,
              updatedAtMs = System.currentTimeMillis(),
            )
          }
          scheduleAutoClearCaption(6500L)
        }
        // If user wants TTS instead of Gemini's native 24kHz voice, enqueue cleanly without chopping
        if (isFinal && currentSettings.speakVietnameseVoice && !currentSettings.geminiNativeVoice && translatedText.isNotBlank()) {
          speakTranslatedText(translatedText, targetOverride = resolveEffectiveTargetLanguage())
        }
      },
      onStatusChanged = { msg ->
        if (!isReleased && currentSettings.enabled && currentSettings.engine == TranslationEngine.GEMINI_LIVE) {
          _state.update { it.copy(isActive = true, statusMessage = msg, needsMicPermission = false) }
        }
      },
      onNativeVoiceSpeakingChanged = { speaking ->
        if (!isReleased) {
          _state.update { it.copy(isSpeaking = speaking) }
          if (currentSettings.duckOriginalAudio) {
            mainHandler.post { onDuckAudio(speaking) }
          }
        }
      },
    )
  }
  private val geminiLiveEngine: GeminiLiveTranslationEngine by geminiLiveLazy

  private val groqWhisperLazy = lazy {
    GroqWhisperTranslationEngine(
      baseClient = okHttpClientProvider(),
      fallbackTranslator = translator,
      scope = scope,
      onTranslatedResult = { original, translated, badge ->
        if (isReleased || !currentSettings.enabled || currentSettings.engine != TranslationEngine.GROQ_WHISPER) return@GroqWhisperTranslationEngine
        if (currentSettings.showTranslatedSubtitles && translated.isNotBlank()) {
          _state.update {
            it.copy(
              isActive = true,
              originalText = original,
              translatedText = translated,
              detectedSourceLabel = badge,
              updatedAtMs = System.currentTimeMillis(),
            )
          }
          scheduleAutoClearCaption(6500L)
        }
        if (currentSettings.speakVietnameseVoice && translated.isNotBlank()) {
          speakTranslatedText(translated, targetOverride = resolveEffectiveTargetLanguage())
        }
      },
      onStatusChanged = { msg ->
        if (!isReleased && currentSettings.enabled && currentSettings.engine == TranslationEngine.GROQ_WHISPER) {
          _state.update { it.copy(isActive = true, statusMessage = msg, needsMicPermission = false) }
        }
      },
    )
  }
  private val groqWhisperEngine: GroqWhisperTranslationEngine by groqWhisperLazy

  private val _state = MutableStateFlow(LiveTranslationState())
  val state: StateFlow<LiveTranslationState> = _state.asStateFlow()

  private var currentSettings: TranslationSettings = TranslationSettings()
  private var currentChannelName: String = ""
  private var currentChannelGroup: String = ""
  private var currentPlaylistId: String = ""
  private var isPlaybackActive: Boolean = false
  private var isReleased: Boolean = false

  // TTS engine + Smooth Non-Chopping Bounded FIFO Dubbing Queue
  private var tts: TextToSpeech? = null
  @Volatile
  private var ttsReady: Boolean = false
  @Volatile
  private var localTtsSupported: Boolean = false
  @Volatile
  private var isTtsSpeaking: Boolean = false
  private var lastAppliedTtsLocale: String? = null
  private val speechQueueLock = Any()
  private val pendingSpeechQueue = ArrayDeque<Pair<String, TargetLanguage>>(3)
  private var ttsDuckReleaseJob: Job? = null

  // SpeechRecognizer (always touched on mainHandler)
  private var speechRecognizer: SpeechRecognizer? = null
  private var activeReadPipeFd: ParcelFileDescriptor? = null
  private var isListening: Boolean = false
  private var useSegmentedDirectPipe: Boolean = true
  private var useAutoLangSwitch: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
  private var lastStartUsedAutoLangSwitch: Boolean = false
  private var directPipeErrorCount: Int = 0
  private var pendingRestartRunnable: Runnable? = null
  private var directPipeWatchdogJob: Job? = null
  private var directPipeReadyConfirmed: Boolean = false
  private var receivedAnySttEventInSession: Boolean = false

  // Ultra-low-latency conflated partial translation pipeline
  private var lastEmbeddedCueMs: Long = 0L
  private var lastCueRawText: String = ""
  private var lastCueTimeMs: Long = 0L
  private var lastTranslatedPartialInput: String = ""
  @Volatile
  private var partialTranslateInFlight: Boolean = false
  @Volatile
  private var pendingPartialCaption: String? = null
  private var lastFinalPhrase: String = ""
  private var lastFinalTimeMs: Long = 0L
  private var lastSpokenText: String = ""
  private var spokenSegmentCursor: Int = 0
  private var lastSpokenSegmentPrefix: String = ""
  private var translateJob: Job? = null
  private var partialJob: Job? = null
  private var incrementalTtsJob: Job? = null
  private var clearCaptionJob: Job? = null
  private var embeddedCueWatchdogJob: Job? = null
  private var pauseGraceJob: Job? = null

  fun applySettings(newSettings: TranslationSettings) {
    val prev = currentSettings
    currentSettings = newSettings

    if (isReleased) return

    if (!newSettings.enabled) {
      stopAllTranslation(clearStatus = true)
      return
    }

    if (!prev.enabled) {
      scope.launch { translator.warmUpConnection() }
    }

    if (newSettings.speakVietnameseVoice) {
      val usesGeminiNativeAudio = newSettings.engine == TranslationEngine.GEMINI_LIVE && newSettings.geminiNativeVoice
      if (!usesGeminiNativeAudio) {
        ensureTtsInitialized()
        applyTtsRate(newSettings.speechRate)
        if (prev.targetLanguage != newSettings.targetLanguage || prev.engine != newSettings.engine) {
          applyTtsLanguage(resolveEffectiveTargetLanguage())
        }
      } else {
        stopTtsSpeakingOnly()
      }
    } else {
      stopTtsSpeakingOnly()
    }

    if (prev.targetLanguage != newSettings.targetLanguage || prev.engine != newSettings.engine) {
      lastSpokenText = ""
      lastFinalPhrase = ""
      lastCueRawText = ""
      lastTranslatedPartialInput = ""
    }

    // Normalize legacy MICROPHONE setting cleanly to DIRECT_AUDIO (never use physical mic!)
    val effectiveMode = if (newSettings.inputMode == TranslationInputMode.MICROPHONE) {
      TranslationInputMode.DIRECT_AUDIO
    } else {
      newSettings.inputMode
    }
    val normalizedSettings = if (effectiveMode != newSettings.inputMode) {
      newSettings.copy(inputMode = effectiveMode)
    } else {
      newSettings
    }
    currentSettings = normalizedSettings

    if (prev.inputMode != normalizedSettings.inputMode || !prev.enabled) {
      useSegmentedDirectPipe = true
      directPipeErrorCount = 0
    }

    // If Gemini Live is already active and only native voice / subtitle display toggled, update live without reconnecting WS
    if (prev.enabled &&
      normalizedSettings.engine == TranslationEngine.GEMINI_LIVE &&
      prev.engine == TranslationEngine.GEMINI_LIVE &&
      prev.geminiApiKey.trim() == normalizedSettings.geminiApiKey.trim() &&
      prev.sourceLanguage == normalizedSettings.sourceLanguage &&
      prev.targetLanguage == normalizedSettings.targetLanguage &&
      prev.inputMode == normalizedSettings.inputMode &&
      isListening
    ) {
      geminiLiveEngine.updateAudioPreferences(
        playNativeAudio = normalizedSettings.speakVietnameseVoice && normalizedSettings.geminiNativeVoice,
        showSubtitles = normalizedSettings.showTranslatedSubtitles,
      )
      return
    }

    val recognizerConfigChanged = !prev.enabled ||
      prev.sourceLanguage != normalizedSettings.sourceLanguage ||
      prev.targetLanguage != normalizedSettings.targetLanguage ||
      prev.inputMode != normalizedSettings.inputMode ||
      prev.engine != normalizedSettings.engine ||
      (normalizedSettings.engine == TranslationEngine.GEMINI_LIVE && prev.geminiApiKey.trim() != normalizedSettings.geminiApiKey.trim()) ||
      (normalizedSettings.engine == TranslationEngine.GROQ_WHISPER && prev.groqApiKey.trim() != normalizedSettings.groqApiKey.trim())

    _state.update {
      it.copy(
        isActive = true,
        ttsReady = ttsReady,
        needsMicPermission = false,
      )
    }

    if (newSettings.inputMode == TranslationInputMode.SUBTITLE_ONLY) {
      mainHandler.post { stopRecognizerInternal() }
      val effTarget = resolveEffectiveTargetLanguage()
      _state.update {
        it.copy(
          isActive = true,
          statusMessage = "Đang chờ phụ đề tích hợp (${newSettings.sourceLanguage.shortCode} → ${effTarget.shortCode})...",
          needsMicPermission = false,
        )
      }
      return
    }

    if (recognizerConfigChanged || !isListening) {
      mainHandler.post {
        stopRecognizerInternal()
        if (isPlaybackActive) {
          startRecognizerIfNeeded()
        } else {
          _state.update { it.copy(statusMessage = "Sẵn sàng dịch khi video đang phát") }
        }
      }
    }
  }

  fun onPlaybackActiveChanged(playing: Boolean) {
    if (isPlaybackActive == playing) return
    isPlaybackActive = playing
    if (isReleased || !currentSettings.enabled) return

    if (playing) {
      pauseGraceJob?.cancel()
      pauseGraceJob = null
      mainHandler.post {
        if (currentSettings.inputMode != TranslationInputMode.SUBTITLE_ONLY && !isListening) {
          startRecognizerIfNeeded()
        }
      }
    } else {
      // 4.5s grace period so brief 0.3s-3s HLS micro-buffers on live IPTV streams NEVER kill
      // active STT, Gemini Live WebSocket, Groq Whisper, or in-progress voiceover!
      pauseGraceJob?.cancel()
      pauseGraceJob = scope.launch {
        delay(4500L)
        if (isActive && !isPlaybackActive && !isReleased && currentSettings.enabled) {
          mainHandler.post {
            stopRecognizerInternal()
            stopTtsSpeakingOnly()
            _state.update { it.copy(statusMessage = "Tạm dừng dịch (video đang dừng)") }
          }
        }
      }
    }
  }

  fun onChannelChanged(
    channelName: String = "",
    channelGroup: String = "",
    playlistId: String = "",
  ) {
    if (channelName.isNotBlank()) {
      currentChannelName = channelName
      currentChannelGroup = channelGroup
      currentPlaylistId = playlistId
    }

    lastEmbeddedCueMs = 0L
    lastCueRawText = ""
    lastTranslatedPartialInput = ""
    pendingPartialCaption = null
    partialTranslateInFlight = false
    lastFinalPhrase = ""
    lastSpokenText = ""
    spokenSegmentCursor = 0
    lastSpokenSegmentPrefix = ""
    translateJob?.cancel()
    partialJob?.cancel()
    incrementalTtsJob?.cancel()
    clearCaptionJob?.cancel()
    embeddedCueWatchdogJob?.cancel()
    pauseGraceJob?.cancel()

    stopTtsSpeakingOnly()
    if (currentSettings.enabled && currentSettings.speakVietnameseVoice && ttsReady) {
      applyTtsLanguage(resolveEffectiveTargetLanguage())
    }
    _state.update {
      it.copy(
        originalText = "",
        translatedText = "",
        detectedSourceLabel = "",
      )
    }

    if (currentSettings.enabled && !isReleased) {
      mainHandler.post {
        stopRecognizerInternal()
        if (isPlaybackActive && currentSettings.inputMode != TranslationInputMode.SUBTITLE_ONLY) {
          scheduleRestartRecognizer(250L)
        }
      }
    }
  }

  fun onMicPermissionGranted() {
    if (isReleased || !currentSettings.enabled) return
    _state.update { it.copy(needsMicPermission = false) }
    mainHandler.post {
      if (isPlaybackActive && currentSettings.inputMode != TranslationInputMode.SUBTITLE_ONLY) {
        stopRecognizerInternal()
        startRecognizerIfNeeded()
      }
    }
  }

  /**
   * Called by TurboPlayerManager whenever ExoPlayer emits embedded subtitle cues (CC / WebVTT / DVB).
   */
  fun onEmbeddedCueText(rawText: String) {
    if (isReleased || !currentSettings.enabled) return
    if (currentSettings.inputMode == TranslationInputMode.MICROPHONE ||
      currentSettings.inputMode == TranslationInputMode.DIRECT_AUDIO
    ) {
      return
    }

    val cleaned = LiveTranslatorService.sanitizeCaptionText(rawText)
    if (cleaned.isBlank()) return

    val now = System.currentTimeMillis()
    if (cleaned.equals(lastCueRawText, ignoreCase = true) && now - lastCueTimeMs < 4000L) {
      return
    }
    lastCueRawText = cleaned
    lastCueTimeMs = now
    lastEmbeddedCueMs = now

    // If embedded subtitles are flowing in AUTO mode, pause speech recognizer to avoid double translation
    if (currentSettings.inputMode == TranslationInputMode.AUTO && isListening) {
      mainHandler.post { stopRecognizerInternal() }
      startEmbeddedCueWatchdog()
    }

    val effTarget = resolveEffectiveTargetLanguage()
    Log.d("TurboTranslate", "Embedded cue (target=${effTarget.shortCode}): $cleaned")
    _state.update {
      it.copy(
        isActive = true,
        statusMessage = "Đang dịch phụ đề kênh (${currentSettings.sourceLanguage.shortCode} → ${effTarget.shortCode})",
        needsMicPermission = false,
      )
    }
    translateAndPresent(cleaned, isFinal = true)
  }

  /**
   * Instant verification test so the user can preview translated subtitles + voiceover
   * in the currently selected target language immediately on any channel.
   */
  fun runDemoTest() {
    if (isReleased) return
    ensureTtsInitialized()
    val target = resolveEffectiveTargetLanguage()
    val (sampleSource, sampleSrcCode, fallbackTranslated) = if (target == TargetLanguage.ENGLISH) {
      Triple(
        "Xin chào! Tính năng dịch trực tiếp từ luồng video trên IPTV PRO đang hoạt động siêu nhanh.",
        "vi",
        "Hello! Live direct-stream translation on IPTV PRO is running super fast.",
      )
    } else {
      Triple(
        "Welcome to IPTV PRO! Live direct-stream translation is running super fast.",
        "en",
        "Chào mừng đến với IPTV PRO! Tính năng dịch trực tiếp từ luồng video đang chạy siêu nhanh.",
      )
    }

    scope.launch {
      val engine = currentSettings.engine
      _state.update {
        it.copy(
          isActive = true,
          originalText = sampleSource,
          statusMessage = "Đang kiểm tra ${engine.label} (${target.shortCode})...",
        )
      }

      val (translated, badge, statusMsg) = when (engine) {
        TranslationEngine.GEMINI_LIVE -> {
          val key = currentSettings.geminiApiKey.trim()
          if (key.isBlank()) {
            Triple(
              fallbackTranslated,
              "DEMO → ${target.shortCode}",
              "Chưa nhập Gemini API Key — vui lòng dán khóa AI để dùng Gemini Live",
            )
          } else {
            val aiRes = geminiLiveEngine.translateTextAndVerify(
              apiKey = key,
              text = sampleSource,
              targetLanguage = target,
              channelContext = currentChannelName,
            )
            aiRes.fold(
              onSuccess = { out ->
                Triple(out, "GEMINI → ${target.shortCode}", "Kết nối Gemini Live AI thành công!")
              },
              onFailure = { err ->
                Triple(
                  fallbackTranslated,
                  "ERR → ${target.shortCode}",
                  "Lỗi Gemini AI: ${err.localizedMessage ?: "Kiểm tra lại API Key"}",
                )
              },
            )
          }
        }

        TranslationEngine.GROQ_WHISPER -> {
          val key = currentSettings.groqApiKey.trim()
          if (key.isBlank()) {
            Triple(
              fallbackTranslated,
              "DEMO → ${target.shortCode}",
              "Chưa nhập Groq API Key — vui lòng dán khóa AI để dùng Groq Whisper",
            )
          } else {
            val aiRes = groqWhisperEngine.translateTextWithContext(
              apiKey = key,
              text = sampleSource,
              targetLanguage = target,
              channelName = currentChannelName,
              channelGroup = currentChannelGroup,
            )
            aiRes.fold(
              onSuccess = { out ->
                Triple(out, "GROQ → ${target.shortCode}", "Kết nối Groq Whisper + Llama AI thành công!")
              },
              onFailure = { err ->
                Triple(
                  fallbackTranslated,
                  "ERR → ${target.shortCode}",
                  "Lỗi Groq AI: ${err.localizedMessage ?: "Kiểm tra lại API Key"}",
                )
              },
            )
          }
        }

        TranslationEngine.STANDARD -> {
          val out = translator.translate(sampleSource, sourceLangCode = sampleSrcCode, targetLangCode = target.translateCode)
            .getOrNull()
            ?.translatedText
            ?.takeIf { it.isNotBlank() }
            ?: fallbackTranslated
          Triple(out, "${sampleSrcCode.uppercase()} → ${target.shortCode}", "Thử nghiệm dịch sang ${target.label} thành công")
        }
      }

      _state.update {
        it.copy(
          isActive = true,
          originalText = sampleSource,
          translatedText = translated,
          detectedSourceLabel = badge,
          statusMessage = statusMsg,
          updatedAtMs = System.currentTimeMillis(),
        )
      }
      scheduleAutoClearCaption(9000L)

      if (currentSettings.speakVietnameseVoice || !currentSettings.enabled) {
        // Wait briefly if TTS engine just booted
        var waited = 0
        while (!ttsReady && waited < 1200) {
          delay(100L)
          waited += 100
        }
        speakTranslatedText(translated, targetOverride = target, forceSpeak = true)
      }
    }
  }

  fun release() {
    isReleased = true
    stopAllTranslation(clearStatus = true)
    if (onlineTtsLazy.isInitialized()) {
      onlineTts.stop()
    }
    runCatching { tts?.stop() }
    runCatching { tts?.shutdown() }
    tts = null
    ttsReady = false
    localTtsSupported = false
    lastAppliedTtsLocale = null
  }

  private fun stopAllTranslation(clearStatus: Boolean) {
    translateJob?.cancel()
    partialJob?.cancel()
    incrementalTtsJob?.cancel()
    clearCaptionJob?.cancel()
    embeddedCueWatchdogJob?.cancel()
    pauseGraceJob?.cancel()
    spokenSegmentCursor = 0
    lastSpokenSegmentPrefix = ""
    mainHandler.post {
      stopRecognizerInternal()
    }
    stopTtsSpeakingOnly()
    _state.update {
      if (clearStatus) {
        LiveTranslationState(ttsReady = ttsReady)
      } else {
        it.copy(isActive = false, isSpeaking = false)
      }
    }
  }

  private fun startEmbeddedCueWatchdog() {
    embeddedCueWatchdogJob?.cancel()
    embeddedCueWatchdogJob = scope.launch {
      delay(10_000L)
      if (isActive &&
        currentSettings.enabled &&
        currentSettings.inputMode == TranslationInputMode.AUTO &&
        isPlaybackActive &&
        System.currentTimeMillis() - lastEmbeddedCueMs >= 9500L
      ) {
        mainHandler.post { startRecognizerIfNeeded() }
      }
    }
  }

  private fun ensureTtsInitialized() {
    if (tts != null) return
    tts = TextToSpeech(context.applicationContext) { status ->
      if (status == TextToSpeech.SUCCESS) {
        val engine = tts ?: return@TextToSpeech
        engine.setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build(),
        )
        engine.setSpeechRate(currentSettings.speechRate.coerceIn(0.75f, 1.8f))
        engine.setOnUtteranceProgressListener(
          object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
              ttsDuckReleaseJob?.cancel()
              isTtsSpeaking = true
              _state.update { it.copy(isSpeaking = true) }
              if (currentSettings.duckOriginalAudio) {
                mainHandler.post { onDuckAudio(true) }
              }
            }

            override fun onDone(utteranceId: String?) {
              onSingleSpeechUtteranceCompleted()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
              onSingleSpeechUtteranceCompleted()
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
              onSingleSpeechUtteranceCompleted()
            }
          },
        )
        ttsReady = true
        lastAppliedTtsLocale = null
        applyTtsLanguage(resolveEffectiveTargetLanguage())
        pumpNextSpeechFromQueue()
      } else {
        ttsReady = false
        localTtsSupported = false
        _state.update { it.copy(ttsReady = false) }
      }
    }
  }

  private fun applyTtsLanguage(target: TargetLanguage) {
    val engine = tts ?: return
    if (!ttsReady) return
    if (lastAppliedTtsLocale == target.ttsLocale && localTtsSupported) return

    val targetLocale = Locale.forLanguageTag(target.ttsLocale)
    val baseLang = target.translateCode.substringBefore('-')
    var langRes = engine.setLanguage(targetLocale)
    if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
      langRes = engine.setLanguage(Locale.forLanguageTag(baseLang))
    }
    val supported = langRes != TextToSpeech.LANG_MISSING_DATA && langRes != TextToSpeech.LANG_NOT_SUPPORTED
    localTtsSupported = supported
    lastAppliedTtsLocale = target.ttsLocale

    if (supported) {
      // Automatically pick the highest-quality local voice for clearer, less robotic dubbing
      runCatching {
        val bestVoice = engine.voices
          ?.filter { v ->
            v.locale?.language.equals(baseLang, ignoreCase = true) &&
              !v.isNetworkConnectionRequired
          }
          ?.maxByOrNull { v ->
            val countryMatch = if (v.locale?.country.equals(targetLocale.country, ignoreCase = true)) 100 else 0
            countryMatch + v.quality
          }
        if (bestVoice != null) {
          engine.voice = bestVoice
        }
      }
      _state.update { it.copy(ttsReady = true) }
    } else {
      // Android TV / Box missing offline voice pack -> seamlessly uses OnlineNeuralTtsPlayer!
      Log.d("TurboTranslate", "Local TTS missing ${target.ttsLocale} — enabling automatic Online Neural TTS fallback")
      _state.update { it.copy(ttsReady = true) }
    }
  }

  private fun onSingleSpeechUtteranceCompleted() {
    isTtsSpeaking = false
    val hasMore = synchronized(speechQueueLock) { pendingSpeechQueue.isNotEmpty() }
    if (hasMore && !isReleased && (currentSettings.enabled && currentSettings.speakVietnameseVoice)) {
      // Keep audio smoothly ducked and speak next queued sentence immediately (0ms gap, zero volume pumping!)
      pumpNextSpeechFromQueue()
      return
    }
    _state.update { it.copy(isSpeaking = false) }
    // Smooth 1.5s hold before restoring original channel volume so continuous commentary doesn't bounce volume
    ttsDuckReleaseJob?.cancel()
    ttsDuckReleaseJob = scope.launch {
      delay(1500L)
      if (isActive && !isTtsSpeaking) {
        mainHandler.post { onDuckAudio(false) }
      }
    }
  }

  private fun applyTtsRate(rate: Float) {
    runCatching { tts?.setSpeechRate(rate.coerceIn(0.75f, 1.8f)) }
  }

  private fun speakTranslatedText(
    text: String,
    targetOverride: TargetLanguage? = null,
    forceSpeak: Boolean = false,
  ) {
    if (!forceSpeak && (!currentSettings.enabled || !currentSettings.speakVietnameseVoice)) return
    val cleaned = text.trim()
    if (cleaned.isBlank()) return
    if (!forceSpeak && isDuplicateSpeechPhrase(lastSpokenText, cleaned)) return

    val target = targetOverride ?: resolveEffectiveTargetLanguage()
    ensureTtsInitialized()

    if (forceSpeak) {
      stopTtsSpeakingOnly()
      lastSpokenText = cleaned
      speakUtteranceNow(cleaned, target, effectiveRate = currentSettings.speechRate)
      return
    }

    // Bounded FIFO dubbing queue (max 2 queued sentences): NEVER chops the current sentence mid-word!
    val shouldStartNow = synchronized(speechQueueLock) {
      if (pendingSpeechQueue.size >= 2) {
        // Drop oldest queued item so dubbing stays fresh with live TV
        pendingSpeechQueue.removeFirst()
      }
      pendingSpeechQueue.addLast(cleaned to target)
      !isTtsSpeaking
    }
    if (shouldStartNow) {
      pumpNextSpeechFromQueue()
    }
  }

  private fun pumpNextSpeechFromQueue() {
    if (isReleased) return
    val (nextItem, backlogSize) = synchronized(speechQueueLock) {
      if (isTtsSpeaking || pendingSpeechQueue.isEmpty()) return
      val item = pendingSpeechQueue.removeFirst()
      isTtsSpeaking = true
      item to pendingSpeechQueue.size
    }
    val (text, target) = nextItem
    lastSpokenText = text
    // Smoothly speed up slightly (+0.14x) if another sentence is already waiting so dubbing never falls behind live TV
    val adaptiveRate = if (backlogSize > 0) {
      (currentSettings.speechRate + 0.14f).coerceIn(1.0f, 1.55f)
    } else {
      currentSettings.speechRate.coerceIn(0.75f, 1.6f)
    }
    speakUtteranceNow(text, target, effectiveRate = adaptiveRate)
  }

  private fun speakUtteranceNow(
    text: String,
    target: TargetLanguage,
    effectiveRate: Float,
  ) {
    val engine = tts
    if (engine != null && ttsReady) {
      applyTtsLanguage(target)
      if (localTtsSupported) {
        isTtsSpeaking = true
        applyTtsRate(effectiveRate)
        val params = Bundle().apply {
          putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        val utteranceId = "iptv_tr_${UUID.randomUUID()}"
        val res = engine.speak(text, TextToSpeech.QUEUE_ADD, params, utteranceId)
        if (res == TextToSpeech.SUCCESS) return
      }
    }

    // Automatic Online Neural TTS fallback (works on Android TV / TV Boxes with ZERO voice packs installed!)
    isTtsSpeaking = true
    onlineTts.speak(
      text = text,
      langCode = target.translateCode,
      speechRate = effectiveRate,
      onStart = {
        ttsDuckReleaseJob?.cancel()
        _state.update { it.copy(isSpeaking = true) }
        if (currentSettings.duckOriginalAudio) {
          mainHandler.post { onDuckAudio(true) }
        }
      },
      onDone = {
        onSingleSpeechUtteranceCompleted()
      },
    )
  }

  private fun stopTtsSpeakingOnly() {
    ttsDuckReleaseJob?.cancel()
    synchronized(speechQueueLock) { pendingSpeechQueue.clear() }
    isTtsSpeaking = false
    runCatching { tts?.stop() }
    if (onlineTtsLazy.isInitialized()) {
      onlineTts.stop()
    }
    mainHandler.post { onDuckAudio(false) }
    _state.update { it.copy(isSpeaking = false) }
  }

  private fun startRecognizerIfNeeded() {
    if (isReleased || !currentSettings.enabled || !isPlaybackActive) return
    if (currentSettings.inputMode == TranslationInputMode.SUBTITLE_ONLY) return
    if (isListening) return

    // In AUTO mode, if embedded subtitles were just received, stay yielded to subtitles
    if (currentSettings.inputMode == TranslationInputMode.AUTO &&
      System.currentTimeMillis() - lastEmbeddedCueMs < 8000L
    ) {
      return
    }

    // Route to Option A (Gemini Live AI) or Option B (Groq Whisper + Llama AI) — works on ALL Android 7–16 without mic permission!
    when (currentSettings.engine) {
      TranslationEngine.GEMINI_LIVE -> {
        startGeminiLiveEngine()
        return
      }

      TranslationEngine.GROQ_WHISPER -> {
        startGroqWhisperEngine()
        return
      }

      TranslationEngine.STANDARD -> Unit
    }

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
      _state.update {
        it.copy(
          isActive = true,
          needsMicPermission = false,
          statusMessage = "Chế độ Tiêu chuẩn cần Android 13+ (hoặc bật Gemini Live / Groq AI để chạy trên mọi Android)",
        )
      }
      return
    }

    if (!SpeechRecognizer.isRecognitionAvailable(context)) {
      _state.update {
        it.copy(
          statusMessage = "Thiết bị chưa cài dịch vụ nhận dạng giọng nói Google — chỉ dịch được phụ đề có sẵn",
        )
      }
      return
    }

    // Android 13+ OS still checks RECORD_AUDIO permission at the RecognitionService IPC boundary
    // even though ZERO microphone hardware is opened (audio is piped strictly from ExoPlayer PCM!)
    val hasAudioApiPerm = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED
    if (!hasAudioApiPerm) {
      _state.update {
        it.copy(
          isActive = true,
          needsMicPermission = true,
          statusMessage = "Cần cấp quyền âm thanh Android để đọc trực tiếp luồng tiếng video (không thu qua Micro)",
        )
      }
      return
    }

    startDirectPipeRecognizer()
  }

  private fun isCurrentChannelVietnamese(): Boolean {
    return isVietnameseChannel(
      channelName = currentChannelName,
      channelGroup = currentChannelGroup,
      playlistId = currentPlaylistId,
    )
  }

  private fun resolveEffectiveTargetLanguage(): TargetLanguage {
    return resolveAutoTargetLanguage(
      selectedTarget = currentSettings.targetLanguage,
      channelName = currentChannelName,
      channelGroup = currentChannelGroup,
      playlistId = currentPlaylistId,
    )
  }

  private fun resolveEffectiveSpeechLocale(): String {
    return resolveAutoSpeechLocale(
      selectedSource = currentSettings.sourceLanguage,
      channelName = currentChannelName,
      channelGroup = currentChannelGroup,
      playlistId = currentPlaylistId,
    )
  }

  private fun resolveEffectiveTranslateSourceCode(): String {
    val src = currentSettings.sourceLanguage
    if (src != SourceLanguage.AUTO) return src.translateCode
    return if (isCurrentChannelVietnamese()) "vi" else "auto"
  }

  private fun startDirectPipeRecognizer(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false

    // IMPORTANT: createFreshRecognizer() MUST run BEFORE startCaptureAndOpenReadPipe(),
    // because createFreshRecognizer() tears down any previous recognizer & pipe first!
    val recognizer = createFreshRecognizer() ?: return false

    val readFd = audioTapProcessor.startCaptureAndOpenReadPipe() ?: run {
      stopRecognizerInternal()
      return false
    }
    activeReadPipeFd = readFd
    directPipeReadyConfirmed = false
    receivedAnySttEventInSession = false

    val speechLocale = resolveEffectiveSpeechLocale()
    val effTarget = resolveEffectiveTargetLanguage()
    val isForeignAuto = currentSettings.sourceLanguage == SourceLanguage.AUTO && !isCurrentChannelVietnamese()
    val enableAutoLangSwitch = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
      isForeignAuto &&
      useAutoLangSwitch
    lastStartUsedAutoLangSwitch = enableAutoLangSwitch

    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
      putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
      putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechLocale)
      putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, speechLocale)
      putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
      putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
      putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readFd)
      putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, StreamPcmAudioTapProcessor.TARGET_CHANNEL_COUNT)
      putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
      putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, StreamPcmAudioTapProcessor.TARGET_SAMPLE_RATE)
      if (useSegmentedDirectPipe) {
        putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
      }
      // On Android 14+, automatically detect & switch foreign spoken languages on the fly!
      if (enableAutoLangSwitch) {
        putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
        putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_QUICK_RESPONSE)
        putStringArrayListExtra(
          RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES,
          arrayListOf(
            "en-US", "es-ES", "fr-FR", "de-DE", "it-IT", "pt-PT",
            "zh-CN", "ko-KR", "ja-JP", "ar-SA", "ru-RU",
          ),
        )
      }
    }

    Log.d(
      "TurboTranslate",
      "Starting DIRECT_PIPE STT locale=$speechLocale target=${effTarget.shortCode} autoLangSwitch=$enableAutoLangSwitch segmented=$useSegmentedDirectPipe channel=$currentChannelName",
    )

    return runCatching {
      isListening = true
      recognizer.startListening(intent)
      startDirectPipeStartupWatchdog()
      val srcBadge = speechLocale.substringBefore('-').uppercase()
      _state.update {
        it.copy(
          isActive = true,
          needsMicPermission = false,
          statusMessage = "Đang dịch trực tiếp luồng video ($srcBadge → ${effTarget.shortCode}) • Không dùng Micro",
        )
      }
      true
    }.getOrElse { err ->
      Log.e("TurboTranslate", "Direct pipe startListening failed", err)
      stopRecognizerInternal()
      false
    }
  }

  /**
   * Checks whether RecognitionService accepted EXTRA_AUDIO_SOURCE via onReadyForSpeech.
   * NEVER falls back to physical Microphone!
   */
  private fun startDirectPipeStartupWatchdog() {
    directPipeWatchdogJob?.cancel()
    directPipeWatchdogJob = scope.launch {
      delay(5_000L)
      if (isActive && isListening && !directPipeReadyConfirmed) {
        Log.w(
          "TurboTranslate",
          "Direct pipe startup watchdog: onReadyForSpeech did not fire in 5s (autoSwitch=$useAutoLangSwitch segmented=$useSegmentedDirectPipe)",
        )
        if (lastStartUsedAutoLangSwitch && useAutoLangSwitch) {
          useAutoLangSwitch = false
          mainHandler.post {
            stopRecognizerInternal()
            startRecognizerIfNeeded()
          }
        } else if (useSegmentedDirectPipe) {
          useSegmentedDirectPipe = false
          mainHandler.post {
            stopRecognizerInternal()
            startRecognizerIfNeeded()
          }
        } else {
          mainHandler.post {
            stopRecognizerInternal()
            _state.update {
              it.copy(statusMessage = "Dịch vụ giọng nói trên máy chưa phản hồi luồng tiếng video — đang thử lại...")
            }
            scheduleRestartRecognizer(2500L)
          }
        }
      }
    }
  }

  private fun createFreshRecognizer(): SpeechRecognizer? {
    stopRecognizerInternal()
    val sr = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull() ?: return null
    sr.setRecognitionListener(recognitionListener)
    speechRecognizer = sr
    return sr
  }

  private fun startGeminiLiveEngine() {
    stopRecognizerInternal()
    val apiKey = currentSettings.geminiApiKey.trim()
    if (apiKey.isBlank()) {
      _state.update {
        it.copy(
          isActive = true,
          needsMicPermission = false,
          statusMessage = "Chưa nhập Gemini API Key — dán khóa trong Cài đặt Dịch hoặc chọn Tiêu chuẩn (Miễn phí)",
        )
      }
      return
    }
    val effTarget = resolveEffectiveTargetLanguage()
    val sourceHint = if (currentSettings.sourceLanguage != SourceLanguage.AUTO) {
      currentSettings.sourceLanguage.label
    } else if (isCurrentChannelVietnamese()) {
      "Vietnamese"
    } else {
      "Auto-detect foreign language"
    }
    isListening = true
    geminiLiveEngine.start(
      GeminiLiveTranslationEngine.SessionConfig(
        apiKey = apiKey,
        channelName = currentChannelName,
        channelGroup = currentChannelGroup,
        sourceHint = sourceHint,
        targetLanguage = effTarget,
        playNativeAudio = currentSettings.speakVietnameseVoice && currentSettings.geminiNativeVoice,
        showSubtitles = currentSettings.showTranslatedSubtitles,
      ),
    )
    audioTapProcessor.startRawPcmCapture { chunk ->
      geminiLiveEngine.feedPcm16kMono(chunk)
    }
  }

  private fun startGroqWhisperEngine() {
    stopRecognizerInternal()
    val apiKey = currentSettings.groqApiKey.trim()
    if (apiKey.isBlank()) {
      _state.update {
        it.copy(
          isActive = true,
          needsMicPermission = false,
          statusMessage = "Chưa nhập Groq API Key — dán khóa trong Cài đặt Dịch hoặc chọn Tiêu chuẩn (Miễn phí)",
        )
      }
      return
    }
    val effTarget = resolveEffectiveTargetLanguage()
    val explicitSrc = when {
      currentSettings.sourceLanguage != SourceLanguage.AUTO ->
        currentSettings.sourceLanguage.translateCode.substringBefore('-')
      isCurrentChannelVietnamese() -> "vi"
      else -> null // Let Whisper Large V3 Turbo auto-detect any foreign language
    }
    isListening = true
    groqWhisperEngine.start(
      GroqWhisperTranslationEngine.SessionConfig(
        apiKey = apiKey,
        channelName = currentChannelName,
        channelGroup = currentChannelGroup,
        explicitSourceLangCode = explicitSrc,
        targetLanguage = effTarget,
      ),
    )
    audioTapProcessor.startRawPcmCapture { chunk ->
      groqWhisperEngine.feedPcm16kMono(chunk)
    }
  }

  private fun stopRecognizerInternal() {
    directPipeWatchdogJob?.cancel()
    directPipeWatchdogJob = null
    pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
    pendingRestartRunnable = null
    isListening = false
    if (geminiLiveLazy.isInitialized()) {
      geminiLiveEngine.stop()
    }
    if (groqWhisperLazy.isInitialized()) {
      groqWhisperEngine.stop()
    }
    audioTapProcessor.stopCapture()
    val fdToClose = activeReadPipeFd
    activeReadPipeFd = null
    runCatching { speechRecognizer?.cancel() }
    runCatching { speechRecognizer?.destroy() }
    speechRecognizer = null
    // Delay closing readFd slightly so any queued SpeechRecognizerImpl.handleStartListening()
    // Binder parceling drains cleanly after cancel()/destroy() without Bad file descriptor.
    if (fdToClose != null) {
      mainHandler.postDelayed({ runCatching { fdToClose.close() } }, 180L)
    }
  }

  private fun scheduleRestartRecognizer(delayMs: Long) {
    pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
    val r = Runnable {
      pendingRestartRunnable = null
      if (!isReleased && currentSettings.enabled && isPlaybackActive) {
        startRecognizerIfNeeded()
      }
    }
    pendingRestartRunnable = r
    mainHandler.postDelayed(r, delayMs)
  }

  private val recognitionListener = object : RecognitionListener {
    override fun onReadyForSpeech(params: Bundle?) {
      directPipeReadyConfirmed = true
      directPipeWatchdogJob?.cancel()
      Log.d("TurboTranslate", "STT onReadyForSpeech (DIRECT_VIDEO_PIPE)")
    }

    override fun onBeginningOfSpeech() {
      Log.d("TurboTranslate", "STT onBeginningOfSpeech")
    }

    override fun onRmsChanged(rmsdB: Float) = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEndOfSpeech() {
      Log.d("TurboTranslate", "STT onEndOfSpeech")
    }

    override fun onEvent(eventType: Int, params: Bundle?) = Unit

    override fun onPartialResults(partialResults: Bundle?) {
      val text = partialResults
        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        ?.firstOrNull()
        ?.trim()
        .orEmpty()
      if (text.length >= 3) {
        Log.d("TurboTranslate", "STT partial: $text")
        receivedAnySttEventInSession = true
        directPipeErrorCount = 0
        handlePartialPhrase(text)
      }
    }

    override fun onSegmentResults(segmentResults: Bundle) {
      val text = segmentResults
        .getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        ?.firstOrNull()
        ?.trim()
        .orEmpty()
      if (text.isNotBlank()) {
        Log.d("TurboTranslate", "STT segment: $text")
        receivedAnySttEventInSession = true
        directPipeErrorCount = 0
        handleFinalPhrase(text)
      }
    }

    override fun onLanguageDetection(results: Bundle) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val detected = results.getString(SpeechRecognizer.DETECTED_LANGUAGE).orEmpty()
        if (detected.isNotBlank()) {
          Log.d("TurboTranslate", "STT onLanguageDetection: $detected")
        }
      }
    }

    override fun onEndOfSegmentedSession() {
      Log.d("TurboTranslate", "STT onEndOfSegmentedSession")
      isListening = false
      stopRecognizerInternal()
      if (!isReleased && currentSettings.enabled && isPlaybackActive) {
        scheduleRestartRecognizer(200L)
      }
    }

    override fun onResults(results: Bundle?) {
      val text = results
        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        ?.firstOrNull()
        ?.trim()
        .orEmpty()
      Log.d("TurboTranslate", "STT final: $text")
      isListening = false
      stopRecognizerInternal()
      if (text.isNotBlank()) {
        receivedAnySttEventInSession = true
        directPipeErrorCount = 0
        handleFinalPhrase(text)
      }
      if (!isReleased && currentSettings.enabled && isPlaybackActive) {
        scheduleRestartRecognizer(200L)
      }
    }

    override fun onError(error: Int) {
      Log.w(
        "TurboTranslate",
        "STT onError code=$error segmented=$useSegmentedDirectPipe autoSwitch=$lastStartUsedAutoLangSwitch readyConfirmed=$directPipeReadyConfirmed tappedBytes=${audioTapProcessor.totalTappedBytes()}",
      )
      isListening = false
      stopRecognizerInternal()
      if (isReleased || !currentSettings.enabled || !isPlaybackActive) return

      when (error) {
        SpeechRecognizer.ERROR_NO_MATCH,
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
        -> {
          scheduleRestartRecognizer(250L)
        }

        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
          _state.update {
            it.copy(
              needsMicPermission = true,
              statusMessage = "Cần cấp quyền âm thanh Android để dịch trực tiếp luồng tiếng video (không thu Micro)",
            )
          }
        }

        SpeechRecognizer.ERROR_AUDIO,
        SpeechRecognizer.ERROR_CLIENT,
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
        -> {
          if (directPipeReadyConfirmed) {
            scheduleRestartRecognizer(350L)
          } else if (lastStartUsedAutoLangSwitch && useAutoLangSwitch) {
            useAutoLangSwitch = false
            scheduleRestartRecognizer(200L)
          } else if (useSegmentedDirectPipe) {
            useSegmentedDirectPipe = false
            scheduleRestartRecognizer(250L)
          } else {
            directPipeErrorCount += 1
            val backoff = (directPipeErrorCount * 1000L).coerceAtMost(3500L)
            scheduleRestartRecognizer(backoff)
          }
        }

        SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> {
          scheduleRestartRecognizer(500L)
        }

        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
        SpeechRecognizer.ERROR_SERVER,
        -> {
          _state.update { it.copy(statusMessage = "Kết nối nhận dạng giọng nói gián đoạn — đang thử lại...") }
          scheduleRestartRecognizer(2000L)
        }

        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
        -> {
          if (lastStartUsedAutoLangSwitch && useAutoLangSwitch) {
            useAutoLangSwitch = false
            scheduleRestartRecognizer(200L)
          } else {
            _state.update {
              it.copy(statusMessage = "Chưa hỗ trợ nhận dạng ngôn ngữ ${currentSettings.sourceLanguage.label} trên máy này")
            }
          }
        }

        else -> {
          scheduleRestartRecognizer(1200L)
        }
      }
    }
  }

  private fun handlePartialPhrase(rawText: String) {
    if (!currentSettings.showTranslatedSubtitles && !currentSettings.speakVietnameseVoice) return
    val cleaned = LiveTranslatorService.sanitizeCaptionText(rawText)
    if (cleaned.length < 2) return

    // Reset cursor if STT started a brand new utterance whose prefix diverged
    if (spokenSegmentCursor > 0 && (cleaned.length < spokenSegmentCursor || !cleaned.startsWith(lastSpokenSegmentPrefix))) {
      spokenSegmentCursor = 0
      lastSpokenSegmentPrefix = ""
    }

    // 1. ZERO-DELAY Conflated Subtitle Translation:
    //    Fires IMMEDIATELY if idle (0ms wait!); if an HTTP call (~90ms) is in flight,
    //    queues the newest caption slice so it runs the millisecond the current call completes!
    if (currentSettings.showTranslatedSubtitles) {
      val captionSlice = tailWindowForCaption(cleaned, maxWords = 14)
      if (captionSlice.isNotBlank() && captionSlice != lastTranslatedPartialInput) {
        if (!partialTranslateInFlight) {
          launchPartialTranslation(captionSlice)
        } else {
          pendingPartialCaption = captionSlice
        }
      }
    }

    // 2. Stable Clause-Committed Voiceover during long non-stop TV monologues:
    //    Waits until 14+ unspoken words accumulate and commits ONLY the stable earlier words
    //    (leaving the trailing 4 unstable words for STT to finish revising) so voiceover NEVER
    //    chops, stutters, or repeats half-revised phrases!
    if (currentSettings.speakVietnameseVoice) {
      val unspoken = cleaned.substring(spokenSegmentCursor.coerceAtMost(cleaned.length)).trim()
      val unspokenWords = unspoken.split(Regex("\\s+")).filter { it.isNotBlank() }
      if (unspokenWords.size >= 14) {
        val stableChunk = unspokenWords.dropLast(4).joinToString(" ").trim()
        val cutPos = cleaned.indexOf(stableChunk, startIndex = spokenSegmentCursor.coerceAtMost(cleaned.length))
        if (stableChunk.length >= 12 && cutPos >= 0) {
          spokenSegmentCursor = cutPos + stableChunk.length
          lastSpokenSegmentPrefix = cleaned.take(24)
          incrementalTtsJob?.cancel()
          incrementalTtsJob = scope.launch {
            val target = resolveEffectiveTargetLanguage()
            val srcCode = resolveEffectiveTranslateSourceCode()
            val res = translator.translate(
              text = stableChunk,
              sourceLangCode = srcCode,
              targetLangCode = target.translateCode,
            ).getOrNull() ?: return@launch
            val translatedOut = res.translatedText.trim()
            if (translatedOut.isBlank()) return@launch
            val targetBase = target.translateCode.substringBefore('-')
            val alreadyInTarget = res.detectedSourceLang.equals(targetBase, ignoreCase = true) &&
              translatedOut.equals(stableChunk, ignoreCase = true)
            if (!alreadyInTarget) {
              speakTranslatedText(translatedOut, targetOverride = target)
            }
          }
        }
      }
    }
  }

  private fun launchPartialTranslation(captionSlice: String) {
    partialTranslateInFlight = true
    lastTranslatedPartialInput = captionSlice
    partialJob = scope.launch {
      try {
        val target = resolveEffectiveTargetLanguage()
        val srcCode = resolveEffectiveTranslateSourceCode()
        val res = translator.translate(
          text = captionSlice,
          sourceLangCode = srcCode,
          targetLangCode = target.translateCode,
        )
        val translated = res.getOrNull()?.translatedText.orEmpty()
        if (translated.isNotBlank()) {
          val detectedCode = res.getOrNull()?.detectedSourceLang.orEmpty().uppercase()
          _state.update {
            it.copy(
              originalText = captionSlice,
              translatedText = translated,
              detectedSourceLabel = buildLangPairBadge(detectedCode, target),
              updatedAtMs = System.currentTimeMillis(),
            )
          }
          scheduleAutoClearCaption(5500L)
        }
      } finally {
        partialTranslateInFlight = false
        val nextPending = pendingPartialCaption
        pendingPartialCaption = null
        if (!nextPending.isNullOrBlank() &&
          nextPending != lastTranslatedPartialInput &&
          currentSettings.enabled &&
          currentSettings.showTranslatedSubtitles &&
          !isReleased
        ) {
          launchPartialTranslation(nextPending)
        }
      }
    }
  }

  private fun handleFinalPhrase(rawText: String) {
    val cleaned = LiveTranslatorService.sanitizeCaptionText(rawText)
    val prevCursor = spokenSegmentCursor
    val prevPrefix = lastSpokenSegmentPrefix
    spokenSegmentCursor = 0
    lastSpokenSegmentPrefix = ""
    pendingPartialCaption = null
    if (cleaned.isBlank()) return

    val now = System.currentTimeMillis()
    if (cleaned.equals(lastFinalPhrase, ignoreCase = true) && now - lastFinalTimeMs < 2500L) {
      return
    }
    lastFinalPhrase = cleaned
    lastFinalTimeMs = now

    val captionSlice = tailWindowForCaption(cleaned, maxWords = 15)
    val unspokenTail = if (prevCursor > 0 && cleaned.length > prevCursor && cleaned.startsWith(prevPrefix)) {
      cleaned.substring(prevCursor).trim()
    } else {
      captionSlice
    }
    translateAndPresent(
      cleanedText = captionSlice,
      isFinal = true,
      speechTextOverride = unspokenTail.takeIf { it.length >= 3 },
    )
  }

  private fun translateAndPresent(
    cleanedText: String,
    isFinal: Boolean,
    speechTextOverride: String? = null,
  ) {
    translateJob?.cancel()
    translateJob = scope.launch {
      val target = resolveEffectiveTargetLanguage()
      val srcCode = resolveEffectiveTranslateSourceCode()
      val aiTextOverride: TranslationResult? = when {
        currentSettings.engine == TranslationEngine.GROQ_WHISPER && currentSettings.groqApiKey.isNotBlank() -> {
          groqWhisperEngine.translateTextWithContext(
            apiKey = currentSettings.groqApiKey,
            text = cleanedText,
            targetLanguage = target,
            channelName = currentChannelName,
            channelGroup = currentChannelGroup,
          ).getOrNull()?.let { TranslationResult(it, "GROQ") }
        }

        currentSettings.engine == TranslationEngine.GEMINI_LIVE && currentSettings.geminiApiKey.isNotBlank() -> {
          geminiLiveEngine.translateTextAndVerify(
            apiKey = currentSettings.geminiApiKey,
            text = cleanedText,
            targetLanguage = target,
            channelContext = currentChannelName,
          ).getOrNull()?.let { TranslationResult(it, "GEMINI") }
        }

        else -> null
      }
      val result = aiTextOverride?.let { Result.success(it) } ?: translator.translate(
        text = cleanedText,
        sourceLangCode = srcCode,
        targetLangCode = target.translateCode,
      )
      result.onSuccess { res ->
        val translatedOut = res.translatedText.trim()
        if (translatedOut.isBlank()) return@onSuccess
        val detectedBadge = buildLangPairBadge(res.detectedSourceLang.uppercase(), target)
        if (currentSettings.showTranslatedSubtitles) {
          _state.update {
            it.copy(
              isActive = true,
              originalText = cleanedText,
              translatedText = translatedOut,
              detectedSourceLabel = detectedBadge,
              updatedAtMs = System.currentTimeMillis(),
            )
          }
          scheduleAutoClearCaption(6000L)
        }

        if (isFinal && currentSettings.speakVietnameseVoice) {
          val textForSpeech = if (!speechTextOverride.isNullOrBlank() && speechTextOverride != cleanedText) {
            translator.translate(
              text = speechTextOverride,
              sourceLangCode = srcCode,
              targetLangCode = target.translateCode,
            ).getOrNull()?.translatedText?.trim().orEmpty()
          } else {
            translatedOut
          }
          val targetBase = target.translateCode.substringBefore('-')
          val alreadyInTargetLang = res.detectedSourceLang.equals(targetBase, ignoreCase = true) &&
            translatedOut.equals(cleanedText, ignoreCase = true)
          if (!alreadyInTargetLang && textForSpeech.isNotBlank()) {
            speakTranslatedText(textForSpeech, targetOverride = target)
          }
        }
      }.onFailure {
        _state.update {
          it.copy(statusMessage = "Không kết nối được máy chủ dịch — kiểm tra mạng")
        }
      }
    }
  }

  private fun buildLangPairBadge(detectedCode: String, target: TargetLanguage): String {
    val src = detectedCode.takeIf { it.isNotBlank() && it != "AUTO" }
      ?: resolveEffectiveSpeechLocale().substringBefore('-').uppercase()
    return "$src → ${target.shortCode}"
  }

  private fun scheduleAutoClearCaption(timeoutMs: Long) {
    clearCaptionJob?.cancel()
    clearCaptionJob = scope.launch {
      delay(timeoutMs)
      if (isActive) {
        _state.update { it.copy(originalText = "", translatedText = "") }
      }
    }
  }

  companion object {
    private val vietnameseChannelGroups = setOf(
      "Bóng Đá Việt Nam", "VTV", "HTV & HTVC", "ON / VTVcab", "SCTV", "K+", "Trung ương", "Địa phương", "Hải ngoại & Khác",
    )

    private val explicitForeignInVnBucketRegex = Regex(
      """\b(afn|asian food|hbo|cinemax|axn|warner|discovery|cartoon network|disney|bbc|cnn|nhk|fox|espn|bein|fifa|mutv|eurosport|dazn|red bull|pluto|canal\+|real madrid|trt spor)\b""",
      RegexOption.IGNORE_CASE,
    )

    private val vietnameseNameRegex = Regex(
      """\b(vtv\d?|htv\d?|htvc|sctv\d?|vtvcab|thvl\d?|vtc\d?|qpvn|antv|an ninh tv|quoc hoi|hanoi|vinh long|on sports|on phim|on football|vov|vietnam today|k\+)\b""",
      RegexOption.IGNORE_CASE,
    )

    fun isVietnameseChannel(
      channelName: String,
      channelGroup: String = "",
      playlistId: String = "",
    ): Boolean {
      val trimmed = channelName.trim()
      if (trimmed.isEmpty()) return false
      if (explicitForeignInVnBucketRegex.containsMatchIn(trimmed)) return false
      if (vietnameseNameRegex.containsMatchIn(trimmed)) return true
      if (LiveTranslatorService.looksVietnamese(trimmed)) return true
      if (channelGroup in vietnameseChannelGroups) return true
      if (playlistId == IptvRepository.BUNDLED_DEFAULT_PLAYLIST_ID && !channelGroup.equals("Quốc tế VN", ignoreCase = true)) {
        return true
      }
      val classified = M3uParser.classifyBroadcaster(trimmed)
      return classified != null && classified in vietnameseChannelGroups
    }

    fun resolveAutoTargetLanguage(
      selectedTarget: TargetLanguage,
      channelName: String,
      channelGroup: String = "",
      playlistId: String = "",
    ): TargetLanguage {
      if (selectedTarget != TargetLanguage.AUTO) return selectedTarget
      return if (isVietnameseChannel(channelName, channelGroup, playlistId)) {
        TargetLanguage.ENGLISH
      } else {
        TargetLanguage.VIETNAMESE
      }
    }

    fun resolveAutoSpeechLocale(
      selectedSource: SourceLanguage,
      channelName: String,
      channelGroup: String = "",
      playlistId: String = "",
    ): String {
      if (selectedSource != SourceLanguage.AUTO) return selectedSource.speechLocale
      if (isVietnameseChannel(channelName, channelGroup, playlistId)) return "vi-VN"

      val nameLower = channelName.lowercase(Locale.ROOT)
      return when {
        Regex("\\b(cctv|cgtn|tvb|phoenix|china|hong kong)\\b").containsMatchIn(nameLower) -> "zh-CN"
        Regex("\\b(kbs|sbs|mbc|arirang|korea|ytn)\\b").containsMatchIn(nameLower) -> "ko-KR"
        Regex("\\b(nhk|japan|tokyo|fuji)\\b").containsMatchIn(nameLower) -> "ja-JP"
        Regex("\\b(thai|ch3|ch7|mcot|tpbs)\\b").containsMatchIn(nameLower) -> "th-TH"
        Regex("\\b(france|tv5|arte|bfm|french|canal\\+)\\b").containsMatchIn(nameLower) -> "fr-FR"
        Regex("\\b(deutsch|german|zdf|dw |dazn.*germany)\\b").containsMatchIn(nameLower) -> "de-DE"
        Regex("\\b(espa[nñ]ol|spain|real madrid tv(?!.*english)|hispanic|argentina|mexico|colombia|gol)\\b").containsMatchIn(nameLower) -> "es-ES"
        Regex("\\b(italy|italia|rai )\\b").containsMatchIn(nameLower) -> "it-IT"
        Regex("\\b(portugal|portuguese|brazil|brasil)\\b").containsMatchIn(nameLower) -> "pt-PT"
        Regex("\\b(trt spor|a spor|turk|turkey)\\b").containsMatchIn(nameLower) -> "tr-TR"
        Regex("\\b(al jazeera|al kass|dubai sports|abu dhabi|sharjah|iraqia|ksa sports|arab)\\b").containsMatchIn(nameLower) -> "ar-SA"
        Regex("\\b(rt |russia|rossiya|ntv)\\b").containsMatchIn(nameLower) -> "ru-RU"
        else -> "en-US"
      }
    }

    internal fun tailWindowForCaption(text: String, maxWords: Int = 14): String {
      val trimmed = text.trim()
      if (trimmed.isEmpty()) return ""
      val words = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
      return when {
        words.size > maxWords -> "…" + words.takeLast(maxWords).joinToString(" ")
        words.size <= 2 && trimmed.length > 42 -> "…" + trimmed.takeLast(42)
        else -> trimmed
      }
    }

    internal fun isDuplicateSpeechPhrase(lastSpoken: String, candidate: String): Boolean {
      if (lastSpoken.isBlank() || candidate.isBlank()) return false
      val a = lastSpoken.trim().lowercase().replace(Regex("[^\\p{L}\\p{N}\\s]"), "")
      val b = candidate.trim().lowercase().replace(Regex("[^\\p{L}\\p{N}\\s]"), "")
      if (a.isBlank() || b.isBlank()) return false
      return a == b || (b.length >= 12 && a.endsWith(b))
    }
  }
}
