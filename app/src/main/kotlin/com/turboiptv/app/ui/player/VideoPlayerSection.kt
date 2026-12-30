package com.turboiptv.app.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.turboiptv.app.R
import com.turboiptv.app.model.AudioTrackOption
import com.turboiptv.app.model.Channel
import com.turboiptv.app.model.ChannelEpgStatus
import com.turboiptv.app.model.ChannelHealth
import com.turboiptv.app.model.LiveTranslationState
import com.turboiptv.app.model.PlayerPlaybackState
import com.turboiptv.app.model.SubtitleTrackOption
import com.turboiptv.app.model.TranslationSettings
import com.turboiptv.app.model.VideoAspectRatio
import com.turboiptv.app.model.VideoHudInfo
import com.turboiptv.app.model.VideoQualityOption
import com.turboiptv.app.ui.components.ChannelLogoTile
import com.turboiptv.app.ui.components.neonCyanGlow
import com.turboiptv.app.ui.theme.TurboCyan
import com.turboiptv.app.ui.theme.TurboCyanBright
import com.turboiptv.app.ui.theme.TurboDivider
import com.turboiptv.app.ui.theme.TurboLiveRed
import com.turboiptv.app.ui.theme.TurboOnCyan
import com.turboiptv.app.ui.theme.TurboSurfaceCard
import com.turboiptv.app.ui.theme.TurboSurfaceCardSelected
import com.turboiptv.app.ui.theme.TurboSurfaceElevated
import com.turboiptv.app.ui.theme.TurboTextMuted
import com.turboiptv.app.ui.theme.TurboTextPrimary
import com.turboiptv.app.ui.theme.TurboTextSecondary
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private enum class SwipeGestureType {
  BRIGHTNESS,
  VOLUME,
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerSection(
  player: ExoPlayer?,
  channel: Channel?,
  channelEpg: ChannelEpgStatus?,
  drawerChannels: List<Channel>,
  drawerCategories: List<String>,
  selectedCategory: String,
  playbackState: PlayerPlaybackState,
  aspectRatio: VideoAspectRatio,
  showHud: Boolean,
  isFullscreen: Boolean,
  fillContainer: Boolean = false,
  drawerOpen: Boolean,
  isInPipMode: Boolean,
  isInitialLoading: Boolean = false,
  sleepTimerRemainingSec: Long,
  tvNumberInput: String,
  channelZapBannerTick: Int,
  channelIndexLabel: String,
  translationSettings: TranslationSettings,
  translationState: LiveTranslationState,
  onDrawerOpenChange: (Boolean) -> Unit,
  onSelectChannel: (Channel) -> Unit,
  onSelectCategory: (String) -> Unit,
  onPrevChannel: () -> Unit,
  onNextChannel: () -> Unit,
  onTogglePlayPause: () -> Unit,
  onStop: () -> Unit,
  onRetry: () -> Unit,
  onCancelReconnect: () -> Unit,
  onSeekFraction: (Float) -> Unit,
  onSelectQuality: (VideoQualityOption) -> Unit,
  onSelectAudioTrack: (AudioTrackOption) -> Unit,
  onSelectSubtitleTrack: (SubtitleTrackOption) -> Unit,
  onToggleMute: () -> Unit,
  onSetMuted: (Boolean) -> Unit,
  onToggleFullscreen: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenDiscovery: () -> Unit,
  onOpenMatchFinder: () -> Unit = {},
  onOpenMultiView: () -> Unit = {},
  onVoiceSearchClick: () -> Unit,
  onEnterPip: () -> Unit,
  onCycleAspectRatio: () -> Unit,
  onSetSleepTimerMinutes: (Int) -> Unit,
  onUpdateTranslationSettings: ((TranslationSettings) -> TranslationSettings) -> Unit,
  onRequestMicPermission: () -> Unit,
  onTestTranslation: () -> Unit,
  epgLookup: (Channel) -> ChannelEpgStatus?,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val activity = remember(context) { context.findActivity() }
  val audioManager = remember(context) {
    context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  }

  val latestIsMuted = rememberUpdatedState(playbackState.isMuted)
  val latestSetMuted = rememberUpdatedState(onSetMuted)

  var controlsVisible by remember { mutableStateOf(false) }
  var qualityMenuExpanded by remember { mutableStateOf(false) }
  var showTrackDialog by remember { mutableStateOf(false) }
  var showSleepTimerDialog by remember { mutableStateOf(false) }
  var showTranslationDialog by remember { mutableStateOf(false) }
  var isLocked by remember { mutableStateOf(false) }
  var lockHintVisible by remember { mutableStateOf(false) }
  var zapOsdVisible by remember { mutableStateOf(false) }
  var interactionCounter by remember { mutableIntStateOf(0) }

  val latestLocked = rememberUpdatedState(isLocked)
  val latestDrawerOpen = rememberUpdatedState(drawerOpen)
  val latestOnDrawerChange = rememberUpdatedState(onDrawerOpenChange)
  val latestPip = rememberUpdatedState(isInPipMode)

  // Swipe gesture overlay state (left = brightness, right = volume)
  var activeGestureType by remember { mutableStateOf<SwipeGestureType?>(null) }
  var gesturePercent by remember { mutableFloatStateOf(0.5f) }
  var isDraggingGesture by remember { mutableStateOf(false) }
  var gestureHudVisible by remember { mutableStateOf(false) }
  var gestureEventTick by remember { mutableIntStateOf(0) }

  // Only show controls when user taps the video; auto-hide after 3.5s
  LaunchedEffect(
    controlsVisible,
    qualityMenuExpanded,
    showTrackDialog,
    showSleepTimerDialog,
    showTranslationDialog,
    drawerOpen,
    interactionCounter,
  ) {
    if (controlsVisible && !qualityMenuExpanded && !showTrackDialog && !showSleepTimerDialog && !showTranslationDialog && !drawerOpen) {
      delay(3500L)
      controlsVisible = false
    }
  }

  // Auto-hide lock button hint after 2.5s
  LaunchedEffect(lockHintVisible, interactionCounter) {
    if (lockHintVisible) {
      delay(2500L)
      lockHintVisible = false
    }
  }

  // Auto-hide brightness/volume swipe indicator shortly after finger lifts
  LaunchedEffect(isDraggingGesture, gestureEventTick) {
    if (!isDraggingGesture && gestureHudVisible) {
      delay(800L)
      gestureHudVisible = false
    }
  }

  // Reset transient overlays when toggling fullscreen or entering PiP
  LaunchedEffect(isFullscreen, isInPipMode) {
    controlsVisible = false
    qualityMenuExpanded = false
    if (!isFullscreen || isInPipMode) {
      isLocked = false
      lockHintVisible = false
      zapOsdVisible = false
    }
  }

  // Brief TV Channel Zap Info Banner when switching channels via remote CH+/CH- or number keys
  LaunchedEffect(channelZapBannerTick) {
    if (channelZapBannerTick > 0 && isFullscreen && !isInPipMode) {
      zapOsdVisible = true
      delay(3000L)
      zapOsdVisible = false
    }
  }

  val containerModifier = if (isFullscreen || isInPipMode || fillContainer) {
    modifier
      .fillMaxSize()
      .background(Color.Black)
  } else {
    modifier
      .fillMaxWidth()
      .aspectRatio(16f / 9f)
      .background(Color.Black)
  }

  BoxWithConstraints(
    modifier = containerModifier
      .pointerInput(isFullscreen, isInPipMode) {
        detectTapGestures(
          onTap = {
            if (latestPip.value) return@detectTapGestures
            if (latestDrawerOpen.value) {
              latestOnDrawerChange.value(false)
              return@detectTapGestures
            }
            if (latestLocked.value) {
              lockHintVisible = !lockHintVisible
              interactionCounter++
              return@detectTapGestures
            }
            controlsVisible = !controlsVisible
            interactionCounter++
          },
          onDoubleTap = {
            if (!latestPip.value && !latestLocked.value && !latestDrawerOpen.value) {
              onToggleFullscreen()
            }
          },
        )
      }
      .pointerInput(isFullscreen, isInPipMode) {
        var gestureMode: SwipeGestureType? = null
        var currentLevel = 0.5f
        var maxStreamVol = 15

        detectVerticalDragGestures(
          onDragStart = { startOffset ->
            if (latestPip.value || latestLocked.value || latestDrawerOpen.value) {
              gestureMode = null
              return@detectVerticalDragGestures
            }
            val isLeftSide = startOffset.x < (size.width / 2f)
            gestureMode = if (isLeftSide) SwipeGestureType.BRIGHTNESS else SwipeGestureType.VOLUME
            activeGestureType = gestureMode
            isDraggingGesture = true
            gestureHudVisible = true
            gestureEventTick++

            if (gestureMode == SwipeGestureType.BRIGHTNESS) {
              val windowBrightness = activity?.window?.attributes?.screenBrightness ?: -1f
              currentLevel = if (windowBrightness in 0f..1f) {
                windowBrightness
              } else {
                val sysBrightness = runCatching {
                  Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
                }.getOrDefault(128)
                (sysBrightness / 255f).coerceIn(0.01f, 1f)
              }
              gesturePercent = currentLevel
            } else {
              maxStreamVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
              val curVol = if (latestIsMuted.value) 0 else audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
              currentLevel = (curVol.toFloat() / maxStreamVol.toFloat()).coerceIn(0f, 1f)
              gesturePercent = currentLevel
            }
          },
          onVerticalDrag = { change, dragAmount ->
            val mode = gestureMode ?: return@detectVerticalDragGestures
            change.consume()

            val dragSpan = (size.height * 0.80f).coerceAtLeast(160f)
            val delta = -dragAmount / dragSpan

            if (mode == SwipeGestureType.BRIGHTNESS) {
              currentLevel = (currentLevel + delta).coerceIn(0.01f, 1f)
              gesturePercent = currentLevel
              activity?.window?.let { win ->
                val lp = win.attributes
                lp.screenBrightness = currentLevel
                win.attributes = lp
              }
            } else {
              currentLevel = (currentLevel + delta).coerceIn(0f, 1f)
              gesturePercent = currentLevel
              val targetStep = (currentLevel * maxStreamVol).roundToInt().coerceIn(0, maxStreamVol)
              if (targetStep > 0 && latestIsMuted.value) {
                latestSetMuted.value(false)
              }
              if (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) != targetStep) {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
              }
            }
            gestureEventTick++
          },
          onDragEnd = {
            isDraggingGesture = false
            gestureMode = null
            gestureEventTick++
          },
          onDragCancel = {
            isDraggingGesture = false
            gestureMode = null
            gestureEventTick++
          },
        )
      },
    contentAlignment = Alignment.Center,
  ) {
    // Video Surface constrained cleanly inside (maxWidth, maxHeight) without clipping on 20:9 landscape phones
    val videoSurfaceModifier = when (aspectRatio) {
      VideoAspectRatio.RATIO_16_9 -> {
        val targetRatio = 16f / 9f
        val fitWidth = (maxHeight * targetRatio).coerceAtMost(maxWidth)
        val fitHeight = (fitWidth / targetRatio).coerceAtMost(maxHeight)
        Modifier.size(width = fitWidth, height = fitHeight)
      }

      VideoAspectRatio.RATIO_4_3 -> {
        val targetRatio = 4f / 3f
        val fitWidth = (maxHeight * targetRatio).coerceAtMost(maxWidth)
        val fitHeight = (fitWidth / targetRatio).coerceAtMost(maxHeight)
        Modifier.size(width = fitWidth, height = fitHeight)
      }

      else -> Modifier.fillMaxSize()
    }

    val resizeMode = when (aspectRatio) {
      VideoAspectRatio.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
      VideoAspectRatio.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
      VideoAspectRatio.FILL,
      VideoAspectRatio.RATIO_16_9,
      VideoAspectRatio.RATIO_4_3,
      -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    }

    val hideNativeSubtitles = translationSettings.enabled &&
      (translationSettings.showTranslatedSubtitles || playbackState.selectedSubtitleTrackId == "off")
    val orientation = LocalConfiguration.current.orientation
    val surfaceSizeKey = "${maxWidth.value.roundToInt()}x${maxHeight.value.roundToInt()}_${orientation}_${isFullscreen}_${aspectRatio.name}"

    AndroidView(
      factory = { ctx ->
        (LayoutInflater.from(ctx).inflate(R.layout.turbo_player_view, null) as PlayerView).apply {
          layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
          useController = false
          setShutterBackgroundColor(android.graphics.Color.BLACK)
          setKeepContentOnPlayerReset(true)
          keepScreenOn = true
          this.resizeMode = resizeMode
          this.subtitleView?.visibility = if (hideNativeSubtitles) android.view.View.GONE else android.view.View.VISIBLE
          this.player = player
          addOnLayoutChangeListener { v, l, t, r, b, oldL, oldT, oldR, oldB ->
            if ((r - l) != (oldR - oldL) || (b - t) != (oldB - oldT)) {
              v.post {
                v.requestLayout()
                (v as? PlayerView)?.videoSurfaceView?.requestLayout()
              }
            }
          }
        }
      },
      update = { view ->
        var layoutDirty = false
        if (view.player !== player) {
          view.player = player
          layoutDirty = true
        }
        if (view.resizeMode != resizeMode) {
          view.resizeMode = resizeMode
          layoutDirty = true
        }
        val expectedSubVis = if (hideNativeSubtitles) android.view.View.GONE else android.view.View.VISIBLE
        if (view.subtitleView?.visibility != expectedSubVis) {
          view.subtitleView?.visibility = expectedSubVis
        }
        if (view.tag != surfaceSizeKey) {
          view.tag = surfaceSizeKey
          layoutDirty = true
        }
        if (layoutDirty) {
          view.requestLayout()
          view.videoSurfaceView?.requestLayout()
          view.post {
            view.requestLayout()
            view.videoSurfaceView?.requestLayout()
          }
        }
      },
      onReset = { view ->
        if (view.player !== player) {
          view.player = player
        }
        view.requestLayout()
      },
      onRelease = { view ->
        view.player = null
      },
      modifier = videoSurfaceModifier,
    )

    // In Picture-in-Picture mode, render ONLY clean video with zero overlays
    if (isInPipMode) return@BoxWithConstraints

    // Empty channel or startup loading placeholder backdrop
    if (channel == null) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0xFF060A10))
          .padding(horizontal = 24.dp),
      ) {
        if (isInitialLoading) {
          CircularProgressIndicator(
            color = TurboCyanBright,
            strokeWidth = 2.5.dp,
            modifier = Modifier.size(34.dp),
          )
          Spacer(Modifier.height(10.dp))
          Text(
            text = "IPTV PRO",
            color = TurboTextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
          )
        } else {
          Text(
            text = "Chưa có kênh phát",
            color = TurboTextPrimary,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.SemiBold,
          )
          Spacer(Modifier.height(4.dp))
          Text(
            text = "Vào Cài đặt để thêm link hoặc nhập tệp .M3U",
            color = TurboTextSecondary,
            fontSize = 12.sp,
          )
        }
      }
    } else if (playbackState.isStopped) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0xCC060A10)),
      ) {
        IconButton(
          onClick = onTogglePlayPause,
          modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(TurboCyan.copy(alpha = 0.2f))
            .border(1.2.dp, TurboCyan, CircleShape),
        ) {
          Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = "Phát lại",
            tint = TurboCyanBright,
            modifier = Modifier.size(30.dp),
          )
        }
        Spacer(Modifier.height(8.dp))
        Text(
          text = "Đã dừng phát • Nhấn để xem tiếp",
          color = TurboTextSecondary,
          fontSize = 12.sp,
        )
      }
    }

    // Auto-Reconnect Banner Overlay
    if (playbackState.reconnectAttempt > 0 && !playbackState.isStopped) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .neonCyanGlow(cornerRadius = 20.dp, alpha = 0.25f, spread = 5.dp)
          .clip(RoundedCornerShape(20.dp))
          .background(Color(0xDE0B131E))
          .border(1.dp, TurboCyanBright.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
          .padding(horizontal = 16.dp, vertical = 9.dp),
      ) {
        CircularProgressIndicator(
          color = TurboCyanBright,
          strokeWidth = 2.dp,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = "Đang tự kết nối lại (${playbackState.reconnectAttempt}/${playbackState.maxReconnectAttempts})...",
          color = Color.White,
          fontSize = 12.5.sp,
          fontWeight = FontWeight.Medium,
        )
        Text(
          text = "Hủy",
          color = TurboCyanBright,
          fontSize = 12.5.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onCancelReconnect)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        )
      }
    } else if (playbackState.isBuffering && playbackState.errorMessage == null && !playbackState.isStopped && channel != null) {
      CircularProgressIndicator(
        color = TurboCyanBright,
        strokeWidth = 2.5.dp,
        modifier = Modifier.size(36.dp),
      )
    }

    // Error state overlay
    if (playbackState.errorMessage != null && playbackState.reconnectAttempt == 0) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0xD9070B11))
          .padding(horizontal = 24.dp),
      ) {
        Text(
          text = playbackState.errorMessage,
          color = TurboTextPrimary,
          fontSize = 13.sp,
          fontWeight = FontWeight.Medium,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(10.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(TurboCyan)
            .clickable(onClick = onRetry)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = null,
            tint = TurboOnCyan,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text(
            text = "Thử lại",
            color = TurboOnCyan,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }

    // Optional Video Telemetry HUD
    if (showHud) {
      VideoHudOverlay(
        hud = playbackState.hudInfo,
        modifier = Modifier
          .align(Alignment.TopStart)
          .padding(
            start = if (isFullscreen) 24.dp else 10.dp,
            top = if (controlsVisible) (if (isFullscreen) 64.dp else 44.dp) else 10.dp,
          ),
      )
    }

    // Portrait compact top-right quick bar (when tapped to show controls)
    AnimatedVisibility(
      visible = !isFullscreen && controlsVisible && !isLocked && channel != null,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.TopEnd)
        .padding(top = 8.dp, end = 10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (sleepTimerRemainingSec > 0L) {
          CompactOverlayChip(
            icon = Icons.Rounded.Bedtime,
            label = formatCountdown(sleepTimerRemainingSec),
            highlighted = true,
            onClick = {
              interactionCounter++
              showSleepTimerDialog = true
            },
          )
        } else {
          CompactOverlayIconButton(
            icon = Icons.Rounded.Bedtime,
            contentDescription = "Hẹn giờ tắt",
            onClick = {
              interactionCounter++
              showSleepTimerDialog = true
            },
          )
        }

        CompactOverlayIconButton(
          icon = Icons.Rounded.Translate,
          contentDescription = "Dịch thuật (Lời nói & Chữ)",
          highlighted = translationSettings.enabled,
          onClick = {
            interactionCounter++
            showTranslationDialog = true
          },
        )

        CompactOverlayIconButton(
          icon = Icons.Rounded.Subtitles,
          contentDescription = "Âm thanh & Phụ đề",
          onClick = {
            interactionCounter++
            showTrackDialog = true
          },
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          CompactOverlayIconButton(
            icon = Icons.Rounded.PictureInPictureAlt,
            contentDescription = "Hình trong hình (PiP)",
            onClick = {
              controlsVisible = false
              onEnterPip()
            },
          )
        }
      }
    }

    // Fullscreen Top Bar (adaptive: single-line on Landscape/TV, clean 2-row on narrow Portrait Fullscreen!)
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val isCompactFullscreen = screenWidthDp < 600

    AnimatedVisibility(
      visible = isFullscreen && controlsVisible && !isLocked && !drawerOpen,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.TopCenter)
        .fillMaxWidth(),
    ) {
      val translateChipLabel = if (translationSettings.enabled) {
        when (translationSettings.engine) {
          com.turboiptv.app.model.TranslationEngine.STANDARD -> "Dịch ON"
          com.turboiptv.app.model.TranslationEngine.GEMINI_LIVE -> "Gemini AI"
          com.turboiptv.app.model.TranslationEngine.GROQ_WHISPER -> "Groq AI"
        }
      } else {
        "Dịch"
      }

      if (isCompactFullscreen) {
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .background(
              Brush.verticalGradient(
                colors = listOf(Color(0xE0000000), Color(0x99000000), Color.Transparent),
              ),
            )
            .displayCutoutPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            IconButton(
              onClick = onToggleFullscreen,
              modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color(0x77121A24)),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Thoát toàn màn hình",
                tint = Color.White,
                modifier = Modifier.size(19.dp),
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = channel?.name ?: "IPTV PRO",
                  color = Color.White,
                  fontSize = 14.5.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f, fill = false),
                )
                if (channel?.isLive == true) {
                  Box(
                    modifier = Modifier
                      .padding(start = 6.dp)
                      .clip(RoundedCornerShape(5.dp))
                      .background(TurboLiveRed)
                      .padding(horizontal = 5.dp, vertical = 1.5.dp),
                  ) {
                    Text("LIVE", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                  }
                }
              }
              channelEpg?.current?.let { nowProg ->
                Text(
                  text = "${nowProg.timeRangeText()} • ${nowProg.title}",
                  color = TurboCyanBright,
                  fontSize = 10.5.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            CompactOverlayChip(
              icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
              label = "Kênh",
              highlighted = true,
              onClick = {
                controlsVisible = false
                onDrawerOpenChange(true)
              },
            )
            CompactOverlayChip(
              icon = Icons.Rounded.Settings,
              label = null,
              highlighted = false,
              onClick = {
                controlsVisible = false
                onOpenSettings()
              },
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
          ) {
            CompactOverlayChip(
              icon = Icons.Rounded.Translate,
              label = translateChipLabel,
              highlighted = translationSettings.enabled,
              onClick = {
                interactionCounter++
                showTranslationDialog = true
              },
            )
            CompactOverlayChip(
              icon = Icons.Rounded.SportsSoccer,
              label = "Tìm trận",
              highlighted = false,
              onClick = {
                controlsVisible = false
                onOpenMatchFinder()
              },
            )
            CompactOverlayChip(
              icon = Icons.Rounded.GridView,
              label = "Chia MH",
              highlighted = false,
              onClick = {
                controlsVisible = false
                onOpenMultiView()
              },
            )
            CompactOverlayChip(
              icon = Icons.Rounded.AspectRatio,
              label = aspectRatio.label,
              highlighted = false,
              onClick = {
                interactionCounter++
                onCycleAspectRatio()
              },
            )
            CompactOverlayChip(
              icon = Icons.Rounded.Bedtime,
              label = if (sleepTimerRemainingSec > 0L) formatCountdown(sleepTimerRemainingSec) else null,
              highlighted = sleepTimerRemainingSec > 0L,
              onClick = {
                interactionCounter++
                showSleepTimerDialog = true
              },
            )
            CompactOverlayChip(
              icon = Icons.Rounded.ClosedCaption,
              label = null,
              highlighted = playbackState.selectedSubtitleTrackId != "off",
              onClick = {
                interactionCounter++
                showTrackDialog = true
              },
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
              CompactOverlayChip(
                icon = Icons.Rounded.PictureInPictureAlt,
                label = null,
                highlighted = false,
                onClick = {
                  controlsVisible = false
                  onEnterPip()
                },
              )
            }
            CompactOverlayChip(
              icon = Icons.Rounded.LockOpen,
              label = null,
              highlighted = false,
              onClick = {
                isLocked = true
                controlsVisible = false
                lockHintVisible = true
                interactionCounter++
              },
            )
          }
        }
      } else {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .background(
              Brush.verticalGradient(
                colors = listOf(Color(0xD9000000), Color.Transparent),
              ),
            )
            .displayCutoutPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
          IconButton(
            onClick = onToggleFullscreen,
            modifier = Modifier
              .size(36.dp)
              .clip(CircleShape)
              .background(Color(0x77121A24)),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Thoát toàn màn hình",
              tint = Color.White,
              modifier = Modifier.size(20.dp),
            )
          }

          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = channel?.name ?: "IPTV PRO",
                color = Color.White,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
              )
              if (channel?.isLive == true) {
                Box(
                  modifier = Modifier
                    .padding(start = 8.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(TurboLiveRed)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                  Text("LIVE", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
                }
              }
            }
            channelEpg?.current?.let { nowProg ->
              Text(
                text = "${nowProg.timeRangeText()} • ${nowProg.title}",
                color = TurboCyanBright,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          // Sleep Timer
          CompactOverlayChip(
            icon = Icons.Rounded.Bedtime,
            label = if (sleepTimerRemainingSec > 0L) formatCountdown(sleepTimerRemainingSec) else null,
            highlighted = sleepTimerRemainingSec > 0L,
            onClick = {
              interactionCounter++
              showSleepTimerDialog = true
            },
          )

          // Live Foreign-Channel Translation (Voice + Subtitles + AI Engine badge)
          CompactOverlayChip(
            icon = Icons.Rounded.Translate,
            label = translateChipLabel,
            highlighted = translationSettings.enabled,
            onClick = {
              interactionCounter++
              showTranslationDialog = true
            },
          )

          // Match Finder (Tìm trận đấu bóng đá)
          CompactOverlayChip(
            icon = Icons.Rounded.SportsSoccer,
            label = "Tìm trận",
            highlighted = false,
            onClick = {
              controlsVisible = false
              onOpenMatchFinder()
            },
          )

          // Multi-View (2 / 3 / 4 Split Screen)
          CompactOverlayChip(
            icon = Icons.Rounded.GridView,
            label = "Chia MH",
            highlighted = false,
            onClick = {
              controlsVisible = false
              onOpenMultiView()
            },
          )

          // Audio / Subtitle Track Switcher
          CompactOverlayChip(
            icon = Icons.Rounded.ClosedCaption,
            label = null,
            highlighted = playbackState.selectedSubtitleTrackId != "off",
            onClick = {
              interactionCounter++
              showTrackDialog = true
            },
          )

          // PiP Button (API 26+)
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            CompactOverlayChip(
              icon = Icons.Rounded.PictureInPictureAlt,
              label = null,
              highlighted = false,
              onClick = {
                controlsVisible = false
                onEnterPip()
              },
            )
          }

          // Screen Lock Button
          CompactOverlayChip(
            icon = Icons.Rounded.LockOpen,
            label = null,
            highlighted = false,
            onClick = {
              isLocked = true
              controlsVisible = false
              lockHintVisible = true
              interactionCounter++
            },
          )

          // Aspect Ratio Quick Cycle
          CompactOverlayChip(
            icon = Icons.Rounded.AspectRatio,
            label = aspectRatio.label,
            highlighted = false,
            onClick = {
              interactionCounter++
              onCycleAspectRatio()
            },
          )

          // Quick Channel Drawer Button
          CompactOverlayChip(
            icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
            label = "Kênh",
            highlighted = true,
            onClick = {
              controlsVisible = false
              onDrawerOpenChange(true)
            },
          )

          // Direct Settings Shortcut from Fullscreen
          CompactOverlayChip(
            icon = Icons.Rounded.Settings,
            label = null,
            highlighted = false,
            onClick = {
              controlsVisible = false
              onOpenSettings()
            },
          )
        }
      }
    }

    // Unlock Screen Floating Pill (only visible when locked and user taps)
    AnimatedVisibility(
      visible = isFullscreen && isLocked && lockHintVisible,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.CenterStart)
        .padding(start = 24.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier = Modifier
          .neonCyanGlow(cornerRadius = 22.dp, alpha = 0.35f, spread = 6.dp)
          .clip(RoundedCornerShape(22.dp))
          .background(Color(0xD90A131E))
          .border(1.2.dp, TurboCyanBright, RoundedCornerShape(22.dp))
          .clickable {
            isLocked = false
            lockHintVisible = false
            controlsVisible = true
            interactionCounter++
          }
          .padding(horizontal = 14.dp, vertical = 10.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Lock,
          contentDescription = "Mở khóa màn hình",
          tint = TurboCyanBright,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = "Mở khóa",
          color = Color.White,
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    // Only show a compact warning chip if Microphone permission is missing
    AnimatedVisibility(
      visible = isFullscreen && translationSettings.enabled && translationState.needsMicPermission && !controlsVisible && !drawerOpen && tvNumberInput.isEmpty(),
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.TopEnd)
        .padding(top = 14.dp, end = 18.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
          .clip(RoundedCornerShape(14.dp))
          .background(Color(0xD9332106))
          .border(1.dp, Color(0xFFF59E0B), RoundedCornerShape(14.dp))
          .clickable { showTranslationDialog = true }
          .padding(horizontal = 9.dp, vertical = 4.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Mic,
          contentDescription = "Cần quyền Micro",
          tint = Color(0xFFFBBF24),
          modifier = Modifier.size(13.dp),
        )
        Text(
          text = "Cấp quyền xử lý âm thanh",
          color = Color(0xFFFDE68A),
          fontSize = 10.5.sp,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }

    // Live Translated Frameless Cinema Subtitle Overlay: ONLY translated text, strictly bounded inside the video frame!
    val showTranslatedOverlay = translationState.translatedText.isNotBlank() &&
      (translationSettings.showTranslatedSubtitles || !translationSettings.enabled) &&
      !drawerOpen

    val detectedVideoAspect = remember(playbackState.hudInfo.resolution, aspectRatio, maxWidth, maxHeight) {
      when (aspectRatio) {
        VideoAspectRatio.RATIO_4_3 -> 4f / 3f
        VideoAspectRatio.RATIO_16_9 -> 16f / 9f
        VideoAspectRatio.FILL, VideoAspectRatio.ZOOM -> {
          if (maxHeight.value > 0f) (maxWidth.value / maxHeight.value).coerceIn(0.5f, 3.0f) else 16f / 9f
        }
        VideoAspectRatio.FIT -> {
          val parts = playbackState.hudInfo.resolution.split("×", "x")
          val w = parts.getOrNull(0)?.trim()?.toFloatOrNull() ?: 0f
          val h = parts.getOrNull(1)?.trim()?.toFloatOrNull() ?: 0f
          if (w > 0f && h > 0f) (w / h).coerceIn(0.5f, 3.0f) else 16f / 9f
        }
      }
    }
    val activeVideoFrameWidth = (maxHeight * detectedVideoAspect).coerceAtMost(maxWidth)
    val activeVideoFrameHeight = (activeVideoFrameWidth / detectedVideoAspect).coerceAtMost(maxHeight)
    val letterboxBottomOffset = ((maxHeight - activeVideoFrameHeight) / 2f).coerceAtLeast(0.dp)
    val maxSubtitleWidth = (activeVideoFrameWidth * 0.86f)
      .coerceAtMost(activeVideoFrameWidth - if (isFullscreen) 40.dp else 16.dp)
      .coerceAtLeast(140.dp)

    val subtitleBottomPadding = when {
      controlsVisible && !isLocked && !drawerOpen -> (if (isFullscreen) 76.dp else 54.dp).coerceAtLeast(letterboxBottomOffset + 8.dp)
      isFullscreen && zapOsdVisible -> 106.dp
      else -> letterboxBottomOffset + (if (isFullscreen) 18.dp else 8.dp)
    }
    val subtitleFontSize = when {
      !isFullscreen -> 12.5.sp
      activeVideoFrameWidth >= 820.dp -> 19.sp
      activeVideoFrameWidth >= 620.dp -> 17.sp
      else -> 15.sp
    }
    val subtitleLineHeight = when {
      !isFullscreen -> 16.5.sp
      activeVideoFrameWidth >= 820.dp -> 24.sp
      activeVideoFrameWidth >= 620.dp -> 22.sp
      else -> 19.5.sp
    }

    AnimatedVisibility(
      visible = showTranslatedOverlay,
      enter = fadeIn(tween(80)),
      exit = fadeOut(tween(140)),
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(bottom = subtitleBottomPadding),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.widthIn(max = maxSubtitleWidth),
      ) {
        CinemaSubtitleText(
          text = translationState.translatedText,
          color = Color.White,
          fontSize = subtitleFontSize,
          lineHeight = subtitleLineHeight,
          fontWeight = FontWeight.Bold,
          maxLines = 2,
          strokeWidthPx = if (isFullscreen) 6f else 4.5f,
        )
      }
    }

    // Bottom Player Control Bar (hidden by default, shows on tap)
    AnimatedVisibility(
      visible = controlsVisible && !isLocked && !drawerOpen,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth(),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(
            Brush.verticalGradient(
              colors = listOf(Color.Transparent, Color(0xCC000000)),
            ),
          )
          .then(if (isFullscreen) Modifier.displayCutoutPadding() else Modifier)
          .padding(
            horizontal = if (isFullscreen) 22.dp else 10.dp,
            vertical = if (isFullscreen) 16.dp else 8.dp,
          ),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(if (isFullscreen) 8.dp else 7.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xCC111822))
            .border(0.8.dp, Color(0x33FFFFFF), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp),
        ) {
          // Prev Channel in Fullscreen
          if (isFullscreen && drawerChannels.size > 1) {
            Icon(
              imageVector = Icons.Rounded.SkipPrevious,
              contentDescription = "Kênh trước",
              tint = Color.White,
              modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .clickable {
                  interactionCounter++
                  onPrevChannel()
                }
                .padding(2.dp),
            )
          }

          // Play / Pause
          Icon(
            imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (playbackState.isPlaying) "Tạm dừng" else "Phát",
            tint = Color.White,
            modifier = Modifier
              .size(28.dp)
              .clip(CircleShape)
              .clickable {
                interactionCounter++
                onTogglePlayPause()
              }
              .padding(3.dp),
          )

          // Next Channel in Fullscreen
          if (isFullscreen && drawerChannels.size > 1) {
            Icon(
              imageVector = Icons.Rounded.SkipNext,
              contentDescription = "Kênh tiếp",
              tint = Color.White,
              modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .clickable {
                  interactionCounter++
                  onNextChannel()
                }
                .padding(2.dp),
            )
          }

          // Stop
          Icon(
            imageVector = Icons.Rounded.Stop,
            contentDescription = "Dừng",
            tint = Color(0xFFCBD5E1),
            modifier = Modifier
              .size(26.dp)
              .clip(CircleShape)
              .clickable {
                interactionCounter++
                onStop()
              }
              .padding(4.dp),
          )

          // Sleek Progress / Live Track
          val progressFraction = remember(
            playbackState.currentPositionMs,
            playbackState.durationMs,
            playbackState.isLiveStream,
            playbackState.isStopped,
          ) {
            when {
              playbackState.isStopped -> 0f
              playbackState.durationMs > 0L -> (playbackState.currentPositionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
              playbackState.isLiveStream -> 0.55f
              else -> 0.35f
            }
          }
          val bufferedFraction = remember(
            playbackState.bufferedPositionMs,
            playbackState.durationMs,
            playbackState.isStopped,
          ) {
            if (playbackState.isStopped || playbackState.durationMs <= 0L) 0f
            else (playbackState.bufferedPositionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
          }

          Box(
            modifier = Modifier
              .weight(1f)
              .height(22.dp)
              .pointerInput(playbackState.durationMs) {
                detectTapGestures { offset ->
                  interactionCounter++
                  if (size.width > 0 && playbackState.durationMs > 0L) {
                    onSeekFraction((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                  }
                }
              },
            contentAlignment = Alignment.CenterStart,
          ) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(3.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(0x45FFFFFF)),
            ) {
              if (bufferedFraction > 0f) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth(bufferedFraction)
                    .fillMaxHeight()
                    .background(Color(0x66FFFFFF)),
                )
              }
              Box(
                modifier = Modifier
                  .fillMaxWidth(progressFraction)
                  .fillMaxHeight()
                  .background(Color.White),
              )
            }
          }

          // Glowing Cyan Quality Selector Pill
          Box {
            val pillShape = RoundedCornerShape(14.dp)
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .neonCyanGlow(cornerRadius = 14.dp, alpha = 0.34f, spread = 4.dp)
                .clip(pillShape)
                .background(Color(0xCC112A35))
                .border(1.2.dp, TurboCyanBright, pillShape)
                .clickable {
                  interactionCounter++
                  qualityMenuExpanded = true
                }
                .padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
              Text(
                text = playbackState.activeQualityLabel,
                color = Color(0xFFEAFBFF),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
              )
              Spacer(Modifier.width(2.dp))
              Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Chọn chất lượng",
                tint = TurboCyanBright,
                modifier = Modifier.size(14.dp),
              )
            }

            DropdownMenu(
              expanded = qualityMenuExpanded,
              onDismissRequest = { qualityMenuExpanded = false },
              modifier = Modifier
                .background(TurboSurfaceCard)
                .border(1.dp, TurboCyan.copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
            ) {
              val options = playbackState.availableQualities.ifEmpty {
                listOf(VideoQualityOption(id = "auto", label = "Auto (ABR)", height = Int.MAX_VALUE, isAuto = true))
              }
              options.forEach { opt ->
                val isCurrent = opt.id == playbackState.selectedQualityId
                DropdownMenuItem(
                  text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Text(
                        text = opt.label,
                        color = if (isCurrent) TurboCyanBright else TurboTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1f),
                      )
                      if (opt.bitrateBps > 0) {
                        Spacer(Modifier.width(10.dp))
                        Text(
                          text = "${opt.bitrateBps / 1000}k",
                          color = TurboTextSecondary,
                          fontSize = 11.sp,
                        )
                      }
                      if (isCurrent) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                          imageVector = Icons.Rounded.Check,
                          contentDescription = null,
                          tint = TurboCyanBright,
                          modifier = Modifier.size(16.dp),
                        )
                      }
                    }
                  },
                  onClick = {
                    qualityMenuExpanded = false
                    interactionCounter++
                    onSelectQuality(opt)
                  },
                )
              }
            }
          }

          // Volume / Mute
          Icon(
            imageVector = if (playbackState.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = if (playbackState.isMuted) "Bật âm thanh" else "Tắt âm thanh",
            tint = Color.White,
            modifier = Modifier
              .size(26.dp)
              .clip(CircleShape)
              .clickable {
                interactionCounter++
                onToggleMute()
              }
              .padding(3.dp),
          )

          // Fullscreen Toggle
          Icon(
            imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
            contentDescription = if (isFullscreen) "Thu nhỏ" else "Toàn màn hình",
            tint = Color.White,
            modifier = Modifier
              .size(28.dp)
              .clip(CircleShape)
              .clickable {
                interactionCounter++
                onToggleFullscreen()
              }
              .padding(3.dp),
          )
        }
      }
    }

    // Center Gesture HUD Overlay (Brightness on Left Swipe / Volume on Right Swipe)
    AnimatedVisibility(
      visible = gestureHudVisible && activeGestureType != null && !isLocked,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.Center),
    ) {
      activeGestureType?.let { type ->
        GestureFeedbackOverlay(
          type = type,
          percent = gesturePercent,
        )
      }
    }

    // TV Remote Channel Number Input OSD (e.g. typing "12" on TV remote)
    AnimatedVisibility(
      visible = tvNumberInput.isNotEmpty(),
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.TopEnd)
        .padding(top = 20.dp, end = 24.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .neonCyanGlow(cornerRadius = 14.dp, alpha = 0.35f, spread = 6.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(Color(0xE608111D))
          .border(1.4.dp, TurboCyanBright, RoundedCornerShape(14.dp))
          .padding(horizontal = 18.dp, vertical = 10.dp),
      ) {
        Text(
          text = "KÊNH",
          color = TurboTextSecondary,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "#$tvNumberInput",
          color = TurboCyanBright,
          fontSize = 24.sp,
          fontWeight = FontWeight.ExtraBold,
          fontFamily = FontFamily.Monospace,
        )
      }
    }

    // TV / Fullscreen Channel Zap Info Banner (responsive: never squashes vertically on narrow Portrait screens!)
    val showTvRemoteHint = screenWidthDp >= 680
    AnimatedVisibility(
      visible = isFullscreen && zapOsdVisible && !controlsVisible && !drawerOpen && channel != null,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .padding(
          horizontal = if (isCompactFullscreen) 12.dp else 28.dp,
          vertical = if (isCompactFullscreen) 16.dp else 22.dp,
        ),
    ) {
      channel?.let { ch ->
        Box(
          modifier = Modifier.fillMaxWidth(),
          contentAlignment = Alignment.Center,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .widthIn(max = 820.dp)
              .neonCyanGlow(cornerRadius = 16.dp, alpha = 0.28f, spread = 6.dp)
              .clip(RoundedCornerShape(16.dp))
              .background(Color(0xE60A121D))
              .border(1.2.dp, TurboCyanBright.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
              .padding(
                horizontal = if (isCompactFullscreen) 12.dp else 16.dp,
                vertical = if (isCompactFullscreen) 10.dp else 12.dp,
              ),
          ) {
            ChannelLogoTile(
              channel = ch,
              isSelected = true,
              width = if (isCompactFullscreen) 46.dp else 58.dp,
              height = if (isCompactFullscreen) 38.dp else 46.dp,
            )
            Spacer(Modifier.width(if (isCompactFullscreen) 10.dp else 14.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                if (channelIndexLabel.isNotBlank()) {
                  Text(
                    text = channelIndexLabel,
                    color = TurboCyanBright,
                    fontSize = if (isCompactFullscreen) 13.5.sp else 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                  )
                }
                Text(
                  text = ch.name,
                  color = Color.White,
                  fontSize = if (isCompactFullscreen) 15.sp else 17.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
              }
              Spacer(Modifier.height(4.dp))
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                if (ch.isLive) {
                  Box(
                    modifier = Modifier
                      .clip(RoundedCornerShape(4.dp))
                      .background(TurboLiveRed)
                      .padding(horizontal = 6.dp, vertical = 1.dp),
                  ) {
                    Text("LIVE", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                  }
                }
                val metaLine = buildString {
                  append("${ch.group} • ${playbackState.activeQualityLabel}")
                  channelEpg?.current?.title?.takeIf { it.isNotBlank() }?.let {
                    append(" • $it")
                  }
                }
                Text(
                  text = metaLine,
                  color = TurboTextSecondary,
                  fontSize = 11.5.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
              }
            }
            if (showTvRemoteHint) {
              Spacer(Modifier.width(12.dp))
              Text(
                text = "▲▼ Đổi kênh • OK Chọn kênh & Cài đặt",
                color = TurboTextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
              )
            }
          }
        }
      }
    }

    // Fullscreen Right-Side Quick Channel Zapping Drawer
    AnimatedVisibility(
      visible = isFullscreen && drawerOpen,
      enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
      exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
      modifier = Modifier
        .align(Alignment.CenterEnd)
        .fillMaxHeight()
        .fillMaxWidth(0.86f)
        .widthIn(max = 340.dp),
    ) {
      FullscreenChannelDrawer(
        channels = drawerChannels,
        categories = drawerCategories,
        selectedCategory = selectedCategory,
        activeChannelId = channel?.id,
        translationEnabled = translationSettings.enabled,
        epgLookup = epgLookup,
        onSelectCategory = onSelectCategory,
        onSelectChannel = { ch ->
          onSelectChannel(ch)
          onDrawerOpenChange(false)
        },
        onOpenSettings = {
          onDrawerOpenChange(false)
          onOpenSettings()
        },
        onOpenDiscovery = {
          onDrawerOpenChange(false)
          onOpenDiscovery()
        },
        onOpenTranslation = {
          onDrawerOpenChange(false)
          showTranslationDialog = true
        },
        onVoiceSearchClick = {
          onDrawerOpenChange(false)
          onVoiceSearchClick()
        },
        onClose = { onDrawerOpenChange(false) },
      )
    }
  }

  // Live Foreign-Channel Translation Dialog (Voiceover & Translated Subtitles)
  if (showTranslationDialog) {
    LiveTranslationDialog(
      settings = translationSettings,
      state = translationState,
      onUpdateSettings = onUpdateTranslationSettings,
      onRequestMicPermission = onRequestMicPermission,
      onTestTranslation = onTestTranslation,
      onDismiss = { showTranslationDialog = false },
    )
  }

  // Audio & Subtitle Track Selection Dialog
  if (showTrackDialog) {
    TrackSelectorDialog(
      audioTracks = playbackState.availableAudioTracks,
      selectedAudioId = playbackState.selectedAudioTrackId,
      subtitleTracks = playbackState.availableSubtitleTracks,
      selectedSubtitleId = playbackState.selectedSubtitleTrackId,
      onSelectAudio = {
        onSelectAudioTrack(it)
      },
      onSelectSubtitle = {
        onSelectSubtitleTrack(it)
      },
      onDismiss = { showTrackDialog = false },
    )
  }

  // Sleep Timer Picker Dialog
  if (showSleepTimerDialog) {
    SleepTimerDialog(
      remainingSec = sleepTimerRemainingSec,
      onSelectMinutes = { mins ->
        showSleepTimerDialog = false
        onSetSleepTimerMinutes(mins)
      },
      onDismiss = { showSleepTimerDialog = false },
    )
  }
}

