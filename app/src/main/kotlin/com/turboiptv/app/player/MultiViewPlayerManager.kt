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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.Locale

/**
 * Manages up to 4 concurrent ExoPlayer instances for 2 / 3 / 4 split-screen Multi-View.
 *
 * Key optimizations for smooth simultaneous playback on phones & Android TV Boxes (including 2 GB RAM boxes):
 * - Only the active audio slot outputs volume (1.0f); all other slots run muted (0.0f) without stealing audio focus.
 * - Supports instant Mute All toggle without dropping streams.
 * - Lean buffer byte cap (6 MB/slot in 3-4 screen mode) + staggered launch (160ms) prevents TV Box OOM & CPU spikes.
 * - Adaptive ABR resolution cap per slot (720p on primary / 2-3 screen, 540p on secondary & 4-screen).
 * - Automatic per-slot SW decoder fallback when hardware codec slots run out on mid-range phones & TV Boxes.
 * - Automatic per-slot silent Auto-Reconnect (3s -> 6s -> 12s) on transient network/HTTP/live-window drops.
 * - Automatic HLS <-> Progressive fallback for extensionless redirecting IPTV URLs (TV360, CCTV5, proxies...).
 */
@OptIn(UnstableApi::class)
class MultiViewPlayerManager(
  private val context: Context,
  private val okHttpClientProvider: () -> OkHttpClient,
  private val scope: CoroutineScope,
  private val onChannelConfirmedLive: (Channel) -> Unit = {},
  private val onSlotsChanged: (MultiViewLayout, List<String>) -> Unit = { _, _ -> },
) {
  companion object {
    const val MAX_SLOTS = 4
    const val MAX_RECONNECT_ATTEMPTS = 3
    private val RECONNECT_DELAYS_MS = longArrayOf(3000L, 6000L, 12000L)
    private const val STAGGER_LAUNCH_STEP_MS = 160L

    fun reconnectDelayMsForAttempt(attempt: Int): Long {
      if (attempt <= 0) return RECONNECT_DELAYS_MS[0]
      return RECONNECT_DELAYS_MS[(attempt - 1).coerceIn(0, RECONNECT_DELAYS_MS.lastIndex)]
    }

    /**
     * Builds initial slot assignments when switching to [targetLayout], preserving currently open slots,
     * restoring saved Multi-View combo slots when entering fresh, and auto-filling any empty slots
     * with distinct channels from [catalog].
     */
    fun resolveSlotChannels(
      targetLayout: MultiViewLayout,
      currentSlots: List<Channel?>,
      activeChannel: Channel?,
      catalog: List<Channel>,
      savedSlotChannels: List<Channel?> = emptyList(),
    ): List<Channel?> {
      val needed = targetLayout.slotCount.coerceIn(0, MAX_SLOTS)
      val out = MutableList<Channel?>(MAX_SLOTS) { idx -> currentSlots.getOrNull(idx) }
      if (needed <= 0) return out

      if (out[0] == null) {
        out[0] = activeChannel ?: savedSlotChannels.firstOrNull { it != null }
      }
      val usedUrls = out.take(needed).mapNotNull { it?.streamUrl }.toMutableSet()

      // First try filling empty slots from the user's saved Multi-View combo
      val savedPool = savedSlotChannels.filterNotNull().distinctBy { it.streamUrl }
      var savedCursor = 0
      for (slotIdx in 0 until needed) {
        if (out[slotIdx] != null) continue
        while (savedCursor < savedPool.size && savedPool[savedCursor].streamUrl in usedUrls) {
          savedCursor++
        }
        if (savedCursor < savedPool.size) {
          val picked = savedPool[savedCursor]
          out[slotIdx] = picked
          usedUrls.add(picked.streamUrl)
          savedCursor++
        }
      }

      // Fill any remaining empty slots from the active catalog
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
  private val reconnectJobs = arrayOfNulls<Job>(MAX_SLOTS)
  private val slotLaunchJobs = arrayOfNulls<Job>(MAX_SLOTS)
  private val reconnectAttempts = IntArray(MAX_SLOTS)

  private val _state = MutableStateFlow(MultiViewUiState())
  val state: StateFlow<MultiViewUiState> = _state.asStateFlow()

  private val _playerListFlow = MutableStateFlow<List<ExoPlayer?>>(List(MAX_SLOTS) { null })
  val playerListFlow: StateFlow<List<ExoPlayer?>> = _playerListFlow.asStateFlow()

  private var hardwareDecodingPreferred: Boolean = true
  private var autoReconnectEnabled: Boolean = true
  private var pausedByLifecycle: Boolean = false

  fun updatePlaybackPreferences(
    hardwareDecoding: Boolean,
    autoReconnect: Boolean,
  ) {
    hardwareDecodingPreferred = hardwareDecoding
    autoReconnectEnabled = autoReconnect
  }

  fun enterOrChangeLayout(
    targetLayout: MultiViewLayout,
    activeChannel: Channel?,
    catalog: List<Channel>,
    savedSlotChannels: List<Channel?> = emptyList(),
  ) {
    if (targetLayout == MultiViewLayout.SINGLE) {
      exitMultiView()
      return
    }

    pausedByLifecycle = false
    val wasAlreadyActive = _state.value.isActive
    val currentChannels = if (wasAlreadyActive) {
      _state.value.slots.map { it.channel }
    } else {
      List(MAX_SLOTS) { null }
    }
    val resolvedChannels = resolveSlotChannels(
      targetLayout = targetLayout,
      currentSlots = currentChannels,
      activeChannel = activeChannel,
      catalog = catalog,
      savedSlotChannels = savedSlotChannels,
    )
    val clampedAudioIdx = _state.value.activeAudioSlotIndex.coerceIn(0, targetLayout.slotCount - 1)

    // Release players beyond the requested slot count
    for (idx in targetLayout.slotCount until MAX_SLOTS) {
      releaseSlotPlayer(idx, resetFlags = true)
    }

    _state.update { cur ->
      cur.copy(
        layout = targetLayout,
        activeAudioSlotIndex = clampedAudioIdx,
        pickingForSlotIndex = cur.pickingForSlotIndex?.takeIf { it < targetLayout.slotCount },
        swapSourceSlotIndex = null,
        slots = List(MAX_SLOTS) { idx ->
          val existing = cur.slots[idx]
          if (idx < targetLayout.slotCount) {
            val targetCh = resolvedChannels[idx]
            val sameAsBefore = wasAlreadyActive &&
              existing.channel?.id == targetCh?.id &&
              existing.channel?.streamUrl == targetCh?.streamUrl
            if (sameAsBefore) {
              existing.copy(channel = targetCh)
            } else {
              MultiViewSlotState(
                index = idx,
                channel = targetCh,
                isBuffering = targetCh != null,
              )
            }
          } else {
            MultiViewSlotState(index = idx, channel = existing.channel)
          }
        },
      )
    }

    // Start or refresh each active slot with subtle stagger on new slots for TV Box CPU/TLS stability
    var freshLaunchIndex = 0
    for (idx in 0 until targetLayout.slotCount) {
      val targetCh = resolvedChannels[idx]
      val prevCh = currentChannels[idx]
      val existingPlayer = players[idx]
      if (targetCh == null) {
        releaseSlotPlayer(idx, resetFlags = true)
      } else if (existingPlayer == null || prevCh?.id != targetCh.id || prevCh.streamUrl != targetCh.streamUrl) {
        cancelSlotJobs(idx)
        val delayMs = freshLaunchIndex * STAGGER_LAUNCH_STEP_MS
        freshLaunchIndex++
        if (delayMs == 0L) {
          playChannelInSlot(idx, targetCh)
        } else {
          slotLaunchJobs[idx] = scope.launch {
            delay(delayMs)
            val stateNow = _state.value
            val stillTarget = stateNow.isActive &&
              idx < stateNow.layout.slotCount &&
              stateNow.slots.getOrNull(idx)?.channel?.id == targetCh.id
            if (stillTarget && !pausedByLifecycle) {
              playChannelInSlot(idx, targetCh)
            }
          }
        }
      } else {
        applySlotAbrCap(idx, targetLayout)
        if (!existingPlayer.isPlaying && existingPlayer.playbackState != Player.STATE_BUFFERING) {
          existingPlayer.playWhenReady = true
        }
      }
    }
    applyAudioVolumes()
    publishPlayerList()
    notifySlotsPersisted()
  }

  /**
   * Launches Multi-View directly with a specific list of 2..4 candidate channels (e.g. from Match Finder
   * "Soi 4 kênh cùng lúc") without requiring manual slot assignment.
   */
  fun enterWithCustomChannels(channels: List<Channel>) {
    val distinct = channels.distinctBy { it.streamUrl }.take(MAX_SLOTS)
    if (distinct.size < 2) return
    val targetLayout = when (distinct.size) {
      2 -> MultiViewLayout.SPLIT_2
      3 -> MultiViewLayout.SPLIT_3
      else -> MultiViewLayout.SPLIT_4
    }

    pausedByLifecycle = false
    for (idx in 0 until MAX_SLOTS) {
      releaseSlotPlayer(idx, resetFlags = true)
    }

    _state.update { cur ->
      cur.copy(
        layout = targetLayout,
        activeAudioSlotIndex = 0,
        isAllMuted = false,
        pickingForSlotIndex = null,
        swapSourceSlotIndex = null,
        slots = List(MAX_SLOTS) { idx ->
          val ch = distinct.getOrNull(idx)
          MultiViewSlotState(
            index = idx,
            channel = ch,
            isBuffering = ch != null,
          )
        },
      )
    }

    distinct.forEachIndexed { idx, ch ->
      cancelSlotJobs(idx)
      val delayMs = idx * STAGGER_LAUNCH_STEP_MS
      if (delayMs == 0L) {
        playChannelInSlot(idx, ch)
      } else {
        slotLaunchJobs[idx] = scope.launch {
          delay(delayMs)
          val stateNow = _state.value
          val stillTarget = stateNow.isActive &&
            idx < stateNow.layout.slotCount &&
            stateNow.slots.getOrNull(idx)?.channel?.id == ch.id
          if (stillTarget && !pausedByLifecycle) {
            playChannelInSlot(idx, ch)
          }
        }
      }
    }
    applyAudioVolumes()
    publishPlayerList()
  }

  fun setSlotChannel(slotIndex: Int, channel: Channel) {
    if (slotIndex !in 0 until MAX_SLOTS) return
    cancelSlotJobs(slotIndex)
    reconnectAttempts[slotIndex] = 0
    _state.update { cur ->
      cur.copy(
        pickingForSlotIndex = null,
        swapSourceSlotIndex = null,
        slots = cur.slots.mapIndexed { idx, s ->
          if (idx == slotIndex) {
            s.copy(
              channel = channel,
              errorMessage = null,
              reconnectAttempt = 0,
              isBuffering = true,
              isPlaying = false,
            )
          } else {
            s
          }
        },
      )
    }
    playChannelInSlot(slotIndex, channel)
    applyAudioVolumes()
    notifySlotsPersisted()
  }

  fun selectAudioSlot(slotIndex: Int) {
    val count = _state.value.layout.slotCount
    if (slotIndex !in 0 until count) return
    _state.update {
      it.copy(
        activeAudioSlotIndex = slotIndex,
        isAllMuted = false,
      )
    }
    applyAudioVolumes()
  }

  fun toggleMuteAll(): Boolean {
    val nextMuted = !_state.value.isAllMuted
    _state.update { it.copy(isAllMuted = nextMuted) }
    applyAudioVolumes()
    return nextMuted
  }

  fun wakeControlsOverlay() {
    _state.update { it.copy(controlsWakeTick = it.controlsWakeTick + 1) }
  }

  /**
   * Unified Swap UX across 2 MH, 3 MH, and 4 MH:
   * - 2 MH: immediately swaps Slot 1 <-> Slot 2 in 1 tap.
   * - 3 MH: tapping Swap on Slot 2/3 immediately promotes it to Main (Slot 1) in 1 tap;
   *   tapping Swap on Slot 1 enters 2-tap swap mode.
   * - 4 MH: 2-tap swap between any pair of slots without re-buffering!
   */
  fun handleSwapAction(slotIndex: Int) {
    val cur = _state.value
    val count = cur.layout.slotCount
    if (slotIndex !in 0 until count) return

    when (cur.layout) {
      MultiViewLayout.SPLIT_2 -> {
        swapSlots(0, 1)
      }
      MultiViewLayout.SPLIT_3 -> {
        val pending = cur.swapSourceSlotIndex
        if (pending == null && slotIndex != 0) {
          swapSlots(0, slotIndex)
        } else if (pending == null) {
          _state.update { it.copy(swapSourceSlotIndex = slotIndex) }
        } else if (pending == slotIndex) {
          _state.update { it.copy(swapSourceSlotIndex = null) }
        } else {
          swapSlots(pending, slotIndex)
        }
      }
      MultiViewLayout.SPLIT_4 -> {
        val pending = cur.swapSourceSlotIndex
        when {
          pending == null -> _state.update { it.copy(swapSourceSlotIndex = slotIndex) }
          pending == slotIndex -> _state.update { it.copy(swapSourceSlotIndex = null) }
          else -> swapSlots(pending, slotIndex)
        }
      }
      MultiViewLayout.SINGLE -> Unit
    }
  }

  fun cancelSwapSelection() {
    if (_state.value.swapSourceSlotIndex != null) {
      _state.update { it.copy(swapSourceSlotIndex = null) }
    }
  }

  fun swapSlots(slotA: Int, slotB: Int) {
    val count = _state.value.layout.slotCount
    if (slotA !in 0 until count || slotB !in 0 until count || slotA == slotB) return
    val chA = _state.value.slots[slotA].channel
    val chB = _state.value.slots[slotB].channel
    if (chA == null && chB == null) return

    // Cancel any pending reconnect timers before index swap (re-triggered cleanly if still needed)
    cancelSlotJobs(slotA)
    cancelSlotJobs(slotB)

    // Swap players & codec/format state cleanly in-place WITHOUT tearing down decoders or re-buffering!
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

    val tmpReconnect = reconnectAttempts[slotA]
    reconnectAttempts[slotA] = reconnectAttempts[slotB]
    reconnectAttempts[slotB] = tmpReconnect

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
        swapSourceSlotIndex = null,
        slots = newSlots,
      )
    }

    val layout = _state.value.layout
    applySlotAbrCap(slotA, layout)
    applySlotAbrCap(slotB, layout)
    applyAudioVolumes()
    publishPlayerList()
    notifySlotsPersisted()
  }

  fun retrySlot(slotIndex: Int) {
    val ch = _state.value.slots.getOrNull(slotIndex)?.channel ?: return
    cancelSlotJobs(slotIndex)
    reconnectAttempts[slotIndex] = 0
    playChannelInSlot(slotIndex, ch, preserveFormatOverride = false, resetReconnectCounter = true)
  }

  fun openChannelPicker(slotIndex: Int) {
    if (slotIndex !in 0 until _state.value.layout.slotCount) return
    _state.update { it.copy(pickingForSlotIndex = slotIndex, swapSourceSlotIndex = null) }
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
      cancelSlotJobs(i)
      players[i]?.playWhenReady = false
    }
  }

  fun resumeFromLifecycle() {
    if (!_state.value.isActive || !pausedByLifecycle) return
    pausedByLifecycle = false
    val count = _state.value.layout.slotCount
    for (i in 0 until count) {
      val existingPlayer = players[i]
      val ch = _state.value.slots.getOrNull(i)?.channel
      if (existingPlayer != null) {
        existingPlayer.playWhenReady = true
      } else if (ch != null) {
        playChannelInSlot(i, ch)
      }
    }
    applyAudioVolumes()
  }

  fun exitMultiView() {
    pausedByLifecycle = false
    for (i in 0 until MAX_SLOTS) {
      releaseSlotPlayer(i, resetFlags = true)
    }
    _state.update { cur ->
      cur.copy(
        layout = MultiViewLayout.SINGLE,
        isAllMuted = false,
        pickingForSlotIndex = null,
        swapSourceSlotIndex = null,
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
    resetReconnectCounter: Boolean = true,
  ) {
    if (resetReconnectCounter) {
      reconnectAttempts[slotIndex] = 0
    }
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
        reconnectAttempt = if (resetReconnectCounter) 0 else it.reconnectAttempt,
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

    // Lean buffer duration & byte ceiling keeps 3-4 simultaneous HD streams safe on 2 GB RAM Android TV Boxes
    val targetBytes = if (_state.value.layout.slotCount >= 3) {
      6 * 1024 * 1024
    } else {
      C.DEFAULT_BUFFER_SEGMENT_SIZE * 160
    }
    val loadControl = DefaultLoadControl.Builder()
      .setBufferDurationsMs(
        /* minBufferMs = */ 2500,
        /* maxBufferMs = */ 8000,
        /* bufferForPlaybackMs = */ 800,
        /* bufferForPlaybackAfterRebufferMs = */ 1500,
      )
      .setTargetBufferBytes(targetBytes)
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
        if (isPlaying) {
          reconnectJobs[slotIndex]?.cancel()
          reconnectJobs[slotIndex] = null
          reconnectAttempts[slotIndex] = 0
          _state.value.slots.getOrNull(slotIndex)?.channel?.let { ch ->
            onChannelConfirmedLive(ch)
          }
        }
        updateSlotState(slotIndex) {
          it.copy(
            isPlaying = isPlaying,
            reconnectAttempt = if (isPlaying) 0 else it.reconnectAttempt,
            errorMessage = if (isPlaying) null else it.errorMessage,
          )
        }
      }

      override fun onPlaybackStateChanged(playbackState: Int) {
        updateSlotState(slotIndex) {
          it.copy(
            isBuffering = playbackState == Player.STATE_BUFFERING || it.reconnectAttempt > 0,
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
          playChannelInSlot(
            slotIndex = slotIndex,
            channel = ch,
            preserveFormatOverride = true,
            resetReconnectCounter = false,
          )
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
            playChannelInSlot(
              slotIndex = slotIndex,
              channel = ch,
              preserveFormatOverride = true,
              resetReconnectCounter = false,
            )
            return
          }
          if (manifestMalformed && formatOverrides[slotIndex] == FormatOverride.FORCE_HLS) {
            triedFormatFallback[slotIndex] = true
            formatOverrides[slotIndex] = FormatOverride.FORCE_PROGRESSIVE
            playChannelInSlot(
              slotIndex = slotIndex,
              channel = ch,
              preserveFormatOverride = true,
              resetReconnectCounter = false,
            )
            return
          }
        }

        // 3. Per-slot silent Auto-Reconnect (3s -> 6s -> 12s) for transient network/HTTP/live-window drops
        if (
          autoReconnectEnabled &&
          !pausedByLifecycle &&
          isTransientReconnectableError(error) &&
          reconnectAttempts[slotIndex] < MAX_RECONNECT_ATTEMPTS
        ) {
          val attempt = ++reconnectAttempts[slotIndex]
          val delayMs = reconnectDelayMsForAttempt(attempt)
          reconnectJobs[slotIndex]?.cancel()
          updateSlotState(slotIndex) {
            it.copy(
              isPlaying = false,
              isBuffering = true,
              reconnectAttempt = attempt,
              errorMessage = null,
            )
          }
          reconnectJobs[slotIndex] = scope.launch {
            delay(delayMs)
            val cur = _state.value
            val stillSameChannel = cur.isActive &&
              slotIndex < cur.layout.slotCount &&
              cur.slots.getOrNull(slotIndex)?.channel?.id == ch.id
            if (stillSameChannel && !pausedByLifecycle) {
              playChannelInSlot(
                slotIndex = slotIndex,
                channel = ch,
                preserveFormatOverride = false,
                resetReconnectCounter = false,
              )
            }
          }
          return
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
            reconnectAttempt = 0,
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
    val cur = _state.value
    val activeAudio = cur.activeAudioSlotIndex
    val allMuted = cur.isAllMuted
    for (i in 0 until MAX_SLOTS) {
      players[i]?.volume = if (!allMuted && i == activeAudio) 1f else 0f
    }
  }

  private fun isTransientReconnectableError(error: PlaybackException): Boolean {
    return when (error.errorCode) {
      PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
      PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
      PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
      PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
      PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
      PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW,
      PlaybackException.ERROR_CODE_TIMEOUT -> true
      else -> error.errorCode in 2000..2999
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

  private fun cancelSlotJobs(slotIndex: Int) {
    reconnectJobs[slotIndex]?.cancel()
    reconnectJobs[slotIndex] = null
    slotLaunchJobs[slotIndex]?.cancel()
    slotLaunchJobs[slotIndex] = null
  }

  private fun releaseSlotPlayer(slotIndex: Int, resetFlags: Boolean = true) {
    if (resetFlags) {
      cancelSlotJobs(slotIndex)
    }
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
      reconnectAttempts[slotIndex] = 0
    }
  }

  private fun notifySlotsPersisted() {
    val cur = _state.value
    if (!cur.isActive) return
    val ids = cur.slots.mapNotNull { it.channel?.id }
    onSlotsChanged(cur.layout, ids)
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
