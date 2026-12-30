package com.turboiptv.app.ui.main

import android.content.res.Configuration
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.exoplayer.ExoPlayer
import com.turboiptv.app.model.AudioTrackOption
import com.turboiptv.app.model.Channel
import com.turboiptv.app.model.ChannelEpgStatus
import com.turboiptv.app.model.ChannelHealth
import com.turboiptv.app.model.LiveTranslationState
import com.turboiptv.app.model.PlayerPlaybackState
import com.turboiptv.app.model.SubtitleTrackOption
import com.turboiptv.app.model.TranslationSettings
import com.turboiptv.app.model.VideoQualityOption
import com.turboiptv.app.ui.TurboUiState
import com.turboiptv.app.ui.components.ChannelLogoTile
import com.turboiptv.app.ui.components.TurboLightningLogo
import com.turboiptv.app.ui.components.neonCyanGlow
import com.turboiptv.app.ui.player.LiveTranslationDialog
import com.turboiptv.app.ui.player.SleepTimerDialog
import com.turboiptv.app.ui.player.VideoPlayerSection
import com.turboiptv.app.ui.player.formatCountdown
import com.turboiptv.app.ui.theme.TurboBgDeep
import com.turboiptv.app.ui.theme.TurboBorderSubtle
import com.turboiptv.app.ui.theme.TurboCyan
import com.turboiptv.app.ui.theme.TurboCyanBright
import com.turboiptv.app.ui.theme.TurboLiveRed
import com.turboiptv.app.ui.theme.TurboOnCyan
import com.turboiptv.app.ui.theme.TurboResolutionBadge
import com.turboiptv.app.ui.theme.TurboSurfaceCard
import com.turboiptv.app.ui.theme.TurboSurfaceCardSelected
import com.turboiptv.app.ui.theme.TurboSurfaceElevated
import com.turboiptv.app.ui.theme.TurboTextMuted
import com.turboiptv.app.ui.theme.TurboTextPrimary
import com.turboiptv.app.ui.theme.TurboTextSecondary
import kotlinx.coroutines.delay

private enum class MainLayoutMode {
  FULLSCREEN,
  TV_LANDSCAPE,
  PHONE_LANDSCAPE,
  PHONE_PORTRAIT,
}

