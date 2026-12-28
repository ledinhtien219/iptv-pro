package com.turboiptv.app.ui.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowRight
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turboiptv.app.BuildConfig
import com.turboiptv.app.data.AppUpdateManager
import com.turboiptv.app.data.AppUpdateUiState
import com.turboiptv.app.data.FootballMatchFinderService
import com.turboiptv.app.model.AbrLimit
import com.turboiptv.app.model.HealthScanProgress
import com.turboiptv.app.model.LiveTranslationState
import com.turboiptv.app.model.PlayerSettings
import com.turboiptv.app.model.PlaylistSource
import com.turboiptv.app.model.TranslationSettings
import com.turboiptv.app.model.TurboMode
import com.turboiptv.app.model.VideoAspectRatio
import com.turboiptv.app.ui.components.TurboSwitch
import com.turboiptv.app.ui.components.neonCyanGlow
import com.turboiptv.app.ui.player.LiveTranslationDialog
import com.turboiptv.app.ui.player.SleepTimerDialog
import com.turboiptv.app.ui.player.formatCountdown
import com.turboiptv.app.ui.theme.TurboBgDeep
import com.turboiptv.app.ui.theme.TurboCyan
import com.turboiptv.app.ui.theme.TurboCyanBright
import com.turboiptv.app.ui.theme.TurboDivider
import com.turboiptv.app.ui.theme.TurboOnCyan
import com.turboiptv.app.ui.theme.TurboSectionLabel
import com.turboiptv.app.ui.theme.TurboSurfaceCard
import com.turboiptv.app.ui.theme.TurboSurfaceCardSelected
import com.turboiptv.app.ui.theme.TurboSurfaceElevated
import com.turboiptv.app.ui.theme.TurboTextMuted
import com.turboiptv.app.ui.theme.TurboTextPrimary
import com.turboiptv.app.ui.theme.TurboTextSecondary
import kotlinx.coroutines.delay

private enum class SettingsTab(
  val title: String,
  val shortLabel: String,
  val icon: ImageVector,
  val accent: Color,
) {
  SOURCES("Nguồn kênh", "Nguồn kênh", Icons.Rounded.LiveTv, Color(0xFF00E5FF)),
  PLAYBACK("Phát & Hiển thị", "Phát", Icons.Rounded.DisplaySettings, Color(0xFF38BDF8)),
  TRANSLATE_EPG("Dịch AI & EPG", "Dịch & EPG", Icons.Rounded.Translate, Color(0xFFA855F7)),
  UPDATES("Cập nhật OTA", "Cập nhật", Icons.Rounded.SystemUpdate, Color(0xFF3B82F6)),
}

private val AccentGreen = Color(0xFF22C55E)
private val AccentAmber = Color(0xFFF59E0B)
private val AccentRose = Color(0xFFFB7185)
private val AccentPurple = Color(0xFFA855F7)
private val AccentBlue = Color(0xFF3B82F6)
private val AccentSky = Color(0xFF38BDF8)
private val AccentIndigo = Color(0xFF818CF8)

