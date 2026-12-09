package com.turboiptv.app.ui.player

import android.content.res.Configuration
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.turboiptv.app.ui.theme.TurboBgDeep
import com.turboiptv.app.ui.theme.TurboCyan
import com.turboiptv.app.ui.theme.TurboCyanBright
import com.turboiptv.app.ui.theme.TurboLiveRed
import com.turboiptv.app.ui.theme.TurboOnCyan
import com.turboiptv.app.ui.theme.TurboSurfaceCard
import com.turboiptv.app.ui.theme.TurboSurfaceElevated
import com.turboiptv.app.ui.theme.TurboTextMuted
import com.turboiptv.app.ui.theme.TurboTextPrimary
import com.turboiptv.app.ui.theme.TurboTextSecondary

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
  var showTileHud by remember { mutableStateOf(true) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black)
      .statusBarsPadding()
      .navigationBarsPadding()
      .displayCutoutPadding(),
  ) {
    // Compact Multi-View Control Top Bar (2 MH | 3 MH | 4 MH + HUD toggle + Exit)
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier
        .fillMaxWidth()
        .background(Color(0xFF0A1018))
        .padding(horizontal = 10.dp, vertical = 6.dp),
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
          .background(if (backFocused) TurboCyan else Color(0xFF15202E))
          .border(
            width = if (backFocused) 2.dp else 1.dp,
            color = if (backFocused) Color.White else Color(0xFF26384D),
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
                  else -> Color(0xFF131C27)
                },
              )
              .border(
                width = if (pillFocused) 2.dp else 1.dp,
                color = when {
                  pillFocused -> Color.White
                  selected -> TurboCyanBright
                  else -> Color(0xFF233245)
                },
                shape = RoundedCornerShape(10.dp),
              )
              .clickable(interactionSource = pillInt, indication = null) {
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
          color = TurboTextMuted,
          fontSize = 11.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(end = 6.dp),
        )
      }

      // Show/Hide Tile Overlays toggle for clean viewing
      val hudInt = remember { MutableInteractionSource() }
      val hudFocused by hudInt.collectIsFocusedAsState()
      Box(
        modifier = Modifier
          .size(32.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(if (hudFocused) TurboCyan else Color(0xFF15202E))
          .border(
            width = if (hudFocused) 2.dp else 1.dp,
            color = if (hudFocused) Color.White else Color(0xFF26384D),
            shape = RoundedCornerShape(10.dp),
          )
          .clickable(interactionSource = hudInt, indication = null) { showTileHud = !showTileHud },
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (showTileHud) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
          contentDescription = if (showTileHud) "Ẩn nhãn trên ô" else "Hiện nhãn trên ô",
          tint = if (hudFocused) TurboOnCyan else TurboCyanBright,
          modifier = Modifier.size(16.dp),
        )
      }
    }

    // Dynamic 2 / 3 / 4 Split-Screen Video Grid
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f)
        .background(Color.Black)
        .padding(3.dp),
    ) {
      @Composable
      fun SlotTile(
        slotIdx: Int,
        canSwapWithMain: Boolean,
        modifier: Modifier,
      ) {
        val slot = multiViewState.slots.getOrElse(slotIdx) { MultiViewSlotState(slotIdx) }
        MultiViewVideoTile(
          slot = slot,
          player = players.getOrNull(slotIdx),
          isAudioActive = multiViewState.activeAudioSlotIndex == slotIdx,
          showHud = showTileHud,
          canSwapWithMain = canSwapWithMain,
          onSelectAudio = { onSelectAudioSlot(slotIdx) },
          onChangeChannel = { onOpenChannelPicker(slotIdx) },
          onSwapWithMain = { onSwapWithMain(slotIdx) },
          onPromoteFullscreen = { onPromoteSlotToFullscreen(slotIdx) },
          onRetry = { onRetrySlot(slotIdx) },
          modifier = modifier,
        )
      }

      val gap = 4.dp
      when (multiViewState.layout) {
        MultiViewLayout.SPLIT_2 -> {
          if (isLandscape) {
            Row(
              modifier = Modifier.fillMaxSize(),
              horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
              SlotTile(0, canSwapWithMain = false, modifier = Modifier.weight(1f).fillMaxHeight())
              SlotTile(1, canSwapWithMain = false, modifier = Modifier.weight(1f).fillMaxHeight())
            }
          } else {
            Column(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.spacedBy(gap),
            ) {
              SlotTile(0, canSwapWithMain = false, modifier = Modifier.fillMaxWidth().weight(1f))
              SlotTile(1, canSwapWithMain = false, modifier = Modifier.fillMaxWidth().weight(1f))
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
              SlotTile(0, canSwapWithMain = false, modifier = Modifier.weight(0.62f).fillMaxHeight())
              Column(
                modifier = Modifier.weight(0.38f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(gap),
              ) {
                SlotTile(1, canSwapWithMain = true, modifier = Modifier.fillMaxWidth().weight(1f))
                SlotTile(2, canSwapWithMain = true, modifier = Modifier.fillMaxWidth().weight(1f))
              }
            }
          } else {
            // Portrait Phone: 3 clean full-width stacked tiles
            Column(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.spacedBy(gap),
            ) {
              SlotTile(0, canSwapWithMain = false, modifier = Modifier.fillMaxWidth().weight(1f))
              SlotTile(1, canSwapWithMain = true, modifier = Modifier.fillMaxWidth().weight(1f))
              SlotTile(2, canSwapWithMain = true, modifier = Modifier.fillMaxWidth().weight(1f))
            }
          }
        }

        MultiViewLayout.SPLIT_4 -> {
          if (isLandscape) {
            // Classic 2x2 Quad Grid on Landscape / Android TV
            Column(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.spacedBy(gap),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gap),
              ) {
                SlotTile(0, canSwapWithMain = false, modifier = Modifier.weight(1f).fillMaxHeight())
                SlotTile(1, canSwapWithMain = false, modifier = Modifier.weight(1f).fillMaxHeight())
              }
              Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gap),
              ) {
                SlotTile(2, canSwapWithMain = false, modifier = Modifier.weight(1f).fillMaxHeight())
                SlotTile(3, canSwapWithMain = false, modifier = Modifier.weight(1f).fillMaxHeight())
              }
            }
          } else {
            // Portrait Phone: 4 clean full-width 16:9 stacked rows so every match stays wide and clear
            Column(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.spacedBy(gap),
            ) {
              SlotTile(0, canSwapWithMain = false, modifier = Modifier.fillMaxWidth().weight(1f))
              SlotTile(1, canSwapWithMain = false, modifier = Modifier.fillMaxWidth().weight(1f))
              SlotTile(2, canSwapWithMain = false, modifier = Modifier.fillMaxWidth().weight(1f))
              SlotTile(3, canSwapWithMain = false, modifier = Modifier.fillMaxWidth().weight(1f))
            }
          }
        }

        MultiViewLayout.SINGLE -> Unit
      }
    }
  }

  // Channel Picker Dialog for replacing any individual Multi-View slot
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