@Composable
private fun FullscreenChannelDrawer(
  channels: List<Channel>,
  categories: List<String>,
  selectedCategory: String,
  activeChannelId: String?,
  translationEnabled: Boolean,
  epgLookup: (Channel) -> ChannelEpgStatus?,
  onSelectCategory: (String) -> Unit,
  onSelectChannel: (Channel) -> Unit,
  onOpenSettings: () -> Unit,
  onOpenDiscovery: () -> Unit,
  onOpenTranslation: () -> Unit,
  onVoiceSearchClick: () -> Unit,
  onClose: () -> Unit,
) {
  val listState = rememberLazyListState()
  val initialFocusRequester = remember { FocusRequester() }
  val activeIndex = remember(channels, activeChannelId) {
    channels.indexOfFirst { it.id == activeChannelId }.coerceAtLeast(0)
  }

  // Immediately focus active channel so TV remote Up/Down/OK works on the VERY FIRST PRESS!
  LaunchedEffect(Unit) {
    if (channels.isNotEmpty()) {
      listState.scrollToItem(activeIndex)
      delay(60L)
      runCatching { initialFocusRequester.requestFocus() }
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xF2080E17))
      .border(1.dp, TurboCyan.copy(alpha = 0.35f))
      .padding(vertical = 12.dp),
  ) {
    // Top Quick Actions Row: prominent Settings + Voice Mic + Close (all 1-press D-Pad focusable!)
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
      val settingsInt = remember { MutableInteractionSource() }
      val settingsFocused by settingsInt.collectIsFocusedAsState()
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
          .weight(1f)
          .height(36.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(if (settingsFocused) TurboCyan else Color(0xFF132634))
          .border(
            width = if (settingsFocused) 2.2.dp else 1.dp,
            color = if (settingsFocused) Color.White else TurboCyanBright.copy(alpha = 0.55f),
            shape = RoundedCornerShape(10.dp),
          )
          .clickable(interactionSource = settingsInt, indication = null, onClick = onOpenSettings)
          .padding(horizontal = 10.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Settings,
          contentDescription = "Cài đặt",
          tint = if (settingsFocused) TurboOnCyan else TurboCyanBright,
          modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
          text = "Cài đặt (${channels.size})",
          color = if (settingsFocused) TurboOnCyan else TurboTextPrimary,
          fontSize = 12.5.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
        )
      }

      val discInt = remember { MutableInteractionSource() }
      val discFocused by discInt.collectIsFocusedAsState()
      Box(
        modifier = Modifier
          .size(36.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(if (discFocused) TurboCyan else TurboSurfaceElevated)
          .border(
            width = if (discFocused) 2.2.dp else 1.dp,
            color = if (discFocused) Color.White else TurboCyan.copy(alpha = 0.45f),
            shape = RoundedCornerShape(10.dp),
          )
          .clickable(interactionSource = discInt, indication = null, onClick = onOpenDiscovery),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.TravelExplore,
          contentDescription = "Kho IPTV tự động",
          tint = if (discFocused) TurboOnCyan else TurboCyanBright,
          modifier = Modifier.size(18.dp),
        )
      }

      val trInt = remember { MutableInteractionSource() }
      val trFocused by trInt.collectIsFocusedAsState()
      Box(
        modifier = Modifier
          .size(36.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(
            when {
              trFocused -> TurboCyan
              translationEnabled -> Color(0xFF123646)
              else -> TurboSurfaceElevated
            },
          )
          .border(
            width = if (trFocused) 2.2.dp else if (translationEnabled) 1.4.dp else 1.dp,
            color = if (trFocused) Color.White else if (translationEnabled) TurboCyanBright else TurboCyan.copy(alpha = 0.45f),
            shape = RoundedCornerShape(10.dp),
          )
          .clickable(interactionSource = trInt, indication = null, onClick = onOpenTranslation),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Translate,
          contentDescription = "Dịch thuật trực tiếp",
          tint = if (trFocused) TurboOnCyan else TurboCyanBright,
          modifier = Modifier.size(18.dp),
        )
      }

      val micInt = remember { MutableInteractionSource() }
      val micFocused by micInt.collectIsFocusedAsState()
      Box(
        modifier = Modifier
          .size(36.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(if (micFocused) TurboCyan else TurboSurfaceElevated)
          .border(
            width = if (micFocused) 2.2.dp else 1.dp,
            color = if (micFocused) Color.White else TurboCyan.copy(alpha = 0.45f),
            shape = RoundedCornerShape(10.dp),
          )
          .clickable(interactionSource = micInt, indication = null, onClick = onVoiceSearchClick),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Mic,
          contentDescription = "Tìm giọng nói",
          tint = if (micFocused) TurboOnCyan else TurboCyanBright,
          modifier = Modifier.size(18.dp),
        )
      }

      val closeInt = remember { MutableInteractionSource() }
      val closeFocused by closeInt.collectIsFocusedAsState()
      Box(
        modifier = Modifier
          .size(36.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(if (closeFocused) TurboCyan else TurboSurfaceElevated)
          .border(
            width = if (closeFocused) 2.2.dp else 1.dp,
            color = if (closeFocused) Color.White else Color(0xFF283748),
            shape = RoundedCornerShape(10.dp),
          )
          .clickable(interactionSource = closeInt, indication = null, onClick = onClose),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Close,
          contentDescription = "Đóng danh sách",
          tint = if (closeFocused) TurboOnCyan else TurboTextSecondary,
          modifier = Modifier.size(17.dp),
        )
      }
    }

    LazyRow(
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      items(categories, key = { it }) { cat ->
        val catInt = remember { MutableInteractionSource() }
        val catFocused by catInt.collectIsFocusedAsState()
        val sel = cat == selectedCategory
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (sel) TurboCyan else if (catFocused) TurboSurfaceCardSelected else TurboSurfaceElevated)
            .border(
              width = if (catFocused) 2.dp else 0.8.dp,
              color = if (catFocused) Color.White else if (sel) TurboCyanBright else Color(0xFF263547),
              shape = RoundedCornerShape(14.dp),
            )
            .clickable(interactionSource = catInt, indication = null) { onSelectCategory(cat) }
            .padding(horizontal = 11.dp, vertical = 5.dp),
        ) {
          Text(
            text = cat,
            color = if (sel) TurboOnCyan else if (catFocused) TurboCyanBright else TurboTextSecondary,
            fontSize = 11.5.sp,
            fontWeight = if (sel || catFocused) FontWeight.Bold else FontWeight.Medium,
          )
        }
      }
    }

    HorizontalDivider(color = TurboDivider, thickness = 1.dp)

    LazyColumn(
      state = listState,
      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(7.dp),
      modifier = Modifier.weight(1f),
    ) {
      items(channels.size, key = { idx -> channels[idx].id }) { idx ->
        val ch = channels[idx]
        val rowInt = remember { MutableInteractionSource() }
        val rowFocused by rowInt.collectIsFocusedAsState()
        val isSel = ch.id == activeChannelId
        val highlighted = isSel || rowFocused
        val epg = epgLookup(ch)
        val shape = RoundedCornerShape(11.dp)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .then(if (idx == activeIndex) Modifier.focusRequester(initialFocusRequester) else Modifier)
            .clip(shape)
            .background(if (rowFocused) Color(0xFF173545) else if (isSel) TurboSurfaceCardSelected else TurboSurfaceCard)
            .border(
              width = if (rowFocused) 2.2.dp else if (isSel) 1.4.dp else 0.8.dp,
              color = if (rowFocused) Color.White else if (isSel) TurboCyanBright else Color(0xFF1E2B3A),
              shape = shape,
            )
            .clickable(interactionSource = rowInt, indication = null) { onSelectChannel(ch) }
            .padding(horizontal = 9.dp, vertical = 8.dp),
        ) {
          Text(
            text = String.format("%02d", idx + 1),
            color = if (highlighted) TurboCyanBright else TurboTextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(end = 7.dp),
          )
          ChannelLogoTile(channel = ch, isSelected = isSel, modifier = Modifier.size(width = 42.dp, height = 32.dp))
          Spacer(Modifier.width(9.dp))
          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (ch.healthStatus != ChannelHealth.UNKNOWN) {
                Box(
                  modifier = Modifier
                    .padding(end = 5.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (ch.healthStatus == ChannelHealth.ONLINE) Color(0xFF22C55E) else Color(0xFFEF4444)),
                )
              }
              Text(
                text = ch.name,
                color = if (highlighted) TurboCyanBright else TurboTextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (epg?.current != null) {
              Text(
                text = epg.current.title,
                color = TurboCyanBright.copy(alpha = 0.85f),
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            } else {
              Text(
                text = "${ch.group} • ${ch.resolutionBadge}",
                color = TurboTextMuted,
                fontSize = 10.5.sp,
                maxLines = 1,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CompactOverlayChip(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String?,
  highlighted: Boolean,
  onClick: () -> Unit,
) {
  val shape = RoundedCornerShape(14.dp)
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    modifier = Modifier
      .clip(shape)
      .background(if (highlighted) Color(0xCC11303C) else Color(0x88131B26))
      .border(1.dp, if (highlighted) TurboCyanBright else TurboCyan.copy(alpha = 0.45f), shape)
      .clickable(onClick = onClick)
      .padding(horizontal = if (label != null) 9.dp else 7.dp, vertical = 6.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = TurboCyanBright,
      modifier = Modifier.size(16.dp),
    )
    if (!label.isNullOrBlank()) {
      Text(
        text = label,
        color = Color.White,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

@Composable
private fun CompactOverlayIconButton(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  contentDescription: String,
  highlighted: Boolean = false,
  onClick: () -> Unit,
) {
  Box(
    modifier = Modifier
      .size(32.dp)
      .clip(CircleShape)
      .background(if (highlighted) Color(0xCC11303C) else Color(0xA8111822))
      .border(if (highlighted) 1.2.dp else 0.8.dp, if (highlighted) TurboCyanBright else Color(0x44FFFFFF), CircleShape)
      .clickable(onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      tint = if (highlighted) TurboCyanBright else Color.White,
      modifier = Modifier.size(17.dp),
    )
  }
}

@Composable
private fun TrackSelectorDialog(
  audioTracks: List<AudioTrackOption>,
  selectedAudioId: String,
  subtitleTracks: List<SubtitleTrackOption>,
  selectedSubtitleId: String,
  onSelectAudio: (AudioTrackOption) -> Unit,
  onSelectSubtitle: (SubtitleTrackOption) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = TurboSurfaceCard,
    titleContentColor = TurboTextPrimary,
    title = {
      Text("Âm thanh & Phụ đề", fontSize = 18.sp, fontWeight = FontWeight.Bold)
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("KÊNH ÂM THANH", color = TurboCyanBright, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        val audios = audioTracks.ifEmpty { listOf(AudioTrackOption(id = "auto", label = "Mặc định", isAuto = true)) }
        audios.forEach { tr ->
          val sel = tr.id == selectedAudioId
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .clickable { onSelectAudio(tr) }
              .padding(vertical = 3.dp),
          ) {
            RadioButton(
              selected = sel,
              onClick = { onSelectAudio(tr) },
              colors = RadioButtonDefaults.colors(selectedColor = TurboCyanBright, unselectedColor = TurboTextSecondary),
            )
            Text(
              text = tr.label,
              color = if (sel) TurboCyanBright else TurboTextPrimary,
              fontSize = 13.5.sp,
            )
          }
        }

        HorizontalDivider(color = TurboDivider, modifier = Modifier.padding(vertical = 4.dp))

        Text("PHỤ ĐỀ (SUBTITLES)", color = TurboCyanBright, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        val subs = subtitleTracks.ifEmpty { listOf(SubtitleTrackOption(id = "off", label = "Tắt phụ đề", isOff = true)) }
        subs.forEach { sub ->
          val sel = sub.id == selectedSubtitleId
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .clickable { onSelectSubtitle(sub) }
              .padding(vertical = 3.dp),
          ) {
            RadioButton(
              selected = sel,
              onClick = { onSelectSubtitle(sub) },
              colors = RadioButtonDefaults.colors(selectedColor = TurboCyanBright, unselectedColor = TurboTextSecondary),
            )
            Text(
              text = sub.label,
              color = if (sel) TurboCyanBright else TurboTextPrimary,
              fontSize = 13.5.sp,
            )
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text("Xong", color = TurboCyanBright, fontWeight = FontWeight.Bold)
      }
    },
  )
}

@Composable
fun SleepTimerDialog(
  remainingSec: Long,
  onSelectMinutes: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  val presets = listOf(0 to "Tắt hẹn giờ", 15 to "15 phút", 30 to "30 phút", 45 to "45 phút", 60 to "60 phút", 90 to "90 phút")
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = TurboSurfaceCard,
    titleContentColor = TurboTextPrimary,
    title = {
      Column {
        Text("Hẹn giờ tắt", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        if (remainingSec > 0L) {
          Text(
            text = "Đang đếm ngược: ${formatCountdown(remainingSec)}",
            color = TurboCyanBright,
            fontSize = 12.sp,
          )
        }
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        presets.forEach { (mins, label) ->
          val isSelected = (mins == 0 && remainingSec == 0L)
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .clickable { onSelectMinutes(mins) }
              .padding(horizontal = 6.dp, vertical = 10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Bedtime,
              contentDescription = null,
              tint = if (mins == 0) TurboTextSecondary else TurboCyanBright,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
              text = label,
              color = if (isSelected) TurboCyanBright else TurboTextPrimary,
              fontSize = 14.sp,
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            )
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text("Đóng", color = TurboCyanBright)
      }
    },
  )
}

@Composable
private fun GestureFeedbackOverlay(
  type: SwipeGestureType,
  percent: Float,
) {
  val clamped = percent.coerceIn(0f, 1f)
  val percentInt = (clamped * 100f).roundToInt()

  val icon = when (type) {
    SwipeGestureType.BRIGHTNESS -> when {
      percentInt < 34 -> Icons.Rounded.BrightnessLow
      percentInt < 68 -> Icons.Rounded.BrightnessMedium
      else -> Icons.Rounded.BrightnessHigh
    }

    SwipeGestureType.VOLUME -> when {
      percentInt == 0 -> Icons.AutoMirrored.Rounded.VolumeOff
      percentInt < 50 -> Icons.AutoMirrored.Rounded.VolumeDown
      else -> Icons.AutoMirrored.Rounded.VolumeUp
    }
  }

  val label = if (type == SwipeGestureType.BRIGHTNESS) "Độ sáng" else "Âm lượng"
  val shape = RoundedCornerShape(14.dp)

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier
      .neonCyanGlow(cornerRadius = 14.dp, alpha = 0.25f, spread = 6.dp)
      .clip(shape)
      .background(Color(0xD90A111B))
      .border(1.dp, TurboCyanBright.copy(alpha = 0.65f), shape)
      .padding(horizontal = 18.dp, vertical = 12.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = TurboCyanBright,
        modifier = Modifier.size(22.dp),
      )
      Text(
        text = "$label  $percentInt%",
        color = Color.White,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Bold,
      )
    }

    Box(
      modifier = Modifier
        .width(136.dp)
        .height(6.dp)
        .clip(RoundedCornerShape(3.dp))
        .background(Color(0x38FFFFFF)),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth(clamped)
          .fillMaxHeight()
          .clip(RoundedCornerShape(3.dp))
          .background(Brush.horizontalGradient(listOf(TurboCyan, TurboCyanBright))),
      )
    }
  }
}

@Composable
private fun VideoHudOverlay(
  hud: VideoHudInfo,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(8.dp))
      .background(Color(0xB3070C14))
      .border(0.8.dp, TurboCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
      .padding(horizontal = 9.dp, vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text(
      text = "TURBO HUD • ${hud.turboLabel} (${hud.decoderType})",
      color = TurboCyanBright,
      fontSize = 9.5.sp,
      fontWeight = FontWeight.Bold,
      fontFamily = FontFamily.Monospace,
    )
    Text(
      text = "RES: ${hud.resolution}  FPS: ${hud.fps}",
      color = Color.White,
      fontSize = 9.5.sp,
      fontFamily = FontFamily.Monospace,
    )
    Text(
      text = "CODEC: ${hud.videoCodec}/${hud.audioCodec}  BR: ${hud.bitrateText}",
      color = Color(0xFFD0DCEB),
      fontSize = 9.5.sp,
      fontFamily = FontFamily.Monospace,
    )
    Text(
      text = "BUF: ${String.format("%.1fs", hud.bufferMs / 1000f)}",
      color = Color(0xFF9FB4C9),
      fontSize = 9.5.sp,
      fontFamily = FontFamily.Monospace,
    )
  }
}

@Composable
private fun CinemaSubtitleText(
  text: String,
  color: Color,
  fontSize: androidx.compose.ui.unit.TextUnit,
  lineHeight: androidx.compose.ui.unit.TextUnit,
  fontWeight: FontWeight,
  maxLines: Int,
  strokeWidthPx: Float,
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier.padding(horizontal = 4.dp),
  ) {
    Text(
      text = text,
      style = TextStyle(
        color = Color.Black.copy(alpha = 0.92f),
        fontSize = fontSize,
        lineHeight = lineHeight,
        fontWeight = fontWeight,
        textAlign = TextAlign.Center,
        drawStyle = Stroke(width = strokeWidthPx, join = StrokeJoin.Round),
        shadow = Shadow(
          color = Color.Black.copy(alpha = 0.95f),
          offset = Offset(0f, 3f),
          blurRadius = 8f,
        ),
      ),
      softWrap = true,
      maxLines = maxLines,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = text,
      style = TextStyle(
        color = color,
        fontSize = fontSize,
        lineHeight = lineHeight,
        fontWeight = fontWeight,
        textAlign = TextAlign.Center,
      ),
      softWrap = true,
      maxLines = maxLines,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

fun formatCountdown(totalSec: Long): String {
  val m = (totalSec / 60L).coerceAtLeast(0L)
  val s = (totalSec % 60L).coerceAtLeast(0L)
  return String.format("%02d:%02d", m, s)
}