@Composable
fun SettingsScreen(
  settings: PlayerSettings,
  playlists: List<PlaylistSource>,
  channelCount: Int,
  deadChannelCount: Int,
  healthScan: HealthScanProgress,
  sleepTimerRemainingSec: Long,
  epgProgramCount: Int,
  isLoadingEpg: Boolean,
  isImporting: Boolean,
  refreshingPlaylistId: String?,
  translationState: LiveTranslationState,
  updateState: AppUpdateUiState,
  onClose: () -> Unit,
  onOpenDiscovery: () -> Unit,
  onAddUrlSubmit: (url: String, name: String, group: String, ua: String, referer: String, replaceList: Boolean, splitByBroadcaster: Boolean) -> Unit,
  onImportLocalFilePath: (filePath: String, replaceList: Boolean) -> Unit,
  onPasteM3uText: (content: String, name: String, replaceList: Boolean) -> Unit,
  onOpenSystemFilePicker: () -> Unit,
  onRequestLegacyStoragePermission: () -> Unit,
  onExportPlaylistClick: () -> Unit,
  onRestoreBundledDefault: () -> Unit,
  onRefreshPlaylist: (PlaylistSource) -> Unit,
  onDeletePlaylist: (String) -> Unit,
  onStartHealthScan: () -> Unit,
  onStopHealthScan: () -> Unit,
  onRemoveDeadChannels: () -> Unit,
  onClearPlaylist: () -> Unit,
  onSelectTurboMode: (TurboMode) -> Unit,
  onToggleHardwareDecoding: (Boolean) -> Unit,
  onToggleAutoReconnect: (Boolean) -> Unit,
  onToggleSmartBranching: (Boolean) -> Unit,
  onToggleHideDeadChannels: (Boolean) -> Unit,
  onSelectAbrLimit: (AbrLimit) -> Unit,
  onSelectAspectRatio: (VideoAspectRatio) -> Unit,
  onSetSleepTimerMinutes: (Int) -> Unit,
  onToggleShowHud: (Boolean) -> Unit,
  onToggleAutoRotateFullscreen: (Boolean) -> Unit,
  onSaveEpgUrl: (String) -> Unit,
  onUpdateTranslationSettings: ((TranslationSettings) -> TranslationSettings) -> Unit,
  onRequestMicPermission: () -> Unit,
  onTestTranslation: () -> Unit,
  onToggleAutoCheckUpdates: (Boolean) -> Unit,
  onCheckAppUpdate: () -> Unit,
) {
  var selectedTab by rememberSaveable { mutableStateOf(SettingsTab.SOURCES) }
  var showAddUrlDialog by remember { mutableStateOf(false) }
  var showImportBoxDialog by remember { mutableStateOf(false) }
  var showClearConfirmDialog by remember { mutableStateOf(false) }
  var showAbrDialog by remember { mutableStateOf(false) }
  var showAspectRatioDialog by remember { mutableStateOf(false) }
  var showSleepTimerDialog by remember { mutableStateOf(false) }
  var showEpgDialog by remember { mutableStateOf(false) }
  var showTranslationDialog by remember { mutableStateOf(false) }

  val configuration = LocalConfiguration.current
  val isWideTwoPane = configuration.screenWidthDp >= 680
  val hasUpdateAvailable = updateState.availableRelease != null

  val initialFocus = remember { FocusRequester() }
  LaunchedEffect(Unit) {
    delay(60L)
    runCatching { initialFocus.requestFocus() }
  }

  @Composable
  fun SourcesTabContent() {
    Column(
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(bottom = 24.dp),
    ) {
      // Primary Glowing Cyan CTA: Add Link / M3U
      val ctaInt = remember { MutableInteractionSource() }
      val ctaFocused by ctaInt.collectIsFocusedAsState()
      val ctaShape = RoundedCornerShape(14.dp)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
          .fillMaxWidth()
          .then(if (!isWideTwoPane) Modifier.focusRequester(initialFocus) else Modifier)
          .neonCyanGlow(cornerRadius = 14.dp, alpha = if (ctaFocused) 0.45f else 0.26f, spread = 6.dp)
          .height(48.dp)
          .clip(ctaShape)
          .background(Brush.horizontalGradient(listOf(TurboCyanBright, TurboCyan)))
          .border(if (ctaFocused) 2.2.dp else 0.dp, Color.White, ctaShape)
          .clickable(enabled = !isImporting, interactionSource = ctaInt, indication = null) {
            showAddUrlDialog = true
          }
          .padding(horizontal = 16.dp),
      ) {
        if (isImporting) {
          CircularProgressIndicator(
            color = TurboOnCyan,
            strokeWidth = 2.dp,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = "Đang tải danh sách...",
            color = TurboOnCyan,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
          )
        } else {
          Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = null,
            tint = TurboOnCyan,
            modifier = Modifier.size(20.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text(
            text = "Thêm link kênh / M3U",
            color = TurboOnCyan,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
          )
        }
      }

      // 2x2 Quick Action Tiles Grid (matching approved mockup)
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        QuickActionTile(
          icon = Icons.Rounded.TravelExplore,
          iconColor = TurboCyanBright,
          title = "Kho kênh miễn phí",
          subtitle = "Bóng đá, TV QT",
          onClick = onOpenDiscovery,
          modifier = Modifier.weight(1f),
        )
        QuickActionTile(
          icon = Icons.Rounded.FolderOpen,
          iconColor = AccentBlue,
          title = "Nhập tệp / USB",
          subtitle = "File .M3U nội bộ",
          onClick = { showImportBoxDialog = true },
          modifier = Modifier.weight(1f),
        )
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        QuickActionTile(
          icon = Icons.Rounded.FileUpload,
          iconColor = AccentPurple,
          title = "Xuất tệp .M3U",
          subtitle = "Sao lưu danh sách",
          onClick = onExportPlaylistClick,
          modifier = Modifier.weight(1f),
        )
        QuickActionTile(
          icon = Icons.Rounded.Radar,
          iconColor = AccentGreen,
          title = if (healthScan.isScanning) {
            "Dừng (${healthScan.checkedCount}/${healthScan.totalCount})"
          } else {
            "Quét sống / chết"
          },
          subtitle = if (healthScan.isScanning) {
            "Sống: ${healthScan.onlineCount} • Lỗi: ${healthScan.offlineCount}"
          } else {
            "Kiểm tra luồng phát"
          },
          highlighted = healthScan.isScanning,
          onClick = { if (healthScan.isScanning) onStopHealthScan() else onStartHealthScan() },
          modifier = Modifier.weight(1f),
        )
      }

      // Clean Dead Channels pill if any dead channels detected
      if (deadChannelCount > 0) {
        val cleanInt = remember { MutableInteractionSource() }
        val cleanFocused by cleanInt.collectIsFocusedAsState()
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
          modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF231814))
            .border(
              width = if (cleanFocused) 2.dp else 1.dp,
              color = if (cleanFocused) Color.White else AccentAmber.copy(alpha = 0.7f),
              shape = RoundedCornerShape(12.dp),
            )
            .clickable(interactionSource = cleanInt, indication = null, onClick = onRemoveDeadChannels)
            .padding(horizontal = 12.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.CleaningServices,
            contentDescription = null,
            tint = Color(0xFFFBBF24),
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text(
            text = "Dọn sạch $deadChannelCount kênh lỗi / chết",
            color = Color(0xFFFBBF24),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      // Saved Sources Card + Bottom Actions Row
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(16.dp))
          .background(TurboSurfaceCard)
          .border(1.dp, Color(0xFF1D2938), RoundedCornerShape(16.dp))
          .padding(13.dp),
      ) {
        Text(
          text = "NGUỒN ĐÃ LƯU (${playlists.size})",
          color = TurboTextMuted,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 0.7.sp,
        )

        if (playlists.isEmpty()) {
          Text(
            text = "Chưa có nguồn M3U nào. Bấm \"Nạp mặc định (237)\" để khôi phục bộ kênh bóng đá & TV Việt Nam.",
            color = TurboTextSecondary,
            fontSize = 12.5.sp,
          )
        } else {
          playlists.forEach { src ->
            val isRefreshing = refreshingPlaylistId == src.id
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
                .background(Color(0xFF0C131D))
                .border(0.8.dp, Color(0xFF1D2A3A), RoundedCornerShape(11.dp))
                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = src.name,
                  color = TurboTextPrimary,
                  fontSize = 13.5.sp,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${src.channelCount} kênh • ${if (!src.url.isNullOrBlank()) "Online M3U" else "Tích hợp / Tệp"}",
                  color = TurboTextSecondary,
                  fontSize = 11.sp,
                  maxLines = 1,
                )
              }
              if (!src.url.isNullOrBlank()) {
                val refInt = remember { MutableInteractionSource() }
                val refFocused by refInt.collectIsFocusedAsState()
                Box(
                  modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (refFocused) TurboCyan else Color.Transparent)
                    .clickable(enabled = !isRefreshing, interactionSource = refInt, indication = null) {
                      onRefreshPlaylist(src)
                    },
                  contentAlignment = Alignment.Center,
                ) {
                  if (isRefreshing) {
                    CircularProgressIndicator(
                      color = TurboCyanBright,
                      strokeWidth = 2.dp,
                      modifier = Modifier.size(16.dp),
                    )
                  } else {
                    Icon(
                      imageVector = Icons.Rounded.Refresh,
                      contentDescription = "Làm mới nguồn",
                      tint = if (refFocused) TurboOnCyan else TurboCyanBright,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
              val delInt = remember { MutableInteractionSource() }
              val delFocused by delInt.collectIsFocusedAsState()
              Box(
                modifier = Modifier
                  .size(34.dp)
                  .clip(CircleShape)
                  .background(if (delFocused) Color(0xFFFF6B70) else Color.Transparent)
                  .clickable(interactionSource = delInt, indication = null) { onDeletePlaylist(src.id) },
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Rounded.DeleteOutline,
                  contentDescription = "Xóa nguồn",
                  tint = if (delFocused) Color.Black else Color(0xFFFF6B70),
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }

        // Compact bottom pair: Nạp mặc định (237) | Xóa tất cả
        Row(
          horizontalArrangement = Arrangement.spacedBy(9.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          val restoreInt = remember { MutableInteractionSource() }
          val restoreFocused by restoreInt.collectIsFocusedAsState()
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
              .weight(1f)
              .height(40.dp)
              .clip(RoundedCornerShape(11.dp))
              .background(if (restoreFocused) Color(0xFF153747) else Color(0xFF0E1B28))
              .border(
                width = if (restoreFocused) 1.8.dp else 1.dp,
                color = if (restoreFocused) Color.White else Color(0xFF283D55),
                shape = RoundedCornerShape(11.dp),
              )
              .clickable(interactionSource = restoreInt, indication = null, onClick = onRestoreBundledDefault)
              .padding(horizontal = 8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Restore,
              contentDescription = null,
              tint = TurboCyanBright,
              modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
              text = "Nạp mặc định (237)",
              color = TurboTextPrimary,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          val hasChannels = channelCount > 0
          val clearInt = remember { MutableInteractionSource() }
          val clearFocused by clearInt.collectIsFocusedAsState()
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
              .weight(0.85f)
              .height(40.dp)
              .clip(RoundedCornerShape(11.dp))
              .background(if (hasChannels) Color(0xFF211217) else Color(0xFF101620))
              .border(
                width = if (clearFocused) 1.8.dp else 1.dp,
                color = if (clearFocused) Color.White else if (hasChannels) Color(0x99EF5350) else Color(0xFF232F3E),
                shape = RoundedCornerShape(11.dp),
              )
              .clickable(enabled = hasChannels, interactionSource = clearInt, indication = null) {
                showClearConfirmDialog = true
              }
              .padding(horizontal = 8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteOutline,
              contentDescription = null,
              tint = if (hasChannels) Color(0xFFFF6B70) else TurboTextMuted,
              modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
              text = "Xóa tất cả",
              color = if (hasChannels) Color(0xFFFF6B70) else TurboTextMuted,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
            )
          }
        }
      }
    }
  }

  @Composable
  fun PlaybackTabContent() {
    Column(
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(bottom = 24.dp),
    ) {
      // 3 Turbo Buffer Mode Cards
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        TurboMode.entries.forEach { mode ->
          TurboModeCard(
            mode = mode,
            selected = settings.turboMode == mode,
            onClick = { onSelectTurboMode(mode) },
            modifier = Modifier.weight(1f),
          )
        }
      }

      // Main Playback Settings Card (with Colored Icon Badges)
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(16.dp))
          .background(TurboSurfaceCard)
          .border(1.dp, Color(0xFF1D2938), RoundedCornerShape(16.dp)),
      ) {
        SettingsToggleRow(
          icon = Icons.Rounded.Memory,
          iconTint = TurboCyanBright,
          title = "Giải mã phần cứng (HW)",
          subtitle = "Tăng tốc mượt 60fps & tiết kiệm pin",
          checked = settings.hardwareDecoding,
          onCheckedChange = onToggleHardwareDecoding,
        )
        SettingsDivider()
        SettingsToggleRow(
          icon = Icons.Rounded.Sync,
          iconTint = AccentSky,
          title = "Tự kết nối lại khi rớt mạng",
          subtitle = "Tự phục hồi luồng live 1 MH & Chia MH",
          checked = settings.autoReconnect,
          onCheckedChange = onToggleAutoReconnect,
        )
        SettingsDivider()
        SettingsValueRow(
          icon = Icons.Rounded.GraphicEq,
          iconTint = AccentAmber,
          title = "Giới hạn chất lượng (ABR)",
          value = settings.abrLimit.label,
          onClick = { showAbrDialog = true },
        )
        SettingsDivider()
        SettingsValueRow(
          icon = Icons.Rounded.AspectRatio,
          iconTint = AccentBlue,
          title = "Tỷ lệ khung hình",
          value = settings.aspectRatio.label,
          onClick = { showAspectRatioDialog = true },
        )
        SettingsDivider()
        SettingsValueRow(
          icon = Icons.Rounded.Bedtime,
          iconTint = AccentRose,
          title = "Hẹn giờ tắt (Sleep Timer)",
          value = if (sleepTimerRemainingSec > 0L) formatCountdown(sleepTimerRemainingSec) else "Tắt",
          onClick = { showSleepTimerDialog = true },
        )
      }

      // Display & Channel Organization Card
      SectionLabel("HIỂN THỊ & PHÂN NHÁNH")
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(16.dp))
          .background(TurboSurfaceCard)
          .border(1.dp, Color(0xFF1D2938), RoundedCornerShape(16.dp)),
      ) {
        SettingsToggleRow(
          icon = Icons.Rounded.AccountTree,
          iconTint = AccentIndigo,
          title = "Tự chia nhỏ theo nhà đài",
          subtitle = "VTV, HTV, FIFA+, beIN, Eurosport...",
          checked = settings.smartBranching,
          onCheckedChange = onToggleSmartBranching,
        )
        SettingsDivider()
        SettingsToggleRow(
          icon = Icons.Rounded.VisibilityOff,
          iconTint = AccentAmber,
          title = "Ẩn kênh bị lỗi / chết",
          checked = settings.hideDeadChannels,
          onCheckedChange = onToggleHideDeadChannels,
        )
        SettingsDivider()
        SettingsToggleRow(
          icon = Icons.Rounded.Info,
          iconTint = AccentGreen,
          title = "Hiện thông số HUD trên video",
          checked = settings.showHud,
          onCheckedChange = onToggleShowHud,
        )
        SettingsDivider()
        SettingsToggleRow(
          icon = Icons.Rounded.ScreenRotation,
          iconTint = TurboCyanBright,
          title = "Tự xoay ngang khi toàn màn hình",
          checked = settings.autoRotateFullscreen,
          onCheckedChange = onToggleAutoRotateFullscreen,
        )
      }
    }
  }

  @Composable
  fun TranslateAndEpgTabContent() {
    Column(
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(bottom = 24.dp),
    ) {
      SectionLabel("DỊCH THUẬT KÊNH NƯỚC NGOÀI (AI)")
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(16.dp))
          .background(TurboSurfaceCard)
          .border(1.dp, Color(0xFF1D2938), RoundedCornerShape(16.dp)),
      ) {
        val tr = settings.translation
        SettingsToggleRow(
          icon = Icons.Rounded.Translate,
          iconTint = AccentPurple,
          title = "Bật dịch thuật trực tiếp",
          subtitle = "Thuyết minh tiếng Việt & phụ đề live",
          checked = tr.enabled,
          onCheckedChange = { enabled ->
            onUpdateTranslationSettings { it.copy(enabled = enabled) }
          },
        )
        SettingsDivider()
        val modeSummary = buildString {
          if (tr.targetLanguage == com.turboiptv.app.model.TargetLanguage.AUTO) {
            append("VN→EN / Ngoại→VI")
          } else {
            append("${tr.sourceLanguage.shortCode} → ${tr.targetLanguage.shortCode}")
          }
          if (tr.speakVietnameseVoice && tr.showTranslatedSubtitles) append(" • Lời nói + Chữ")
          else if (tr.speakVietnameseVoice) append(" • Thuyết minh")
          else if (tr.showTranslatedSubtitles) append(" • Phụ đề")
        }
        SettingsValueRow(
          icon = Icons.Rounded.Tune,
          iconTint = AccentIndigo,
          title = "Tùy chỉnh AI, ngôn ngữ & giọng đọc",
          subtitle = modeSummary,
          value = tr.engine.shortBadge,
          onClick = { showTranslationDialog = true },
        )
      }

      SectionLabel("LỊCH PHÁT SÓNG (EPG XMLTV)")
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(16.dp))
          .background(TurboSurfaceCard)
          .border(1.dp, Color(0xFF1D2938), RoundedCornerShape(16.dp)),
      ) {
        val epgSummary = when {
          isLoadingEpg -> "Đang tải..."
          epgProgramCount > 0 -> "$epgProgramCount lịch phát"
          settings.epgUrl.isNotBlank() -> "Đã lưu URL"
          else -> "Chưa thiết lập"
        }
        SettingsValueRow(
          icon = Icons.Rounded.Tv,
          iconTint = AccentGreen,
          title = "Nguồn lịch EPG (.xml / .xml.gz)",
          subtitle = "Hiển thị chương trình đang chiếu & hỗ trợ Tìm trận đấu",
          value = epgSummary,
          onClick = { showEpgDialog = true },
        )
        SettingsDivider()
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp),
        ) {
          Text(
            text = "Nạp nhanh nguồn EPG miễn phí (1 chạm):",
            color = TurboTextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            items(FootballMatchFinderService.FREE_EPG_PRESETS, key = { it.id }) { preset ->
              val isActive = settings.epgUrl.equals(preset.url, ignoreCase = true)
              val chipInt = remember { MutableInteractionSource() }
              val chipFocused by chipInt.collectIsFocusedAsState()
              Box(
                modifier = Modifier
                  .clip(RoundedCornerShape(11.dp))
                  .background(
                    when {
                      chipFocused -> TurboCyanBright
                      isActive -> Color(0xFF123225)
                      else -> Color(0xFF101925)
                    },
                  )
                  .border(
                    width = if (chipFocused) 1.8.dp else 1.dp,
                    color = when {
                      chipFocused -> Color.White
                      isActive -> AccentGreen
                      else -> Color(0xFF23354A)
                    },
                    shape = RoundedCornerShape(11.dp),
                  )
                  .clickable(interactionSource = chipInt, indication = null) {
                    onSaveEpgUrl(preset.url)
                  }
                  .padding(horizontal = 11.dp, vertical = 7.dp),
              ) {
                Text(
                  text = preset.label,
                  color = when {
                    chipFocused -> TurboOnCyan
                    isActive -> Color(0xFF86EFAC)
                    else -> TurboCyanBright
                  },
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }
        }
      }
    }
  }

  @Composable
  fun UpdatesTabContent() {
    Column(
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(bottom = 24.dp),
    ) {
      // Hero Version & OTA Card
      Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(16.dp))
          .background(
            Brush.verticalGradient(
              colors = listOf(Color(0xFF0E1D2D), TurboSurfaceCard),
            ),
          )
          .border(
            width = 1.dp,
            color = if (hasUpdateAvailable) AccentGreen.copy(alpha = 0.7f) else Color(0xFF1E3247),
            shape = RoundedCornerShape(16.dp),
          )
          .padding(16.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          ColoredIconBox(
            icon = Icons.Rounded.SystemUpdate,
            tint = if (hasUpdateAvailable) AccentGreen else AccentBlue,
            size = 44.dp,
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "IPTV PRO v${BuildConfig.VERSION_NAME}",
              color = TurboTextPrimary,
              fontSize = 17.sp,
              fontWeight = FontWeight.ExtraBold,
            )
            Text(
              text = "Build ${BuildConfig.VERSION_CODE} • GitHub OTA (${AppUpdateManager.GITHUB_REPO_SLUG})",
              color = TurboTextSecondary,
              fontSize = 11.5.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        val statusText = when {
          updateState.isChecking -> "Đang kết nối GitHub Releases để kiểm tra phiên bản mới..."
          updateState.isDownloading -> updateState.statusMessage ?: "Đang tải tệp APK (${(updateState.downloadProgress * 100f).toInt()}%)..."
          updateState.availableRelease != null -> "Đã có bản mới v${updateState.availableRelease.versionName} • Nhấn nút bên dưới để tải và cài đặt tự động."
          !updateState.errorMessage.isNullOrBlank() -> updateState.errorMessage
          !updateState.statusMessage.isNullOrBlank() -> updateState.statusMessage
          else -> "Bạn đang sử dụng phiên bản mới nhất."
        }
        Text(
          text = statusText,
          color = if (hasUpdateAvailable) Color(0xFF86EFAC) else TurboTextSecondary,
          fontSize = 12.5.sp,
        )

        val updInt = remember { MutableInteractionSource() }
        val updFocused by updInt.collectIsFocusedAsState()
        val updShape = RoundedCornerShape(13.dp)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
          modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(updShape)
            .background(
              Brush.horizontalGradient(
                if (hasUpdateAvailable) listOf(Color(0xFF22C55E), Color(0xFF16A34A))
                else listOf(TurboCyanBright, TurboCyan),
              ),
            )
            .border(if (updFocused) 2.dp else 0.dp, Color.White, updShape)
            .clickable(interactionSource = updInt, indication = null, onClick = onCheckAppUpdate)
            .padding(horizontal = 16.dp),
        ) {
          if (updateState.isChecking || updateState.isDownloading) {
            CircularProgressIndicator(
              color = TurboOnCyan,
              strokeWidth = 2.dp,
              modifier = Modifier.size(17.dp),
            )
            Spacer(Modifier.width(8.dp))
          }
          Text(
            text = when {
              updateState.isChecking -> "Đang kiểm tra..."
              updateState.isDownloading -> "Đang tải ${(updateState.downloadProgress * 100f).toInt()}%..."
              updateState.availableRelease != null -> "Cập nhật ngay lên v${updateState.availableRelease.versionName}"
              else -> "Kiểm tra bản cập nhật mới"
            },
            color = TurboOnCyan,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
          )
        }
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(16.dp))
          .background(TurboSurfaceCard)
          .border(1.dp, Color(0xFF1D2938), RoundedCornerShape(16.dp)),
      ) {
        SettingsToggleRow(
          icon = Icons.Rounded.Sync,
          iconTint = AccentBlue,
          title = "Tự động kiểm tra bản mới khi mở app",
          subtitle = "Thông báo ngay khi có bản nâng cấp trên GitHub",
          checked = settings.autoCheckUpdates,
          onCheckedChange = onToggleAutoCheckUpdates,
        )
      }
    }
  }

  @Composable
  fun TabBodySwitcher(tab: SettingsTab) {
    AnimatedContent(
      targetState = tab,
      transitionSpec = { fadeIn() togetherWith fadeOut() },
      label = "settings_tab_content",
    ) { active ->
      when (active) {
        SettingsTab.SOURCES -> SourcesTabContent()
        SettingsTab.PLAYBACK -> PlaybackTabContent()
        SettingsTab.TRANSLATE_EPG -> TranslateAndEpgTabContent()
        SettingsTab.UPDATES -> UpdatesTabContent()
      }
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(TurboBgDeep)
      .statusBarsPadding()
      .navigationBarsPadding()
      .displayCutoutPadding(),
  ) {
    if (isWideTwoPane) {
      // =========================================================================
      // ANDROID TV / ANDROID BOX / LANDSCAPE 2-COLUMN PRO SETTINGS DASHBOARD
      // =========================================================================
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Left Sidebar (30% width, capped 250dp)
        Column(
          modifier = Modifier
            .width(248.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF0A111B))
            .border(1.dp, Color(0xFF1A2839), RoundedCornerShape(18.dp))
            .padding(14.dp),
        ) {
          Text(
            text = "IPTV PRO • Cài đặt",
            color = TurboTextPrimary,
            fontSize = 17.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 14.dp),
          )

          Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            SettingsTab.entries.forEachIndexed { idx, tab ->
              val isSelected = selectedTab == tab
              val tabInt = remember { MutableInteractionSource() }
              val tabFocused by tabInt.collectIsFocusedAsState()
              val showBadgeDot = tab == SettingsTab.UPDATES && hasUpdateAvailable
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .then(if (idx == 0) Modifier.focusRequester(initialFocus) else Modifier)
                  .then(
                    if (isSelected || tabFocused) {
                      Modifier.neonCyanGlow(cornerRadius = 13.dp, alpha = if (tabFocused) 0.42f else 0.24f, spread = 5.dp)
                    } else {
                      Modifier
                    },
                  )
                  .clip(RoundedCornerShape(13.dp))
                  .background(
                    when {
                      tabFocused -> Color(0xFF15384A)
                      isSelected -> Color(0xFF102A38)
                      else -> Color.Transparent
                    },
                  )
                  .border(
                    width = if (tabFocused) 2.dp else if (isSelected) 1.3.dp else 0.dp,
                    color = when {
                      tabFocused -> Color.White
                      isSelected -> TurboCyanBright
                      else -> Color.Transparent
                    },
                    shape = RoundedCornerShape(13.dp),
                  )
                  .clickable(interactionSource = tabInt, indication = null) { selectedTab = tab }
                  .padding(horizontal = 10.dp, vertical = 10.dp),
              ) {
                Box {
                  ColoredIconBox(icon = tab.icon, tint = tab.accent, size = 34.dp)
                  if (showBadgeDot) {
                    Box(
                      modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(AccentGreen)
                        .border(1.5.dp, Color(0xFF0A111B), CircleShape),
                    )
                  }
                }
                Text(
                  text = tab.title,
                  color = if (isSelected || tabFocused) Color.White else TurboTextSecondary,
                  fontSize = 14.sp,
                  fontWeight = if (isSelected || tabFocused) FontWeight.Bold else FontWeight.Medium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }

          // Bottom Version / Channel Summary Pill
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(11.dp))
              .background(Color(0xFF101925))
              .border(1.dp, Color(0xFF1D2C3F), RoundedCornerShape(11.dp))
              .padding(horizontal = 10.dp, vertical = 8.dp),
          ) {
            Text(
              text = "v${BuildConfig.VERSION_NAME} • $channelCount kênh",
              color = TurboTextSecondary,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
            )
          }
        }

        // Right Content Pane (70% width)
        Column(
          modifier = Modifier
            .weight(1f)
            .fillMaxHeight(),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 12.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              ColoredIconBox(icon = selectedTab.icon, tint = selectedTab.accent, size = 34.dp)
              Text(
                text = selectedTab.title,
                color = TurboTextPrimary,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
              )
            }
            SettingsCloseButton(onClick = onClose)
          }

          Box(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f),
          ) {
            TabBodySwitcher(selectedTab)
          }
        }
      }
    } else {
      // =========================================================================
      // PHONE PORTRAIT 4-TAB MODERN SETTINGS LAYOUT
      // =========================================================================
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 16.dp),
      ) {
        // Header: "Cài đặt" + Close button
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 10.dp),
        ) {
          Text(
            text = "Cài đặt",
            color = TurboTextPrimary,
            fontSize = 25.sp,
            fontWeight = FontWeight.Bold,
          )
          SettingsCloseButton(onClick = onClose)
        }

        // Compact 3-Pill Status Strip (Channels • EPG • Version)
        Row(
          horizontalArrangement = Arrangement.spacedBy(7.dp),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 11.dp),
        ) {
          StatusBadgePill(
            text = "$channelCount kênh",
            accentColor = TurboCyanBright,
            onClick = { selectedTab = SettingsTab.SOURCES },
          )
          StatusBadgePill(
            text = if (epgProgramCount > 0) "● EPG sẵn sàng" else "EPG chưa nạp",
            accentColor = if (epgProgramCount > 0) AccentGreen else TurboTextMuted,
            onClick = { selectedTab = SettingsTab.TRANSLATE_EPG },
          )
          val availableVer = updateState.availableRelease?.versionName
          StatusBadgePill(
            text = if (hasUpdateAvailable && !availableVer.isNullOrBlank()) "● Có v$availableVer" else "v${BuildConfig.VERSION_NAME}",
            accentColor = if (hasUpdateAvailable) AccentGreen else AccentBlue,
            onClick = { selectedTab = SettingsTab.UPDATES },
          )
        }

        // 4 Horizontal Pill Tabs
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(7.dp),
          contentPadding = PaddingValues(horizontal = 1.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 13.dp),
        ) {
          items(SettingsTab.entries, key = { it.name }) { tab ->
            val isSel = selectedTab == tab
            val tabInt = remember { MutableInteractionSource() }
            val tabFocused by tabInt.collectIsFocusedAsState()
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(
                  when {
                    tabFocused -> TurboCyanBright
                    isSel -> TurboCyan
                    else -> Color(0xFF101925)
                  },
                )
                .border(
                  width = if (tabFocused) 1.8.dp else 1.dp,
                  color = when {
                    tabFocused -> Color.White
                    isSel -> TurboCyanBright
                    else -> Color(0xFF213144)
                  },
                  shape = RoundedCornerShape(16.dp),
                )
                .clickable(interactionSource = tabInt, indication = null) { selectedTab = tab }
                .padding(horizontal = 13.dp, vertical = 7.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Text(
                  text = tab.shortLabel,
                  color = if (isSel || tabFocused) TurboOnCyan else TurboTextPrimary,
                  fontSize = 12.5.sp,
                  fontWeight = if (isSel || tabFocused) FontWeight.ExtraBold else FontWeight.SemiBold,
                  maxLines = 1,
                )
                if (tab == SettingsTab.UPDATES && hasUpdateAvailable) {
                  Box(
                    modifier = Modifier
                      .size(7.dp)
                      .clip(CircleShape)
                      .background(if (isSel) TurboOnCyan else AccentGreen),
                  )
                }
              }
            }
          }
        }

        // Active Tab Scrollable Body
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        ) {
          TabBodySwitcher(selectedTab)
        }
      }
    }
  }

  // =========================================================================
  // SUB-DIALOGS (ALL PRESERVED)
  // =========================================================================

  if (showImportBoxDialog) {
    ImportM3uBoxDialog(
      onDismiss = { showImportBoxDialog = false },
      onPickLocalFile = { path, replace ->
        showImportBoxDialog = false
        onImportLocalFilePath(path, replace)
      },
      onPasteM3uText = { content, name, replace ->
        showImportBoxDialog = false
        onPasteM3uText(content, name, replace)
      },
      onOpenSystemPicker = {
        showImportBoxDialog = false
        onOpenSystemFilePicker()
      },
      onRequestLegacyPermission = onRequestLegacyStoragePermission,
    )
  }

  if (showClearConfirmDialog) {
    AlertDialog(
      onDismissRequest = { showClearConfirmDialog = false },
      containerColor = TurboSurfaceCard,
      titleContentColor = TurboTextPrimary,
      textContentColor = TurboTextSecondary,
      icon = {
        Icon(
          imageVector = Icons.Rounded.DeleteOutline,
          contentDescription = null,
          tint = Color(0xFFFF6B70),
        )
      },
      title = {
        Text(
          text = "Xóa danh sách M3U cũ?",
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
        )
      },
      text = {
        Text(
          text = "Toàn bộ $channelCount kênh và các nguồn M3U đã lưu sẽ bị xóa. Bạn vẫn có thể nạp lại danh sách mặc định bất cứ lúc nào.",
          fontSize = 13.5.sp,
          color = TurboTextSecondary,
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            showClearConfirmDialog = false
            onClearPlaylist()
          },
        ) {
          Text("Xóa tất cả", color = Color(0xFFFF6B70), fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearConfirmDialog = false }) {
          Text("Hủy", color = TurboCyanBright)
        }
      },
    )
  }

  if (showAddUrlDialog) {
    AddChannelUrlDialog(
      defaultSplitByBroadcaster = settings.smartBranching,
      onDismiss = { showAddUrlDialog = false },
      onConfirm = { url, name, group, ua, ref, replace, split ->
        showAddUrlDialog = false
        onAddUrlSubmit(url, name, group, ua, ref, replace, split)
      },
    )
  }

  if (showAbrDialog) {
    SingleChoiceSettingsDialog(
      title = "Giới hạn trần Auto ABR",
      options = AbrLimit.entries,
      selected = settings.abrLimit,
      labelOf = { it.label },
      onSelect = {
        onSelectAbrLimit(it)
        showAbrDialog = false
      },
      onDismiss = { showAbrDialog = false },
    )
  }

  if (showAspectRatioDialog) {
    SingleChoiceSettingsDialog(
      title = "Tỷ lệ khung hình",
      options = VideoAspectRatio.entries,
      selected = settings.aspectRatio,
      labelOf = { it.label },
      onSelect = {
        onSelectAspectRatio(it)
        showAspectRatioDialog = false
      },
      onDismiss = { showAspectRatioDialog = false },
    )
  }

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

  if (showEpgDialog) {
    EpgUrlDialog(
      currentUrl = settings.epgUrl,
      onDismiss = { showEpgDialog = false },
      onSave = { newUrl ->
        showEpgDialog = false
        onSaveEpgUrl(newUrl)
      },
    )
  }

  if (showTranslationDialog) {
    LiveTranslationDialog(
      settings = settings.translation,
      state = translationState,
      onUpdateSettings = onUpdateTranslationSettings,
      onRequestMicPermission = onRequestMicPermission,
      onTestTranslation = onTestTranslation,
      onDismiss = { showTranslationDialog = false },
    )
  }
}

