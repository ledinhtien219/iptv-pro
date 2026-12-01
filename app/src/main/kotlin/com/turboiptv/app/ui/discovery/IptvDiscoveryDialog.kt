package com.turboiptv.app.ui.discovery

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.turboiptv.app.data.DiscoveryCatalogItem
import com.turboiptv.app.data.DiscoverySection
import com.turboiptv.app.data.IptvDiscoveryService
import com.turboiptv.app.model.Channel
import com.turboiptv.app.model.ChannelHealth
import com.turboiptv.app.ui.DiscoveryUiState
import com.turboiptv.app.ui.components.ChannelLogoTile
import com.turboiptv.app.ui.components.neonCyanGlow
import com.turboiptv.app.ui.theme.TurboCyan
import com.turboiptv.app.ui.theme.TurboCyanBright
import com.turboiptv.app.ui.theme.TurboDivider
import com.turboiptv.app.ui.theme.TurboOnCyan
import com.turboiptv.app.ui.theme.TurboSurfaceCard
import com.turboiptv.app.ui.theme.TurboSurfaceCardSelected
import com.turboiptv.app.ui.theme.TurboSurfaceElevated
import com.turboiptv.app.ui.theme.TurboTextMuted
import com.turboiptv.app.ui.theme.TurboTextPrimary
import com.turboiptv.app.ui.theme.TurboTextSecondary
import kotlinx.coroutines.delay

private enum class DiscoveryTab(val label: String) {
  CATEGORY("Thể loại"),
  COUNTRY("Quốc gia"),
  SEARCH("Tìm toàn cầu"),
}

