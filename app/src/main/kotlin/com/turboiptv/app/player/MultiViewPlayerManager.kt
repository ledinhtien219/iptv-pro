package com.turboiptv.app.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.turboiptv.app.data.IptvRepository
import com.turboiptv.app.model.Channel
import com.turboiptv.app.model.MultiViewLayout
import com.turboiptv.app.model.MultiViewSlotState
import com.turboiptv.app.model.MultiViewUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.OkHttpClient
import java.util.Locale

/**
 * Manages up to 4 concurrent ExoPlayer instances for 2 / 3 / 4 split-screen Multi-View.
 *
 * Key optimizations for smooth simultaneous playback on phones & Android TV Boxes:
 * - Only the active audio slot outputs volume (1.0f); all other slots run muted (0.0f) without stealing audio focus.
 * - Adaptive ABR resolution cap per slot (720p on primary / 2-3 screen, 540p on 4-screen) prevents hardware codec exhaustion & OOM.
 * - Automatic per-slot SW decoder fallback when hardware codec slots run out on mid-range devices.
 * - Automatic HLS <-> Progressive fallback for extensionless redirecting IPTV URLs (TV360, CCTV5, proxies...).
 */
@OptIn(UnstableApi::class)
class MultiViewPlayerManager(
  private val context: Context,
  private val okHttpClientProvider: () -> OkHttpClient,
) {
  companion object {
    const val MAX_SLOTS = 4

    /**
     * Builds initial slot assignments when switching to [targetLayout], keeping existing slot channels
     * and auto-filling any empty slots with distinct channels from [catalog].
     */
    fun resolveSlotChannels(
      targetLayout: MultiViewLayout,
      currentSlots: List<Channel?>,
      activeChannel: Channel?,
      catalog: List<Channel>,
    ): List<Channel?> {
      val needed = targetLayout.slotCount.coerceIn(0, MAX_SLOTS)
      val out = MutableList<Channel?>(MAX_SLOTS) { idx -> currentSlots.getOrNull(idx) }
      if (needed <= 0) return out

      if (out[0] == null && activeChannel != null) {
        out[0] = activeChannel
      }
      val usedUrls = out.take(needed).mapNotNull { it?.streamUrl }.toMutableSet()
      val uniqueCatalog = catalog.distinctBy { it.streamUrl }
      var cursor = 0
      for (slotIdx in 0 until needed) {
        if (out[slotIdx] != null) continue
        while (cursor < uniqueCatalog.size && uniqueCatalog[cursor].streamUrl in usedUrls) {
          cursor++
        }
        if (cursor < uniqueCatalog.size) {
          val picked = uniqueCatalog[cursor]
          out[slotIdx] = picked
          usedUrls.add(picked.streamUrl)
          cursor++
        }
      }
      return out
    }
  }

  private enum class FormatOverride { AUTO, FORCE_HLS, FORCE_PROGRESSIVE }

  private val okHttpClient: OkHttpClient
    get() = okHttpClientProvider()

  private val players = arrayOfNulls<ExoPlayer>(MAX_SLOTS)
  private val trackSelectors = arrayOfNulls<DefaultTrackSelector>(MAX_SLOTS)
  private val forceSwDecoder = BooleanArray(MAX_SLOTS)
  private val formatOverrides = Array(MAX_SLOTS) { FormatOverride.AUTO }
  private val triedFormatFallback = BooleanArray(MAX_SLOTS)
  private val slotListeners = arrayOfNulls<Player.Listener>(MAX_SLOTS)

  private val _state = MutableStateFlow(MultiViewUiState())
  val state: StateFlow<MultiViewUiState> = _state.asStateFlow()

  private val _playerListFlow = MutableStateFlow<List<ExoPlayer?>>(List(MAX_SLOTS) { null })
  val playerListFlow: StateFlow<List<ExoPlayer?>> = _playerListFlow.asStateFlow()

  private var hardwareDecodingPreferred: Boolean = true
  private var pausedByLifecycle: Boolean = false

  fun updateHardwareDecoding(enabled: Boolean) {
    hardwareDecodingPreferred = enabled
  }

  fun enterOrChangeLayout(
    targetLayout: MultiViewLayout,
    activeChannel: Channel?,
    catalog: List<Channel>,
  ) {
    if (targetLayout == MultiViewLayout.SINGLE) {
      exitMultiView()
      return
    }

    pausedByLifecycle = false
    val currentChannels = _state.value.slots.map { it.channel }
    val resolvedChannels = resolveSlotChannels(
      targetLayout = targetLayout,
      currentSlots = currentChannels,
      activeChannel = activeChannel,
      catalog = catalog,
    )
    val clampedAudioIdx = _state.value.activeAudioSlotIndex.coerceIn(0, targetLayout.slotCount - 1)

    // Release players beyond the requested slot count
    for (idx in targetLayout.slotCount until MAX_SLOTS) {
      releaseSlotPlayer(idx)
    }

    _state.update { cur ->
      cur.copy(
        layout = targetLayout,
        activeAudioSlotIndex = clampedAudioIdx,
        pickingForSlotIndex = cur.pickingForSlotIndex?.takeIf { it < targetLayout.slotCount },
        slots = List(MAX_SLOTS) { idx ->
          val existing = cur.slots[idx]
          if (idx < targetLayout.slotCount) {
            existing.copy(channel = resolvedChannels[idx])
          } else {
            MultiViewSlotState(index = idx, channel = existing.channel)
          }
        },
      )
    }

    // Start or refresh each active slot
    for (idx in 0 until targetLayout.slotCount) {
      val targetCh = resolvedChannels[idx]
      val prevCh = currentChannels[idx]
      val existingPlayer = players[idx]
      if (targetCh == null) {
        releaseSlotPlayer(idx)
      } else if (existingPlayer == null || prevCh?.id != targetCh.id || prevCh.streamUrl != targetCh.streamUrl) {
        playChannelInSlot(idx, targetCh)
      } else {
        applySlotAbrCap(idx, targetLayout)
        if (!existingPlayer.isPlaying && existingPlayer.playbackState != Player.STATE_BUFFERING) {
          existingPlayer.playWhenReady = true
        }
      }
    }
    applyAudioVolumes()
    publishPlayerList()
  }

  fun setSlotChannel(slotIndex: Int, channel: Channel) {
    if (slotIndex !in 0 until MAX_SLOTS) return
    _state.update { cur ->
      cur.copy(
        pickingForSlotIndex = null,
        slots = cur.slots.mapIndexed { idx, s ->
          if (idx == slotIndex) {
            s.copy(channel = channel, errorMessage = null, isBuffering = true)
          } else {
            s
          }
        },
      )
    }
    playChannelInSlot(slotIndex, channel)
    applyAudioVolumes()
  }

  fun selectAudioSlot(slotIndex: Int) {
    val count = _state.value.layout.slotCount
    if (slotIndex !in 0 until count) return
    _state.update { it.copy(activeAudioSlotIndex = slotIndex) }
    applyAudioVolumes()
  }

  fun swapSlots(slotA: Int, slotB: Int) {
    val count = _state.value.layout.slotCount
    if (slotA !in 0 until count || slotB !in 0 until count || slotA == slotB) return
    val chA = _state.value.slots[slotA].channel
    val chB = _state.value.slots[slotB].channel
    if (chA == null && chB == null) return

    // Swap players & state cleanly in-place WITHOUT tearing down decoders or re-buffering!
    val tmpPlayer = players[slotA]
    players[slotA] = players[slotB]
    players[slotB] = tmpPlayer

    val tmpSelector = trackSelectors[slotA]
    trackSelectors[slotA] = trackSelectors[slotB]
    trackSelectors[slotB] = tmpSelector

    val tmpSw = forceSwDecoder[slotA]
    forceSwDecoder[slotA] = forceSwDecoder[slotB]
    forceSwDecoder[slotB] = tmpSw

    val tmpFmt = formatOverrides[slotA]
    formatOverrides[slotA] = formatOverrides[slotB]
    formatOverrides[slotB] = tmpFmt

    val tmpTried = triedFormatFallback[slotA]
    triedFormatFallback[slotA] = triedFormatFallback[slotB]
    triedFormatFallback[slotB] = tmpTried

    // Re-attach slot listeners so callbacks point to the swapped slot indices
    rebindListener(slotA)
    rebindListener(slotB)

    _state.update { cur ->
      val newSlots = cur.slots.toMutableList()
      val stateA = cur.slots[slotA].copy(index = slotB)
      val stateB = cur.slots[slotB].copy(index = slotA)
      newSlots[slotA] = stateB
      newSlots[slotB] = stateA
      val nextAudio = when (cur.activeAudioSlotIndex) {
        slotA -> slotB
        slotB -> slotA
        else -> cur.activeAudioSlotIndex
      }
      cur.copy(
        activeAudioSlotIndex = nextAudio,
        slots = newSlots,
      )
    }

    val layout = _state.value.layout
    applySlotAbrCap(slotA, layout)
    applySlotAbrCap(slotB, layout)
    applyAudioVolumes()
    publishPlayerList()
  }

  fun retrySlot(slotIndex: Int) {
    val ch = _state.value.slots.getOrNull(slotIndex)?.channel ?: return
    playChannelInSlot(slotIndex, ch)
  }

  fun openChannelPicker(slotIndex: Int) {
    if (slotIndex !in 0 until _state.value.layout.slotCount) return
    _state.update { it.copy(pickingForSlotIndex = slotIndex) }
  }

  fun closeChannelPicker() {
    _state.update { it.copy(pickingForSlotIndex = null) }
  }

  fun getActiveAudioChannel(): Channel? {
    val cur = _state.value
    return cur.slots.getOrNull(cur.activeAudioSlotIndex)?.channel
      ?: cur.slots.firstOrNull { it.channel != null }?.channel
  }

  fun pauseForLifecycle() {
    if (!_state.value.isActive) return
    pausedByLifecycle = true
    for (i in 0 until MAX_SLOTS) {
      players[i]?.playWhenReady = false
    }
  }

  fun resumeFromLifecycle() {
    if (!_state.value.isActive || !pausedByLifecycle) return
    pausedByLifecycle = false
    val count = _state.value.layout.slotCount
    for (i in 0 until count) {
      players[i]?.playWhenReady = true
    }
    applyAudioVolumes()
  }

  fun exitMultiView() {
    pausedByLifecycle = false
    for (i in 0 until MAX_SLOTS) {
      releaseSlotPlayer(i)
    }
    _state.update { cur ->
      cur.copy(
        layout = MultiViewLayout.SINGLE,
        pickingForSlotIndex = null,
        slots = List(MAX_SLOTS) { idx ->
          MultiViewSlotState(index = idx, channel = cur.slots[idx].channel)
        },
      )
    }
    publishPlayerList()
  }

  fun releaseAll() {
    exitMultiView()
  }

  private fun playChannelInSlot(
    slotIndex: Int,
    channel: Channel,
    preserveFormatOverride: Boolean = false,
  ) {
    if (!preserveFormatOverride) {
      triedFormatFallback[slotIndex] = false
      formatOverrides[slotIndex] = if (shouldPreferHlsForUrl(channel.streamUrl)) {
        FormatOverride.FORCE_HLS
      } else {
        FormatOverride.AUTO
      }
    }

    val player = players[slotIndex] ?: buildSlotPlayer(slotIndex)
    applySlotAbrCap(slotIndex, _state.value.layout)

    updateSlotState(slotIndex) {
      it.copy(
        channel = channel,
        isBuffering = true,
        errorMessage = null,
      )
    }

    val mediaSource = buildMediaSource(channel, formatOverrides[slotIndex])
    player.setMediaSource(mediaSource)
    player.prepare()
    player.playWhenReady = !pausedByLifecycle
    applyAudioVolumes()
    publishPlayerList()
  }

  private fun buildSlotPlayer(slotIndex: Int): ExoPlayer {
    releaseSlotPlayer(slotIndex, resetFlags = false)

    // Keep buffers lean so 3-4 concurrent HD streams stay responsive and memory-safe
    val loadControl = DefaultLoadControl.Builder()
      .setBufferDurationsMs(
        /* minBufferMs = */ 2500,
        /* maxBufferMs = */ 9000,
        /* bufferForPlaybackMs = */ 800,
        /* bufferForPlaybackAfterRebufferMs = */ 1500,
      )
      .setPrioritizeTimeOverSizeThresholds(true)
      .build()

    // Use SW decoder when preferred, after HW decoder fallback, or when QEMU goldfish virtual codec is present
    val useSw = !hardwareDecodingPreferred || forceSwDecoder[slotIndex]
    val renderersFactory = DefaultRenderersFactory(context)
      .setEnableDecoderFallback(true)
      .apply {
        setMediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
          val infos = MediaCodecSelector.DEFAULT.getDecoderInfos(
            mimeType,
            requiresSecureDecoder,
            requiresTunnelingDecoder,
          )
          val hasGoldfish = infos.any { it.name.contains("goldfish", ignoreCase = true) }
          if (useSw || hasGoldfish) {
            val filtered = infos
              .filterNot { it.name.contains("goldfish", ignoreCase = true) }
              .ifEmpty { infos }
            filtered.sortedWith(
              compareByDescending<MediaCodecInfo> { it.softwareOnly }
                .thenByDescending { it.name.startsWith("c2.android.", ignoreCase = true) },
            )
          } else {
            infos
          }
        }
      }

    val selector = DefaultTrackSelector(context)
    trackSelectors[slotIndex] = selector

    val defaultDataSource = OkHttpDataSource.Factory(okHttpClient)
      .setUserAgent(IptvRepository.DEFAULT_USER_AGENT)

    val audioAttributes = AudioAttributes.Builder()
      .setUsage(C.USAGE_MEDIA)
      .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
      .build()

    // handleAudioFocus = false so multiple ExoPlayers never pause each other!
    val player = ExoPlayer.Builder(context, renderersFactory)
      .setTrackSelector(selector)
      .setLoadControl(loadControl)
      .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ false)
      .setMediaSourceFactory(DefaultMediaSourceFactory(defaultDataSource))
      .build()

    players[slotIndex] = player
    rebindListener(slotIndex)
    applySlotAbrCap(slotIndex, _state.value.layout)
    applyAudioVolumes()
    publishPlayerList()
    return player
  }

  private fun rebindListener(slotIndex: Int) {
    val player = players[slotIndex] ?: return
    slotListeners[slotIndex]?.let { player.removeListener(it) }
    val listener = object : Player.Listener {
      override fun onIsPlayingChanged(isPlaying: Boolean) {
        updateSlotState(slotIndex) {
          it.copy(
            isPlaying = isPlaying,
            errorMessage = if (isPlaying) null else it.errorMessage,
          )
        }
      }

      override fun onPlaybackStateChanged(playbackState: Int) {
        updateSlotState(slotIndex) {
          it.copy(
            isBuffering = playbackState == Player.STATE_BUFFERING,
            isPlaying = player.isPlaying,
          )
        }
      }

      override fun onVideoSizeChanged(videoSize: VideoSize) {
        if (videoSize.width > 0 && videoSize.height > 0) {
          updateSlotState(slotIndex) {
            it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height)
          }
        }
      }

      override fun onPlayerError(error: PlaybackException) {
        val ch = _state.value.slots.getOrNull(slotIndex)?.channel ?: return

        // 1. Hardware decoder limit / MediaCodec failure -> rebuild this slot with Software Decoder
        if (isDecoderFailure(error) && !forceSwDecoder[slotIndex]) {
          forceSwDecoder[slotIndex] = true
          buildSlotPlayer(slotIndex)
          playChannelInSlot(slotIndex, ch, preserveFormatOverride = true)
          return
        }

        // 2. Auto HLS <-> Progressive fallback for extensionless URLs
        if (!triedFormatFallback[slotIndex]) {
          val containerUnsupported = error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
            error.cause?.javaClass?.simpleName?.contains("UnrecognizedInputFormat", ignoreCase = true) == true
          val manifestMalformed = error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED
          if (containerUnsupported && formatOverrides[slotIndex] != FormatOverride.FORCE_HLS) {
            triedFormatFallback[slotIndex] = true
            formatOverrides[slotIndex] = FormatOverride.FORCE_HLS
            playChannelInSlot(slotIndex, ch, preserveFormatOverride = true)
            return
          }
          if (manifestMalformed && formatOverrides[slotIndex] == FormatOverride.FORCE_HLS) {
            triedFormatFallback[slotIndex] = true
            formatOverrides[slotIndex] = FormatOverride.FORCE_PROGRESSIVE
            playChannelInSlot(slotIndex, ch, preserveFormatOverride = true)
            return
          }
        }

        val friendly = when {
          error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Mất kết nối luồng"
          error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "Nguồn phát lỗi HTTP"
          error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED -> "Định dạng không hỗ trợ"
          error.errorCode in 4000..4999 -> "Lỗi giải mã video"
          else -> "Lỗi phát luồng"
        }
        updateSlotState(slotIndex) {
          it.copy(
            isPlaying = false,
            isBuffering = false,
            errorMessage = friendly,
          )
        }
      }
    }
    slotListeners[slotIndex] = listener
    player.addListener(listener)
  }

  private fun applySlotAbrCap(slotIndex: Int, layout: MultiViewLayout) {
    val selector = trackSelectors[slotIndex] ?: return
    val maxHeight = when (layout) {
      MultiViewLayout.SPLIT_4 -> 540
      MultiViewLayout.SPLIT_3 -> if (slotIndex == 0) 720 else 540
      MultiViewLayout.SPLIT_2 -> 720
      MultiViewLayout.SINGLE -> 1080
    }
    selector.parameters = selector.buildUponParameters()
      .setMaxVideoSize(Int.MAX_VALUE, maxHeight)
      .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
      .build()
  }

  private fun applyAudioVolumes() {
    val activeAudio = _state.value.activeAudioSlotIndex
    for (i in 0 until MAX_SLOTS) {
      players[i]?.volume = if (i == activeAudio) 1f else 0f
    }
  }

  private fun isDecoderFailure(error: PlaybackException): Boolean {
    if (error.errorCode in 4000..4999 || error.errorCode in 7000..7999) {
      return true
    }
    var cause: Throwable? = error.cause
    var depth = 0
    while (cause != null && depth < 5) {
      val name = cause.javaClass.simpleName
      if (
        cause is IllegalStateException ||
        name.contains("MediaCodec", ignoreCase = true) ||
        name.contains("Decoder", ignoreCase = true) ||
        cause.message?.contains("MediaCodec", ignoreCase = true) == true
      ) {
        return true
      }
      cause = cause.cause
      depth++
    }
    return false
  }

  private fun releaseSlotPlayer(slotIndex: Int, resetFlags: Boolean = true) {
    val p = players[slotIndex]
    if (p != null) {
      slotListeners[slotIndex]?.let { p.removeListener(it) }
      slotListeners[slotIndex] = null
      p.stop()
      p.release()
      players[slotIndex] = null
      trackSelectors[slotIndex] = null
    }
    if (resetFlags) {
      forceSwDecoder[slotIndex] = false
      triedFormatFallback[slotIndex] = false
      formatOverrides[slotIndex] = FormatOverride.AUTO
    }
  }

  private fun publishPlayerList() {
    _playerListFlow.value = players.toList()
  }

  private fun updateSlotState(slotIndex: Int, transform: (MultiViewSlotState) -> MultiViewSlotState) {
    _state.update { cur ->
      cur.copy(
        slots = cur.slots.mapIndexed { idx, s -> if (idx == slotIndex) transform(s) else s },
      )
    }
  }

  private fun shouldPreferHlsForUrl(url: String): Boolean {
    val lower = url.lowercase(Locale.ROOT)
    val pathNoQuery = lower.substringBefore('?')
    if (pathNoQuery.endsWith(".m3u8") || pathNoQuery.endsWith(".m3u") || pathNoQuery.endsWith(".mpd") || pathNoQuery.endsWith(".ts") || pathNoQuery.endsWith(".mp4")) {
      return false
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

  private fun buildMediaSource(channel: Channel, override: FormatOverride): MediaSource {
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

    val builder = MediaItem.Builder()
      .setUri(channel.streamUrl)
      .setMediaId("mv_${channel.id}")

    return when (override) {
      FormatOverride.FORCE_HLS -> {
        val item = builder.setMimeType(MimeTypes.APPLICATION_M3U8).build()
        HlsMediaSource.Factory(dataSourceFactory)
          .setAllowChunklessPreparation(true)
          .createMediaSource(item)
      }
      FormatOverride.FORCE_PROGRESSIVE -> {
        ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(builder.build())
      }
      FormatOverride.AUTO -> {
        DefaultMediaSourceFactory(dataSourceFactory).createMediaSource(builder.build())
      }
    }
  }
}
