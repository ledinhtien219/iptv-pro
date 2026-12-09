package com.turboiptv.app.ui.player

import android.content.res.Configuration
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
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
import com.turboiptv.app.model.Channel
import com.turboiptv.app.model.MultiViewLayout
import com.turboiptv.app.model.MultiViewSlotState
import com.turboiptv.app.model.MultiViewUiState
import com.turboiptv.app.ui.TurboUiState
import com.turboiptv.app.ui.components.ChannelLogoTile
import com.turboiptv.app.ui.theme.TurboCyan
import com.turboiptv.app.ui.theme.TurboCyanBright
import com.turboiptv.app.ui.theme.TurboLiveRed
import com.turboiptv.app.ui.theme.TurboOnCyan
import com.turboiptv.app.ui.theme.TurboSurfaceCard
import com.turboiptv.app.ui.theme.TurboTextMuted
import com.turboiptv.app.ui.theme.TurboTextPrimary
import com.turboiptv.app.ui.theme.TurboTextSecondary
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
private enum class MultiViewResizeMode(
  val label: String,
  val shortLabel: String,
  val media3Mode: Int,
) {
  FILL("Tràn khung", "Tràn", AspectRatioFrameLayout.RESIZE_MODE_FILL),
  ZOOM("Phóng lấp", "Phóng", AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
  FIT("Chuẩn 16:9", "16:9", AspectRatioFrameLayout.RESIZE_MODE_FIT);

  fun next(): MultiViewResizeMode = when (this) {
    FILL -> ZOOM
    ZOOM -> FIT
    FIT -> FILL
  }
}

@OptIn(UnstableApi::class)
@Composable
fun MultiViewScreen(
  multiViewState: MultiViewUiState,
  players: List<ExoPlayer?>,
  allChannels: List<Channel>,
  categories: List<String>,
  onSelectLayout: (MultiViewLayout) -> Unit,
  onSelectAudioSlot: (Int) -> Unit,
  onOpenChannelPicker: (Int) -> Unit,
  onCloseChannelPicker: () -> Unit,
  onPickChannelForSlot: (slotIndex: Int, channel: Channel) -> Unit,
  onSwapWithMain: (Int) -> Unit,
  onPromoteSlotToFullscreen: (Int) -> Unit,
  onRetrySlot: (Int) -> Unit,
  onExitMultiView: () -> Unit,
) {
  val configuration = LocalConfiguration.current
  val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

  // Default to FILL ("Tràn khung") so all 2/3/4 tiles fill 100% edge-to-edge with zero black bars & zero cropped scoreboards
  var resizeMode by remember { mutableStateOf(MultiViewResizeMode.FILL) }
  var showTileLabels by remember { mutableStateOf(true) }
  var showControlsOverlay by remember { mutableStateOf(true) }
  var interactionTick by remember { mutableIntStateOf(0) }

  // In Landscape, auto-hide floating top bar & tile action icons after 4.2s for 100% pure full-screen viewing
  LaunchedEffect(isLandscape, showControlsOverlay, interactionTick, multiViewState.pickingForSlotIndex) {
    if (isLandscape && showControlsOverlay && multiViewState.pickingForSlotIndex == null) {
      delay(4200L)
      showControlsOverlay = false
    }
  }

  val controlsVisible = !isLandscape || showControlsOverlay

  @Composable
  fun MultiViewTopBar(floating: Boolean) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      modifier = Modifier
        .fillMaxWidth()
        .background(
          if (floating) {
            Brush.verticalGradient(
              colors = listOf(Color(0xE605090F), Color(0xAA070D16), Color.Transparent),
            )
          } else {
            Brush.verticalGradient(
              colors = listOf(Color(0xFF0A1018), Color(0xFF0A1018)),
            )
          },
        )
        .then(if (floating) Modifier.displayCutoutPadding() else Modifier)
        .padding(horizontal = 10.dp, vertical = if (floating) 7.dp else 6.dp),
    ) {
      // Back to 1-screen
      val backInt = remember { MutableInteractionSource() }
      val backFocused by backInt.collectIsFocusedAsState()
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
          .height(32.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(if (backFocused) TurboCyan else Color(0xCC15202E))
          .border(
            width = if (backFocused) 2.dp else 1.dp,
            color = if (backFocused) Color.White else Color(0xFF2B4058),
            shape = RoundedCornerShape(10.dp),
          )
          .clickable(interactionSource = backInt, indication = null, onClick = onExitMultiView)
          .padding(horizontal = 9.dp),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
          contentDescription = "Thoát chia màn hình",
          tint = if (backFocused) TurboOnCyan else Color.White,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = "1 MH",
          color = if (backFocused) TurboOnCyan else Color.White,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.Bold,
        )
      }

      // 2 MH / 3 MH / 4 MH Layout Switcher Pills
      Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        listOf(
          MultiViewLayout.SPLIT_2,
          MultiViewLayout.SPLIT_3,
          MultiViewLayout.SPLIT_4,
        ).forEach { mode ->
          val selected = multiViewState.layout == mode
          val pillInt = remember { MutableInteractionSource() }
          val pillFocused by pillInt.collectIsFocusedAsState()
          Box(
            modifier = Modifier
              .height(32.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(
                when {
                  pillFocused -> TurboCyanBright
                  selected -> TurboCyan
                  else -> Color(0xCC131C27)
                },
              )
              .border(
                width = if (pillFocused) 2.dp else 1.dp,
                color = when {
                  pillFocused -> Color.White
                  selected -> TurboCyanBright
                  else -> Color(0xFF26384D)
                },
                shape = RoundedCornerShape(10.dp),
              )
              .clickable(interactionSource = pillInt, indication = null) {
                interactionTick++
                onSelectLayout(mode)
              }
              .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = mode.shortLabel,
              color = if (selected || pillFocused) TurboOnCyan else TurboTextPrimary,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.ExtraBold,
              maxLines = 1,
            )
          }
        }
      }

      Spacer(Modifier.weight(1f))

      if (isLandscape) {
        Text(
          text = "Chạm ô: đổi tiếng • Đúp: phóng to",
          color = Color(0xFFB5C7DA),
          fontSize = 10.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(end = 4.dp),
        )
      }

      // 1-tap Aspect / Fill Ratio Toggle (Tràn khung -> Phóng lấp -> Chuẩn 16:9)
      val aspectInt = remember { MutableInteractionSource() }
      val aspectFocused by aspectInt.collectIsFocusedAsState()
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
          .height(32.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(if (aspectFocused) TurboCyan else Color(0xCC15202E))
          .border(
            width = if (aspectFocused) 2.dp else 1.dp,
            color = if (aspectFocused) Color.White else Color(0xFF2B4058),
            shape = RoundedCornerShape(10.dp),
          )
          .clickable(interactionSource = aspectInt, indication = null) {
            resizeMode = resizeMode.next()
            interactionTick++
          }
          .padding(horizontal = 8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.AspectRatio,
          contentDescription = "Tỷ lệ khung hình",
          tint = if (aspectFocused) TurboOnCyan else TurboCyanBright,
          modifier = Modifier.size(15.dp),
        )
        Text(
          text = if (isLandscape) resizeMode.label else resizeMode.shortLabel,
          color = if (aspectFocused) TurboOnCyan else TurboTextPrimary,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
        )
      }

      // Show/Hide Tile Labels toggle for zero-distraction viewing
      val hudInt = remember { MutableInteractionSource() }
      val hudFocused by hudInt.collectIsFocusedAsState()
      Box(
        modifier = Modifier
          .size(32.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(if (hudFocused) TurboCyan else Color(0xCC15202E))
          .border(
            width = if (hudFocused) 2.dp else 1.dp,
            color = if (hudFocused) Color.White else Color(0xFF2B4058),
            shape = RoundedCornerShape(10.dp),
          )
          .clickable(interactionSource = hudInt, indication = null) {
            showTileLabels = !showTileLabels
            interactionTick++
          },
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (showTileLabels) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
          contentDescription = if (showTileLabels) "Ẩn nhãn trên ô" else "Hiện nhãn trên ô",
          tint = if (hudFocused) TurboOnCyan else TurboCyanBright,
          modifier = Modifier.size(16.dp),
        )
      }
    }
  }

  @Composable
  fun MultiViewGrid(modifier: Modifier) {
    Box(
      modifier = modifier
        .background(Color.Black)
        .padding(if (isLandscape) 1.dp else 2.dp),
    ) {
      @Composable
      fun SlotTile(
        slotIdx: Int,
        canSwapWithMain: Boolean,
        isTopRow: Boolean,
        tileModifier: Modifier,
      ) {
        val slot = multiViewState.slots.getOrElse(slotIdx) { MultiViewSlotState(slotIdx) }
        val isAudioActive = multiViewState.activeAudioSlotIndex == slotIdx
        MultiViewVideoTile(
          slot = slot,
          player = players.getOrNull(slotIdx),
          resizeMode = resizeMode.media3Mode,
          isLandscape = isLandscape,
          isTopRow = isTopRow,
          isAudioActive = isAudioActive,
          showActionButtons = controlsVisible,
          showBottomLabel = showTileLabels,
          canSwapWithMain = canSwapWithMain,
          onTapTile = {
            if (isAudioActive && isLandscape) {
              // Tapping already-active audio tile toggles floating controls cleanly
              showControlsOverlay = !showControlsOverlay
              if (showControlsOverlay) interactionTick++
            } else {
              onSelectAudioSlot(slotIdx)
              if (isLandscape) {
                showControlsOverlay = true
                interactionTick++
              }
            }
          },
          onChangeChannel = {
            interactionTick++
            onOpenChannelPicker(slotIdx)
          },
          onSwapWithMain = {
            interactionTick++
            onSwapWithMain(slotIdx)
          },
          onPromoteFullscreen = { onPromoteSlotToFullscreen(slotIdx) },
          onRetry = { onRetrySlot(slotIdx) },
          modifier = tileModifier,
        )
      }

      val gap = if (isLandscape) 2.dp else 3.dp
      when (multiViewState.layout) {
        MultiViewLayout.SPLIT_2 -> {
          if (isLandscape) {
            Row(
              modifier = Modifier.fillMaxSize(),
              horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
              SlotTile(0, canSwapWithMain = false, isTopRow = true, tileModifier = Modifier.weight(1f).fillMaxHeight())
              SlotTile(1, canSwapWithMain = false, isTopRow = true, tileModifier = Modifier.weight(1f).fillMaxHeight())
            }
          } else {
            Column(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.spacedBy(gap),
            ) {
              SlotTile(0, canSwapWithMain = false, isTopRow = true, tileModifier = Modifier.fillMaxWidth().weight(1f))
              SlotTile(1, canSwapWithMain = false, isTopRow = false, tileModifier = Modifier.fillMaxWidth().weight(1f))
            }
          }
        }

        MultiViewLayout.SPLIT_3 -> {
          if (isLandscape) {
            // Pro Sports 3-Screen Layout: 62% Large Main Screen + 38% 2 Stacked Side Screens
            Row(
              modifier = Modifier.fillMaxSize(),
              horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
              SlotTile(0, canSwapWithMain = false, isTopRow = true, tileModifier = Modifier.weight(0.62f).fillMaxHeight())
              Column(
                modifier = Modifier.weight(0.38f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(gap),
              ) {
                SlotTile(1, canSwapWithMain = true, isTopRow = true, tileModifier = Modifier.fillMaxWidth().weight(1f))
                SlotTile(2, canSwapWithMain = true, isTopRow = false, tileModifier = Modifier.fillMaxWidth().weight(1f))
              }
            }
          } else {
            // Portrait Phone: 3 full-width stacked tiles
            Column(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.spacedBy(gap),
            ) {
              SlotTile(0, canSwapWithMain = false, isTopRow = true, tileModifier = Modifier.fillMaxWidth().weight(1f))
              SlotTile(1, canSwapWithMain = true, isTopRow = false, tileModifier = Modifier.fillMaxWidth().weight(1f))
              SlotTile(2, canSwapWithMain = true, isTopRow = false, tileModifier = Modifier.fillMaxWidth().weight(1f))
            }
          }
        }

        MultiViewLayout.SPLIT_4 -> {
          if (isLandscape) {
            // True Full-Screen Edge-to-Edge 2x2 Quad Grid on Landscape / Android TV
            Column(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.spacedBy(gap),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gap),
              ) {
                SlotTile(0, canSwapWithMain = false, isTopRow = true, tileModifier = Modifier.weight(1f).fillMaxHeight())
                SlotTile(1, canSwapWithMain = false, isTopRow = true, tileModifier = Modifier.weight(1f).fillMaxHeight())
              }
              Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gap),
              ) {
                SlotTile(2, canSwapWithMain = false, isTopRow = false, tileModifier = Modifier.weight(1f).fillMaxHeight())
                SlotTile(3, canSwapWithMain = false, isTopRow = false, tileModifier = Modifier.weight(1f).fillMaxHeight())
              }
            }
          } else {
            // Portrait Phone: 4 clean full-width stacked rows
            Column(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.spacedBy(gap),
            ) {
              SlotTile(0, canSwapWithMain = false, isTopRow = true, tileModifier = Modifier.fillMaxWidth().weight(1f))
              SlotTile(1, canSwapWithMain = false, isTopRow = false, tileModifier = Modifier.fillMaxWidth().weight(1f))
              SlotTile(2, canSwapWithMain = false, isTopRow = false, tileModifier = Modifier.fillMaxWidth().weight(1f))
              SlotTile(3, canSwapWithMain = false, isTopRow = false, tileModifier = Modifier.fillMaxWidth().weight(1f))
            }
          }
        }

        MultiViewLayout.SINGLE -> Unit
      }
    }
  }

  Box(modifier = Modifier.fillMaxSize()) {
    if (isLandscape) {
      // True 100% Edge-to-Edge Immersive Landscape Multi-View with Floating Auto-Hiding Bar
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color.Black),
      ) {
        MultiViewGrid(modifier = Modifier.fillMaxSize())

        AnimatedVisibility(
          visible = controlsVisible,
          enter = fadeIn() + slideInVertically { -it },
          exit = fadeOut() + slideOutVertically { -it },
          modifier = Modifier.align(Alignment.TopCenter),
        ) {
          MultiViewTopBar(floating = true)
        }
      }
    } else {
      // Portrait Mode: Clean docked top bar under status bar + full-width video tiles
      Column(
        modifier = Modifier
          .fillMaxSize()
          .background(Color.Black)
          .statusBarsPadding()
          .navigationBarsPadding(),
      ) {
        MultiViewTopBar(floating = false)
        MultiViewGrid(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        )
      }
    }

    // Wide 5x4 Channel Picker Overlay (in-window so Landscape immersive bars stay 100% hidden)
    val pickSlotIdx = multiViewState.pickingForSlotIndex
    if (pickSlotIdx != null) {
      val activeSlotUrls = remember(multiViewState.slots, multiViewState.layout) {
        multiViewState.activeSlots.mapNotNull { it.channel?.streamUrl }.toSet()
      }
      MultiViewChannelPickerDialog(
        slotNumber = pickSlotIdx + 1,
        currentChannelId = multiViewState.slots.getOrNull(pickSlotIdx)?.channel?.id,
        activeMultiViewUrls = activeSlotUrls,
        channels = allChannels,
        categories = categories,
        onSelectChannel = { ch -> onPickChannelForSlot(pickSlotIdx, ch) },
        onDismiss = onCloseChannelPicker,
      )
    }
  }
}