@Composable
fun IptvDiscoveryDialog(
  state: DiscoveryUiState,
  existingUrls: Set<String>,
  onImportPreset: (DiscoveryCatalogItem) -> Unit,
  onOpenPreview: (DiscoveryCatalogItem) -> Unit,
  onClosePreview: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onTriggerSearch: (String) -> Unit,
  onScanDisplayedLive: () -> Unit,
  onStopScan: () -> Unit,
  onAddSingleChannel: (Channel, playImmediately: Boolean) -> Unit,
  onAddAllDisplayed: (onlyOnline: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  var activeTab by remember { mutableStateOf(DiscoveryTab.CATEGORY) }
  var previewFilter by remember { mutableStateOf("") }
  val initialFocus = remember { FocusRequester() }

  LaunchedEffect(Unit) {
    delay(60L)
    runCatching { initialFocus.requestFocus() }
  }

  // Reset local filter when switching preview
  LaunchedEffect(state.previewTitle) {
    previewFilter = ""
  }

  val isPreviewMode = state.previewTitle != null

  Dialog(
    onDismissRequest = {
      onStopScan()
      onDismiss()
    },
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    val cardShape = RoundedCornerShape(18.dp)
    Column(
      modifier = Modifier
        .fillMaxWidth(0.94f)
        .fillMaxHeight(0.88f)
        .widthIn(max = 680.dp)
        .neonCyanGlow(cornerRadius = 18.dp, alpha = 0.26f, spread = 8.dp)
        .clip(cardShape)
        .background(Color(0xFA0A111B))
        .border(1.2.dp, TurboCyan.copy(alpha = 0.6f), cardShape)
        .padding(16.dp),
    ) {
      // Top Header
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        if (isPreviewMode) {
          val backInt = remember { MutableInteractionSource() }
          val backFocused by backInt.collectIsFocusedAsState()
          Box(
            modifier = Modifier
              .size(36.dp)
              .clip(CircleShape)
              .background(if (backFocused) TurboCyan else TurboSurfaceElevated)
              .border(
                width = if (backFocused) 2.dp else 1.dp,
                color = if (backFocused) Color.White else TurboCyan.copy(alpha = 0.5f),
                shape = CircleShape,
              )
              .clickable(interactionSource = backInt, indication = null) {
                onStopScan()
                onClosePreview()
              },
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Quay lại",
              tint = if (backFocused) TurboOnCyan else TurboCyanBright,
              modifier = Modifier.size(18.dp),
            )
          }
        } else {
          Box(
            modifier = Modifier
              .size(36.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(Color(0xFF122C3A))
              .border(1.dp, TurboCyanBright.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.TravelExplore,
              contentDescription = null,
              tint = TurboCyanBright,
              modifier = Modifier.size(20.dp),
            )
          }
        }

        Spacer(Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = state.previewTitle ?: "Kho & Tìm nguồn IPTV tự động",
            color = TurboTextPrimary,
            fontSize = 16.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = if (isPreviewMode) {
              "${state.previewChannels.size} kênh • Lọc kênh sống rồi thêm 1 chạm"
            } else {
              "Nguồn mở công khai (iptv-org & Free-TV) • Thể thao, Phim, Quốc tế"
            },
            color = TurboTextSecondary,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        val closeInt = remember { MutableInteractionSource() }
        val closeFocused by closeInt.collectIsFocusedAsState()
        Box(
          modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (closeFocused) TurboCyan else TurboSurfaceElevated)
            .border(
              width = if (closeFocused) 2.dp else 1.dp,
              color = if (closeFocused) Color.White else Color(0xFF283748),
              shape = CircleShape,
            )
            .clickable(interactionSource = closeInt, indication = null) {
              onStopScan()
              onDismiss()
            },
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Đóng",
            tint = if (closeFocused) TurboOnCyan else TurboTextSecondary,
            modifier = Modifier.size(17.dp),
          )
        }
      }

      Spacer(Modifier.height(12.dp))

      if (!isPreviewMode) {
        // Tabs: Thể loại | Quốc gia | Tìm toàn cầu
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          DiscoveryTab.entries.forEachIndexed { idx, tab ->
            val selected = activeTab == tab
            val tabInt = remember { MutableInteractionSource() }
            val focused by tabInt.collectIsFocusedAsState()
            val shape = RoundedCornerShape(12.dp)
            Box(
              modifier = Modifier
                .weight(1f)
                .then(if (idx == 0) Modifier.focusRequester(initialFocus) else Modifier)
                .height(38.dp)
                .clip(shape)
                .background(
                  when {
                    selected -> TurboCyan
                    focused -> TurboSurfaceCardSelected
                    else -> TurboSurfaceElevated
                  },
                )
                .border(
                  width = if (focused) 2.dp else 1.dp,
                  color = if (focused) Color.White else if (selected) TurboCyanBright else Color(0xFF253548),
                  shape = shape,
                )
                .clickable(interactionSource = tabInt, indication = null) {
                  activeTab = tab
                  if (tab == DiscoveryTab.SEARCH && state.searchQuery.isNotBlank() && state.searchResults.isEmpty()) {
                    onTriggerSearch(state.searchQuery)
                  }
                },
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = tab.label,
                color = if (selected) TurboOnCyan else if (focused) TurboCyanBright else TurboTextPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
              )
            }
          }
        }

        Spacer(Modifier.height(11.dp))
      }

      // Error banner if any
      if (!state.errorMessage.isNullOrBlank()) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF2B1418))
            .border(1.dp, Color(0x99EF5350), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
          Text(
            text = state.errorMessage,
            color = Color(0xFFFFA4A8),
            fontSize = 12.sp,
          )
        }
      }

      // BODY CONTENT
      if (isPreviewMode) {
        DiscoveryChannelResultsPane(
          channels = state.previewChannels,
          localFilter = previewFilter,
          onLocalFilterChange = { previewFilter = it },
          isLoading = state.isLoadingPreview,
          loadingMessage = "Đang tải danh sách kênh từ kho công khai...",
          emptyMessage = "Không tìm thấy kênh nào trong gói này.",
          state = state,
          existingUrls = existingUrls,
          onScanLive = onScanDisplayedLive,
          onStopScan = onStopScan,
          onAddSingleChannel = { ch, playNow ->
            onAddSingleChannel(ch, playNow)
            if (playNow) onDismiss()
          },
          onAddAllDisplayed = { onlyOnline ->
            onAddAllDisplayed(onlyOnline)
          },
          modifier = Modifier.weight(1f),
        )
      } else {
        when (activeTab) {
          DiscoveryTab.CATEGORY,
          DiscoveryTab.COUNTRY,
          -> {
            val section = if (activeTab == DiscoveryTab.CATEGORY) DiscoverySection.CATEGORY else DiscoverySection.COUNTRY
            val presets = remember(section) {
              IptvDiscoveryService.catalogPresets.filter { it.section == section }
            }
            LazyColumn(
              verticalArrangement = Arrangement.spacedBy(9.dp),
              contentPadding = PaddingValues(bottom = 8.dp),
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            ) {
              items(presets, key = { it.id }) { item ->
                DiscoveryPresetCard(
                  item = item,
                  isImporting = state.importingPresetId == item.id,
                  onQuickAdd = { onImportPreset(item) },
                  onPreview = { onOpenPreview(item) },
                )
              }
            }
          }

          DiscoveryTab.SEARCH -> {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            ) {
              // Search Bar + Go Button
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(TurboSurfaceElevated)
                    .border(1.dp, TurboCyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = TurboCyanBright,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(8.dp))
                  Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (state.searchQuery.isEmpty()) {
                      Text(
                        text = "Nhập tên kênh (VD: FIFA, Real Madrid, BBC, KBS...)",
                        color = TurboTextMuted,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    BasicTextField(
                      value = state.searchQuery,
                      onValueChange = onSearchQueryChange,
                      singleLine = true,
                      textStyle = TextStyle(color = TurboTextPrimary, fontSize = 13.5.sp),
                      cursorBrush = SolidColor(TurboCyanBright),
                      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                      keyboardActions = KeyboardActions(onSearch = { onTriggerSearch(state.searchQuery) }),
                      modifier = Modifier.fillMaxWidth(),
                    )
                  }
                  if (state.searchQuery.isNotEmpty()) {
                    Icon(
                      imageVector = Icons.Rounded.Close,
                      contentDescription = "Xóa",
                      tint = TurboTextMuted,
                      modifier = Modifier
                        .size(17.dp)
                        .clickable { onSearchQueryChange("") },
                    )
                  }
                }

                val searchBtnInt = remember { MutableInteractionSource() }
                val searchBtnFocused by searchBtnInt.collectIsFocusedAsState()
                Box(
                  modifier = Modifier
                    .height(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.horizontalGradient(listOf(TurboCyanBright, TurboCyan)))
                    .border(if (searchBtnFocused) 2.dp else 0.dp, Color.White, RoundedCornerShape(12.dp))
                    .clickable(interactionSource = searchBtnInt, indication = null) {
                      onTriggerSearch(state.searchQuery)
                    }
                    .padding(horizontal = 16.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = "Tìm",
                    color = TurboOnCyan,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }

              Spacer(Modifier.height(8.dp))

              // Quick Suggestion Chips (1-click on TV Remote!)
              LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
              ) {
                items(IptvDiscoveryService.quickSearchSuggestions, key = { it }) { chip ->
                  val chipInt = remember { MutableInteractionSource() }
                  val focused by chipInt.collectIsFocusedAsState()
                  val active = state.searchQuery.equals(chip, ignoreCase = true)
                  Box(
                    modifier = Modifier
                      .clip(RoundedCornerShape(14.dp))
                      .background(if (active) TurboCyan else if (focused) TurboSurfaceCardSelected else TurboSurfaceElevated)
                      .border(
                        width = if (focused) 2.dp else 1.dp,
                        color = if (focused) Color.White else if (active) TurboCyanBright else Color(0xFF263547),
                        shape = RoundedCornerShape(14.dp),
                      )
                      .clickable(interactionSource = chipInt, indication = null) {
                        onSearchQueryChange(chip)
                        onTriggerSearch(chip)
                      }
                      .padding(horizontal = 11.dp, vertical = 5.dp),
                  ) {
                    Text(
                      text = chip,
                      color = if (active) TurboOnCyan else if (focused) TurboCyanBright else TurboTextPrimary,
                      fontSize = 11.5.sp,
                      fontWeight = if (active || focused) FontWeight.Bold else FontWeight.Medium,
                    )
                  }
                }
              }

              Spacer(Modifier.height(9.dp))

              DiscoveryChannelResultsPane(
                channels = state.searchResults,
                localFilter = "",
                onLocalFilterChange = null,
                isLoading = state.isSearching || state.isLoadingIndex,
                loadingMessage = if (state.isLoadingIndex) {
                  "Đang tải mục lục 10.000+ kênh IPTV toàn cầu (lần đầu ~2 giây)..."
                } else {
                  "Đang tìm kênh phù hợp..."
                },
                emptyMessage = if (state.searchQuery.isBlank()) {
                  "Chọn gợi ý nhanh phía trên hoặc nhập từ khóa để tìm trong 10.000+ kênh IPTV mở toàn cầu."
                } else {
                  "Không tìm thấy kênh nào khớp \"${state.searchQuery}\"."
                },
                state = state,
                existingUrls = existingUrls,
                onScanLive = onScanDisplayedLive,
                onStopScan = onStopScan,
                onAddSingleChannel = { ch, playNow ->
                  onAddSingleChannel(ch, playNow)
                  if (playNow) onDismiss()
                },
                onAddAllDisplayed = { onlyOnline ->
                  onAddAllDisplayed(onlyOnline)
                },
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DiscoveryPresetCard(
  item: DiscoveryCatalogItem,
  isImporting: Boolean,
  onQuickAdd: () -> Unit,
  onPreview: () -> Unit,
) {
  val cardShape = RoundedCornerShape(13.dp)
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(cardShape)
      .background(TurboSurfaceCard)
      .border(1.dp, Color(0xFF1E2C3D), cardShape)
      .padding(horizontal = 13.dp, vertical = 11.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Box(
        modifier = Modifier
          .clip(RoundedCornerShape(6.dp))
          .background(if (item.badge == "HOT") Color(0xFF123644) else Color(0xFF142130))
          .border(1.dp, TurboCyan.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
          .padding(horizontal = 7.dp, vertical = 2.dp),
      ) {
        Text(
          text = item.badge,
          color = TurboCyanBright,
          fontSize = 10.sp,
          fontWeight = FontWeight.ExtraBold,
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = item.title,
          color = TurboTextPrimary,
          fontSize = 14.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = item.subtitle,
          color = TurboTextSecondary,
          fontSize = 11.5.sp,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      // Preview & Filter Live button
      val prevInt = remember { MutableInteractionSource() }
      val prevFocused by prevInt.collectIsFocusedAsState()
      val btnShape = RoundedCornerShape(10.dp)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
          .weight(1f)
          .height(36.dp)
          .clip(btnShape)
          .background(if (prevFocused) Color(0xFF193C4C) else Color(0xFF101C28))
          .border(
            width = if (prevFocused) 2.dp else 1.dp,
            color = if (prevFocused) Color.White else TurboCyan.copy(alpha = 0.55f),
            shape = btnShape,
          )
          .clickable(interactionSource = prevInt, indication = null, onClick = onPreview)
          .padding(horizontal = 8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Radar,
          contentDescription = null,
          tint = TurboCyanBright,
          modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
          text = "Xem & Lọc sống",
          color = TurboCyanBright,
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
        )
      }

      // Quick Add Full Pack button
      val addInt = remember { MutableInteractionSource() }
      val addFocused by addInt.collectIsFocusedAsState()
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
          .weight(1f)
          .height(36.dp)
          .clip(btnShape)
          .background(Brush.horizontalGradient(listOf(TurboCyanBright, TurboCyan)))
          .border(if (addFocused) 2.dp else 0.dp, Color.White, btnShape)
          .clickable(enabled = !isImporting, interactionSource = addInt, indication = null, onClick = onQuickAdd)
          .padding(horizontal = 8.dp),
      ) {
        if (isImporting) {
          CircularProgressIndicator(
            color = TurboOnCyan,
            strokeWidth = 2.dp,
            modifier = Modifier.size(15.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text("Đang thêm...", color = TurboOnCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        } else {
          Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = null,
            tint = TurboOnCyan,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(4.dp))
          Text(
            text = "Thêm gói ngay",
            color = TurboOnCyan,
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
private fun DiscoveryChannelResultsPane(
  channels: List<Channel>,
  localFilter: String,
  onLocalFilterChange: ((String) -> Unit)?,
  isLoading: Boolean,
  loadingMessage: String,
  emptyMessage: String,
  state: DiscoveryUiState,
  existingUrls: Set<String>,
  onScanLive: () -> Unit,
  onStopScan: () -> Unit,
  onAddSingleChannel: (Channel, playImmediately: Boolean) -> Unit,
  onAddAllDisplayed: (onlyOnline: Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val shown = remember(channels, localFilter) {
    val q = localFilter.trim().lowercase()
    val base = if (q.isEmpty()) channels else {
      channels.filter {
        it.name.lowercase().contains(q) || it.group.lowercase().contains(q)
      }
    }
    base.sortedByDescending { ch ->
      when (ch.healthStatus) {
        ChannelHealth.ONLINE -> 2
        ChannelHealth.UNKNOWN -> 1
        ChannelHealth.OFFLINE -> 0
      }
    }
  }
  val onlineCount = remember(shown) { shown.count { it.healthStatus == ChannelHealth.ONLINE } }

  Column(modifier = modifier.fillMaxWidth()) {
    if (onLocalFilterChange != null) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxWidth()
          .height(38.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(TurboSurfaceElevated)
          .border(1.dp, Color(0xFF263547), RoundedCornerShape(10.dp))
          .padding(horizontal = 10.dp),
      ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = TurboTextMuted, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
          if (localFilter.isEmpty()) {
            Text("Lọc nhanh tên kênh trong gói...", color = TurboTextMuted, fontSize = 12.sp)
          }
          BasicTextField(
            value = localFilter,
            onValueChange = onLocalFilterChange,
            singleLine = true,
            textStyle = TextStyle(color = TurboTextPrimary, fontSize = 12.5.sp),
            cursorBrush = SolidColor(TurboCyanBright),
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
      Spacer(Modifier.height(8.dp))
    }

    // Action Bar: Scan Live + Add All Online / All Shown
    if (!isLoading && shown.isNotEmpty()) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 8.dp),
      ) {
        val scanInt = remember { MutableInteractionSource() }
        val scanFocused by scanInt.collectIsFocusedAsState()
        val scanShape = RoundedCornerShape(10.dp)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
          modifier = Modifier
            .weight(1f)
            .height(36.dp)
            .clip(scanShape)
            .background(if (state.isScanningLive || scanFocused) Color(0xFF143442) else Color(0xFF101C28))
            .border(
              width = if (scanFocused) 2.dp else 1.dp,
              color = if (scanFocused) Color.White else TurboCyan.copy(alpha = 0.6f),
              shape = scanShape,
            )
            .clickable(interactionSource = scanInt, indication = null) {
              if (state.isScanningLive) onStopScan() else onScanLive()
            }
            .padding(horizontal = 8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Radar,
            contentDescription = null,
            tint = TurboCyanBright,
            modifier = Modifier.size(15.dp),
          )
          Spacer(Modifier.width(5.dp))
          Text(
            text = if (state.isScanningLive) {
              "Dừng (${state.scannedCount}/${state.scanTotal} • ${state.onlineFoundCount} sống)"
            } else {
              "Quét lọc kênh sống"
            },
            color = TurboCyanBright,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        val addAllInt = remember { MutableInteractionSource() }
        val addAllFocused by addAllInt.collectIsFocusedAsState()
        val addAllShape = RoundedCornerShape(10.dp)
        val addOnlyOnline = onlineCount > 0
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
          modifier = Modifier
            .weight(1f)
            .height(36.dp)
            .clip(addAllShape)
            .background(Brush.horizontalGradient(listOf(TurboCyanBright, TurboCyan)))
            .border(if (addAllFocused) 2.dp else 0.dp, Color.White, addAllShape)
            .clickable(interactionSource = addAllInt, indication = null) {
              onAddAllDisplayed(addOnlyOnline)
            }
            .padding(horizontal = 8.dp),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, tint = TurboOnCyan, modifier = Modifier.size(15.dp))
          Spacer(Modifier.width(4.dp))
          Text(
            text = if (addOnlyOnline) "Thêm $onlineCount kênh sống" else "Thêm ${shown.size} kênh",
            color = TurboOnCyan,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
          )
        }
      }
      HorizontalDivider(color = TurboDivider, thickness = 1.dp)
      Spacer(Modifier.height(6.dp))
    }

    if (isLoading) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          CircularProgressIndicator(color = TurboCyanBright, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
          Text(
            text = loadingMessage,
            color = TurboTextSecondary,
            fontSize = 12.5.sp,
          )
        }
      }
    } else if (shown.isEmpty()) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
          .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = emptyMessage,
          color = TurboTextSecondary,
          fontSize = 13.sp,
        )
      }
    } else {
      LazyColumn(
        verticalArrangement = Arrangement.spacedBy(7.dp),
        contentPadding = PaddingValues(bottom = 8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f),
      ) {
        items(shown.take(150), key = { it.id }) { ch ->
          val alreadyAdded = ch.streamUrl in existingUrls
          val rowShape = RoundedCornerShape(11.dp)
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .clip(rowShape)
              .background(TurboSurfaceCard)
              .border(0.9.dp, Color(0xFF1F2D3E), rowShape)
              .padding(horizontal = 9.dp, vertical = 7.dp),
          ) {
            ChannelLogoTile(channel = ch, isSelected = false, modifier = Modifier.size(width = 44.dp, height = 34.dp))
            Spacer(Modifier.width(9.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = ch.name,
                color = TurboTextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                if (ch.healthStatus != ChannelHealth.UNKNOWN) {
                  val isOk = ch.healthStatus == ChannelHealth.ONLINE
                  Box(
                    modifier = Modifier
                      .clip(RoundedCornerShape(4.dp))
                      .background(if (isOk) Color(0xFF0E2B1C) else Color(0xFF2C1317))
                      .padding(horizontal = 5.dp, vertical = 1.dp),
                  ) {
                    Text(
                      text = if (isOk) "● Sống" else "● Lỗi",
                      color = if (isOk) Color(0xFF4ADE80) else Color(0xFFF87171),
                      fontSize = 9.5.sp,
                      fontWeight = FontWeight.Bold,
                    )
                  }
                }
                Text(
                  text = "${ch.group} • ${ch.resolutionBadge}",
                  color = TurboTextMuted,
                  fontSize = 10.5.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }

            Spacer(Modifier.width(6.dp))

            // Play Immediately button
            val playInt = remember { MutableInteractionSource() }
            val playFocused by playInt.collectIsFocusedAsState()
            Box(
              modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(if (playFocused) TurboCyan else Color(0xFF132D3A))
                .border(
                  width = if (playFocused) 2.dp else 1.dp,
                  color = if (playFocused) Color.White else TurboCyanBright.copy(alpha = 0.6f),
                  shape = CircleShape,
                )
                .clickable(interactionSource = playInt, indication = null) {
                  onAddSingleChannel(ch, true)
                },
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Xem ngay",
                tint = if (playFocused) TurboOnCyan else TurboCyanBright,
                modifier = Modifier.size(18.dp),
              )
            }

            Spacer(Modifier.width(6.dp))

            // Add / Added button
            val addInt = remember { MutableInteractionSource() }
            val addFocused by addInt.collectIsFocusedAsState()
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .height(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                  when {
                    addFocused -> TurboCyan
                    alreadyAdded -> Color(0xFF102A1E)
                    else -> TurboSurfaceElevated
                  },
                )
                .border(
                  width = if (addFocused) 2.dp else 1.dp,
                  color = if (addFocused) Color.White else if (alreadyAdded) Color(0xFF22C55E) else TurboCyan.copy(alpha = 0.55f),
                  shape = RoundedCornerShape(10.dp),
                )
                .clickable(enabled = !alreadyAdded, interactionSource = addInt, indication = null) {
                  onAddSingleChannel(ch, false)
                }
                .padding(horizontal = 9.dp),
            ) {
              Icon(
                imageVector = if (alreadyAdded) Icons.Rounded.Check else Icons.Rounded.Add,
                contentDescription = if (alreadyAdded) "Đã có" else "Thêm",
                tint = if (addFocused) TurboOnCyan else if (alreadyAdded) Color(0xFF4ADE80) else TurboCyanBright,
                modifier = Modifier.size(15.dp),
              )
              Spacer(Modifier.width(3.dp))
              Text(
                text = if (alreadyAdded) "Đã có" else "Thêm",
                color = if (addFocused) TurboOnCyan else if (alreadyAdded) Color(0xFF4ADE80) else TurboTextPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
      }
    }
  }
}