@Composable
private fun SettingsCloseButton(onClick: () -> Unit) {
  val closeInt = remember { MutableInteractionSource() }
  val closeFocused by closeInt.collectIsFocusedAsState()
  Box(
    modifier = Modifier
      .size(36.dp)
      .clip(CircleShape)
      .background(if (closeFocused) TurboCyan else TurboSurfaceElevated)
      .border(
        width = if (closeFocused) 2.dp else 1.dp,
        color = if (closeFocused) Color.White else Color(0xFF283546),
        shape = CircleShape,
      )
      .clickable(interactionSource = closeInt, indication = null, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = Icons.Rounded.Close,
      contentDescription = "Đóng cài đặt",
      tint = if (closeFocused) TurboOnCyan else Color(0xFFA2B3C7),
      modifier = Modifier.size(18.dp),
    )
  }
}

@Composable
private fun StatusBadgePill(
  text: String,
  accentColor: Color,
  onClick: () -> Unit,
) {
  Box(
    modifier = Modifier
      .clip(RoundedCornerShape(10.dp))
      .background(accentColor.copy(alpha = 0.13f))
      .border(0.9.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 9.dp, vertical = 4.dp),
  ) {
    Text(
      text = text,
      color = accentColor,
      fontSize = 11.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
    )
  }
}

