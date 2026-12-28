package com.turboiptv.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TravelExplore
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
  var showAddUrlDialog by remember { mutableStateOf(false) }
  var showImportBoxDialog by remember { mutableStateOf(false) }
  var showClearConfirmDialog by remember { mutableStateOf(false) }
  var showAbrDialog by remember { mutableStateOf(false) }
  var showAspectRatioDialog by remember { mutableStateOf(false) }
  var showSleepTimerDialog by remember { mutableStateOf(false) }
  var showEpgDialog by remember { mutableStateOf(false) }
  var showTranslationDialog by remember { mutableStateOf(false) }

  val initialFocus = remember { FocusRequester() }
  LaunchedEffect(Unit) {
    delay(60L)
    runCatching { initialFocus.requestFocus() }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(TurboBgDeep)
      .statusBarsPadding()
      .navigationBarsPadding(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 760.dp),
    ) {
      // Top Header: "Cài đặt" + Circular Close button
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 20.dp, end = 18.dp, top = 14.dp, bottom = 14.dp),
      ) {
        Text(
          text = "Cài đặt",
          color = TurboTextPrimary,
          fontSize = 26.sp,
          fontWeight = FontWeight.Bold,
        )

        val closeInt = remember { MutableInteractionSource() }
        val closeFocused by closeInt.collectIsFocusedAsState()
        Box(
          modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(if (closeFocused) TurboCyan else TurboSurfaceElevated)
            .border(
              width = if (closeFocused) 2.dp else 1.dp,
              color = if (closeFocused) Color.White else Color(0xFF283546),
              shape = CircleShape,
            )
            .clickable(interactionSource = closeInt, indication = null, onClick = onClose),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Đóng cài đặt",
            tint = if (closeFocused) TurboOnCyan else Color(0xFFA2B3C7),
            modifier = Modifier.size(19.dp),
          )
        }
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 18.dp),
      ) {
        // Section 1: NGUỒN PHÁT IPTV
        SectionLabel("NGUỒN PHÁT IPTV")

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(TurboSurfaceCard)
            .border(1.dp, Color(0xFF1D2938), RoundedCornerShape(16.dp))
            .padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
          // Primary Cyan Pill CTA
          val ctaInt = remember { MutableInteractionSource() }
          val ctaFocused by ctaInt.collectIsFocusedAsState()
          val ctaShape = RoundedCornerShape(23.dp)
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
              .fillMaxWidth()
              .focusRequester(initialFocus)
              .neonCyanGlow(cornerRadius = 23.dp, alpha = if (ctaFocused) 0.42f else 0.22f, spread = 5.dp)
              .height(46.dp)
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
                modifier = Modifier.size(19.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text = "Thêm link kênh / M3U (.m3u8, .m3u)",
                color = TurboOnCyan,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
              )
            }
          }

          // Auto-Discovery Catalog CTA (Search & 1-click add official public IPTV packs!)
          val discInt = remember { MutableInteractionSource() }
          val discFocused by discInt.collectIsFocusedAsState()
          val discShape = RoundedCornerShape(22.dp)
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
              .fillMaxWidth()
              .height(44.dp)
              .clip(discShape)
              .background(if (discFocused) Color(0xFF15394A) else Color(0xFF0F2432))
              .border(
                width = if (discFocused) 2.2.dp else 1.2.dp,
                color = if (discFocused) Color.White else TurboCyanBright.copy(alpha = 0.78f),
                shape = discShape,
              )
              .clickable(interactionSource = discInt, indication = null, onClick = onOpenDiscovery)
              .padding(horizontal = 14.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.TravelExplore,
              contentDescription = null,
              tint = TurboCyanBright,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text(
              text = "Tự tìm & thêm kho kênh IPTV miễn phí (Bóng đá, Phim...)",
              color = TurboCyanBright,
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          // Secondary Outlined Pill Buttons (Nhập tệp .M3U opens Box/USB File Browser!)
          Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            OutlinedCyanPillButton(
              text = "Nhập tệp .M3U",
              onClick = { showImportBoxDialog = true },
              modifier = Modifier.weight(1f),
            )
            OutlinedCyanPillButton(
              text = "Xuất danh sách",
              onClick = onExportPlaylistClick,
              modifier = Modifier.weight(1f),
            )
          }

          // Restore Bundled VIE Default Playlist Button (100 channels built-in!)
          val restoreInt = remember { MutableInteractionSource() }
          val restoreFocused by restoreInt.collectIsFocusedAsState()
          val restoreShape = RoundedCornerShape(21.dp)
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
              .fillMaxWidth()
              .height(40.dp)
              .clip(restoreShape)
              .background(if (restoreFocused) Color(0xFF163544) else Color(0xFF101F2A))
              .border(
                width = if (restoreFocused) 2.dp else 1.dp,
                color = if (restoreFocused) Color.White else TurboCyan.copy(alpha = 0.5f),
                shape = restoreShape,
              )
              .clickable(interactionSource = restoreInt, indication = null, onClick = onRestoreBundledDefault)
              .padding(horizontal = 12.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.LiveTv,
              contentDescription = null,
              tint = TurboCyanBright,
              modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = "Nạp lại danh sách mặc định tích hợp sẵn (416 kênh VN & Bóng đá)",
              color = TurboCyanBright,
              fontSize = 12.5.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          // Health Scan & Clean Dead Channels Row
          if (channelCount > 0) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              val scanInt = remember { MutableInteractionSource() }
              val scanFocused by scanInt.collectIsFocusedAsState()
              val scanShape = RoundedCornerShape(21.dp)
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                  .weight(1f)
                  .height(40.dp)
                  .clip(scanShape)
                  .background(if (healthScan.isScanning || scanFocused) Color(0xFF132D3A) else Color(0xFF101924))
                  .border(
                    width = if (scanFocused) 2.dp else 1.dp,
                    color = if (scanFocused) Color.White else TurboCyan.copy(alpha = 0.55f),
                    shape = scanShape,
                  )
                  .clickable(interactionSource = scanInt, indication = null) {
                    if (healthScan.isScanning) onStopHealthScan() else onStartHealthScan()
                  }
                  .padding(horizontal = 10.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Radar,
                  contentDescription = null,
                  tint = TurboCyanBright,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                  text = if (healthScan.isScanning) {
                    "Dừng (${healthScan.checkedCount}/${healthScan.totalCount})"
                  } else {
                    "Quét kênh sống/chết"
                  },
                  color = TurboCyanBright,
                  fontSize = 12.5.sp,
                  fontWeight = FontWeight.Medium,
                  maxLines = 1,
                )
              }

              if (deadChannelCount > 0) {
                val cleanInt = remember { MutableInteractionSource() }
                val cleanFocused by cleanInt.collectIsFocusedAsState()
                val cleanShape = RoundedCornerShape(21.dp)
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.Center,
                  modifier = Modifier
                    .height(40.dp)
                    .clip(cleanShape)
                    .background(Color(0xFF231814))
                    .border(
                      width = if (cleanFocused) 2.dp else 1.dp,
                      color = if (cleanFocused) Color.White else Color(0x99F59E0B),
                      shape = cleanShape,
                    )
                    .clickable(interactionSource = cleanInt, indication = null, onClick = onRemoveDeadChannels)
                    .padding(horizontal = 12.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.CleaningServices,
                    contentDescription = null,
                    tint = Color(0xFFFBBF24),
                    modifier = Modifier.size(15.dp),
                  )
                  Spacer(Modifier.width(5.dp))
                  Text(
                    text = "Dọn lỗi ($deadChannelCount)",
                    color = Color(0xFFFBBF24),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              }
            }
          }

          // Multi-M3U Sources List
          if (playlists.isNotEmpty()) {
            HorizontalDivider(color = TurboDivider, thickness = 1.dp)
            Text(
              text = "NGUỒN ĐÃ LƯU (${playlists.size})",
              color = TurboTextMuted,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              letterSpacing = 0.6.sp,
            )
            playlists.forEach { src ->
              val isRefreshing = refreshingPlaylistId == src.id
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(11.dp))
                  .background(Color(0xFF0E151F))
                  .border(0.8.dp, Color(0xFF1D2A3A), RoundedCornerShape(11.dp))
                  .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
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

          // Clear All M3U Playlist Button
          val hasChannels = channelCount > 0
          val clearInt = remember { MutableInteractionSource() }
          val clearFocused by clearInt.collectIsFocusedAsState()
          val clearShape = RoundedCornerShape(21.dp)
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
              .fillMaxWidth()
              .height(42.dp)
              .clip(clearShape)
              .background(if (hasChannels) Color(0xFF1F1217) else Color(0xFF101620))
              .border(
                width = if (clearFocused) 2.dp else 1.dp,
                color = if (clearFocused) Color.White else if (hasChannels) Color(0x99EF5350) else Color(0xFF232F3E),
                shape = clearShape,
              )
              .clickable(enabled = hasChannels, interactionSource = clearInt, indication = null) {
                showClearConfirmDialog = true
              }
              .padding(horizontal = 16.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteOutline,
              contentDescription = null,
              tint = if (hasChannels) Color(0xFFFF6B70) else TurboTextMuted,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = if (hasChannels) {
                "Xóa toàn bộ danh sách M3U ($channelCount kênh)"
              } else {
                "Danh sách M3U đang trống"
              },
              color = if (hasChannels) Color(0xFFFF6B70) else TurboTextMuted,
              fontSize = 13.sp,
              fontWeight = FontWeight.Medium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Spacer(Modifier.height(20.dp))

        // Section 2: DỊCH THUẬT KÊNH NƯỚC NGOÀI (LỜI NÓI & CHỮ)
        SectionLabel("DỊCH THUẬT KÊNH NƯỚC NGOÀI (LỜI NÓI & CHỮ)")

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(TurboSurfaceCard)
            .border(1.dp, Color(0xFF1D2938), RoundedCornerShape(16.dp)),
        ) {
          val tr = settings.translation
          SettingsToggleRow(
            title = "Bật dịch thuật trực tiếp (Lời nói & Chữ)",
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
            title = "Tùy chỉnh AI, ngôn ngữ & giọng đọc",
            subtitle = modeSummary,
            value = tr.engine.shortBadge,
            onClick = { showTranslationDialog = true },
          )
        }

        Spacer(Modifier.height(20.dp))

        // Section 3: TỐC ĐỘ & BỘ ĐỆM (TURBO)
        SectionLabel("TỐC ĐỘ & BỘ ĐỆM (TURBO)")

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

        Spacer(Modifier.height(12.dp))

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(TurboSurfaceCard)
            .border(1.dp, Color(0xFF1D2938), RoundedCornerShape(16.dp)),
        ) {
          SettingsToggleRow(
            title = "Giải mã phần cứng (Tăng tốc)",
            checked = settings.hardwareDecoding,
            onCheckedChange = onToggleHardwareDecoding,
          )
          SettingsDivider()
          SettingsToggleRow(
            title = "Tự động kết nối lại khi rớt mạng",
            checked = settings.autoReconnect,
            onCheckedChange = onToggleAutoReconnect,
          )
        }

        Spacer(Modifier.height(20.dp))

        // Section 3: PHÁT & HIỂN THỊ
        SectionLabel("PHÁT & HIỂN THỊ")

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(TurboSurfaceCard)
            .border(1.dp, Color(0xFF1D2938), RoundedCornerShape(16.dp)),
        ) {
          SettingsValueRow(
            title = "Giới hạn trần Auto ABR",
            value = settings.abrLimit.label,
            onClick = { showAbrDialog = true },
          )
          SettingsDivider()
          SettingsValueRow(
            title = "Tỷ lệ khung hình",
            value = settings.aspectRatio.label,
            onClick = { showAspectRatioDialog = true },
          )
          SettingsDivider()
          SettingsValueRow(
            title = "Hẹn giờ tắt (Sleep Timer)",
            value = if (sleepTimerRemainingSec > 0L) formatCountdown(sleepTimerRemainingSec) else "Tắt",
            onClick = { showSleepTimerDialog = true },
          )
          SettingsDivider()
          SettingsToggleRow(
            title = "Tự chia nhỏ nhà đài (VTV, HTV, FIFA+, Eurosport...)",
            checked = settings.smartBranching,
            onCheckedChange = onToggleSmartBranching,
          )
          SettingsDivider()
          SettingsToggleRow(
            title = "Ẩn kênh bị lỗi / chết",
            checked = settings.hideDeadChannels,
            onCheckedChange = onToggleHideDeadChannels,
          )
          SettingsDivider()
          SettingsToggleRow(
            title = "Hiện thông số HUD trên video",
            checked = settings.showHud,
            onCheckedChange = onToggleShowHud,
          )
          SettingsDivider()
          SettingsToggleRow(
            title = "Tự xoay ngang khi toàn màn hình",
            checked = settings.autoRotateFullscreen,
            onCheckedChange = onToggleAutoRotateFullscreen,
          )
        }

        Spacer(Modifier.height(20.dp))

        // Section 4: LỊCH PHÁT SÓNG (EPG XMLTV)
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
            title = "Nguồn lịch EPG (.xml / .xml.gz)",
            value = epgSummary,
            onClick = { showEpgDialog = true },
          )
        }

        Spacer(Modifier.height(20.dp))

        // Section 5: CẬP NHẬT ỨNG DỤNG (GitHub Releases OTA)
        SectionLabel("CẬP NHẬT ỨNG DỤNG")

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(TurboSurfaceCard)
            .border(1.dp, Color(0xFF1D2938), RoundedCornerShape(16.dp)),
        ) {
          SettingsToggleRow(
            title = "Tự động kiểm tra bản mới khi mở app",
            checked = settings.autoCheckUpdates,
            onCheckedChange = onToggleAutoCheckUpdates,
          )
          SettingsDivider()
          val updateSubtitle = when {
            updateState.isChecking -> "Đang kết nối GitHub (${AppUpdateManager.GITHUB_REPO_SLUG})..."
            updateState.isDownloading -> updateState.statusMessage ?: "Đang tải tệp APK..."
            updateState.availableRelease != null -> "Có bản mới v${updateState.availableRelease.versionName} • Nhấn để tải & cài đặt"
            !updateState.errorMessage.isNullOrBlank() -> updateState.errorMessage
            !updateState.statusMessage.isNullOrBlank() -> updateState.statusMessage
            else -> "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) • ${AppUpdateManager.GITHUB_REPO_SLUG}"
          }
          val updateActionLabel = when {
            updateState.isChecking -> "Đang kiểm tra..."
            updateState.isDownloading -> "${(updateState.downloadProgress * 100f).toInt()}%"
            updateState.availableRelease != null -> "Cập nhật v${updateState.availableRelease.versionName}"
            else -> "Kiểm tra"
          }
          SettingsValueRow(
            title = "Kiểm tra bản cập nhật mới",
            subtitle = updateSubtitle,
            value = updateActionLabel,
            onClick = onCheckAppUpdate,
          )
        }

        Spacer(Modifier.height(26.dp))

        Text(
          text = "IPTV PRO v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) • AI Live Translate & Auto-Broadcaster",
          color = TurboTextMuted,
          fontSize = 12.sp,
          textAlign = TextAlign.Center,
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 22.dp),
        )
      }
    }
  }

  // Built-in Android Box / USB / Local File Browser Dialog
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

  // Clear M3U Playlist Confirmation Dialog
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
          text = "Toàn bộ $channelCount kênh và các nguồn M3U đã lưu sẽ bị xóa. Bạn vẫn có thể nạp lại danh sách VIE mặc định bất cứ lúc nào.",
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
private fun SectionLabel(text: String) {
  Text(
    text = text,
    color = TurboSectionLabel,
    fontSize = 12.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 0.8.sp,
    modifier = Modifier.padding(start = 2.dp, bottom = 10.dp),
  )
}