@Composable
fun MainScreen(
  uiState: TurboUiState,
  playbackState: PlayerPlaybackState,
  translationState: LiveTranslationState,
  player: ExoPlayer?,
  onSelectChannel: (Channel) -> Unit,
  onPrevChannel: () -> Unit,
  onNextChannel: () -> Unit,
  onToggleFavorite: (String) -> Unit,
  onUpdateChannelDetails: (id: String, name: String, url: String, ua: String, referer: String) -> Unit,
  onDeleteChannel: (String) -> Unit,
  onSelectCategory: (String) -> Unit,
  onSelectPlaylistFilter: (String?) -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onVoiceSearchClick: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenDiscovery: () -> Unit,
  onOpenMatchFinder: () -> Unit,
  onOpenMultiView: () -> Unit,
  onStopHealthScan: () -> Unit,
  onDrawerOpenChange: (Boolean) -> Unit,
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
  onEnterPip: () -> Unit,
  onCycleAspectRatio: () -> Unit,
  onSetSleepTimerMinutes: (Int) -> Unit,
  onUpdateTranslationSettings: ((TranslationSettings) -> TranslationSettings) -> Unit,
  onRequestMicPermission: () -> Unit,
  onTestTranslation: () -> Unit,
) {
  var channelBeingEdited by remember { mutableStateOf<Channel?>(null) }
  var showSleepTimerFromTopBar by remember { mutableStateOf(false) }
  var showTranslationFromTopBar by remember { mutableStateOf(false) }

  val configuration = LocalConfiguration.current
  val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
  val isTvOrTabletLandscape = isLandscape &&
    configuration.screenWidthDp >= 720 &&
    configuration.screenHeightDp >= 520
  val isPhoneLandscape = isLandscape && !isTvOrTabletLandscape

  val drawerList = uiState.filteredChannels.ifEmpty { uiState.scopedChannels }
  val activeChannel = uiState.activeChannel
  val idxInList = drawerList.indexOfFirst { it.id == activeChannel?.id }
  val indexLabel = if (idxInList >= 0) String.format("#%02d", idxInList + 1) else ""

  val isFullEdgeToEdge = uiState.isInPipMode || uiState.isFullscreen
  val layoutMode = when {
    isFullEdgeToEdge -> MainLayoutMode.FULLSCREEN
    isTvOrTabletLandscape -> MainLayoutMode.TV_LANDSCAPE
    isPhoneLandscape -> MainLayoutMode.PHONE_LANDSCAPE
    else -> MainLayoutMode.PHONE_PORTRAIT
  }

  val density = LocalDensity.current
  val layoutDirection = LocalLayoutDirection.current
  val sysBars = WindowInsets.systemBars
  val insetLeftPx = if (isFullEdgeToEdge) 0 else sysBars.getLeft(density, layoutDirection)
  val insetRightPx = if (isFullEdgeToEdge) 0 else sysBars.getRight(density, layoutDirection)
  val insetTopPx = if (isFullEdgeToEdge) 0 else sysBars.getTop(density)
  val insetBottomPx = if (isFullEdgeToEdge) 0 else sysBars.getBottom(density)

  val tvVideoInt = remember { MutableInteractionSource() }
  val tvVideoFocused by tvVideoInt.collectIsFocusedAsState()

  // Single root Layout keeps VideoPlayerSection / AndroidView(PlayerView) permanently at child #0
  // across Portrait <-> Landscape <-> Fullscreen <-> PiP transitions without EVER detaching,
  // reparenting, or resetting its video surface (zero crop, zero black flash, zero BLAST stall).
  Layout(
    modifier = Modifier
      .fillMaxSize()
      .background(if (isFullEdgeToEdge) Color.Black else TurboBgDeep),
    content = {
      // Child #0 (ALWAYS present in exact same Compose slot): Persistent Video Player
      Box(
        modifier = Modifier
          .layoutId("player")
          .then(
            when (layoutMode) {
              MainLayoutMode.TV_LANDSCAPE -> {
                Modifier
                  .then(
                    if (tvVideoFocused) {
                      Modifier.neonCyanGlow(cornerRadius = 14.dp, alpha = 0.45f, spread = 7.dp)
                    } else {
                      Modifier
                    },
                  )
                  .clip(RoundedCornerShape(14.dp))
                  .border(
                    width = if (tvVideoFocused) 2.2.dp else 1.dp,
                    color = if (tvVideoFocused) Color.White else Color(0xFF1F2D3D),
                    shape = RoundedCornerShape(14.dp),
                  )
                  .clickable(interactionSource = tvVideoInt, indication = null) { onToggleFullscreen() }
              }

              MainLayoutMode.PHONE_LANDSCAPE -> {
                Modifier
                  .clip(RoundedCornerShape(12.dp))
                  .border(1.dp, Color(0xFF1F2D3D), RoundedCornerShape(12.dp))
              }

              else -> Modifier
            },
          ),
      ) {
        VideoPlayerSection(
          player = player,
          channel = activeChannel,
          channelEpg = activeChannel?.let { uiState.epgFor(it) },
          drawerChannels = drawerList,
          drawerCategories = uiState.categories,
          selectedCategory = uiState.selectedCategory,
          playbackState = playbackState,
          aspectRatio = uiState.settings.aspectRatio,
          showHud = uiState.settings.showHud,
          isFullscreen = uiState.isFullscreen,
          fillContainer = true,
          drawerOpen = uiState.isFullscreenDrawerOpen,
          isInPipMode = uiState.isInPipMode,
          isInitialLoading = uiState.isInitialLoading,
          sleepTimerRemainingSec = uiState.sleepTimerRemainingSec,
          tvNumberInput = uiState.tvNumberInput,
          channelZapBannerTick = uiState.channelZapBannerTick,
          channelIndexLabel = indexLabel,
          translationSettings = uiState.settings.translation,
          translationState = translationState,
          onDrawerOpenChange = onDrawerOpenChange,
          onSelectChannel = onSelectChannel,
          onSelectCategory = onSelectCategory,
          onPrevChannel = onPrevChannel,
          onNextChannel = onNextChannel,
          onTogglePlayPause = onTogglePlayPause,
          onStop = onStop,
          onRetry = onRetry,
          onCancelReconnect = onCancelReconnect,
          onSeekFraction = onSeekFraction,
          onSelectQuality = onSelectQuality,
          onSelectAudioTrack = onSelectAudioTrack,
          onSelectSubtitleTrack = onSelectSubtitleTrack,
          onToggleMute = onToggleMute,
          onSetMuted = onSetMuted,
          onToggleFullscreen = onToggleFullscreen,
          onOpenSettings = onOpenSettings,
          onOpenDiscovery = onOpenDiscovery,
          onOpenMatchFinder = onOpenMatchFinder,
          onOpenMultiView = onOpenMultiView,
          onVoiceSearchClick = onVoiceSearchClick,
          onEnterPip = onEnterPip,
          onCycleAspectRatio = onCycleAspectRatio,
          onSetSleepTimerMinutes = onSetSleepTimerMinutes,
          onUpdateTranslationSettings = onUpdateTranslationSettings,
          onRequestMicPermission = onRequestMicPermission,
          onTestTranslation = onTestTranslation,
          epgLookup = { ch -> uiState.epgFor(ch) },
        )
      }

      // Chrome children for non-fullscreen layouts
      when (layoutMode) {
        MainLayoutMode.FULLSCREEN -> Unit

        MainLayoutMode.TV_LANDSCAPE -> {
          Box(modifier = Modifier.layoutId("topBar")) {
            TurboTopBar(
              sleepTimerRemainingSec = uiState.sleepTimerRemainingSec,
              translationEnabled = uiState.settings.translation.enabled,
              onClickSleepTimer = { showSleepTimerFromTopBar = true },
              onClickTranslation = { showTranslationFromTopBar = true },
              onClickDiscovery = onOpenDiscovery,
              onClickMatchFinder = onOpenMatchFinder,
              onClickMultiView = onOpenMultiView,
              onVoiceSearchClick = onVoiceSearchClick,
              onOpenSettings = onOpenSettings,
              isTvCompact = true,
            )
          }

          Column(modifier = Modifier.layoutId("bottomPanel")) {
            if (uiState.healthScan.isScanning) {
              HealthScanBanner(
                checked = uiState.healthScan.checkedCount,
                total = uiState.healthScan.totalCount,
                online = uiState.healthScan.onlineCount,
                offline = uiState.healthScan.offlineCount,
                onStop = onStopHealthScan,
              )
              Spacer(Modifier.height(6.dp))
            }
            TvNowPlayingCard(
              channel = uiState.activeChannel,
              epgStatus = uiState.activeChannel?.let { uiState.epgFor(it) },
              qualityLabel = playbackState.activeQualityLabel,
              onEnterFullscreen = onToggleFullscreen,
            )
          }

          Column(
            modifier = Modifier
              .layoutId("rightPane")
              .clip(RoundedCornerShape(16.dp))
              .background(Color(0xFF0C131C))
              .border(1.dp, Color(0xFF1C2837), RoundedCornerShape(16.dp))
              .padding(top = 12.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            ) {
              TurboSearchPill(
                query = uiState.searchQuery,
                onQueryChange = onSearchQueryChange,
                modifier = Modifier.weight(1f),
              )
              VoiceMicIconButton(onClick = onVoiceSearchClick)
            }

            Spacer(Modifier.height(10.dp))

            if (uiState.playlists.size > 1) {
              LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(bottom = 8.dp),
              ) {
                item(key = "tv_src_all") {
                  SourcePillChip(
                    label = "Tất cả (${uiState.channels.size})",
                    selected = uiState.selectedPlaylistId == null,
                    onClick = { onSelectPlaylistFilter(null) },
                  )
                }
                items(uiState.playlists, key = { it.id }) { src ->
                  SourcePillChip(
                    label = "${src.name} (${src.channelCount})",
                    selected = uiState.selectedPlaylistId == src.id,
                    onClick = { onSelectPlaylistFilter(src.id) },
                  )
                }
              }
            }

            LazyRow(
              contentPadding = PaddingValues(horizontal = 12.dp),
              horizontalArrangement = Arrangement.spacedBy(7.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              items(uiState.categories, key = { it }) { category ->
                CategoryFilterChip(
                  label = category,
                  selected = uiState.selectedCategory == category,
                  onClick = { onSelectCategory(category) },
                )
              }
            }

            Spacer(Modifier.height(10.dp))

            ChannelListSection(
              uiState = uiState,
              showNumbers = true,
              doubleClickActiveEntersFullscreen = true,
              autoFocusActiveChannel = true,
              onSelectChannel = onSelectChannel,
              onToggleFullscreen = onToggleFullscreen,
              onLongClickChannel = { channelBeingEdited = it },
              onToggleFavorite = onToggleFavorite,
              onOpenSettings = onOpenSettings,
              horizontalPadding = 12.dp,
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            )
          }
        }

        MainLayoutMode.PHONE_LANDSCAPE -> {
          Column(
            modifier = Modifier
              .layoutId("rightPane")
              .clip(RoundedCornerShape(14.dp))
              .background(Color(0xFF0C131C))
              .border(1.dp, Color(0xFF1C2837), RoundedCornerShape(14.dp))
              .padding(top = 8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            ) {
              TurboSearchPill(
                query = uiState.searchQuery,
                onQueryChange = onSearchQueryChange,
                modifier = Modifier.weight(1f),
              )
              IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.size(34.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Menu,
                  contentDescription = "Cài đặt",
                  tint = TurboTextPrimary,
                  modifier = Modifier.size(20.dp),
                )
              }
            }

            Spacer(Modifier.height(6.dp))

            LazyRow(
              contentPadding = PaddingValues(horizontal = 10.dp),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              items(uiState.categories, key = { it }) { category ->
                CategoryFilterChip(
                  label = category,
                  selected = uiState.selectedCategory == category,
                  onClick = { onSelectCategory(category) },
                )
              }
            }

            Spacer(Modifier.height(6.dp))

            ChannelListSection(
              uiState = uiState,
              showNumbers = false,
              doubleClickActiveEntersFullscreen = true,
              autoFocusActiveChannel = false,
              onSelectChannel = onSelectChannel,
              onToggleFullscreen = onToggleFullscreen,
              onLongClickChannel = { channelBeingEdited = it },
              onToggleFavorite = onToggleFavorite,
              onOpenSettings = onOpenSettings,
              horizontalPadding = 10.dp,
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            )
          }
        }

        MainLayoutMode.PHONE_PORTRAIT -> {
          Box(modifier = Modifier.layoutId("topBar")) {
            TurboTopBar(
              sleepTimerRemainingSec = uiState.sleepTimerRemainingSec,
              translationEnabled = uiState.settings.translation.enabled,
              onClickSleepTimer = { showSleepTimerFromTopBar = true },
              onClickTranslation = { showTranslationFromTopBar = true },
              onClickDiscovery = onOpenDiscovery,
              onClickMatchFinder = onOpenMatchFinder,
              onClickMultiView = onOpenMultiView,
              onVoiceSearchClick = onVoiceSearchClick,
              onOpenSettings = onOpenSettings,
              isTvCompact = false,
            )
          }

          Column(modifier = Modifier.layoutId("bottomPanel")) {
            if (uiState.healthScan.isScanning) {
              HealthScanBanner(
                checked = uiState.healthScan.checkedCount,
                total = uiState.healthScan.totalCount,
                online = uiState.healthScan.onlineCount,
                offline = uiState.healthScan.offlineCount,
                onStop = onStopHealthScan,
              )
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
              val rawHeader = uiState.activeChannel?.headerSubtitle
              val displayHeader = when {
                uiState.activeChannel == null -> "Danh sách kênh • Trống"
                rawHeader.isNullOrBlank() -> "${uiState.activeChannel?.name} • Trực tiếp"
                rawHeader.startsWith("Undefined", ignoreCase = true) ->
                  "${uiState.activeChannel?.name ?: "IPTV"} • Trực tiếp"
                else -> rawHeader
              }
              Text(
                text = displayHeader,
                color = TurboTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )

              TurboSearchPill(
                query = uiState.searchQuery,
                onQueryChange = onSearchQueryChange,
                modifier = Modifier.width(166.dp),
              )

              VoiceMicIconButton(onClick = onVoiceSearchClick)
            }

            if (uiState.playlists.size > 1) {
              LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(bottom = 9.dp),
              ) {
                item(key = "src_all") {
                  SourcePillChip(
                    label = "Tất cả nguồn (${uiState.channels.size})",
                    selected = uiState.selectedPlaylistId == null,
                    onClick = { onSelectPlaylistFilter(null) },
                  )
                }
                items(uiState.playlists, key = { it.id }) { src ->
                  SourcePillChip(
                    label = "${src.name} (${src.channelCount})",
                    selected = uiState.selectedPlaylistId == src.id,
                    onClick = { onSelectPlaylistFilter(src.id) },
                  )
                }
              }
            }

            LazyRow(
              contentPadding = PaddingValues(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(9.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              items(uiState.categories, key = { it }) { category ->
                CategoryFilterChip(
                  label = category,
                  selected = uiState.selectedCategory == category,
                  onClick = { onSelectCategory(category) },
                )
              }
            }

            Spacer(Modifier.height(12.dp))

            ChannelListSection(
              uiState = uiState,
              showNumbers = false,
              doubleClickActiveEntersFullscreen = false,
              autoFocusActiveChannel = false,
              onSelectChannel = onSelectChannel,
              onToggleFullscreen = onToggleFullscreen,
              onLongClickChannel = { channelBeingEdited = it },
              onToggleFavorite = onToggleFavorite,
              onOpenSettings = onOpenSettings,
              horizontalPadding = 16.dp,
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            )
          }
        }
      }
    },
  ) { measurables, constraints ->
    val totalW = constraints.maxWidth
    val totalH = constraints.maxHeight
    val playerMeasurable = measurables.first { it.layoutId == "player" }
    val topBarMeasurable = measurables.firstOrNull { it.layoutId == "topBar" }
    val bottomPanelMeasurable = measurables.firstOrNull { it.layoutId == "bottomPanel" }
    val rightPaneMeasurable = measurables.firstOrNull { it.layoutId == "rightPane" }

    when (layoutMode) {
      MainLayoutMode.FULLSCREEN -> {
        val playerPlaceable = playerMeasurable.measure(Constraints.fixed(totalW, totalH))
        layout(totalW, totalH) {
          playerPlaceable.placeRelative(0, 0)
        }
      }

      MainLayoutMode.PHONE_PORTRAIT -> {
        val safeW = (totalW - insetLeftPx - insetRightPx).coerceAtLeast(0)
        val safeH = (totalH - insetTopPx - insetBottomPx).coerceAtLeast(0)
        val topBarPlaceable = topBarMeasurable?.measure(
          Constraints(minWidth = safeW, maxWidth = safeW, minHeight = 0, maxHeight = safeH),
        )
        val topBarH = topBarPlaceable?.height ?: 0
        val playerH = (safeW * 9f / 16f).roundToInt().coerceIn(0, (safeH - topBarH).coerceAtLeast(0))
        val playerPlaceable = playerMeasurable.measure(Constraints.fixed(safeW, playerH))
        val bottomH = (safeH - topBarH - playerH).coerceAtLeast(0)
        val bottomPlaceable = bottomPanelMeasurable?.measure(Constraints.fixed(safeW, bottomH))

        layout(totalW, totalH) {
          topBarPlaceable?.placeRelative(insetLeftPx, insetTopPx)
          playerPlaceable.placeRelative(insetLeftPx, insetTopPx + topBarH)
          bottomPlaceable?.placeRelative(insetLeftPx, insetTopPx + topBarH + playerH)
        }
      }

      MainLayoutMode.PHONE_LANDSCAPE -> {
        val padH = 12.dp.roundToPx()
        val padV = 6.dp.roundToPx()
        val gap = 12.dp.roundToPx()
        val originX = insetLeftPx + padH
        val originY = insetTopPx + padV
        val availW = (totalW - insetLeftPx - insetRightPx - padH * 2).coerceAtLeast(0)
        val availH = (totalH - insetTopPx - insetBottomPx - padV * 2).coerceAtLeast(0)
        val leftW = ((availW - gap).coerceAtLeast(0) * 0.54f).roundToInt()
        val rightW = (availW - gap - leftW).coerceAtLeast(0)
        val playerPlaceable = playerMeasurable.measure(Constraints.fixed(leftW, availH))
        val rightPlaceable = rightPaneMeasurable?.measure(Constraints.fixed(rightW, availH))

        layout(totalW, totalH) {
          playerPlaceable.placeRelative(originX, originY)
          rightPlaceable?.placeRelative(originX + leftW + gap, originY)
        }
      }

      MainLayoutMode.TV_LANDSCAPE -> {
        val padH = 18.dp.roundToPx()
        val padV = 10.dp.roundToPx()
        val colGap = 16.dp.roundToPx()
        val topGap = 6.dp.roundToPx()
        val bottomGap = 8.dp.roundToPx()
        val originX = insetLeftPx + padH
        val originY = insetTopPx + padV
        val availW = (totalW - insetLeftPx - insetRightPx - padH * 2).coerceAtLeast(0)
        val availH = (totalH - insetTopPx - insetBottomPx - padV * 2).coerceAtLeast(0)
        val leftW = ((availW - colGap).coerceAtLeast(0) * 0.58f).roundToInt()
        val rightW = (availW - colGap - leftW).coerceAtLeast(0)

        val topBarPlaceable = topBarMeasurable?.measure(
          Constraints(minWidth = leftW, maxWidth = leftW, minHeight = 0, maxHeight = availH),
        )
        val topBarH = topBarPlaceable?.height ?: 0
        val bottomPlaceable = bottomPanelMeasurable?.measure(
          Constraints(minWidth = leftW, maxWidth = leftW, minHeight = 0, maxHeight = (availH - topBarH).coerceAtLeast(0)),
        )
        val bottomH = bottomPlaceable?.height ?: 0
        val playerH = (availH - topBarH - topGap - bottomGap - bottomH).coerceAtLeast(0)
        val playerPlaceable = playerMeasurable.measure(Constraints.fixed(leftW, playerH))
        val rightPlaceable = rightPaneMeasurable?.measure(Constraints.fixed(rightW, availH))

        layout(totalW, totalH) {
          topBarPlaceable?.placeRelative(originX, originY)
          playerPlaceable.placeRelative(originX, originY + topBarH + topGap)
          bottomPlaceable?.placeRelative(originX, originY + topBarH + topGap + playerH + bottomGap)
          rightPlaceable?.placeRelative(originX + leftW + colGap, originY)
        }
      }
    }
  }

  // Long-press Channel Edit / Favorite / Headers / Delete Dialog
  channelBeingEdited?.let { ch ->
    EditChannelDialog(
      channel = ch,
      onDismiss = { channelBeingEdited = null },
      onToggleFavorite = {
        onToggleFavorite(ch.id)
        channelBeingEdited = null
      },
      onSave = { name, url, ua, ref ->
        onUpdateChannelDetails(ch.id, name, url, ua, ref)
        channelBeingEdited = null
      },
      onDelete = {
        onDeleteChannel(ch.id)
        channelBeingEdited = null
      },
    )
  }

  if (showSleepTimerFromTopBar) {
    SleepTimerDialog(
      remainingSec = uiState.sleepTimerRemainingSec,
      onSelectMinutes = { mins ->
        showSleepTimerFromTopBar = false
        onSetSleepTimerMinutes(mins)
      },
      onDismiss = { showSleepTimerFromTopBar = false },
    )
  }

  if (showTranslationFromTopBar) {
    LiveTranslationDialog(
      settings = uiState.settings.translation,
      state = translationState,
      onUpdateSettings = onUpdateTranslationSettings,
      onRequestMicPermission = onRequestMicPermission,
      onTestTranslation = onTestTranslation,
      onDismiss = { showTranslationFromTopBar = false },
    )
  }
}