@OptIn(UnstableApi::class)
@Composable
private fun MultiViewVideoTile(
  slot: MultiViewSlotState,
  player: ExoPlayer?,
  resizeMode: Int,
  isLandscape: Boolean,
  isTopRow: Boolean,
  isAudioActive: Boolean,
  showActionButtons: Boolean,
  showBottomLabel: Boolean,
  canSwapWithMain: Boolean,
  onTapTile: () -> Unit,
  onChangeChannel: () -> Unit,
  onSwapWithMain: () -> Unit,
  onPromoteFullscreen: () -> Unit,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tileInteraction = remember { MutableInteractionSource() }
  val tileFocused by tileInteraction.collectIsFocusedAsState()
  val tileShape = RoundedCornerShape(if (isLandscape) 4.dp else 6.dp)

  val latestOnTapTile = rememberUpdatedState(onTapTile)
  val latestOnPromoteFullscreen = rememberUpdatedState(onPromoteFullscreen)
  val latestOnChangeChannel = rememberUpdatedState(onChangeChannel)
  val hasChannel = slot.channel != null

  Box(
    modifier = modifier
      .clip(tileShape)
      .background(Color(0xFF060A0F))
      .border(
        width = when {
          tileFocused -> 2.dp
          isAudioActive -> 1.8.dp
          else -> 0.8.dp
        },
        color = when {
          tileFocused -> Color.White
          isAudioActive -> TurboCyanBright
          else -> Color(0xFF1A2634)
        },
        shape = tileShape,
      )
      .focusable(interactionSource = tileInteraction)
      .onKeyEvent { event ->
        if (event.type == KeyEventType.KeyUp && (event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter)) {
          if (hasChannel) latestOnTapTile.value() else latestOnChangeChannel.value()
          true
        } else {
          false
        }
      }
      .pointerInput(hasChannel) {
        detectTapGestures(
          onTap = {
            if (hasChannel) latestOnTapTile.value() else latestOnChangeChannel.value()
          },
          onDoubleTap = {
            if (hasChannel) latestOnPromoteFullscreen.value() else latestOnChangeChannel.value()
          },
        )
      },
    contentAlignment = Alignment.Center,
  ) {
    if (slot.channel != null) {
      // TextureView-backed PlayerView prevents SurfaceView Z-order overlap & fills cleanly edge-to-edge
      AndroidView(
        factory = { ctx ->
          (LayoutInflater.from(ctx).inflate(R.layout.multi_view_player_tile, null) as PlayerView).apply {
            useController = false
            this.resizeMode = resizeMode
            setKeepContentOnPlayerReset(false)
            keepScreenOn = true
            this.player = player
          }
        },
        update = { view ->
          if (view.resizeMode != resizeMode) {
            view.resizeMode = resizeMode
          }
          if (view.player !== player) {
            view.player = player
            view.requestLayout()
          }
        },
        onRelease = { view ->
          view.player = null
        },
        modifier = Modifier.fillMaxSize(),
      )

      // Buffering spinner
      if (slot.isBuffering && slot.errorMessage == null) {
        CircularProgressIndicator(
          color = TurboCyanBright,
          strokeWidth = 2.5.dp,
          modifier = Modifier.size(28.dp),
        )
      }

      // Per-slot error overlay with independent Retry + Change Channel
      if (slot.errorMessage != null) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier
            .background(Color(0xCC000000), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
          Text(
            text = slot.errorMessage,
            color = Color(0xFFFF8A80),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TileMiniPillButton(
              icon = Icons.Rounded.Refresh,
              label = "Thử lại",
              highlighted = true,
              onClick = onRetry,
            )
            TileMiniPillButton(
              icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
              label = "Đổi kênh",
              highlighted = false,
              onClick = onChangeChannel,
            )
          }
        }
      }

      // Top-right mini actions (Swap to Main / Change Channel / Fullscreen)
      // Shown when floating controls are active, focused on TV, or in Portrait
      AnimatedVisibility(
        visible = showActionButtons || tileFocused,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(
            top = if (isLandscape && isTopRow && showActionButtons) 46.dp else 6.dp,
            end = 6.dp,
          ),
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (canSwapWithMain) {
            TileMiniIconButton(
              icon = Icons.Rounded.SwapHoriz,
              contentDescription = "Đưa lên màn chính",
              onClick = onSwapWithMain,
            )
          }
          TileMiniIconButton(
            icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
            contentDescription = "Chọn kênh cho ô ${slot.index + 1}",
            onClick = onChangeChannel,
          )
          TileMiniIconButton(
            icon = Icons.Rounded.Fullscreen,
            contentDescription = "Phóng to kênh này",
            onClick = onPromoteFullscreen,
          )
        }
      }

      // Bottom-left compact channel & audio badge
      if (showBottomLabel || showActionButtons || tileFocused) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
          modifier = Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .background(
              Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color(0xB8000000)),
              ),
            )
            .padding(horizontal = 7.dp, vertical = 4.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .background(if (isAudioActive) TurboCyan else Color(0xAA16202C))
              .padding(horizontal = 5.dp, vertical = 2.dp),
          ) {
            Icon(
              imageVector = if (isAudioActive) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
              contentDescription = if (isAudioActive) "Đang phát tiếng" else "Đã tắt tiếng",
              tint = if (isAudioActive) TurboOnCyan else TurboTextMuted,
              modifier = Modifier.size(11.dp),
            )
            Text(
              text = "${slot.index + 1}",
              color = if (isAudioActive) TurboOnCyan else Color.White,
              fontSize = 10.sp,
              fontWeight = FontWeight.ExtraBold,
            )
          }

          Text(
            text = slot.channel.name,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )

          if (slot.isPlaying) {
            Box(
              modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(TurboLiveRed),
            )
          }
        }
      }
    } else {
      // Empty slot CTA
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .clip(RoundedCornerShape(12.dp))
          .clickable(onClick = onChangeChannel)
          .padding(14.dp),
      ) {
        Box(
          modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color(0xFF152536))
            .border(1.dp, TurboCyan.copy(alpha = 0.6f), CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = "Thêm kênh",
            tint = TurboCyanBright,
            modifier = Modifier.size(22.dp),
          )
        }
        Text(
          text = "Chọn kênh #${slot.index + 1}",
          color = TurboTextSecondary,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.Medium,
        )
      }
    }
  }
}