@Composable
private fun OutlinedCyanPillButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val interaction = remember { MutableInteractionSource() }
  val focused by interaction.collectIsFocusedAsState()
  val shape = RoundedCornerShape(21.dp)
  Box(
    modifier = modifier
      .height(42.dp)
      .clip(shape)
      .background(if (focused) Color(0xFF163544) else Color(0xFF101924))
      .border(
        width = if (focused) 2.dp else 1.dp,
        color = if (focused) Color.White else TurboCyan.copy(alpha = 0.58f),
        shape = shape,
      )
      .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = text,
      color = if (focused) Color.White else TurboCyanBright,
      fontSize = 13.5.sp,
      fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
      maxLines = 1,
    )
  }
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
      .height(82.dp)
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
        fontSize = 11.5.sp,
        textAlign = TextAlign.Center,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun SettingsValueRow(
  title: String,
  value: String,
  subtitle: String? = null,
  onClick: () -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val focused by interaction.collectIsFocusedAsState()
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier
      .fillMaxWidth()
      .background(if (focused) Color(0xFF173444) else Color.Transparent)
      .border(
        width = if (focused) 1.5.dp else 0.dp,
        color = if (focused) Color.White else Color.Transparent,
      )
      .clickable(interactionSource = interaction, indication = null, onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 14.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        color = if (focused) TurboCyanBright else TurboTextPrimary,
        fontSize = 14.5.sp,
        fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      if (!subtitle.isNullOrBlank()) {
        Spacer(Modifier.height(2.dp))
        Text(
          text = subtitle,
          color = TurboTextSecondary,
          fontSize = 12.sp,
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
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Medium,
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
  title: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val focused by interaction.collectIsFocusedAsState()
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = Modifier
      .fillMaxWidth()
      .background(if (focused) Color(0xFF173444) else Color.Transparent)
      .border(
        width = if (focused) 1.5.dp else 0.dp,
        color = if (focused) Color.White else Color.Transparent,
      )
      .clickable(interactionSource = interaction, indication = null) { onCheckedChange(!checked) }
      .padding(horizontal = 16.dp, vertical = 13.dp),
  ) {
    Text(
      text = title,
      color = if (focused) TurboCyanBright else TurboTextPrimary,
      fontSize = 14.5.sp,
      fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Normal,
      modifier = Modifier
        .weight(1f)
        .padding(end = 10.dp),
    )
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