@Composable
private fun ChannelListSection(
  uiState: TurboUiState,
  showNumbers: Boolean,
  doubleClickActiveEntersFullscreen: Boolean,
  autoFocusActiveChannel: Boolean,
  onSelectChannel: (Channel) -> Unit,
  onToggleFullscreen: () -> Unit,
  onLongClickChannel: (Channel) -> Unit,
  onToggleFavorite: (String) -> Unit,
  onOpenSettings: () -> Unit,
  horizontalPadding: androidx.compose.ui.unit.Dp,
  modifier: Modifier = Modifier,
) {
  val filtered = uiState.filteredChannels
  val listState = rememberLazyListState()
  val activeFocusRequester = remember { FocusRequester() }
  val activeIdx = remember(filtered, uiState.activeChannel?.id) {
    filtered.indexOfFirst { it.id == uiState.activeChannel?.id }.coerceAtLeast(0)
  }

  LaunchedEffect(autoFocusActiveChannel, filtered.isNotEmpty()) {
    if (autoFocusActiveChannel && filtered.isNotEmpty()) {
      listState.scrollToItem(activeIdx)
      delay(60L)
      runCatching { activeFocusRequester.requestFocus() }
    }
  }

  if (filtered.isEmpty()) {
    Box(
      modifier = modifier.padding(horizontal = 24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = when {
            uiState.channels.isEmpty() ->
              "Chưa có danh sách kênh M3U.\nMở Cài đặt để thêm link hoặc nhập tệp .M3U."
            uiState.selectedCategory == TurboUiState.CATEGORY_RECENT ->
              "Chưa có kênh xem gần đây.\nChọn bất kỳ kênh nào để bắt đầu lưu lịch sử."
            uiState.selectedCategory == TurboUiState.CATEGORY_FAVORITE ->
              "Chưa có kênh yêu thích nào.\nNhấn biểu tượng ★ trên kênh để lưu nhanh."
            else -> "Không tìm thấy kênh phù hợp."
          },
          color = TurboTextSecondary,
          fontSize = 13.5.sp,
          lineHeight = 20.sp,
          textAlign = TextAlign.Center,
        )
        if (uiState.channels.isEmpty()) {
          val ctaInt = remember { MutableInteractionSource() }
          val ctaFocused by ctaInt.collectIsFocusedAsState()
          Box(
            modifier = Modifier
              .neonCyanGlow(cornerRadius = 20.dp, alpha = if (ctaFocused) 0.45f else 0.25f, spread = 5.dp)
              .clip(RoundedCornerShape(20.dp))
              .background(Brush.horizontalGradient(listOf(TurboCyanBright, TurboCyan)))
              .border(if (ctaFocused) 2.dp else 0.dp, Color.White, RoundedCornerShape(20.dp))
              .clickable(interactionSource = ctaInt, indication = null, onClick = onOpenSettings)
              .padding(horizontal = 20.dp, vertical = 10.dp),
          ) {
            Text(
              text = "+ Thêm link / Nhập tệp .M3U",
              color = TurboOnCyan,
              fontSize = 13.5.sp,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }
    }
  } else {
    LazyColumn(
      state = listState,
      contentPadding = PaddingValues(
        start = horizontalPadding,
        end = horizontalPadding,
        top = 2.dp,
        bottom = 16.dp,
      ),
      verticalArrangement = Arrangement.spacedBy(9.dp),
      modifier = modifier,
    ) {
      items(filtered.size, key = { idx -> filtered[idx].id }) { idx ->
        val channel = filtered[idx]
        val isSelected = channel.id == uiState.activeChannel?.id
        ChannelCard(
          channel = channel,
          channelNumber = if (showNumbers) String.format("%02d", idx + 1) else null,
          epgStatus = uiState.epgFor(channel),
          isSelected = isSelected,
          onClick = {
            if (doubleClickActiveEntersFullscreen && isSelected) {
              onToggleFullscreen()
            } else {
              onSelectChannel(channel)
            }
          },
          onLongClick = { onLongClickChannel(channel) },
          onToggleFavorite = { onToggleFavorite(channel.id) },
          modifier = if (idx == activeIdx) Modifier.focusRequester(activeFocusRequester) else Modifier,
        )
      }
    }
  }
}

@Composable
private fun TvNowPlayingCard(
  channel: Channel?,
  epgStatus: ChannelEpgStatus?,
  qualityLabel: String,
  onEnterFullscreen: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val btnInt = remember { MutableInteractionSource() }
  val btnFocused by btnInt.collectIsFocusedAsState()
  Column(
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(TurboSurfaceCard)
      .border(1.dp, Color(0xFF1D2938), RoundedCornerShape(14.dp))
      .padding(horizontal = 16.dp, vertical = 11.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = channel?.name ?: "Chưa chọn kênh phát",
          color = TurboTextPrimary,
          fontSize = 16.5.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (channel?.isLive == true) {
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(TurboLiveRed)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
              Text("LIVE", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
            }
          }
          Text(
            text = if (channel != null) "${channel.group} • $qualityLabel" else "Mở Cài đặt để thêm danh sách M3U",
            color = TurboTextSecondary,
            fontSize = 12.sp,
          )
        }
        epgStatus?.current?.let { prog ->
          Spacer(Modifier.height(4.dp))
          Text(
            text = "Đang chiếu (${prog.timeRangeText()}): ${prog.title}",
            color = TurboCyanBright,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      if (channel != null) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier
            .then(
              if (btnFocused) Modifier.neonCyanGlow(cornerRadius = 18.dp, alpha = 0.45f, spread = 6.dp)
              else Modifier,
            )
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.horizontalGradient(listOf(TurboCyanBright, TurboCyan)))
            .border(if (btnFocused) 2.2.dp else 0.dp, Color.White, RoundedCornerShape(18.dp))
            .clickable(interactionSource = btnInt, indication = null, onClick = onEnterFullscreen)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Fullscreen,
            contentDescription = "Toàn màn hình",
            tint = TurboOnCyan,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "Toàn màn hình",
            color = TurboOnCyan,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }

    Text(
      text = "Remote TV:  OK kênh đang xem = Toàn màn hình  •  ▲▼ / CH+ CH- = Đổi kênh  •  MENU = Cài đặt",
      color = TurboTextMuted,
      fontSize = 10.5.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun TurboTopBar(
  sleepTimerRemainingSec: Long,
  translationEnabled: Boolean,
  onClickSleepTimer: () -> Unit,
  onClickTranslation: () -> Unit,
  onClickDiscovery: () -> Unit,
  onClickMatchFinder: () -> Unit,
  onClickMultiView: () -> Unit,
  onVoiceSearchClick: () -> Unit,
  onOpenSettings: () -> Unit,
  isTvCompact: Boolean,
) {
  val menuInt = remember { MutableInteractionSource() }
  val menuFocused by menuInt.collectIsFocusedAsState()

  val compactPhoneBar = !isTvCompact && sleepTimerRemainingSec > 0L

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = Modifier
      .fillMaxWidth()
      .padding(
        horizontal = if (isTvCompact) 2.dp else 14.dp,
        vertical = if (isTvCompact) 4.dp else 10.dp,
      ),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.weight(1f, fill = false),
    ) {
      TurboLightningLogo(size = if (compactPhoneBar) 24.dp else 28.dp)
      Spacer(Modifier.width(if (compactPhoneBar) 6.dp else 8.dp))
      Text(
        text = "IPTV PRO",
        color = TurboTextPrimary,
        fontSize = if (compactPhoneBar) 18.sp else 21.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
      )
      if (isTvCompact) {
        Box(
          modifier = Modifier
            .padding(start = 8.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF122935))
            .border(0.8.dp, TurboCyan.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        ) {
          Text("TV PRO", color = TurboCyanBright, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
        }
      }
    }

    Spacer(Modifier.width(6.dp))

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(if (compactPhoneBar) 5.dp else 7.dp),
    ) {
      if (sleepTimerRemainingSec > 0L) {
        val timerInt = remember { MutableInteractionSource() }
        val timerFocused by timerInt.collectIsFocusedAsState()
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF112833))
            .border(
              width = if (timerFocused) 2.dp else 1.dp,
              color = if (timerFocused) Color.White else TurboCyanBright.copy(alpha = 0.65f),
              shape = RoundedCornerShape(14.dp),
            )
            .clickable(interactionSource = timerInt, indication = null, onClick = onClickSleepTimer)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Bedtime,
            contentDescription = "Hẹn giờ tắt",
            tint = TurboCyanBright,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = formatCountdown(sleepTimerRemainingSec),
            color = TurboCyanBright,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      // Match Finder (Tìm trận MU / bóng đá + soi 4 kênh) Quick Button
      val mfInt = remember { MutableInteractionSource() }
      val mfFocused by mfInt.collectIsFocusedAsState()
      Box(
        modifier = Modifier
          .size(34.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(if (mfFocused) TurboCyan else Color(0xFF102A20))
          .border(
            width = if (mfFocused) 2.dp else 1.dp,
            color = if (mfFocused) Color.White else Color(0xFF22C55E).copy(alpha = 0.65f),
            shape = RoundedCornerShape(10.dp),
          )
          .clickable(interactionSource = mfInt, indication = null, onClick = onClickMatchFinder),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.SportsSoccer,
          contentDescription = "Tìm trận đấu bóng đá",
          tint = if (mfFocused) TurboOnCyan else Color(0xFF4ADE80),
          modifier = Modifier.size(18.dp),
        )
      }

      // Multi-View (2/3/4 Split Screen) Quick Button
      val mvInt = remember { MutableInteractionSource() }
      val mvFocused by mvInt.collectIsFocusedAsState()
      Box(
        modifier = Modifier
          .size(34.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(if (mvFocused) TurboCyan else TurboSurfaceElevated)
          .border(
            width = if (mvFocused) 2.dp else 1.dp,
            color = if (mvFocused) Color.White else TurboCyan.copy(alpha = 0.55f),
            shape = RoundedCornerShape(10.dp),
          )
          .clickable(interactionSource = mvInt, indication = null, onClick = onClickMultiView),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.GridView,
          contentDescription = "Chia 2/3/4 màn hình",
          tint = if (mvFocused) TurboOnCyan else TurboCyanBright,
          modifier = Modifier.size(18.dp),
        )
      }

      // Auto-Discovery Catalog Quick Button
      val discInt = remember { MutableInteractionSource() }
      val discFocused by discInt.collectIsFocusedAsState()
      Box(
        modifier = Modifier
          .size(34.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(if (discFocused) TurboCyan else TurboSurfaceElevated)
          .border(
            width = if (discFocused) 2.dp else 1.dp,
            color = if (discFocused) Color.White else TurboCyan.copy(alpha = 0.45f),
            shape = RoundedCornerShape(10.dp),
          )
          .clickable(interactionSource = discInt, indication = null, onClick = onClickDiscovery),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.TravelExplore,
          contentDescription = "Kho IPTV tự động",
          tint = if (discFocused) TurboOnCyan else TurboCyanBright,
          modifier = Modifier.size(18.dp),
        )
      }

      // Live Translation Quick Button
      val trInt = remember { MutableInteractionSource() }
      val trFocused by trInt.collectIsFocusedAsState()
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
          .height(34.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(
            when {
              trFocused -> TurboCyan
              translationEnabled -> Color(0xFF11303E)
              else -> TurboSurfaceElevated
            },
          )
          .border(
            width = if (trFocused) 2.dp else if (translationEnabled) 1.2.dp else 1.dp,
            color = if (trFocused) Color.White else if (translationEnabled) TurboCyanBright else Color(0xFF253447),
            shape = RoundedCornerShape(10.dp),
          )
          .clickable(interactionSource = trInt, indication = null, onClick = onClickTranslation)
          .padding(horizontal = if (compactPhoneBar) 8.dp else 9.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Translate,
          contentDescription = "Dịch thuật trực tiếp",
          tint = if (trFocused) TurboOnCyan else if (translationEnabled) TurboCyanBright else Color(0xFFDCE6F2),
          modifier = Modifier.size(16.dp),
        )
        if (!compactPhoneBar) {
          Text(
            text = if (translationEnabled) "Dịch ON" else "Dịch",
            color = if (trFocused) TurboOnCyan else if (translationEnabled) TurboCyanBright else Color(0xFFDCE6F2),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
          )
        }
      }

      if (isTvCompact) {
        VoiceMicIconButton(onClick = onVoiceSearchClick)
      }

      val menuShape = RoundedCornerShape(10.dp)
      Box(
        modifier = Modifier
          .size(38.dp)
          .clip(menuShape)
          .background(if (menuFocused) TurboCyan else TurboSurfaceElevated)
          .border(
            width = if (menuFocused) 2.dp else 1.dp,
            color = if (menuFocused) Color.White else Color(0xFF253447),
            shape = menuShape,
          )
          .clickable(interactionSource = menuInt, indication = null, onClick = onOpenSettings),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Menu,
          contentDescription = "Cài đặt",
          tint = if (menuFocused) TurboOnCyan else Color(0xFFDCE6F2),
          modifier = Modifier.size(21.dp),
        )
      }
    }
  }
}

@Composable
private fun VoiceMicIconButton(
  onClick: () -> Unit,
) {
  val micInt = remember { MutableInteractionSource() }
  val focused by micInt.collectIsFocusedAsState()
  val shape = CircleShape
  Box(
    modifier = Modifier
      .size(34.dp)
      .clip(shape)
      .background(if (focused) TurboCyan else Color(0xFF12212E))
      .border(
        width = if (focused) 2.dp else 1.dp,
        color = if (focused) Color.White else TurboCyan.copy(alpha = 0.55f),
        shape = shape,
      )
      .clickable(interactionSource = micInt, indication = null, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = Icons.Rounded.Mic,
      contentDescription = "Tìm kênh bằng giọng nói",
      tint = if (focused) TurboOnCyan else TurboCyanBright,
      modifier = Modifier.size(18.dp),
    )
  }
}

@Composable
private fun HealthScanBanner(
  checked: Int,
  total: Int,
  online: Int,
  offline: Int,
  onStop: () -> Unit,
) {
  val progress = if (total > 0) (checked.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(Color(0xFF0E1B28))
      .padding(horizontal = 16.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Radar,
          contentDescription = null,
          tint = TurboCyanBright,
          modifier = Modifier.size(15.dp),
        )
        Text(
          text = "Quét kênh: $checked/$total • Sống: $online • Lỗi: $offline",
          color = TurboTextPrimary,
          fontSize = 12.sp,
          fontWeight = FontWeight.Medium,
        )
      }
      Text(
        text = "Dừng",
        color = Color(0xFFFF6B70),
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
          .clip(RoundedCornerShape(6.dp))
          .clickable(onClick = onStop)
          .padding(horizontal = 6.dp, vertical = 2.dp),
      )
    }
    LinearProgressIndicator(
      progress = { progress },
      color = TurboCyanBright,
      trackColor = Color(0xFF1E2D3D),
      modifier = Modifier
        .fillMaxWidth()
        .height(3.dp)
        .clip(RoundedCornerShape(2.dp)),
    )
  }
}