@Composable
private fun TileMiniIconButton(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val focused by interaction.collectIsFocusedAsState()
  Box(
    modifier = Modifier
      .size(28.dp)
      .clip(CircleShape)
      .background(if (focused) TurboCyan else Color(0xBA091019))
      .border(
        width = if (focused) 1.5.dp else 1.dp,
        color = if (focused) Color.White else Color(0x66FFFFFF),
        shape = CircleShape,
      )
      .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      tint = if (focused) TurboOnCyan else Color.White,
      modifier = Modifier.size(15.dp),
    )
  }
}

@Composable
private fun TileMiniPillButton(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  highlighted: Boolean,
  onClick: () -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(3.dp),
    modifier = Modifier
      .clip(RoundedCornerShape(14.dp))
      .background(if (highlighted) TurboCyan else Color(0xFF1A2636))
      .clickable(onClick = onClick)
      .padding(horizontal = 9.dp, vertical = 5.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (highlighted) TurboOnCyan else Color.White,
      modifier = Modifier.size(13.dp),
    )
    Text(
      text = label,
      color = if (highlighted) TurboOnCyan else Color.White,
      fontSize = 11.sp,
      fontWeight = FontWeight.Bold,
    )
  }
}

@Composable
private fun MultiViewChannelPickerDialog(
  slotNumber: Int,
  currentChannelId: String?,
  activeMultiViewUrls: Set<String>,
  channels: List<Channel>,
  categories: List<String>,
  onSelectChannel: (Channel) -> Unit,
  onDismiss: () -> Unit,
) {
  val configuration = LocalConfiguration.current
  val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

  var searchQuery by remember { mutableStateOf("") }
  var selectedCategory by remember { mutableStateOf(TurboUiState.CATEGORY_ALL) }

  val filtered = remember(channels, selectedCategory, searchQuery) {
    val q = searchQuery.trim().lowercase()
    val byCat = when (selectedCategory) {
      TurboUiState.CATEGORY_ALL -> channels.distinctBy { it.streamUrl }
      TurboUiState.CATEGORY_RECENT -> channels.filter { it.lastWatchedAt > 0L }.sortedByDescending { it.lastWatchedAt }.distinctBy { it.streamUrl }
      TurboUiState.CATEGORY_FAVORITE -> channels.filter { it.isFavorite }.distinctBy { it.streamUrl }
      else -> channels.filter { it.group.equals(selectedCategory, ignoreCase = true) }
    }
    if (q.isEmpty()) {
      byCat
    } else {
      byCat.filter { ch ->
        ch.name.lowercase().contains(q) || ch.group.lowercase().contains(q)
      }
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xB8000000))
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = onDismiss,
      )
      .then(if (isLandscape) Modifier.displayCutoutPadding() else Modifier.statusBarsPadding().navigationBarsPadding())
      .padding(
        horizontal = if (isLandscape) 14.dp else 10.dp,
        vertical = if (isLandscape) 10.dp else 18.dp,
      ),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(if (isLandscape) 7.dp else 9.dp),
      modifier = Modifier
        .fillMaxWidth(0.98f)
        .fillMaxHeight(if (isLandscape) 0.96f else 0.90f)
        .clip(RoundedCornerShape(16.dp))
        .background(TurboSurfaceCard)
        .border(1.dp, Color(0xFF23374E), RoundedCornerShape(16.dp))
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = {},
        )
        .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (isLandscape) {
          // Single-line compact Header + Inline Search + Close so 4 full rows fit cleanly on screen
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(
              imageVector = Icons.Rounded.GridView,
              contentDescription = null,
              tint = TurboCyanBright,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "Chọn kênh • Màn hình #$slotNumber",
              color = TurboTextPrimary,
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
            )
            Text(
              text = "(${filtered.size})",
              color = TurboCyanBright,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
            )

            // Inline Search Box
            PickerSearchBar(
              query = searchQuery,
              onQueryChange = { searchQuery = it },
              modifier = Modifier
                .weight(1f)
                .height(34.dp),
            )

            // Close Pill
            val closeInt = remember { MutableInteractionSource() }
            val closeFocused by closeInt.collectIsFocusedAsState()
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(3.dp),
              modifier = Modifier
                .height(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (closeFocused) TurboCyan else Color(0xFF172230))
                .border(
                  width = if (closeFocused) 1.5.dp else 1.dp,
                  color = if (closeFocused) Color.White else Color(0xFF283B52),
                  shape = RoundedCornerShape(10.dp),
                )
                .clickable(interactionSource = closeInt, indication = null, onClick = onDismiss)
                .padding(horizontal = 10.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Đóng",
                tint = if (closeFocused) TurboOnCyan else TurboCyanBright,
                modifier = Modifier.size(15.dp),
              )
              Text(
                text = "Đóng",
                color = if (closeFocused) TurboOnCyan else TurboTextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        } else {
          // Portrait Header + Search
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(
              imageVector = Icons.Rounded.GridView,
              contentDescription = null,
              tint = TurboCyanBright,
              modifier = Modifier.size(19.dp),
            )
            Text(
              text = "Chọn kênh • Màn hình #$slotNumber (${filtered.size})",
              color = TurboTextPrimary,
              fontSize = 14.5.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.weight(1f),
            )
            Box(
              modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(Color(0xFF172230))
                .clickable(onClick = onDismiss),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Đóng",
                tint = TurboTextPrimary,
                modifier = Modifier.size(17.dp),
              )
            }
          }
          PickerSearchBar(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            modifier = Modifier
              .fillMaxWidth()
              .height(36.dp),
          )
        }

        // Branch category filter chips
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          contentPadding = PaddingValues(horizontal = 1.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          items(categories, key = { it }) { cat ->
            val isSel = selectedCategory == cat
            val catInt = remember { MutableInteractionSource() }
            val catFocused by catInt.collectIsFocusedAsState()
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(
                  when {
                    catFocused -> TurboCyanBright
                    isSel -> TurboCyan
                    else -> Color(0xFF141E2B)
                  },
                )
                .border(
                  width = if (catFocused) 1.5.dp else 1.dp,
                  color = if (catFocused) Color.White else if (isSel) TurboCyanBright else Color(0xFF223144),
                  shape = RoundedCornerShape(14.dp),
                )
                .clickable(interactionSource = catInt, indication = null) { selectedCategory = cat }
                .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
              Text(
                text = cat,
                color = if (isSel || catFocused) TurboOnCyan else TurboTextPrimary,
                fontSize = 11.sp,
                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
              )
            }
          }
        }

        // 5-Column x 4-Row Channel Grid (Landscape) / 3-Column x 6-Row Grid (Portrait)
        if (filtered.isEmpty()) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "Không tìm thấy kênh phù hợp",
              color = TurboTextMuted,
              fontSize = 13.sp,
            )
          }
        } else {
          BoxWithConstraints(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f),
          ) {
            val cols = if (isLandscape) 5 else 3
            val visibleRows = if (isLandscape) 4 else 6
            val rowGap = 6.dp
            val cellHeight = ((maxHeight - rowGap * (visibleRows - 1)) / visibleRows)
              .coerceIn(52.dp, 92.dp)

            LazyVerticalGrid(
              columns = GridCells.Fixed(cols),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(rowGap),
              modifier = Modifier.fillMaxSize(),
            ) {
              items(filtered, key = { it.id }) { ch ->
                val isCurrent = ch.id == currentChannelId
                val inAnotherSlot = !isCurrent && ch.streamUrl in activeMultiViewUrls
                val cellInt = remember { MutableInteractionSource() }
                val cellFocused by cellInt.collectIsFocusedAsState()

                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(7.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(cellHeight)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                      when {
                        cellFocused -> Color(0xFF17384A)
                        isCurrent -> Color(0xFF102C3A)
                        inAnotherSlot -> Color(0xFF121C29)
                        else -> Color(0xFF0E1621)
                      },
                    )
                    .border(
                      width = if (cellFocused || isCurrent) 1.5.dp else 1.dp,
                      color = when {
                        cellFocused -> Color.White
                        isCurrent -> TurboCyanBright
                        inAnotherSlot -> Color(0xFF2D435B)
                        else -> Color(0xFF1B2838)
                      },
                      shape = RoundedCornerShape(10.dp),
                    )
                    .clickable(interactionSource = cellInt, indication = null) {
                      onSelectChannel(ch)
                    }
                    .padding(horizontal = 7.dp, vertical = 5.dp),
                ) {
                  ChannelLogoTile(
                    channel = ch,
                    isSelected = isCurrent,
                    width = 40.dp,
                    height = 34.dp,
                  )
                  Column(
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.weight(1f),
                  ) {
                    Text(
                      text = ch.name,
                      color = if (cellFocused || isCurrent) TurboCyanBright else TurboTextPrimary,
                      fontSize = 11.sp,
                      fontWeight = FontWeight.SemiBold,
                      lineHeight = 13.5.sp,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                    when {
                      isCurrent -> {
                        Text(
                          text = "● Đang phát",
                          color = TurboCyanBright,
                          fontSize = 9.5.sp,
                          fontWeight = FontWeight.Bold,
                          maxLines = 1,
                        )
                      }
                      inAnotherSlot -> {
                        Text(
                          text = "● Đang mở ô khác",
                          color = Color(0xFFF6C453),
                          fontSize = 9.5.sp,
                          fontWeight = FontWeight.Medium,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                      else -> {
                        Text(
                          text = ch.group,
                          color = TurboTextMuted,
                          fontSize = 9.5.sp,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
}

@Composable
private fun PickerSearchBar(
  query: String,
  onQueryChange: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(Color(0xFF0E1520))
      .border(1.dp, Color(0xFF213145), RoundedCornerShape(10.dp))
      .padding(horizontal = 9.dp),
  ) {
    Icon(
      imageVector = Icons.Rounded.Search,
      contentDescription = null,
      tint = TurboTextMuted,
      modifier = Modifier.size(15.dp),
    )
    Spacer(Modifier.width(6.dp))
    Box(modifier = Modifier.weight(1f)) {
      if (query.isEmpty()) {
        Text(
          text = "Tìm kênh bóng đá, VTV, beIN...",
          color = TurboTextMuted,
          fontSize = 12.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = TextStyle(color = TurboTextPrimary, fontSize = 12.5.sp),
        cursorBrush = SolidColor(TurboCyanBright),
        modifier = Modifier.fillMaxWidth(),
      )
    }
    if (query.isNotEmpty()) {
      Icon(
        imageVector = Icons.Rounded.Close,
        contentDescription = "Xóa tìm kiếm",
        tint = TurboTextMuted,
        modifier = Modifier
          .size(15.dp)
          .clickable { onQueryChange("") },
      )
    }
  }
}
