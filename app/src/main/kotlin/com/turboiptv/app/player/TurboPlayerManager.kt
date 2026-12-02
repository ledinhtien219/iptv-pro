package com.turboiptv.app.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.turboiptv.app.data.IptvRepository
import com.turboiptv.app.model.AbrLimit
import com.turboiptv.app.model.AudioTrackOption
import com.turboiptv.app.model.Channel
import com.turboiptv.app.model.PlayerPlaybackState
import com.turboiptv.app.model.PlayerSettings
import com.turboiptv.app.model.SubtitleTrackOption
import com.turboiptv.app.model.VideoHudInfo
import com.turboiptv.app.model.VideoQualityOption
import com.turboiptv.app.translation.StreamPcmAudioTapProcessor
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

@OptIn(UnstableApi::class)
class TurboPlayerManager(
  private val context: Context,
  private val okHttpClientProvider: () -> OkHttpClient,
  private val scope: CoroutineScope,
) {
  private val okHttpClient: OkHttpClient
    get() = okHttpClientProvider()
  private var exoPlayer: ExoPlayer? = null
  private var trackSelector: DefaultTrackSelector? = null
  private var currentSettings: PlayerSettings = PlayerSettings()
  private var currentChannel: Channel? = null
  private var tickerJob: Job? = null
  private var reconnectJob: Job? = null
  private var forceSoftwareFallback: Boolean = false
  private var reconnectAttempts: Int = 0
  private var isAudioDucked: Boolean = false
  private var translationWantsEmbeddedCaptions: Boolean = false
  private var activeSourceOverride: SourceFormatOverride = SourceFormatOverride.AUTO
  private var triedFormatFallbackForChannel: Boolean = false

  private enum class SourceFormatOverride {
    AUTO,
    FORCE_HLS,
    FORCE_PROGRESSIVE,
  }

  val audioTapProcessor = StreamPcmAudioTapProcessor()
  var onCueText: ((String) -> Unit)? = null

  private val _playerFlow = MutableStateFlow<ExoPlayer?>(null)
  val playerFlow: StateFlow<ExoPlayer?> = _playerFlow.asStateFlow()

  private val _playbackState = MutableStateFlow(PlayerPlaybackState())
  val playbackState: StateFlow<PlayerPlaybackState> = _playbackState.asStateFlow()

  private val playerListener = object : Player.Listener {
    override fun onIsPlayingChanged(isPlaying: Boolean) {
      _playbackState.update { it.copy(isPlaying = isPlaying) }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
      if (playbackState == Player.STATE_READY) {
        reconnectJob?.cancel()
        reconnectAttempts = 0
      }
      _playbackState.update { state ->
        state.copy(
          isBuffering = playbackState == Player.STATE_BUFFERING,
          reconnectAttempt = if (playbackState == Player.STATE_READY) 0 else state.reconnectAttempt,
          errorMessage = if (playbackState == Player.STATE_READY) null else state.errorMessage,
        )
      }
      refreshTelemetry()
    }

    override fun onTracksChanged(tracks: Tracks) {
      extractAllTracks(tracks)
      refreshTelemetry()
    }

    override fun onCues(cueGroup: CueGroup) {
      val text = cueGroup.cues
        .mapNotNull { it.text?.toString()?.trim() }
        .filter { it.isNotBlank() }
        .joinToString(" ")
      if (text.isNotBlank()) {
        onCueText?.invoke(text)
      }
    }

    override fun onVideoSizeChanged(videoSize: VideoSize) {
      if (videoSize.height > 0) {
        val label = formatHeightLabel(videoSize.height)
        _playbackState.update { state ->
          state.copy(
            activeQualityLabel = if (state.selectedQualityId == "auto") label else state.activeQualityLabel,
          )
        }
      }
      refreshTelemetry()
    }

    override fun onPlayerError(error: PlaybackException) {
      // 1. Auto fallback from buggy HW decoder (e.g. emulator goldfish) to SW decoder seamlessly
      val isDecoderError = error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
        error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
        error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
        error.cause?.javaClass?.simpleName?.contains("MediaCodec", ignoreCase = true) == true

      if (isDecoderError && !forceSoftwareFallback) {
        forceSoftwareFallback = true
        buildPlayer(currentSettings, restoreChannel = true)
        return
      }

      // 1b. Auto fallback between HLS <-> Progressive for extensionless/redirecting IPTV URLs (e.g. TV360, CCTV5, php proxies)
      val chForFormat = currentChannel
      if (chForFormat != null && !triedFormatFallbackForChannel && !_playbackState.value.isStopped) {
        val containerUnsupported = error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
          error.cause?.javaClass?.simpleName?.contains("UnrecognizedInputFormat", ignoreCase = true) == true
        val manifestMalformed = error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED
        if (containerUnsupported && activeSourceOverride != SourceFormatOverride.FORCE_HLS) {
          triedFormatFallbackForChannel = true
          activeSourceOverride = SourceFormatOverride.FORCE_HLS
          playChannel(chForFormat, autoPlay = true, isReconnect = true)
          return
        }
        if (manifestMalformed && activeSourceOverride == SourceFormatOverride.FORCE_HLS) {
          triedFormatFallbackForChannel = true
          activeSourceOverride = SourceFormatOverride.FORCE_PROGRESSIVE
          playChannel(chForFormat, autoPlay = true, isReconnect = true)
          return
        }
      }

      // 2. Auto-reconnect with exponential backoff on transient network/live stream drops
      val isRetriableError = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
        error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
        error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
        error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW ||
        error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
        error.errorCode == PlaybackException.ERROR_CODE_TIMEOUT

      val ch = currentChannel
      if (currentSettings.autoReconnect && isRetriableError && ch != null && !_playbackState.value.isStopped && reconnectAttempts < MAX_RECONNECT_ATTEMPTS) {
        scheduleAutoReconnect(ch)
        return
      }

      val friendly = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Không thể kết nối luồng phát. Kiểm tra kết nối mạng."
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "Nguồn phát phản hồi lỗi HTTP (${error.errorCodeName})."
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED -> "Định dạng luồng phát không được hỗ trợ."
        else -> "Lỗi phát luồng: ${error.localizedMessage ?: error.errorCodeName}"
      }
      _playbackState.update {
        it.copy(
          isBuffering = false,
          isPlaying = false,
          reconnectAttempt = 0,
          errorMessage = friendly,
        )
      }
    }
  }

  fun initialize(settings: PlayerSettings) {
    currentSettings = settings
    buildPlayer(settings, restoreChannel = false)
    startTelemetryTicker()
  }

  fun applySettings(newSettings: PlayerSettings) {
    val needsRebuild = newSettings.turboMode != currentSettings.turboMode ||
      newSettings.hardwareDecoding != currentSettings.hardwareDecoding
    val abrChanged = newSettings.abrLimit != currentSettings.abrLimit
    currentSettings = newSettings

    if (!newSettings.autoReconnect) {
      cancelReconnect()
    }

    if (needsRebuild) {
      buildPlayer(newSettings, restoreChannel = true)
    } else if (abrChanged) {
      applyAbrLimit(newSettings.abrLimit)
    }
    refreshTelemetry()
  }

  fun playChannel(channel: Channel, autoPlay: Boolean = true, isReconnect: Boolean = false) {
    currentChannel = channel
    if (!isReconnect) {
      reconnectJob?.cancel()
      reconnectAttempts = 0
      triedFormatFallbackForChannel = false
      activeSourceOverride = if (shouldPreferHlsForUrl(channel.streamUrl)) {
        SourceFormatOverride.FORCE_HLS
      } else {
        SourceFormatOverride.AUTO
      }
    }

    val player = exoPlayer ?: run {
      buildPlayer(currentSettings, restoreChannel = false)
      exoPlayer
    } ?: return

    val mediaSource = buildChannelMediaSource(channel)

    _playbackState.update {
      it.copy(
        isStopped = false,
        isBuffering = autoPlay,
        errorMessage = null,
        reconnectAttempt = if (isReconnect) reconnectAttempts else 0,
        activeQualityLabel = channel.resolutionBadge,
        selectedQualityId = "auto",
        selectedAudioTrackId = "auto",
        selectedSubtitleTrackId = "off",
        availableQualities = listOf(VideoQualityOption(id = "auto", label = "Auto (ABR)", height = Int.MAX_VALUE, isAuto = true)),
        availableAudioTracks = listOf(AudioTrackOption(id = "auto", label = "Mặc định", isAuto = true)),
        availableSubtitleTracks = listOf(SubtitleTrackOption(id = "off", label = "Tắt phụ đề", isOff = true)),
      )
    }

    applyAbrLimit(currentSettings.abrLimit)
    trackSelector?.let { sel ->
      sel.parameters = sel.buildUponParameters()
        .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !translationWantsEmbeddedCaptions)
        .build()
    }
    player.setMediaSource(mediaSource)
    player.prepare()
    player.playWhenReady = autoPlay
  }

  fun togglePlayPause() {
    val player = exoPlayer ?: return
    if (_playbackState.value.isStopped || player.playbackState == Player.STATE_IDLE) {
      currentChannel?.let { playChannel(it, autoPlay = true) }
      return
    }
    if (player.isPlaying) {
      player.pause()
    } else {
      if (player.playbackState == Player.STATE_ENDED) {
        player.seekTo(0)
      }
      player.play()
    }
  }

  fun stopPlayback() {
    reconnectJob?.cancel()
    reconnectAttempts = 0
    val player = exoPlayer ?: return
    player.stop()
    player.clearMediaItems()
    _playbackState.update {
      it.copy(
        isPlaying = false,
        isBuffering = false,
        isStopped = true,
        reconnectAttempt = 0,
        currentPositionMs = 0L,
        bufferedPositionMs = 0L,
        errorMessage = null,
      )
    }
  }

  fun retryCurrentChannel() {
    reconnectJob?.cancel()
    reconnectAttempts = 0
    currentChannel?.let { playChannel(it, autoPlay = true) }
  }

  fun cancelReconnect() {
    reconnectJob?.cancel()
    reconnectAttempts = 0
    _playbackState.update {
      it.copy(
        isBuffering = false,
        reconnectAttempt = 0,
        errorMessage = "Đã hủy kết nối lại. Nhấn Thử lại để phát tiếp.",
      )
    }
  }

  fun toggleMute() {
    setMuted(!_playbackState.value.isMuted)
  }

  fun setMuted(muted: Boolean) {
    _playbackState.update { it.copy(isMuted = muted) }
    applyEffectiveVolume()
  }

  fun setAudioDucked(ducked: Boolean) {
    isAudioDucked = ducked
    applyEffectiveVolume()
  }

  private fun applyEffectiveVolume() {
    val player = exoPlayer ?: return
    player.volume = when {
      _playbackState.value.isMuted -> 0f
      isAudioDucked -> 0.18f
      else -> 1f
    }
  }

  fun setEmbeddedCaptionsEnabledForTranslation(enabled: Boolean) {
    translationWantsEmbeddedCaptions = enabled
    val selector = trackSelector ?: return
    if (_playbackState.value.selectedSubtitleTrackId == "off") {
      selector.parameters = selector.buildUponParameters()
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !enabled)
        .build()
    }
  }

  fun seekToFraction(fraction: Float) {
    val player = exoPlayer ?: return
    val duration = player.duration
    if (duration > 0L && duration != C.TIME_UNSET) {
      val targetMs = (duration * fraction.coerceIn(0f, 1f)).toLong()
      player.seekTo(targetMs)
      _playbackState.update { it.copy(currentPositionMs = targetMs) }
    }
  }

  fun selectQuality(option: VideoQualityOption) {
    val player = exoPlayer ?: return
    val selector = trackSelector ?: return

    if (option.isAuto) {
      val params = selector.buildUponParameters()
        .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        .apply {
          if (currentSettings.abrLimit == AbrLimit.UNLIMITED) {
            clearVideoSizeConstraints()
          } else {
            setMaxVideoSize(Int.MAX_VALUE, currentSettings.abrLimit.maxHeight)
          }
        }
        .build()
      selector.parameters = params
      val detected = player.videoSize.height.takeIf { it > 0 }?.let { formatHeightLabel(it) } ?: "Auto"
      _playbackState.update {
        it.copy(selectedQualityId = "auto", activeQualityLabel = detected)
      }
      return
    }

    val tracks = player.currentTracks
    val targetGroup = tracks.groups.getOrNull(option.groupIndex)
    if (targetGroup != null && option.trackIndex in 0 until targetGroup.length) {
      val override = TrackSelectionOverride(targetGroup.mediaTrackGroup, listOf(option.trackIndex))
      val params = selector.buildUponParameters()
        .clearVideoSizeConstraints()
        .setOverrideForType(override)
        .build()
      selector.parameters = params
      _playbackState.update {
        it.copy(
          selectedQualityId = option.id,
          activeQualityLabel = option.label,
        )
      }
    }
  }

  fun selectAudioTrack(option: AudioTrackOption) {
    val player = exoPlayer ?: return
    val selector = trackSelector ?: return

    if (option.isAuto) {
      selector.parameters = selector.buildUponParameters()
        .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        .build()
      _playbackState.update { it.copy(selectedAudioTrackId = "auto") }
      return
    }

    val targetGroup = player.currentTracks.groups.getOrNull(option.groupIndex)
    if (targetGroup != null && option.trackIndex in 0 until targetGroup.length) {
      val override = TrackSelectionOverride(targetGroup.mediaTrackGroup, listOf(option.trackIndex))
      selector.parameters = selector.buildUponParameters()
        .setOverrideForType(override)
        .build()
      _playbackState.update { it.copy(selectedAudioTrackId = option.id) }
    }
  }

  fun selectSubtitleTrack(option: SubtitleTrackOption) {
    val player = exoPlayer ?: return
    val selector = trackSelector ?: return

    if (option.isOff) {
      selector.parameters = selector.buildUponParameters()
        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !translationWantsEmbeddedCaptions)
        .build()
      _playbackState.update { it.copy(selectedSubtitleTrackId = "off") }
      return
    }

    val targetGroup = player.currentTracks.groups.getOrNull(option.groupIndex)
    if (targetGroup != null && option.trackIndex in 0 until targetGroup.length) {
      val override = TrackSelectionOverride(targetGroup.mediaTrackGroup, listOf(option.trackIndex))
      selector.parameters = selector.buildUponParameters()
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
        .setOverrideForType(override)
        .build()
      _playbackState.update { it.copy(selectedSubtitleTrackId = option.id) }
    }
  }

  fun pauseForLifecycle() {
    exoPlayer?.pause()
  }

  fun release() {
    reconnectJob?.cancel()
    tickerJob?.cancel()
    audioTapProcessor.stopCapture()
    exoPlayer?.removeListener(playerListener)
    exoPlayer?.release()
    exoPlayer = null
    _playerFlow.value = null
  }

  private fun scheduleAutoReconnect(channel: Channel) {
    reconnectJob?.cancel()
    reconnectAttempts += 1
    val attempt = reconnectAttempts
    val backoffMs = (attempt * 1500L).coerceAtMost(8000L)

    _playbackState.update {
      it.copy(
        isBuffering = true,
        isPlaying = false,
        reconnectAttempt = attempt,
        maxReconnectAttempts = MAX_RECONNECT_ATTEMPTS,
        errorMessage = null,
      )
    }

    reconnectJob = scope.launch {
      delay(backoffMs)
      if (isActive && currentChannel?.id == channel.id && !_playbackState.value.isStopped) {
        playChannel(channel, autoPlay = true, isReconnect = true)
      }
    }
  }

  private fun shouldPreferHlsForUrl(url: String): Boolean {
    val lower = url.lowercase(Locale.ROOT)
    val pathNoQuery = lower.substringBefore('?')
    if (pathNoQuery.endsWith(".m3u8") || pathNoQuery.endsWith(".m3u") || pathNoQuery.endsWith(".mpd") || pathNoQuery.endsWith(".ts") || pathNoQuery.endsWith(".mp4")) {
      return false // DefaultMediaSourceFactory already infers these extensions accurately
    }
    return lower.contains("tv360") ||
      lower.contains("m3u8") ||
      lower.contains("/hls/") ||
      lower.contains("relinkerservlet") ||
      lower.contains(".php?") ||
      lower.contains("workers.dev") ||
      lower.contains("/cctv") ||
      lower.contains("got.htm")
  }

  private fun buildChannelMediaSource(channel: Channel): androidx.media3.exoplayer.source.MediaSource {
    val headers = buildMap {
      channel.referer?.takeIf { it.isNotBlank() }?.let { put("Referer", it) }
      channel.origin?.takeIf { it.isNotBlank() }?.let { put("Origin", it) }
    }
    val dataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
      .setUserAgent(channel.userAgent ?: IptvRepository.DEFAULT_USER_AGENT)
      .apply {
        if (headers.isNotEmpty()) {
          setDefaultRequestProperties(headers)
        }
      }

    val mediaItemBuilder = MediaItem.Builder()
      .setUri(channel.streamUrl)
      .setMediaId(channel.id)

    return when (activeSourceOverride) {
      SourceFormatOverride.FORCE_HLS -> {
        val hlsItem = mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8).build()
        HlsMediaSource.Factory(dataSourceFactory)
          .setAllowChunklessPreparation(true)
          .createMediaSource(hlsItem)
      }
      SourceFormatOverride.FORCE_PROGRESSIVE -> {
        ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItemBuilder.build())
      }
      SourceFormatOverride.AUTO -> {
        DefaultMediaSourceFactory(dataSourceFactory).createMediaSource(mediaItemBuilder.build())
      }
    }
  }

  private fun buildPlayer(settings: PlayerSettings, restoreChannel: Boolean) {
    val previousPosition = exoPlayer?.currentPosition ?: 0L
    val wasPlaying = exoPlayer?.playWhenReady ?: true
    val wasMuted = _playbackState.value.isMuted

    exoPlayer?.removeListener(playerListener)
    exoPlayer?.release()

    val mode = settings.turboMode
    val loadControl = DefaultLoadControl.Builder()
      .setBufferDurationsMs(
        mode.minBufferMs,
        mode.maxBufferMs,
        mode.playbackBufferMs,
        mode.rebufferMs,
      )
      .setPrioritizeTimeOverSizeThresholds(true)
      .build()

    val useSoftware = !settings.hardwareDecoding || forceSoftwareFallback
    val renderersFactory = object : DefaultRenderersFactory(context) {
      override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
      ): AudioSink {
        return DefaultAudioSink.Builder(context)
          .setEnableFloatOutput(false)
          .setAudioProcessors(arrayOf(audioTapProcessor))
          .build()
      }
    }
      .setEnableDecoderFallback(true)
      .apply {
        if (useSoftware) {
          setMediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            val defaultInfos = MediaCodecSelector.DEFAULT.getDecoderInfos(
              mimeType,
              requiresSecureDecoder,
              requiresTunnelingDecoder,
            )
            val filtered = if (forceSoftwareFallback) {
              defaultInfos.filterNot { it.name.contains("goldfish", ignoreCase = true) }
                .ifEmpty { defaultInfos }
            } else {
              defaultInfos
            }
            filtered.sortedByDescending { it.softwareOnly }
          }
        }
      }

    val newTrackSelector = DefaultTrackSelector(context)
    trackSelector = newTrackSelector

    val defaultDataSource = OkHttpDataSource.Factory(okHttpClient)
      .setUserAgent(currentChannel?.userAgent ?: IptvRepository.DEFAULT_USER_AGENT)

    val mediaAudioAttributes = AudioAttributes.Builder()
      .setUsage(C.USAGE_MEDIA)
      .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
      .build()

    val player = ExoPlayer.Builder(context, renderersFactory)
      .setTrackSelector(newTrackSelector)
      .setLoadControl(loadControl)
      .setAudioAttributes(mediaAudioAttributes, /* handleAudioFocus= */ true)
      .setMediaSourceFactory(DefaultMediaSourceFactory(defaultDataSource))
      .build()

    player.volume = when {
      wasMuted -> 0f
      isAudioDucked -> 0.18f
      else -> 1f
    }
    player.addListener(playerListener)
    exoPlayer = player
    _playerFlow.value = player

    applyAbrLimit(settings.abrLimit)

    if (restoreChannel && currentChannel != null && !_playbackState.value.isStopped) {
      val ch = currentChannel!!
      player.setMediaSource(buildChannelMediaSource(ch))
      player.prepare()
      if (previousPosition > 0L && !ch.isLive) {
        player.seekTo(previousPosition)
      }
      player.playWhenReady = wasPlaying
    }
  }

  private fun applyAbrLimit(limit: AbrLimit) {
    val selector = trackSelector ?: return
    val builder = selector.buildUponParameters()
    if (limit == AbrLimit.UNLIMITED) {
      builder.clearVideoSizeConstraints()
    } else {
      builder.setMaxVideoSize(Int.MAX_VALUE, limit.maxHeight)
    }
    selector.parameters = builder.build()
  }

  private fun extractAllTracks(tracks: Tracks) {
    val videoOptions = mutableListOf(
      VideoQualityOption(id = "auto", label = "Auto (ABR)", height = Int.MAX_VALUE, isAuto = true),
    )
    val audioOptions = mutableListOf(
      AudioTrackOption(id = "auto", label = "Mặc định", isAuto = true),
    )
    val subtitleOptions = mutableListOf(
      SubtitleTrackOption(id = "off", label = "Tắt phụ đề", isOff = true),
    )

    val seenHeights = mutableSetOf<Int>()
    var audioCounter = 1
    var subCounter = 1

    tracks.groups.forEachIndexed { groupIdx, group ->
      when (group.type) {
        C.TRACK_TYPE_VIDEO -> {
          for (trackIdx in 0 until group.length) {
            if (!group.isTrackSupported(trackIdx)) continue
            val format = group.getTrackFormat(trackIdx)
            val h = format.height
            if (h > 0 && seenHeights.add(h)) {
              videoOptions += VideoQualityOption(
                id = "${groupIdx}_${trackIdx}_$h",
                label = formatHeightLabel(h),
                height = h,
                bitrateBps = format.bitrate.coerceAtLeast(0),
                groupIndex = groupIdx,
                trackIndex = trackIdx,
                isAuto = false,
              )
            }
          }
        }

        C.TRACK_TYPE_AUDIO -> {
          for (trackIdx in 0 until group.length) {
            if (!group.isTrackSupported(trackIdx)) continue
            val format = group.getTrackFormat(trackIdx)
            val langName = formatLanguageLabel(format.language, format.label, "Âm thanh #$audioCounter")
            val chHint = if (format.channelCount >= 6) " (5.1)" else ""
            audioOptions += AudioTrackOption(
              id = "aud_${groupIdx}_$trackIdx",
              label = "$langName$chHint",
              language = format.language.orEmpty(),
              groupIndex = groupIdx,
              trackIndex = trackIdx,
              isAuto = false,
            )
            audioCounter++
          }
        }

        C.TRACK_TYPE_TEXT -> {
          for (trackIdx in 0 until group.length) {
            if (!group.isTrackSupported(trackIdx)) continue
            val format = group.getTrackFormat(trackIdx)
            val langName = formatLanguageLabel(format.language, format.label, "Phụ đề #$subCounter")
            subtitleOptions += SubtitleTrackOption(
              id = "sub_${groupIdx}_$trackIdx",
              label = langName,
              language = format.language.orEmpty(),
              groupIndex = groupIdx,
              trackIndex = trackIdx,
              isOff = false,
            )
            subCounter++
          }
        }
      }
    }

    val sortedVideo = listOf(videoOptions.first()) + videoOptions.drop(1).sortedByDescending { it.height }
    _playbackState.update { state ->
      state.copy(
        availableQualities = sortedVideo,
        availableAudioTracks = audioOptions,
        availableSubtitleTracks = subtitleOptions,
      )
    }
  }

  private fun formatLanguageLabel(langCode: String?, rawLabel: String?, fallback: String): String {
    if (!rawLabel.isNullOrBlank()) return rawLabel
    if (langCode.isNullOrBlank() || langCode.equals("und", true)) return fallback
    return when (langCode.lowercase(Locale.ROOT).take(2)) {
      "vi" -> "Tiếng Việt"
      "en" -> "Tiếng Anh"
      "zh" -> "Tiếng Trung"
      "ko" -> "Tiếng Hàn"
      "ja" -> "Tiếng Nhật"
      "th" -> "Tiếng Thái"
      "fr" -> "Tiếng Pháp"
      else -> Locale.forLanguageTag(langCode).getDisplayLanguage(Locale.forLanguageTag("vi")).replaceFirstChar { it.uppercase() }
    }
  }

  private fun startTelemetryTicker() {
    tickerJob?.cancel()
    tickerJob = scope.launch {
      while (isActive) {
        refreshTelemetry()
        delay(500L)
      }
    }
  }

  private fun refreshTelemetry() {
    val player = exoPlayer ?: return
    val duration = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
    val position = player.currentPosition.coerceAtLeast(0L)
    val buffered = player.bufferedPosition.coerceAtLeast(position)
    val bufferAheadMs = (buffered - position).coerceAtLeast(0L)

    val videoFormat = player.videoFormat
    val audioFormat = player.audioFormat

    val width = videoFormat?.width?.takeIf { it > 0 } ?: player.videoSize.width
    val height = videoFormat?.height?.takeIf { it > 0 } ?: player.videoSize.height
    val resText = if (width > 0 && height > 0) "${width}×${height}" else "--"

    val fpsVal = videoFormat?.frameRate?.takeIf { it > 0f }
    val fpsText = fpsVal?.let { "${it.toInt()} fps" } ?: "--"

    val vCodec = simplifyCodec(videoFormat?.sampleMimeType)
    val aCodec = simplifyCodec(audioFormat?.sampleMimeType)

    val bps = (videoFormat?.bitrate?.takeIf { it > 0 } ?: 0) + (audioFormat?.bitrate?.takeIf { it > 0 } ?: 0)
    val bitrateText = when {
      bps >= 1_000_000 -> String.format("%.2f Mbps", bps / 1_000_000f)
      bps > 0 -> "${bps / 1000} kbps"
      else -> "--"
    }

    val hud = VideoHudInfo(
      resolution = resText,
      fps = fpsText,
      videoCodec = vCodec,
      audioCodec = aCodec,
      bitrateText = bitrateText,
      bufferMs = bufferAheadMs,
      decoderType = if (currentSettings.hardwareDecoding && !forceSoftwareFallback) "HW" else "SW",
      turboLabel = currentSettings.turboMode.title,
    )

    _playbackState.update { state ->
      state.copy(
        currentPositionMs = position,
        durationMs = duration,
        bufferedPositionMs = buffered,
        isLiveStream = player.isCurrentMediaItemLive || (currentChannel?.isLive == true && duration == 0L),
        hudInfo = hud,
      )
    }
  }

  private fun simplifyCodec(mime: String?): String = when {
    mime == null -> "--"
    mime.contains("avc", true) || mime.contains("h264", true) -> "H.264"
    mime.contains("hevc", true) || mime.contains("h265", true) -> "H.265/HEVC"
    mime.contains("vp9", true) -> "VP9"
    mime.contains("av01", true) -> "AV1"
    mime.contains("mp4a", true) || mime.contains("aac", true) -> "AAC"
    mime.contains("ac3", true) || mime.contains("eac3", true) -> "Dolby"
    mime.contains("opus", true) -> "Opus"
    else -> mime.substringAfter('/').uppercase()
  }

  private fun formatHeightLabel(height: Int): String = when {
    height >= 2000 -> "4K"
    height >= 1350 -> "1440p"
    height >= 960 -> "1080p"
    height >= 640 -> "720p"
    height >= 440 -> "480p"
    height >= 320 -> "360p"
    else -> "${height}p"
  }

  companion object {
    const val MAX_RECONNECT_ATTEMPTS = 5
  }
}