@Composable
private fun SourcePillChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val focused by interaction.collectIsFocusedAsState()
  val shape = RoundedCornerShape(12.dp)
  Box(
    modifier = Modifier
      .clip(shape)
      .background(if (selected || focused) Color(0xFF132D3A) else Color(0xFF111822))
      .border(
        width = if (focused) 2.dp else 1.dp,
        color = if (focused) Color.White else if (selected) TurboCyanBright else Color(0xFF212E3E),
        shape = shape,
      )
      .clickable(interactionSource = interaction, indication = null, onClick = onClick)
      .padding(horizontal = 11.dp, vertical = 5.dp),
  ) {
    Text(
      text = label,
      color = if (selected || focused) TurboCyanBright else TurboTextSecondary,
      fontSize = 11.5.sp,
      fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
      maxLines = 1,
    )
  }
}

@Composable
private fun TurboSearchPill(
  query: String,
  onQueryChange: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val shape = RoundedCornerShape(18.dp)
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier
      .height(34.dp)
      .clip(shape)
      .background(Color(0xFF101721))
      .border(1.dp, Color(0xFF263446), shape)
      .padding(start = 11.dp, end = 8.dp),
  ) {
    Box(
      modifier = Modifier.weight(1f),
      contentAlignment = Alignment.CenterStart,
    ) {
      if (query.isEmpty()) {
        Text(
          text = "Tìm kênh...",
          color = TurboTextMuted,
          fontSize = 11.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = TextStyle(
          color = TurboTextPrimary,
          fontSize = 12.sp,
        ),
        cursorBrush = SolidColor(TurboCyanBright),
        modifier = Modifier.fillMaxWidth(),
      )
    }
    Spacer(Modifier.width(4.dp))
    if (query.isNotEmpty()) {
      Icon(
        imageVector = Icons.Rounded.Close,
        contentDescription = "Xóa tìm kiếm",
        tint = TurboTextSecondary,
        modifier = Modifier
          .size(16.dp)
          .clickable { onQueryChange("") },
      )
    } else {
      Icon(
        imageVector = Icons.Rounded.Search,
        contentDescription = "Tìm kiếm",
        tint = TurboTextMuted,
        modifier = Modifier.size(16.dp),
      )
    }
  }
}