@OptIn(UnstableApi::class)
@Composable
private fun MultiViewVideoTile(
  slot: MultiViewSlotState,
  player: ExoPlayer?,
  isAudioActive: Boolean,
  showHud: Boolean,
  canSwapWithMain: Boolean,
  onSelectAudio: () -> Unit,
  onChangeChannel: () -> Unit,
  onSwapWithMain: () -> Unit,
  onPromoteFullscreen: () -> Unit,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tileInteraction = remember { MutableInteractionSource() }
  val tileFocused by tileInteraction.collectIsFocusedAsState()
  val tileShape = RoundedCornerShape(8.dp)

  val latestOnSelectAudio = rememberUpdatedState(onSelectAudio)
  val latestOnPromoteFullscreen = rememberUpdatedState(onPromoteFullscreen)
  val latestOnChangeChannel = rememberUpdatedState(onChangeChannel)
  val hasChannel = slot.channel != null

  Box(
    modifier = modifier
      .clip(tileShape)
      .background(Color(0xFF070B10))
      .border(
        width = when {
          tileFocused -> 2.5.dp
          isAudioActive -> 2.dp
          else -> 1.dp
        },
        color = when {
          tileFocused -> Color.White
          isAudioActive -> TurboCyanBright
          else -> Color(0xFF1F2D3D)
        },
        shape = tileShape,
      )
      .clickable(interactionSource = tileInteraction, indication = null) {
        // D-pad OK on Android TV focuses audio; if empty, opens picker immediately
        if (hasChannel) onSelectAudio() else onChangeChannel()
      }
      .pointerInput(hasChannel) {
        detectTapGestures(
          onTap = {
            if (hasChannel) latestOnSelectAudio.value() else latestOnChangeChannel.value()
          },
          onDoubleTap = {
            if (hasChannel) latestOnPromoteFullscreen.value() else latestOnChangeChannel.value()
          },
        )
      },
    contentAlignment = Alignment.Center,
  ) {
    if (slot.channel != null) {
      // TextureView-backed PlayerView prevents SurfaceView Z-order overlap & preserves rounded clipping
      AndroidView(
        factory = { ctx ->
          (LayoutInflater.from(ctx).inflate(R.layout.multi_view_player_tile, null) as PlayerView).apply {
            useController = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setKeepContentOnPlayerReset(false)
            keepScreenOn = true
            this.player = player
          }
        },
        update = { view ->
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
            .background(Color(0xBB000000), RoundedCornerShape(10.dp))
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
      if (showHud || tileFocused) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(6.dp),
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
      if (showHud || isAudioActive || tileFocused) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
          modifier = Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .background(
              Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color(0xCC000000)),
              ),
            )
            .padding(horizontal = 7.dp, vertical = 5.dp),
        ) {
          // Slot index + active audio icon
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
              modifier = Modifier.size(12.dp),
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
            fontSize = 11.5.sp,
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
            modifier = Modifier.size(20.dp),
          )
        }
        Text(
          text = "Chọn kênh #${slot.index + 1}",
          color = TurboTextSecondary,
          fontSize = 12.sp,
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
      .background(if (focused) TurboCyan else Color(0xB30B131D))
      .border(
        width = if (focused) 1.5.dp else 0.8.dp,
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

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = TurboSurfaceCard,
    titleContentColor = TurboTextPrimary,
    textContentColor = TurboTextSecondary,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(
          imageVector = Icons.Rounded.GridView,
          contentDescription = null,
          tint = TurboCyanBright,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = "Chọn kênh cho Màn hình #$slotNumber",
          color = TurboTextPrimary,
          fontSize = 16.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.weight(1f),
        )
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 240.dp, max = 420.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        // Compact search input
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0E1520))
            .border(1.dp, Color(0xFF213145), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = TurboTextMuted,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(7.dp))
          Box(modifier = Modifier.weight(1f)) {
            if (searchQuery.isEmpty()) {
              Text(
                text = "Tìm kênh bóng đá, VTV, beIN...",
                color = TurboTextMuted,
                fontSize = 12.5.sp,
              )
            }
            BasicTextField(
              value = searchQuery,
              onValueChange = { searchQuery = it },
              singleLine = true,
              textStyle = TextStyle(color = TurboTextPrimary, fontSize = 13.sp),
              cursorBrush = SolidColor(TurboCyanBright),
              modifier = Modifier.fillMaxWidth(),
            )
          }
          if (searchQuery.isNotEmpty()) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Xóa tìm kiếm",
              tint = TurboTextMuted,
              modifier = Modifier
                .size(16.dp)
                .clickable { searchQuery = "" },
            )
          }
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
                .clip(RoundedCornerShape(16.dp))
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
                  shape = RoundedCornerShape(16.dp),
                )
                .clickable(interactionSource = catInt, indication = null) { selectedCategory = cat }
                .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
              Text(
                text = cat,
                color = if (isSel || catFocused) TurboOnCyan else TurboTextPrimary,
                fontSize = 11.5.sp,
                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
              )
            }
          }
        }

        // Channel list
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
          LazyColumn(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f),
          ) {
            items(filtered, key = { it.id }) { ch ->
              val isCurrent = ch.id == currentChannelId
              val inAnotherSlot = !isCurrent && ch.streamUrl in activeMultiViewUrls
              val rowInt = remember { MutableInteractionSource() }
              val rowFocused by rowInt.collectIsFocusedAsState()
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .background(
                    when {
                      rowFocused -> Color(0xFF173545)
                      isCurrent -> Color(0xFF122B38)
                      else -> Color(0xFF0E1520)
                    },
                  )
                  .border(
                    width = if (rowFocused) 1.6.dp else 1.dp,
                    color = when {
                      rowFocused -> Color.White
                      isCurrent -> TurboCyanBright
                      else -> Color(0xFF1C2938)
                    },
                    shape = RoundedCornerShape(10.dp),
                  )
                  .clickable(interactionSource = rowInt, indication = null) {
                    onSelectChannel(ch)
                  }
                  .padding(horizontal = 9.dp, vertical = 7.dp),
              ) {
                ChannelLogoTile(
                  channel = ch,
                  isSelected = isCurrent,
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = ch.name,
                    color = if (rowFocused || isCurrent) TurboCyanBright else TurboTextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = ch.group,
                    color = TurboTextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                if (isCurrent) {
                  Text(
                    text = "Đang phát",
                    color = TurboCyanBright,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                  )
                } else if (inAnotherSlot) {
                  Text(
                    text = "Ô khác",
                    color = TurboTextMuted,
                    fontSize = 10.5.sp,
                  )
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text("Đóng", color = TurboCyanBright, fontWeight = FontWeight.SemiBold)
      }
    },
  )
}
