package com.turboiptv.app.model

import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Serializable
enum class ChannelHealth {
  UNKNOWN,
  ONLINE,
  OFFLINE,
}

@Serializable
data class Channel(
  val id: String,
  val name: String,
  val streamUrl: String,
  val group: String = "Trực tiếp",
  val headerSubtitle: String = "Trực tiếp",
  val resolutionBadge: String = "1080p",
  val isLive: Boolean = true,
  val isFavorite: Boolean = false,
  val logoUrl: String? = null,
  val logoCode: String = "TV",
  val userAgent: String? = null,
  val referer: String? = null,
  val origin: String? = null,
  val tvgId: String? = null,
  val playlistId: String = "manual",
  val lastWatchedAt: Long = 0L,
  val healthStatus: ChannelHealth = ChannelHealth.UNKNOWN,
)

@Serializable
data class PlaylistSource(
  val id: String,
  val name: String,
  val url: String? = null,
  val epgUrl: String? = null,
  val channelCount: Int = 0,
  val updatedAt: Long = System.currentTimeMillis(),
)

data class EpgProgram(
  val channelId: String,
  val title: String,
  val description: String = "",
  val startTimeMs: Long,
  val endTimeMs: Long,
) {
  fun isActiveAt(nowMs: Long): Boolean = nowMs in startTimeMs until endTimeMs

  fun progressAt(nowMs: Long): Float {
    val span = (endTimeMs - startTimeMs).coerceAtLeast(1L)
    return ((nowMs - startTimeMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
  }

  fun timeRangeText(): String {
    val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    return "${fmt.format(Date(startTimeMs))} - ${fmt.format(Date(endTimeMs))}"
  }
}

data class ChannelEpgStatus(
  val current: EpgProgram? = null,
  val next: EpgProgram? = null,
)

@Serializable
enum class TurboMode(
  val title: String,
  val subtitle: String,
  val minBufferMs: Int,
  val maxBufferMs: Int,
  val playbackBufferMs: Int,
  val rebufferMs: Int,
) {
  ULTRA_FAST(
    title = "Siêu tốc",
    subtitle = "Độ trễ thấp",
    minBufferMs = 2000,
    maxBufferMs = 6000,
    playbackBufferMs = 500,
    rebufferMs = 1000,
  ),
  BALANCED(
    title = "Cân bằng",
    subtitle = "Mặc định",
    minBufferMs = 6000,
    maxBufferMs = 18000,
    playbackBufferMs = 1500,
    rebufferMs = 2500,
  ),
  ANTI_STUTTER(
    title = "Chống giật",
    subtitle = "Mạng yếu",
    minBufferMs = 15000,
    maxBufferMs = 45000,
    playbackBufferMs = 3500,
    rebufferMs = 6000,
  ),
}

@Serializable
enum class AbrLimit(
  val label: String,
  val maxHeight: Int,
) {
  UNLIMITED("Không giới hạn", Int.MAX_VALUE),
  P1080("1080p (Full HD)", 1080),
  P720("720p (HD)", 720),
  P480("480p (SD)", 480),
}

@Serializable
enum class VideoAspectRatio(
  val label: String,
) {
  FIT("Vừa khung"),
  ZOOM("Lấp đầy"),
  FILL("Kéo giãn"),
  RATIO_16_9("16:9"),
  RATIO_4_3("4:3"),
}

@Serializable
enum class SourceLanguage(
  val label: String,
  val shortCode: String,
  val translateCode: String,
  val speechLocale: String,
) {
  AUTO("Tự động (Auto)", "AUTO", "auto", "vi-VN"),
  VIETNAMESE("Tiếng Việt", "VI", "vi", "vi-VN"),
  ENGLISH("Tiếng Anh", "EN", "en", "en-US"),
  CHINESE("Tiếng Trung", "ZH", "zh-CN", "zh-CN"),
  KOREAN("Tiếng Hàn", "KO", "ko", "ko-KR"),
  JAPANESE("Tiếng Nhật", "JA", "ja", "ja-JP"),
  THAI("Tiếng Thái", "TH", "th", "th-TH"),
  LAO("Tiếng Lào", "LO", "lo", "lo-LA"),
  FRENCH("Tiếng Pháp", "FR", "fr", "fr-FR"),
  GERMAN("Tiếng Đức", "DE", "de", "de-DE"),
  SPANISH("Tiếng Tây Ban Nha", "ES", "es", "es-ES"),
  ITALIAN("Tiếng Ý", "IT", "it", "it-IT"),
  PORTUGUESE("Tiếng Bồ Đào Nha", "PT", "pt", "pt-PT"),
  TURKISH("Tiếng Thổ Nhĩ Kỳ", "TR", "tr", "tr-TR"),
  ARABIC("Tiếng Ả Rập", "AR", "ar", "ar-SA"),
  RUSSIAN("Tiếng Nga", "RU", "ru", "ru-RU"),
}

@Serializable
enum class TargetLanguage(
  val label: String,
  val shortCode: String,
  val translateCode: String,
  val ttsLocale: String,
) {
  AUTO("Tự động (VN→Anh / Ngoại→Việt)", "AUTO", "auto", "vi-VN"),
  VIETNAMESE("Tiếng Việt", "VI", "vi", "vi-VN"),
  ENGLISH("Tiếng Anh", "EN", "en", "en-US"),
  CHINESE("Tiếng Trung", "ZH", "zh-CN", "zh-CN"),
  KOREAN("Tiếng Hàn", "KO", "ko", "ko-KR"),
  JAPANESE("Tiếng Nhật", "JA", "ja", "ja-JP"),
  THAI("Tiếng Thái", "TH", "th", "th-TH"),
  FRENCH("Tiếng Pháp", "FR", "fr", "fr-FR"),
  SPANISH("Tiếng Tây Ban Nha", "ES", "es", "es-ES"),
  RUSSIAN("Tiếng Nga", "RU", "ru", "ru-RU"),
  GERMAN("Tiếng Đức", "DE", "de", "de-DE"),
}

@Serializable
enum class TranslationInputMode(
  val label: String,
  val subtitle: String,
) {
  AUTO(
    "Tự động (Âm thanh video + Phụ đề)",
    "Tách tiếng trực tiếp từ video đang phát (dùng tốt với tai nghe & TV) hoặc phụ đề sẵn",
  ),
  DIRECT_AUDIO(
    "Tách âm thanh trực tiếp từ video",
    "Chỉ lấy luồng tiếng gốc trong video — không thu qua Micro",
  ),
  SUBTITLE_ONLY(
    "Chỉ dịch phụ đề có sẵn",
    "Dịch phụ đề tích hợp trong kênh (CC / WebVTT)",
  ),
  // Legacy enum entry retained solely for backwards JSON compatibility; mapped to DIRECT_AUDIO
  MICROPHONE(
    "Tách âm thanh trực tiếp từ video",
    "Chỉ lấy luồng tiếng gốc trong video — không thu qua Micro",
  );

  companion object {
    val userSelectable: List<TranslationInputMode> = listOf(AUTO, DIRECT_AUDIO, SUBTITLE_ONLY)
  }
}

@Serializable
enum class TranslationEngine(
  val label: String,
  val shortBadge: String,
  val subtitle: String,
) {
  STANDARD(
    label = "Tiêu chuẩn (Miễn phí)",
    shortBadge = "Miễn phí",
    subtitle = "Android Speech + Google Translate • 0đ, siêu tốc, không cần API key",
  ),
  GEMINI_LIVE(
    label = "Gemini Live AI",
    shortBadge = "Gemini AI",
    subtitle = "Phương án A • Nghe & dịch trực tiếp qua WebSocket (giọng AI tự nhiên, chạy mọi Android)",
  ),
  GROQ_WHISPER(
    label = "Groq Whisper AI",
    shortBadge = "Groq AI",
    subtitle = "Phương án B • Whisper Turbo + Llama hiểu ngữ cảnh bóng đá/thời sự (chạy mọi Android)",
  ),
}

@Serializable
data class TranslationSettings(
  val enabled: Boolean = false,
  val showTranslatedSubtitles: Boolean = true,
  val speakVietnameseVoice: Boolean = true,
  val bilingualSubtitles: Boolean = false,
  val duckOriginalAudio: Boolean = true,
  val sourceLanguage: SourceLanguage = SourceLanguage.AUTO,
  val targetLanguage: TargetLanguage = TargetLanguage.AUTO,
  val inputMode: TranslationInputMode = TranslationInputMode.AUTO,
  val speechRate: Float = 1.2f,
  val autoDirectionMigrated: Boolean = false,
  val engine: TranslationEngine = TranslationEngine.STANDARD,
  val geminiApiKey: String = "",
  val geminiNativeVoice: Boolean = true,
  val groqApiKey: String = "",
)

data class LiveTranslationState(
  val isActive: Boolean = false,
  val originalText: String = "",
  val translatedText: String = "",
  val isSpeaking: Boolean = false,
  val statusMessage: String = "",
  val detectedSourceLabel: String = "",
  val needsMicPermission: Boolean = false,
  val ttsReady: Boolean = false,
  val updatedAtMs: Long = 0L,
)

@Serializable
data class PlayerSettings(
  val turboMode: TurboMode = TurboMode.ULTRA_FAST,
  val hardwareDecoding: Boolean = true,
  val autoReconnect: Boolean = true,
  val smartBranching: Boolean = true,
  val hideDeadChannels: Boolean = false,
  val abrLimit: AbrLimit = AbrLimit.UNLIMITED,
  val aspectRatio: VideoAspectRatio = VideoAspectRatio.FIT,
  val showHud: Boolean = false,
  val autoRotateFullscreen: Boolean = true,
  val epgUrl: String = "",
  val lastChannelId: String? = null,
  val autoCheckUpdates: Boolean = true,
  val skippedUpdateVersion: String = "",
  val bundledCatalogVersion: Int = 0,
  val multiViewLastLayout: MultiViewLayout = MultiViewLayout.SPLIT_3,
  val multiViewFitMode: MultiViewFitMode = MultiViewFitMode.FILL,
  val multiViewSavedSlotIds: List<String> = emptyList(),
  val translation: TranslationSettings = TranslationSettings(),
)

data class VideoQualityOption(
  val id: String,
  val label: String,
  val height: Int,
  val bitrateBps: Int = 0,
  val groupIndex: Int = -1,
  val trackIndex: Int = -1,
  val isAuto: Boolean = false,
)

data class AudioTrackOption(
  val id: String,
  val label: String,
  val language: String = "",
  val groupIndex: Int = -1,
  val trackIndex: Int = -1,
  val isAuto: Boolean = false,
)

data class SubtitleTrackOption(
  val id: String,
  val label: String,
  val language: String = "",
  val groupIndex: Int = -1,
  val trackIndex: Int = -1,
  val isOff: Boolean = false,
)

data class VideoHudInfo(
  val resolution: String = "--",
  val fps: String = "--",
  val videoCodec: String = "--",
  val audioCodec: String = "--",
  val bitrateText: String = "--",
  val bufferMs: Long = 0L,
  val decoderType: String = "HW",
  val turboLabel: String = "Siêu tốc",
)

data class HealthScanProgress(
  val isScanning: Boolean = false,
  val checkedCount: Int = 0,
  val totalCount: Int = 0,
  val onlineCount: Int = 0,
  val offlineCount: Int = 0,
)

data class PlayerPlaybackState(
  val isPlaying: Boolean = false,
  val isBuffering: Boolean = false,
  val isStopped: Boolean = false,
  val isMuted: Boolean = false,
  val isLiveStream: Boolean = true,
  val currentPositionMs: Long = 0L,
  val durationMs: Long = 0L,
  val bufferedPositionMs: Long = 0L,
  val activeQualityLabel: String = "Auto",
  val availableQualities: List<VideoQualityOption> = emptyList(),
  val selectedQualityId: String = "auto",
  val availableAudioTracks: List<AudioTrackOption> = emptyList(),
  val selectedAudioTrackId: String = "auto",
  val availableSubtitleTracks: List<SubtitleTrackOption> = emptyList(),
  val selectedSubtitleTrackId: String = "off",
  val reconnectAttempt: Int = 0,
  val maxReconnectAttempts: Int = 5,
  val errorMessage: String? = null,
  val hudInfo: VideoHudInfo = VideoHudInfo(),
)

@Serializable
enum class MultiViewLayout(
  val slotCount: Int,
  val shortLabel: String,
  val title: String,
) {
  SINGLE(1, "1 MH", "1 màn hình"),
  SPLIT_2(2, "2 MH", "Chia 2 màn hình"),
  SPLIT_3(3, "3 MH", "Chia 3 màn hình"),
  SPLIT_4(4, "4 MH", "Chia 4 màn hình"),
}

@Serializable
enum class MultiViewFitMode(
  val label: String,
  val shortLabel: String,
) {
  FILL("Tràn khung", "Tràn"),
  ZOOM("Phóng lấp", "Phóng"),
  FIT("Chuẩn 16:9", "16:9");

  fun next(): MultiViewFitMode = when (this) {
    FILL -> ZOOM
    ZOOM -> FIT
    FIT -> FILL
  }
}

data class MultiViewSlotState(
  val index: Int,
  val channel: Channel? = null,
  val isPlaying: Boolean = false,
  val isBuffering: Boolean = false,
  val reconnectAttempt: Int = 0,
  val maxReconnectAttempts: Int = 3,
  val errorMessage: String? = null,
  val videoWidth: Int = 0,
  val videoHeight: Int = 0,
)

data class MultiViewUiState(
  val layout: MultiViewLayout = MultiViewLayout.SINGLE,
  val activeAudioSlotIndex: Int = 0,
  val isAllMuted: Boolean = false,
  val slots: List<MultiViewSlotState> = List(4) { MultiViewSlotState(index = it) },
  val pickingForSlotIndex: Int? = null,
  val swapSourceSlotIndex: Int? = null,
  val controlsWakeTick: Int = 0,
) {
  val isActive: Boolean
    get() = layout != MultiViewLayout.SINGLE

  val activeSlots: List<MultiViewSlotState>
    get() = slots.take(layout.slotCount)
}