@Composable
private fun CategoryFilterChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val isFocused by interaction.collectIsFocusedAsState()
  val shape = RoundedCornerShape(20.dp)
  Box(
    modifier = Modifier
      .then(
        if (selected || isFocused) {
          Modifier.neonCyanGlow(cornerRadius = 20.dp, alpha = 0.28f, spread = 5.dp)
        } else {
          Modifier
        },
      )
      .height(36.dp)
      .clip(shape)
      .background(
        if (selected) {
          Brush.horizontalGradient(listOf(TurboCyanBright, TurboCyan))
        } else if (isFocused) {
          Brush.horizontalGradient(listOf(TurboSurfaceCardSelected, TurboSurfaceCardSelected))
        } else {
          Brush.horizontalGradient(listOf(TurboSurfaceElevated, TurboSurfaceElevated))
        },
      )
      .border(
        width = if (isFocused) 2.dp else if (!selected) 1.dp else 0.dp,
        color = if (isFocused) Color.White else if (!selected) TurboBorderSubtle else Color.Transparent,
        shape = shape,
      )
      .clickable(interactionSource = interaction, indication = null, onClick = onClick)
      .padding(horizontal = 15.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      color = if (selected) TurboOnCyan else if (isFocused) TurboCyanBright else Color(0xFFD8E2EE),
      fontSize = 13.sp,
      fontWeight = if (selected || isFocused) FontWeight.Bold else FontWeight.Medium,
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChannelCard(
  channel: Channel,
  channelNumber: String?,
  epgStatus: ChannelEpgStatus?,
  isSelected: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onToggleFavorite: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val interaction = remember { MutableInteractionSource() }
  val isFocused by interaction.collectIsFocusedAsState()
  val shape = RoundedCornerShape(14.dp)
  val isDead = channel.healthStatus == ChannelHealth.OFFLINE
  val highlighted = isSelected || isFocused

  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier
      .fillMaxWidth()
      .then(
        if (highlighted) {
          Modifier.neonCyanGlow(cornerRadius = 14.dp, alpha = if (isFocused) 0.45f else 0.34f, spread = 7.dp)
        } else {
          Modifier
        },
      )
      .clip(shape)
      .background(
        if (isFocused) {
          Brush.horizontalGradient(listOf(Color(0xFF173546), TurboSurfaceCardSelected))
        } else if (isSelected) {
          Brush.horizontalGradient(listOf(TurboSurfaceCardSelected, TurboSurfaceCard))
        } else {
          Brush.horizontalGradient(listOf(TurboSurfaceCard, TurboSurfaceCard))
        },
      )
      .border(
        width = if (isFocused) 2.2.dp else if (isSelected) 1.5.dp else 1.dp,
        color = if (isFocused) Color.White else if (isSelected) TurboCyanBright else Color(0xFF1D2837),
        shape = shape,
      )
      .combinedClickable(
        interactionSource = interaction,
        indication = null,
        onClick = onClick,
        onLongClick = onLongClick,
      )
      .alpha(if (isDead && !isSelected) 0.6f else 1f)
      .padding(horizontal = 11.dp, vertical = 9.dp),
  ) {
    if (channelNumber != null) {
      Text(
        text = channelNumber,
        color = if (highlighted) TurboCyanBright else TurboTextMuted,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        modifier = Modifier.padding(end = 8.dp),
      )
    }

    ChannelLogoTile(channel = channel, isSelected = isSelected)

    Spacer(Modifier.width(11.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = channel.name,
        color = if (isFocused) TurboCyanBright else TurboTextPrimary,
        fontSize = 14.5.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      Spacer(Modifier.height(4.dp))

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (channel.isLive) {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(5.dp))
              .background(TurboLiveRed)
              .padding(horizontal = 6.dp, vertical = 2.dp),
          ) {
            Text(
              text = "LIVE",
              color = Color.White,
              fontSize = 9.5.sp,
              fontWeight = FontWeight.ExtraBold,
            )
          }
        }
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(TurboResolutionBadge)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
          Text(
            text = channel.resolutionBadge,
            color = Color(0xFFCAD6E5),
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }

        if (channel.healthStatus != ChannelHealth.UNKNOWN) {
          val ok = channel.healthStatus == ChannelHealth.ONLINE
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
              .clip(RoundedCornerShape(5.dp))
              .background(if (ok) Color(0x2622C55E) else Color(0x26EF4444))
              .padding(horizontal = 6.dp, vertical = 2.dp),
          ) {
            Box(
              modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (ok) Color(0xFF22C55E) else Color(0xFFEF4444)),
            )
            Text(
              text = if (ok) "Sống" else "Lỗi",
              color = if (ok) Color(0xFF86EFAC) else Color(0xFFFCA5A5),
              fontSize = 9.5.sp,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }

      epgStatus?.current?.let { nowProg ->
        Spacer(Modifier.height(4.dp))
        Text(
          text = "${nowProg.timeRangeText()} • ${nowProg.title}",
          color = TurboCyanBright.copy(alpha = 0.88f),
          fontSize = 11.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Box(
          modifier = Modifier
            .fillMaxWidth(0.75f)
            .height(2.5.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(Color(0xFF233244)),
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth(nowProg.progressAt(System.currentTimeMillis()))
              .fillMaxHeight()
              .background(TurboCyanBright),
          )
        }
      }
    }

    // Keep favorite clickable by touch while skipping D-Pad focus so TV remote moves 1 press per channel!
    IconButton(
      onClick = onToggleFavorite,
      modifier = Modifier
        .size(36.dp)
        .focusProperties { canFocus = false },
    ) {
      Icon(
        imageVector = if (channel.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
        contentDescription = if (channel.isFavorite) "Bỏ yêu thích" else "Yêu thích",
        tint = if (channel.isFavorite) TurboCyanBright else Color(0xFF4C5E73),
        modifier = Modifier.size(22.dp),
      )
    }
  }
}

@Composable
private fun EditChannelDialog(
  channel: Channel,
  onDismiss: () -> Unit,
  onToggleFavorite: () -> Unit,
  onSave: (name: String, url: String, ua: String, referer: String) -> Unit,
  onDelete: () -> Unit,
) {
  var name by remember(channel) { mutableStateOf(channel.name) }
  var url by remember(channel) { mutableStateOf(channel.streamUrl) }
  var userAgent by remember(channel) { mutableStateOf(channel.userAgent.orEmpty()) }
  var referer by remember(channel) { mutableStateOf(channel.referer.orEmpty()) }

  val tfColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = TurboCyanBright,
    unfocusedBorderColor = Color(0xFF2B3B4E),
    focusedTextColor = TurboTextPrimary,
    unfocusedTextColor = TurboTextPrimary,
    focusedLabelColor = TurboCyanBright,
    unfocusedLabelColor = TurboTextSecondary,
    cursorColor = TurboCyanBright,
  )

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = TurboSurfaceCard,
    titleContentColor = TurboTextPrimary,
    icon = {
      Icon(
        imageVector = Icons.Rounded.Edit,
        contentDescription = null,
        tint = TurboCyanBright,
      )
    },
    title = {
      Text("Tùy chọn kênh & Header", fontSize = 17.sp, fontWeight = FontWeight.Bold)
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF10202C))
            .clickable(onClick = onToggleFavorite)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
          Icon(
            imageVector = if (channel.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
            contentDescription = null,
            tint = TurboCyanBright,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = if (channel.isFavorite) "Bỏ khỏi danh sách Yêu thích" else "Thêm vào danh sách Yêu thích",
            color = TurboCyanBright,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Tên kênh") },
          singleLine = true,
          colors = tfColors,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = url,
          onValueChange = { url = it },
          label = { Text("Link phát (.m3u8, .mpd...)") },
          singleLine = true,
          colors = tfColors,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = userAgent,
          onValueChange = { userAgent = it },
          label = { Text("User-Agent (tùy chọn)") },
          singleLine = true,
          colors = tfColors,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = referer,
          onValueChange = { referer = it },
          label = { Text("Referer (tùy chọn)") },
          singleLine = true,
          colors = tfColors,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onDelete)
            .padding(vertical = 6.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = null,
            tint = Color(0xFFFF6B70),
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text(
            text = "Xóa kênh này khỏi danh sách",
            color = Color(0xFFFF6B70),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        enabled = name.isNotBlank() && url.isNotBlank(),
        onClick = { onSave(name, url, userAgent, referer) },
      ) {
        Text("Lưu", color = TurboCyanBright, fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Đóng", color = TurboTextSecondary)
      }
    },
  )
}