@Composable
private fun ColoredIconBox(
  icon: ImageVector,
  tint: Color,
  size: androidx.compose.ui.unit.Dp = 34.dp,
) {
  Box(
    modifier = Modifier
      .size(size)
      .clip(RoundedCornerShape(10.dp))
      .background(tint.copy(alpha = 0.16f))
      .border(0.9.dp, tint.copy(alpha = 0.38f), RoundedCornerShape(10.dp)),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = tint,
      modifier = Modifier.size(size * 0.54f),
    )
  }
}

@Composable
private fun QuickActionTile(
  icon: ImageVector,
  iconColor: Color,
  title: String,
  subtitle: String,
  highlighted: Boolean = false,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val interaction = remember { MutableInteractionSource() }
  val focused by interaction.collectIsFocusedAsState()
  val shape = RoundedCornerShape(15.dp)
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
    modifier = modifier
      .heightIn(min = 104.dp)
      .clip(shape)
      .background(
        when {
          focused -> Color(0xFF163547)
          highlighted -> Color(0xFF102B36)
          else -> TurboSurfaceCard
        },
      )
      .border(
        width = if (focused) 2.dp else 1.dp,
        color = when {
          focused -> Color.White
          highlighted -> iconColor
          else -> Color(0xFF1D2B3B)
        },
        shape = shape,
      )
      .clickable(interactionSource = interaction, indication = null, onClick = onClick)
      .padding(horizontal = 10.dp, vertical = 12.dp),
  ) {
    ColoredIconBox(icon = icon, tint = iconColor, size = 36.dp)
    Spacer(Modifier.height(7.dp))
    Text(
      text = title,
      color = if (focused) TurboCyanBright else TurboTextPrimary,
      fontSize = 12.5.sp,
      lineHeight = 16.sp,
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(2.dp))
    Text(
      text = subtitle,
      color = TurboTextMuted,
      fontSize = 11.sp,
      lineHeight = 14.sp,
      textAlign = TextAlign.Center,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun SectionLabel(text: String) {
  Text(
    text = text,
    color = TurboSectionLabel,
    fontSize = 11.5.sp,
    fontWeight = FontWeight.Bold,
    letterSpacing = 0.8.sp,
    modifier = Modifier.padding(start = 2.dp, top = 2.dp),
  )
}

@Composable
private fun TurboModeCard(
  mode: TurboMode,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val interaction = remember { MutableInteractionSource() }
  val focused by interaction.collectIsFocusedAsState()
  val shape = RoundedCornerShape(14.dp)
  Box(
    modifier = modifier
      .then(
        if (selected || focused) {
          Modifier.neonCyanGlow(cornerRadius = 14.dp, alpha = if (focused) 0.45f else 0.34f, spread = 7.dp)
        } else {
          Modifier
        },
      )
      .height(78.dp)
      .clip(shape)
      .background(
        if (selected || focused) {
          Brush.verticalGradient(listOf(TurboSurfaceCardSelected, TurboSurfaceCard))
        } else {
          Brush.verticalGradient(listOf(TurboSurfaceCard, TurboSurfaceCard))
        },
      )
      .border(
        width = if (focused) 2.2.dp else if (selected) 1.6.dp else 1.dp,
        color = if (focused) Color.White else if (selected) TurboCyanBright else Color(0xFF1D2938),
        shape = shape,
      )
      .clickable(interactionSource = interaction, indication = null, onClick = onClick)
      .padding(horizontal = 8.dp, vertical = 10.dp),
  ) {
    if (selected) {
      Box(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .size(18.dp)
          .clip(CircleShape)
          .background(TurboCyanBright),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Check,
          contentDescription = "Đang chọn",
          tint = TurboOnCyan,
          modifier = Modifier.size(12.dp),
        )
      }
    }

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier.align(Alignment.Center),
    ) {
      Text(
        text = mode.title,
        color = if (focused) TurboCyanBright else TurboTextPrimary,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 1,
      )
      Spacer(Modifier.height(3.dp))
      Text(
        text = mode.subtitle,
        color = TurboTextSecondary,
        fontSize = 11.sp,
        textAlign = TextAlign.Center,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun SettingsValueRow(
  icon: ImageVector,
  iconTint: Color,
  title: String,
  value: String,
  subtitle: String? = null,
  onClick: () -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val focused by interaction.collectIsFocusedAsState()
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier
      .fillMaxWidth()
      .background(if (focused) Color(0xFF173444) else Color.Transparent)
      .border(
        width = if (focused) 1.5.dp else 0.dp,
        color = if (focused) Color.White else Color.Transparent,
      )
      .clickable(interactionSource = interaction, indication = null, onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 12.dp),
  ) {
    ColoredIconBox(icon = icon, tint = iconTint, size = 34.dp)
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        color = if (focused) TurboCyanBright else TurboTextPrimary,
        fontSize = 14.sp,
        fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      if (!subtitle.isNullOrBlank()) {
        Spacer(Modifier.height(2.dp))
        Text(
          text = subtitle,
          color = TurboTextSecondary,
          fontSize = 11.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.widthIn(max = 155.dp),
    ) {
      Text(
        text = value,
        color = TurboCyanBright,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false),
      )
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.ArrowRight,
        contentDescription = null,
        tint = TurboCyanBright,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
private fun SettingsToggleRow(
  icon: ImageVector,
  iconTint: Color,
  title: String,
  subtitle: String? = null,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val focused by interaction.collectIsFocusedAsState()
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier
      .fillMaxWidth()
      .background(if (focused) Color(0xFF173444) else Color.Transparent)
      .border(
        width = if (focused) 1.5.dp else 0.dp,
        color = if (focused) Color.White else Color.Transparent,
      )
      .clickable(interactionSource = interaction, indication = null) { onCheckedChange(!checked) }
      .padding(horizontal = 14.dp, vertical = 11.dp),
  ) {
    ColoredIconBox(icon = icon, tint = iconTint, size = 34.dp)
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        color = if (focused) TurboCyanBright else TurboTextPrimary,
        fontSize = 14.sp,
        fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      if (!subtitle.isNullOrBlank()) {
        Spacer(Modifier.height(2.dp))
        Text(
          text = subtitle,
          color = TurboTextSecondary,
          fontSize = 11.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    TurboSwitch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      interactive = false,
    )
  }
}

@Composable
private fun SettingsDivider() {
  HorizontalDivider(
    color = TurboDivider,
    thickness = 1.dp,
    modifier = Modifier.padding(horizontal = 14.dp),
  )
}

@Composable
private fun AddChannelUrlDialog(
  defaultSplitByBroadcaster: Boolean,
  onDismiss: () -> Unit,
  onConfirm: (url: String, name: String, group: String, ua: String, referer: String, replaceList: Boolean, splitByBroadcaster: Boolean) -> Unit,
) {
  var url by remember { mutableStateOf("") }
  var name by remember { mutableStateOf("") }
  var selectedGroup by remember { mutableStateOf("Trực tiếp") }
  var userAgent by remember { mutableStateOf("") }
  var referer by remember { mutableStateOf("") }
  var showAdvanced by remember { mutableStateOf(false) }
  var replaceList by remember { mutableStateOf(false) }
  var splitByBroadcaster by remember { mutableStateOf(defaultSplitByBroadcaster) }

  val textFieldColors = OutlinedTextFieldDefaults.colors(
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
    title = {
      Text(
        text = "Thêm link kênh / M3U",
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(9.dp),
        modifier = Modifier.verticalScroll(rememberScrollState()),
      ) {
        OutlinedTextField(
          value = url,
          onValueChange = { url = it },
          label = { Text("URL (.m3u8, .m3u, .mpd)") },
          placeholder = { Text("https://example.com/playlist.m3u", color = TurboTextMuted) },
          singleLine = true,
          colors = textFieldColors,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Tên nguồn / Tên kênh (tùy chọn)") },
          placeholder = { Text("VD: VIE Tổng hợp hoặc VTV3 HD", color = TurboTextMuted) },
          singleLine = true,
          colors = textFieldColors,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          listOf("Trực tiếp", "Phim").forEach { grp ->
            val isSel = selectedGroup == grp
            Box(
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isSel) TurboCyan.copy(alpha = 0.22f) else TurboSurfaceElevated)
                .border(1.dp, if (isSel) TurboCyanBright else Color(0xFF283748), RoundedCornerShape(10.dp))
                .clickable { selectedGroup = grp }
                .padding(vertical = 8.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = grp,
                color = if (isSel) TurboCyanBright else TurboTextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }

        Text(
          text = if (showAdvanced) "▾ Ẩn tùy chọn HTTP Headers" else "▸ Tùy chọn nâng cao (User-Agent / Referer)",
          color = TurboCyanBright,
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier
            .clickable { showAdvanced = !showAdvanced }
            .padding(vertical = 2.dp),
        )

        if (showAdvanced) {
          OutlinedTextField(
            value = userAgent,
            onValueChange = { userAgent = it },
            label = { Text("User-Agent") },
            singleLine = true,
            colors = textFieldColors,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = referer,
            onValueChange = { referer = it },
            label = { Text("Referer") },
            singleLine = true,
            colors = textFieldColors,
            modifier = Modifier.fillMaxWidth(),
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .clickable { splitByBroadcaster = !splitByBroadcaster },
        ) {
          Checkbox(
            checked = splitByBroadcaster,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(
              checkedColor = TurboCyan,
              uncheckedColor = TurboTextSecondary,
              checkmarkColor = TurboOnCyan,
            ),
          )
          Text(
            text = "Tự động chia nhỏ theo nhà đài (VTV, FIFA+, Eurosport...)",
            color = TurboTextPrimary,
            fontSize = 12.sp,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .clickable { replaceList = !replaceList },
        ) {
          Checkbox(
            checked = replaceList,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(
              checkedColor = TurboCyan,
              uncheckedColor = TurboTextSecondary,
              checkmarkColor = TurboOnCyan,
            ),
          )
          Text(
            text = "Thay thế toàn bộ danh sách hiện tại",
            color = TurboTextSecondary,
            fontSize = 12.sp,
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        enabled = url.isNotBlank(),
        onClick = { onConfirm(url.trim(), name.trim(), selectedGroup, userAgent.trim(), referer.trim(), replaceList, splitByBroadcaster) },
      ) {
        Text("Thêm ngay", color = TurboCyanBright, fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Hủy", color = TurboTextSecondary)
      }
    },
  )
}

@Composable
private fun EpgUrlDialog(
  currentUrl: String,
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
) {
  var url by remember(currentUrl) { mutableStateOf(currentUrl) }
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
    title = {
      Text("Lịch phát sóng EPG (XMLTV)", fontSize = 18.sp, fontWeight = FontWeight.Bold)
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Nhập link XMLTV (.xml hoặc .xml.gz) để hiển thị chương trình đang chiếu & tìm trận đấu theo lịch phát sóng.",
          color = TurboTextSecondary,
          fontSize = 12.5.sp,
        )
        OutlinedTextField(
          value = url,
          onValueChange = { url = it },
          label = { Text("URL EPG XMLTV") },
          placeholder = { Text("https://example.com/epg.xml.gz", color = TurboTextMuted) },
          singleLine = true,
          colors = tfColors,
          modifier = Modifier.fillMaxWidth(),
        )
        Text(
          text = "Chọn nhanh nguồn EPG miễn phí:",
          color = TurboCyanBright,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.Bold,
        )
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
          FootballMatchFinderService.FREE_EPG_PRESETS.forEach { preset ->
            val selectedPreset = url.equals(preset.url, ignoreCase = true)
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (selectedPreset) Color(0xFF10303E) else Color(0xFF101824))
                .border(
                  width = 1.dp,
                  color = if (selectedPreset) TurboCyanBright else Color(0xFF213146),
                  shape = RoundedCornerShape(10.dp),
                )
                .clickable { url = preset.url }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
              Text(
                text = preset.label,
                color = if (selectedPreset) TurboCyanBright else TurboTextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = preset.subtitle,
                color = TurboTextSecondary,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = { onSave(url.trim()) }) {
        Text(
          text = if (url.isBlank()) "Xóa EPG" else "Tải lịch EPG",
          color = TurboCyanBright,
          fontWeight = FontWeight.Bold,
        )
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Đóng", color = TurboTextSecondary)
      }
    },
  )
}

@Composable
private fun <T> SingleChoiceSettingsDialog(
  title: String,
  options: List<T>,
  selected: T,
  labelOf: (T) -> String,
  onSelect: (T) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = TurboSurfaceCard,
    titleContentColor = TurboTextPrimary,
    title = {
      Text(text = title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { option ->
          val isSel = option == selected
          val rowInt = remember { MutableInteractionSource() }
          val rowFocused by rowInt.collectIsFocusedAsState()
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(if (rowFocused) TurboSurfaceCardSelected else Color.Transparent)
              .border(
                width = if (rowFocused) 1.5.dp else 0.dp,
                color = if (rowFocused) Color.White else Color.Transparent,
                shape = RoundedCornerShape(10.dp),
              )
              .clickable(interactionSource = rowInt, indication = null) { onSelect(option) }
              .padding(horizontal = 4.dp, vertical = 6.dp),
          ) {
            RadioButton(
              selected = isSel,
              onClick = null,
              colors = RadioButtonDefaults.colors(
                selectedColor = TurboCyanBright,
                unselectedColor = TurboTextSecondary,
              ),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = labelOf(option),
              color = if (isSel || rowFocused) TurboCyanBright else TurboTextPrimary,
              fontSize = 14.5.sp,
              fontWeight = if (isSel || rowFocused) FontWeight.SemiBold else FontWeight.Normal,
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
