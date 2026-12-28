package com.turboiptv.app.ui

import android.app.Application
import android.app.UiModeManager
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.BatteryManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.turboiptv.app.data.AppReleaseInfo
import com.turboiptv.app.data.AppUpdateManager
import com.turboiptv.app.data.AppUpdateUiState
import com.turboiptv.app.data.DiscoveryCatalogItem
import com.turboiptv.app.data.FootballMatchFinderService
import com.turboiptv.app.data.FreeEpgPreset
import com.turboiptv.app.data.ImportUrlResult
import com.turboiptv.app.data.IptvDiscoveryService
import com.turboiptv.app.data.IptvRepository
import com.turboiptv.app.data.M3uParser
import com.turboiptv.app.data.UpdateCheckResult
import com.turboiptv.app.data.VoiceChannelMatcher
import com.turboiptv.app.data.XmltvEpgParser
import com.turboiptv.app.ui.discovery.MatchFinderUiState
import java.io.File
import com.turboiptv.app.model.AbrLimit
import com.turboiptv.app.model.AudioTrackOption
import com.turboiptv.app.model.Channel
import com.turboiptv.app.model.ChannelEpgStatus
import com.turboiptv.app.model.ChannelHealth
import com.turboiptv.app.model.EpgProgram
import com.turboiptv.app.model.HealthScanProgress
import com.turboiptv.app.model.LiveTranslationState
import com.turboiptv.app.model.MultiViewFitMode
import com.turboiptv.app.model.MultiViewLayout
import com.turboiptv.app.model.MultiViewUiState
import com.turboiptv.app.model.PlayerPlaybackState
import com.turboiptv.app.model.PlayerSettings
import com.turboiptv.app.model.PlaylistSource
import com.turboiptv.app.model.SubtitleTrackOption
import com.turboiptv.app.model.TranslationInputMode
import com.turboiptv.app.model.TranslationSettings
import com.turboiptv.app.model.TurboMode
import com.turboiptv.app.model.VideoAspectRatio
import com.turboiptv.app.model.VideoQualityOption
import com.turboiptv.app.player.MultiViewPlayerManager
import com.turboiptv.app.player.TurboPlayerManager
import androidx.media3.exoplayer.ExoPlayer
import com.turboiptv.app.translation.LiveTranslationCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class TurboUiState(
  val channels: List<Channel> = emptyList(),
  val playlists: List<PlaylistSource> = emptyList(),
  val selectedPlaylistId: String? = null,
  val selectedChannelId: String? = null,
  val selectedCategory: String = CATEGORY_ALL,
  val searchQuery: String = "",
  val settings: PlayerSettings = PlayerSettings(),
  val isFullscreen: Boolean = false,
  val isFullscreenDrawerOpen: Boolean = false,
  val isInPipMode: Boolean = false,
  val showSettings: Boolean = false,
  val isImporting: Boolean = false,
  val refreshingPlaylistId: String? = null,
  val healthScan: HealthScanProgress = HealthScanProgress(),
  val sleepTimerRemainingSec: Long = 0L,
  val epgIndex: Map<String, List<EpgProgram>> = emptyMap(),
  val isLoadingEpg: Boolean = false,
  val epgProgramCount: Int = 0,
  val tvNumberInput: String = "",
  val channelZapBannerTick: Int = 0,
  val isInitialLoading: Boolean = true,
) {
  val activeChannel: Channel?
    get() = channels.firstOrNull { it.id == selectedChannelId } ?: scopedChannels.firstOrNull()

  val scopedChannels: List<Channel>
    get() {
      val bySource = if (selectedPlaylistId == null) {
        channels
      } else {
        channels.filter { it.playlistId == selectedPlaylistId }
      }
      return if (settings.hideDeadChannels) {
        bySource.filter { it.healthStatus != ChannelHealth.OFFLINE }
      } else {
        bySource
      }
    }

  val deadChannelCount: Int
    get() = channels.count { it.healthStatus == ChannelHealth.OFFLINE }

  val categories: List<String>
    get() {
      val defaults = listOf(CATEGORY_ALL, CATEGORY_RECENT, CATEGORY_FAVORITE)
      val preferredBranchOrder = listOf(
        "Bóng Đá Việt Nam",
        "Giải Hàng Đầu Châu Âu",
        "Chuyên Bóng Đá & CLB",
        "Bóng Đá Châu Mỹ",
        "Bóng Đá Châu Á & Ả Rập",
        "VTV",
        "HTV & HTVC",
        "ON / VTVcab",
        "SCTV",
        "K+",
        "Trung ương",
        "Địa phương",
        "Quốc tế VN",
        "Hải ngoại & Khác",
        "FIFA+",
        "beIN Sports",
        "CLB Bóng đá",
        "CBS / Golazo",
        "Eurosport",
        "ESPN",
        "DAZN",
        "FOX Sports",
        "Sky Sports",
        "TNT Sports",
        "Canal+",
        "Pluto TV",
        "Red Bull TV",
        "5Sport",
        "Prima Sport",
        "Eleven Sports",
        "Arena Sport",
        "TRT Spor",
        "Setanta",
        "Sony Sports",
        "CCTV",
        "TVS",
        "Võ thuật",
        "Thể thao",
        "Trực tiếp",
        "Phim",
      )
      val countsByGroup = scopedChannels.groupingBy { it.group }.eachCount()
      val presentGroups = scopedChannels.map { it.group }
        .filter { it.isNotBlank() && it !in defaults }
        .distinct()
      val orderedPresent = preferredBranchOrder.filter { it in presentGroups } +
        presentGroups.filterNot { it in preferredBranchOrder }
          .sortedByDescending { countsByGroup[it] ?: 0 }
      return defaults + orderedPresent
    }

  val filteredChannels: List<Channel>
    get() {
      val q = searchQuery.trim().lowercase()
      val base = when (selectedCategory) {
        CATEGORY_ALL -> scopedChannels.distinctBy { it.streamUrl }
        CATEGORY_RECENT -> scopedChannels
          .filter { it.lastWatchedAt > 0L }
          .sortedByDescending { it.lastWatchedAt }
          .distinctBy { it.streamUrl }
        CATEGORY_FAVORITE -> scopedChannels.filter { it.isFavorite }.distinctBy { it.streamUrl }
        else -> scopedChannels.filter { it.group.equals(selectedCategory, ignoreCase = true) }
      }
      if (q.isEmpty()) return base
      val expandedEpgTerms = if (epgIndex.isNotEmpty()) {
        FootballMatchFinderService.expandEpgSearchTerms(q)
      } else {
        emptyList()
      }
      return base.filter { ch ->
        ch.name.lowercase().contains(q) ||
          ch.group.lowercase().contains(q) ||
          ch.resolutionBadge.lowercase().contains(q) ||
          (expandedEpgTerms.isNotEmpty() && XmltvEpgParser.findMatchingProgram(ch, epgIndex, expandedEpgTerms) != null)
      }
    }

  fun epgFor(channel: Channel): ChannelEpgStatus? {
    return XmltvEpgParser.findStatusForChannel(channel, epgIndex)
  }

  companion object {
    const val CATEGORY_ALL = "Tất cả"
    const val CATEGORY_RECENT = "Gần đây"
    const val CATEGORY_FAVORITE = "Yêu thích"
  }
}

data class DiscoveryUiState(
  val previewTitle: String? = null,
  val previewUrl: String? = null,
  val previewChannels: List<Channel> = emptyList(),
  val isLoadingPreview: Boolean = false,
  val searchQuery: String = "",
  val searchResults: List<Channel> = emptyList(),
  val isLoadingIndex: Boolean = false,
  val isSearching: Boolean = false,
  val isScanningLive: Boolean = false,
  val scannedCount: Int = 0,
  val scanTotal: Int = 0,
  val onlineFoundCount: Int = 0,
  val importingPresetId: String? = null,
  val errorMessage: String? = null,
)

class TurboIptvViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = IptvRepository(application)
  private val discoveryService: IptvDiscoveryService by lazy { IptvDiscoveryService(repository.okHttpClient) }
  private val matchFinderService: FootballMatchFinderService by lazy {
    FootballMatchFinderService { repository.okHttpClient }
  }
  val appUpdateManager: AppUpdateManager by lazy { AppUpdateManager(application) { repository.okHttpClient } }
  val playerManager = TurboPlayerManager(application, { repository.okHttpClient }, viewModelScope)
  val multiViewManager = MultiViewPlayerManager(
    context = application,
    okHttpClientProvider = { repository.okHttpClient },
    scope = viewModelScope,
    onChannelConfirmedLive = { ch -> markChannelRuntimeOnline(ch) },
    onSlotsChanged = { layout, slotIds -> persistMultiViewState(layout = layout, slotIds = slotIds) },
  )
  private val translationCoordinator = LiveTranslationCoordinator(
    context = application,
    okHttpClientProvider = { repository.okHttpClient },
    audioTapProcessor = playerManager.audioTapProcessor,
    scope = viewModelScope,
    onDuckAudio = { ducked -> playerManager.setAudioDucked(ducked) },
  )

  private val startInFullscreenByDefault: Boolean = detectTvOrBoxDevice(application)

  private val _uiState = MutableStateFlow(TurboUiState(isFullscreen = startInFullscreenByDefault))
  val uiState: StateFlow<TurboUiState> = _uiState.asStateFlow()

  val playbackState: StateFlow<PlayerPlaybackState> = playerManager.playbackState
  val translationState: StateFlow<LiveTranslationState> = translationCoordinator.state
  val multiViewState: StateFlow<MultiViewUiState> = multiViewManager.state
  val multiViewPlayers: StateFlow<List<ExoPlayer?>> = multiViewManager.playerListFlow

  private val _discoveryState = MutableStateFlow(DiscoveryUiState())
  val discoveryState: StateFlow<DiscoveryUiState> = _discoveryState.asStateFlow()

  private val _matchFinderState = MutableStateFlow(MatchFinderUiState())
  val matchFinderState: StateFlow<MatchFinderUiState> = _matchFinderState.asStateFlow()

  private val _updateState = MutableStateFlow(AppUpdateUiState())
  val updateState: StateFlow<AppUpdateUiState> = _updateState.asStateFlow()

  private val _installApkEvent = MutableSharedFlow<File>(extraBufferCapacity = 2)
  val installApkEvent: SharedFlow<File> = _installApkEvent.asSharedFlow()

  private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 6)
  val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

  private var healthScanJob: Job? = null
  private var discoveryScanJob: Job? = null
  private var discoverySearchJob: Job? = null
  private var matchFinderJob: Job? = null
  private var sleepTimerJob: Job? = null
  private var tvNumberZapJob: Job? = null
  private var updateCheckJob: Job? = null
  private var updateDownloadJob: Job? = null
  private var isDataLoaded: Boolean = false
  private var pendingVoiceQuery: Pair<String, Boolean>? = null
  private var wasFullscreenBeforeSettings: Boolean = true

  init {
    playerManager.onCueText = { rawCue ->
      translationCoordinator.onEmbeddedCueText(rawCue)
    }

    viewModelScope.launch {
      playerManager.playbackState
        .map { it.isPlaying }
        .distinctUntilChanged()
        .collect { playing ->
          translationCoordinator.onPlaybackActiveChanged(playing)
          if (playing) {
            _uiState.value.activeChannel?.let { markChannelRuntimeOnline(it) }
          }
        }
    }

    viewModelScope.launch {
      // Phase 1 (Ultra-Fast TV Boot): read tiny settings + 1 cached channel (~2ms) and start ExoPlayer IMMEDIATELY!
      val (settings, quickChannel) = coroutineScope {
        val settingsDeferred = async(Dispatchers.IO) { repository.loadSettings() }
        val quickChDeferred = async(Dispatchers.IO) { repository.loadQuickBootChannel() }
        settingsDeferred.await() to quickChDeferred.await()
      }

      playerManager.initialize(settings)
      syncTranslationConfig(settings.translation)

      var alreadyStartedChannelId: String? = null
      if (quickChannel != null && pendingVoiceQuery == null) {
        alreadyStartedChannelId = quickChannel.id
        _uiState.update {
          it.copy(
            channels = listOf(quickChannel),
            selectedChannelId = quickChannel.id,
            settings = settings,
            isFullscreen = startInFullscreenByDefault,
            isInitialLoading = false,
            channelZapBannerTick = if (startInFullscreenByDefault) it.channelZapBannerTick + 1 else it.channelZapBannerTick,
          )
        }
        translationCoordinator.onChannelChanged(quickChannel.name, quickChannel.group, quickChannel.playlistId)
        playerManager.playChannel(quickChannel, autoPlay = true)
      }

      // Phase 2 (Background Full Load): parse 416 channels & playlists in parallel OFF the Main Thread!
      val (loadedChannels, loadedPlaylists) = coroutineScope {
        val chDeferred = async(Dispatchers.IO) { repository.loadChannels() }
        val plDeferred = async(Dispatchers.IO) { repository.loadPlaylists() }
        chDeferred.await() to plDeferred.await()
      }

      var channels = loadedChannels
      var playlists = loadedPlaylists
      var activeSettings = settings

      // Auto-upgrade bundled default catalog (e.g. v2.11 curated 5-branch 100%-live football + VIE TV)
      // while preserving user's custom added playlists, favorites, and all settings/API keys!
      if (activeSettings.bundledCatalogVersion < IptvRepository.CURRENT_BUNDLED_CATALOG_VERSION) {
        val (freshBundledPlaylists, freshBundledChannels) = repository.loadBundledDefaultBundle(
          smartBranching = activeSettings.smartBranching,
        )
        if (freshBundledChannels.isNotEmpty()) {
          val favoriteUrls = channels.filter { it.isFavorite }.map { it.streamUrl }.toSet()
          val customChannels = channels.filterNot { it.playlistId in IptvRepository.LEGACY_BUNDLED_PLAYLIST_IDS }
          val customPlaylists = playlists.filterNot { it.id in IptvRepository.LEGACY_BUNDLED_PLAYLIST_IDS }
          val mergedBundled = freshBundledChannels.map { ch ->
            if (ch.streamUrl in favoriteUrls) ch.copy(isFavorite = true) else ch
          }
          channels = mergedBundled + customChannels
          playlists = freshBundledPlaylists + customPlaylists
          activeSettings = activeSettings.copy(bundledCatalogVersion = IptvRepository.CURRENT_BUNDLED_CATALOG_VERSION)
          launch(Dispatchers.IO) {
            repository.saveChannels(channels)
            repository.savePlaylists(playlists)
            repository.saveSettings(activeSettings)
          }
        }
      }

      // Only run broadcaster splitting OFF the Main Thread when needed (never stalls TV UI!)
      if (activeSettings.smartBranching && channels.isNotEmpty() && channels.any { it.group == "Trực tiếp" || it.group == "Thể thao" || it.group == "Undefined" }) {
        val split = withContext(Dispatchers.Default) {
          M3uParser.applyBroadcasterSplitting(channels, enabled = true)
        }
        if (split != channels) {
          channels = split
          launch(Dispatchers.IO) { repository.saveChannels(channels) }
        }
      }

      if (channels.isNotEmpty() && playlists.isEmpty()) {
        val defaultSrc = PlaylistSource(
          id = channels.first().playlistId.ifBlank { "manual" },
          name = "Danh sách hiện tại",
          url = null,
          channelCount = channels.size,
        )
        playlists = listOf(defaultSrc)
        launch(Dispatchers.IO) { repository.savePlaylists(playlists) }
      }

      val initialChannel = activeSettings.lastChannelId?.let { lastId ->
        channels.firstOrNull { it.id == lastId }
      } ?: channels.firstOrNull()

      _uiState.update {
        it.copy(
          channels = channels,
          playlists = playlists,
          selectedChannelId = initialChannel?.id,
          settings = activeSettings,
          isFullscreen = startInFullscreenByDefault && initialChannel != null,
          isInitialLoading = false,
          channelZapBannerTick = if (startInFullscreenByDefault && initialChannel != null && initialChannel.id != alreadyStartedChannelId) {
            it.channelZapBannerTick + 1
          } else {
            it.channelZapBannerTick
          },
        )
      }
      isDataLoaded = true
      val pendingVoice = pendingVoiceQuery
      if (pendingVoice != null) {
        pendingVoiceQuery = null
        playChannelByVoiceQuery(pendingVoice.first, openFullscreen = pendingVoice.second)
      } else if (initialChannel != null) {
        if (initialChannel.id != alreadyStartedChannelId) {
          translationCoordinator.onChannelChanged(initialChannel.name, initialChannel.group, initialChannel.playlistId)
          playerManager.playChannel(initialChannel, autoPlay = true)
        }
        launch(Dispatchers.IO) { repository.saveQuickBootChannel(initialChannel) }
      }

      if (settings.epgUrl.isNotBlank()) {
        loadEpgFromUrl(settings.epgUrl, silent = true)
      }

      // Deferred background OTA update check (runs well after cold-start video playback is live)
      if (settings.autoCheckUpdates) {
        launch {
          delay(4500L)
          checkForAppUpdate(silent = true)
        }
      }
    }
  }

  fun selectChannel(channel: Channel, showZapOsd: Boolean = false) {
    val now = System.currentTimeMillis()
    val updatedChannels = _uiState.value.channels.map { ch ->
      if (ch.id == channel.id) ch.copy(lastWatchedAt = now) else ch
    }
    val updatedSettings = _uiState.value.settings.copy(lastChannelId = channel.id)
    _uiState.update {
      it.copy(
        channels = updatedChannels,
        selectedChannelId = channel.id,
        settings = updatedSettings,
        channelZapBannerTick = if (showZapOsd) it.channelZapBannerTick + 1 else it.channelZapBannerTick,
      )
    }
    translationCoordinator.onChannelChanged(channel.name, channel.group, channel.playlistId)
    playerManager.playChannel(channel, autoPlay = true)
    viewModelScope.launch {
      repository.saveQuickBootChannel(channel.copy(lastWatchedAt = now))
      repository.saveChannels(updatedChannels)
      repository.saveSettings(updatedSettings)
    }
  }

  fun zapNextChannel() {
    val list = _uiState.value.filteredChannels.ifEmpty { _uiState.value.scopedChannels }
    if (list.size <= 1) return
    val curIdx = list.indexOfFirst { it.id == _uiState.value.activeChannel?.id }
    val next = list[(curIdx + 1) % list.size]
    selectChannel(next, showZapOsd = true)
  }

  fun zapPreviousChannel() {
    val list = _uiState.value.filteredChannels.ifEmpty { _uiState.value.scopedChannels }
    if (list.size <= 1) return
    val curIdx = list.indexOfFirst { it.id == _uiState.value.activeChannel?.id }
    val prevIdx = if (curIdx <= 0) list.lastIndex else curIdx - 1
    val prev = list[prevIdx]
    selectChannel(prev, showZapOsd = true)
  }

  fun onTvNumberDigit(digit: Int) {
    if (digit !in 0..9) return
    val current = _uiState.value.tvNumberInput
    val nextInput = (current + digit.toString()).takeLast(3)
    _uiState.update { it.copy(tvNumberInput = nextInput) }

    tvNumberZapJob?.cancel()
    tvNumberZapJob = viewModelScope.launch {
      delay(1300L)
      val num = _uiState.value.tvNumberInput.toIntOrNull()
      _uiState.update { it.copy(tvNumberInput = "") }
      if (num != null && num > 0) {
        val list = _uiState.value.filteredChannels.ifEmpty { _uiState.value.scopedChannels }
        val target = list.getOrNull(num - 1)
        if (target != null) {
          selectChannel(target, showZapOsd = true)
        } else {
          _toastMessage.tryEmit("Không có kênh số #$num")
        }
      }
    }
  }

  fun playChannelByVoiceQuery(query: String, openFullscreen: Boolean = true) {
    val trimmed = query.trim()
    if (trimmed.isBlank()) return
    if (!isDataLoaded) {
      pendingVoiceQuery = trimmed to openFullscreen
      return
    }
    val pool = _uiState.value.scopedChannels.ifEmpty { _uiState.value.channels }
    val matched = VoiceChannelMatcher.findBestMatch(trimmed, pool)
    if (matched != null) {
      _uiState.update {
        it.copy(
          showSettings = false,
          isFullscreenDrawerOpen = false,
          isFullscreen = if (openFullscreen) true else it.isFullscreen,
        )
      }
      selectChannel(matched, showZapOsd = true)
      _toastMessage.tryEmit("Đang mở: ${matched.name}")
    } else {
      _uiState.update {
        it.copy(
          showSettings = false,
          isFullscreen = false,
          isFullscreenDrawerOpen = false,
          selectedCategory = TurboUiState.CATEGORY_ALL,
          searchQuery = trimmed,
        )
      }
      _toastMessage.tryEmit("Đã lọc danh sách theo \"$trimmed\"")
    }
  }

  fun setFullscreenDrawerOpen(open: Boolean) {
    _uiState.update { it.copy(isFullscreenDrawerOpen = open) }
  }

  fun toggleFullscreenDrawer() {
    _uiState.update { it.copy(isFullscreenDrawerOpen = !it.isFullscreenDrawerOpen) }
  }

  fun selectCategory(category: String) {
    _uiState.update { it.copy(selectedCategory = category) }
  }

  fun selectPlaylistFilter(playlistId: String?) {
    _uiState.update {
      it.copy(
        selectedPlaylistId = playlistId,
        selectedCategory = TurboUiState.CATEGORY_ALL,
      )
    }
  }

  fun updateSearchQuery(query: String) {
    _uiState.update { it.copy(searchQuery = query) }
  }

  fun toggleFavorite(channelId: String) {
    val updated = _uiState.value.channels.map { ch ->
      if (ch.id == channelId) ch.copy(isFavorite = !ch.isFavorite) else ch
    }
    _uiState.update { it.copy(channels = updated) }
    viewModelScope.launch { repository.saveChannels(updated) }
  }

  fun updateChannelDetails(
    channelId: String,
    newName: String,
    newUrl: String,
    newUserAgent: String,
    newReferer: String,
  ) {
    val updated = _uiState.value.channels.map { ch ->
      if (ch.id == channelId) {
        ch.copy(
          name = newName.trim().ifBlank { ch.name },
          streamUrl = newUrl.trim().ifBlank { ch.streamUrl },
          userAgent = newUserAgent.trim().takeIf { it.isNotBlank() },
          referer = newReferer.trim().takeIf { it.isNotBlank() },
        )
      } else {
        ch
      }
    }
    _uiState.update { it.copy(channels = updated) }
    viewModelScope.launch { repository.saveChannels(updated) }
    if (_uiState.value.activeChannel?.id == channelId) {
      updated.firstOrNull { it.id == channelId }?.let { playerManager.playChannel(it, autoPlay = true) }
    }
    _toastMessage.tryEmit("Đã cập nhật thông tin kênh")
  }

  fun deleteChannel(channelId: String) {
    val wasSelected = _uiState.value.selectedChannelId == channelId
    val updated = _uiState.value.channels.filterNot { it.id == channelId }
    val newSelected = if (wasSelected) updated.firstOrNull()?.id else _uiState.value.selectedChannelId
    val updatedPlaylists = syncPlaylistCounts(_uiState.value.playlists, updated)
    _uiState.update {
      it.copy(
        channels = updated,
        playlists = updatedPlaylists,
        selectedChannelId = newSelected,
      )
    }
    viewModelScope.launch {
      repository.saveChannels(updated)
      repository.savePlaylists(updatedPlaylists)
    }
    if (wasSelected) {
      val next = updated.firstOrNull()
      if (next != null) playerManager.playChannel(next, autoPlay = true) else playerManager.stopPlayback()
    }
    _toastMessage.tryEmit("Đã xóa kênh khỏi danh sách")
  }

  fun openSettings() {
    wasFullscreenBeforeSettings = _uiState.value.isFullscreen
    _uiState.update {
      it.copy(
        showSettings = true,
        isFullscreen = false,
        isFullscreenDrawerOpen = false,
      )
    }
  }

  fun closeSettings(forceFullscreenOnTv: Boolean = false) {
    val restoreFull = (wasFullscreenBeforeSettings || forceFullscreenOnTv) && _uiState.value.channels.isNotEmpty()
    _uiState.update {
      it.copy(
        showSettings = false,
        isFullscreen = restoreFull,
        isFullscreenDrawerOpen = false,
      )
    }
  }

  fun setFullscreen(fullscreen: Boolean) {
    _uiState.update {
      it.copy(
        isFullscreen = fullscreen,
        isFullscreenDrawerOpen = if (!fullscreen) false else it.isFullscreenDrawerOpen,
      )
    }
  }

  fun toggleFullscreen() {
    _uiState.update {
      val next = !it.isFullscreen
      it.copy(
        isFullscreen = next,
        isFullscreenDrawerOpen = if (!next) false else it.isFullscreenDrawerOpen,
      )
    }
  }

  fun setPipMode(inPip: Boolean) {
    _uiState.update { it.copy(isInPipMode = inPip) }
  }

  // =========================================================================
  // MULTI-VIEW SPLIT SCREEN (2 / 3 / 4 SIMULTANEOUS CHANNELS)
  // =========================================================================

  fun openMultiView(layout: MultiViewLayout? = null) {
    val state = _uiState.value
    val targetLayout = (layout ?: state.settings.multiViewLastLayout)
      .takeIf { it != MultiViewLayout.SINGLE }
      ?: MultiViewLayout.SPLIT_3
    val catalog = state.filteredChannels.ifEmpty { state.scopedChannels }.ifEmpty { state.channels }
    if (catalog.isEmpty()) {
      _toastMessage.tryEmit("Chưa có kênh nào để chia màn hình")
      return
    }
    // Pause & release single-screen decoder so hardware codecs are free for 2-4 simultaneous streams
    playerManager.stopPlayback()
    _uiState.update {
      it.copy(
        showSettings = false,
        isFullscreenDrawerOpen = false,
      )
    }
    val channelById = state.channels.associateBy { it.id }
    val savedSlots = state.settings.multiViewSavedSlotIds.mapNotNull { channelById[it] }
    multiViewManager.updatePlaybackPreferences(
      hardwareDecoding = state.settings.hardwareDecoding,
      autoReconnect = state.settings.autoReconnect,
    )
    multiViewManager.enterOrChangeLayout(
      targetLayout = targetLayout,
      activeChannel = state.activeChannel,
      catalog = catalog,
      savedSlotChannels = savedSlots,
    )
    _toastMessage.tryEmit("Đã mở chế độ ${targetLayout.title} • Chạm ô để chọn âm thanh")
  }

  fun openMultiViewWithChannels(channels: List<Channel>) {
    val distinct = channels.distinctBy { it.streamUrl }.take(MultiViewPlayerManager.MAX_SLOTS)
    if (distinct.isEmpty()) {
      _toastMessage.tryEmit("Chưa có kênh ứng viên để mở")
      return
    }
    if (distinct.size == 1) {
      selectChannel(distinct.first())
      _uiState.update { it.copy(isFullscreen = true, isFullscreenDrawerOpen = false) }
      return
    }
    val state = _uiState.value
    playerManager.stopPlayback()
    _uiState.update {
      it.copy(
        showSettings = false,
        isFullscreenDrawerOpen = false,
      )
    }
    multiViewManager.updatePlaybackPreferences(
      hardwareDecoding = state.settings.hardwareDecoding,
      autoReconnect = state.settings.autoReconnect,
    )
    multiViewManager.enterWithCustomChannels(distinct)
    _toastMessage.tryEmit("Đang soi ${distinct.size} kênh ứng viên cùng lúc • Chạm đúp ô để phóng to")
  }

  // =========================================================================
  // FOOTBALL MATCH FINDER (TEAM SCHEDULE + EPG + CHANNEL MATCHING)
  // =========================================================================

  fun searchFootballMatch(rawQuery: String) {
    val trimmed = rawQuery.trim()
    if (trimmed.isBlank()) return
    matchFinderJob?.cancel()
    _matchFinderState.update {
      it.copy(
        query = trimmed,
        isLoading = true,
        errorMessage = null,
      )
    }
    matchFinderJob = viewModelScope.launch {
      val state = _uiState.value
      val catalog = state.channels.ifEmpty { state.scopedChannels }
      runCatching {
        matchFinderService.findMatchAndChannels(
          rawQuery = trimmed,
          catalog = catalog,
          epgIndex = state.epgIndex,
        )
      }.onSuccess { result ->
        _matchFinderState.update {
          it.copy(
            isLoading = false,
            result = result,
            errorMessage = null,
          )
        }
      }.onFailure { err ->
        _matchFinderState.update {
          it.copy(
            isLoading = false,
            errorMessage = "Lỗi tra lịch trận: ${err.localizedMessage ?: "Không có kết nối mạng"}",
          )
        }
      }
    }
  }

  fun selectMatchFinderFixture(index: Int) {
    val cur = _matchFinderState.value.result ?: return
    val fixture = cur.fixtures.getOrNull(index) ?: return
    val state = _uiState.value
    val preset = FootballMatchFinderService.resolveKnownTeam(cur.query)
    val aliases = FootballMatchFinderService.expandEpgSearchTerms(cur.query)
    val rescored = FootballMatchFinderService.matchChannelsInCatalog(
      teamName = cur.teamName,
      aliases = aliases,
      clubKeywords = preset?.clubChannelKeywords.orEmpty(),
      fixture = fixture,
      catalog = state.channels.ifEmpty { state.scopedChannels },
      epgIndex = state.epgIndex,
    )
    _matchFinderState.update {
      it.copy(
        result = cur.copy(
          selectedFixtureIndex = index,
          candidates = rescored,
        ),
      )
    }
  }

  fun loadFreeEpgPreset(preset: FreeEpgPreset) {
    _toastMessage.tryEmit("Đang nạp ${preset.label}...")
    loadEpgFromUrl(preset.url, silent = false)
  }

  fun setMultiViewLayout(layout: MultiViewLayout) {
    if (layout == MultiViewLayout.SINGLE) {
      exitMultiView()
      return
    }
    val state = _uiState.value
    val catalog = state.filteredChannels.ifEmpty { state.scopedChannels }.ifEmpty { state.channels }
    val channelById = state.channels.associateBy { it.id }
    val savedSlots = state.settings.multiViewSavedSlotIds.mapNotNull { channelById[it] }
    multiViewManager.updatePlaybackPreferences(
      hardwareDecoding = state.settings.hardwareDecoding,
      autoReconnect = state.settings.autoReconnect,
    )
    multiViewManager.enterOrChangeLayout(
      targetLayout = layout,
      activeChannel = state.activeChannel,
      catalog = catalog,
      savedSlotChannels = savedSlots,
    )
  }

  fun selectMultiViewAudioSlot(slotIndex: Int) {
    multiViewManager.selectAudioSlot(slotIndex)
  }

  fun selectMultiViewAudioSlotByNumber(slotNumber: Int) {
    val idx = slotNumber - 1
    val mv = multiViewManager.state.value
    if (!mv.isActive || idx !in 0 until mv.layout.slotCount) return
    multiViewManager.selectAudioSlot(idx)
    multiViewManager.wakeControlsOverlay()
    val chName = mv.slots.getOrNull(idx)?.channel?.name
    if (!chName.isNullOrBlank()) {
      _toastMessage.tryEmit("Âm thanh Ô #$slotNumber: $chName")
    }
  }

  fun toggleMultiViewMuteAll() {
    val muted = multiViewManager.toggleMuteAll()
    multiViewManager.wakeControlsOverlay()
    _toastMessage.tryEmit(if (muted) "Đã tắt tiếng toàn bộ màn hình" else "Đã bật lại âm thanh")
  }

  fun cycleMultiViewFitMode() {
    val next = _uiState.value.settings.multiViewFitMode.next()
    persistMultiViewState(fitMode = next)
    _toastMessage.tryEmit("Khung hình Multi-View: ${next.label}")
  }

  fun openMultiViewChannelPicker(slotIndex: Int) {
    multiViewManager.openChannelPicker(slotIndex)
  }

  fun closeMultiViewChannelPicker() {
    multiViewManager.closeChannelPicker()
  }

  fun pickMultiViewSlotChannel(slotIndex: Int, channel: Channel) {
    multiViewManager.setSlotChannel(slotIndex, channel)
  }

  fun handleMultiViewSwapAction(slotIndex: Int) {
    multiViewManager.handleSwapAction(slotIndex)
  }

  fun cancelMultiViewSwap() {
    multiViewManager.cancelSwapSelection()
  }

  fun wakeMultiViewControls() {
    multiViewManager.wakeControlsOverlay()
  }

  fun retryMultiViewSlot(slotIndex: Int) {
    multiViewManager.retrySlot(slotIndex)
  }

  fun promoteMultiViewSlotToFullscreen(slotIndex: Int) {
    val ch = multiViewManager.state.value.slots.getOrNull(slotIndex)?.channel
      ?: multiViewManager.getActiveAudioChannel()
      ?: _uiState.value.activeChannel
    multiViewManager.exitMultiView()
    _uiState.update { it.copy(isFullscreen = true, isFullscreenDrawerOpen = false) }
    if (ch != null) {
      selectChannel(ch)
    }
  }

  fun exitMultiView() {
    val ch = multiViewManager.getActiveAudioChannel() ?: _uiState.value.activeChannel
    multiViewManager.exitMultiView()
    if (ch != null) {
      selectChannel(ch)
    }
  }

  private fun persistMultiViewState(
    layout: MultiViewLayout? = null,
    fitMode: MultiViewFitMode? = null,
    slotIds: List<String>? = null,
  ) {
    val current = _uiState.value.settings
    val updated = current.copy(
      multiViewLastLayout = layout?.takeIf { it != MultiViewLayout.SINGLE } ?: current.multiViewLastLayout,
      multiViewFitMode = fitMode ?: current.multiViewFitMode,
      multiViewSavedSlotIds = slotIds?.takeIf { it.isNotEmpty() } ?: current.multiViewSavedSlotIds,
    )
    if (updated == current) return
    _uiState.update { it.copy(settings = updated) }
    viewModelScope.launch { repository.saveSettings(updated) }
  }

  private fun markChannelRuntimeOnline(channel: Channel) {
    val curChannels = _uiState.value.channels
    val needsUpdate = curChannels.any {
      (it.id == channel.id || it.streamUrl == channel.streamUrl) &&
        it.healthStatus != ChannelHealth.ONLINE
    }
    if (!needsUpdate) return
    _uiState.update { state ->
      state.copy(
        channels = state.channels.map { ch ->
          if (ch.id == channel.id || ch.streamUrl == channel.streamUrl) {
            ch.copy(healthStatus = ChannelHealth.ONLINE)
          } else {
            ch
          }
        },
      )
    }
  }

  fun updateTurboMode(mode: TurboMode) = updateSettings { it.copy(turboMode = mode) }
  fun updateHardwareDecoding(enabled: Boolean) = updateSettings { it.copy(hardwareDecoding = enabled) }
  fun updateAutoReconnect(enabled: Boolean) = updateSettings { it.copy(autoReconnect = enabled) }
  fun updateHideDeadChannels(enabled: Boolean) = updateSettings { it.copy(hideDeadChannels = enabled) }
  fun updateAbrLimit(limit: AbrLimit) = updateSettings { it.copy(abrLimit = limit) }
  fun updateAspectRatio(ratio: VideoAspectRatio) = updateSettings { it.copy(aspectRatio = ratio) }
  fun updateShowHud(enabled: Boolean) = updateSettings { it.copy(showHud = enabled) }
  fun updateAutoRotateFullscreen(enabled: Boolean) = updateSettings { it.copy(autoRotateFullscreen = enabled) }

  // Live Foreign-Channel Translation (Speech Voiceover & Translated Subtitles)
  fun updateTranslationSettings(transform: (TranslationSettings) -> TranslationSettings) {
    val prev = _uiState.value.settings.translation
    val next = transform(prev)
    updateSettings { it.copy(translation = next) }
    syncTranslationConfig(next)
    if (prev.enabled != next.enabled) {
      val pairMsg = if (next.targetLanguage == com.turboiptv.app.model.TargetLanguage.AUTO) {
        "Tự động: VN→Anh / Ngoại→Việt"
      } else {
        "${next.sourceLanguage.shortCode} → ${next.targetLanguage.shortCode}"
      }
      _toastMessage.tryEmit(
        if (next.enabled) "Đã bật dịch [${next.engine.shortBadge}] ($pairMsg)" else "Đã tắt dịch thuật",
      )
    } else if (prev.engine != next.engine) {
      _toastMessage.tryEmit("Bộ máy dịch: ${next.engine.label}")
    }
  }

  fun toggleLiveTranslation() {
    updateTranslationSettings { it.copy(enabled = !it.enabled) }
  }

  fun onMicPermissionResult(granted: Boolean) {
    if (granted) {
      translationCoordinator.onMicPermissionGranted()
      _toastMessage.tryEmit("Đã cấp quyền xử lý âm thanh • Đang dịch trực tiếp từ luồng video")
    } else {
      _toastMessage.tryEmit("Chưa cấp quyền âm thanh hệ thống — chỉ dịch được kênh có phụ đề sẵn")
    }
  }

  fun testLiveTranslation() {
    translationCoordinator.runDemoTest()
  }

  private fun syncTranslationConfig(tr: TranslationSettings) {
    val wantEmbeddedCues = tr.enabled &&
      (tr.inputMode == TranslationInputMode.AUTO || tr.inputMode == TranslationInputMode.SUBTITLE_ONLY)
    playerManager.setEmbeddedCaptionsEnabledForTranslation(wantEmbeddedCues)
    translationCoordinator.applySettings(tr)
  }

  fun updateSmartBranching(enabled: Boolean) {
    updateSettings { it.copy(smartBranching = enabled) }
    if (enabled) {
      val rebranched = M3uParser.applyBroadcasterSplitting(_uiState.value.channels, enabled = true)
      _uiState.update { it.copy(channels = rebranched, selectedCategory = TurboUiState.CATEGORY_ALL) }
      viewModelScope.launch { repository.saveChannels(rebranched) }
      _toastMessage.tryEmit("Đã tự động chia nhỏ toàn bộ nhà đài")
    }
  }

  fun cycleAspectRatio() {
    val all = VideoAspectRatio.entries
    val currentIdx = all.indexOf(_uiState.value.settings.aspectRatio)
    val next = all[(currentIdx + 1) % all.size]
    updateAspectRatio(next)
    _toastMessage.tryEmit("Tỷ lệ khung hình: ${next.label}")
  }

  // Sleep Timer
  fun setSleepTimerMinutes(minutes: Int) {
    sleepTimerJob?.cancel()
    if (minutes <= 0) {
      _uiState.update { it.copy(sleepTimerRemainingSec = 0L) }
      _toastMessage.tryEmit("Đã tắt hẹn giờ")
      return
    }
    var remaining = minutes * 60L
    _uiState.update { it.copy(sleepTimerRemainingSec = remaining) }
    _toastMessage.tryEmit("Sẽ tự dừng phát sau $minutes phút")
    sleepTimerJob = viewModelScope.launch {
      while (isActive && remaining > 0L) {
        delay(1000L)
        remaining -= 1L
        _uiState.update { it.copy(sleepTimerRemainingSec = remaining) }
      }
      if (isActive) {
        if (multiViewManager.state.value.isActive) {
          multiViewManager.exitMultiView()
        }
        playerManager.stopPlayback()
        _uiState.update { it.copy(sleepTimerRemainingSec = 0L, isFullscreen = false) }
        _toastMessage.tryEmit("Đã hết giờ hẹn • Tự động dừng phát")
      }
    }
  }

  // Track selectors
  fun selectQuality(option: VideoQualityOption) = playerManager.selectQuality(option)
  fun selectAudioTrack(option: AudioTrackOption) {
    playerManager.selectAudioTrack(option)
    _toastMessage.tryEmit("Âm thanh: ${option.label}")
  }

  fun selectSubtitleTrack(option: SubtitleTrackOption) {
    playerManager.selectSubtitleTrack(option)
    _toastMessage.tryEmit("Phụ đề: ${option.label}")
  }

  // Multi-M3U Sources & Add Channel
  fun addChannelOrM3uUrl(
    url: String,
    name: String,
    group: String,
    userAgent: String = "",
    referer: String = "",
    replaceList: Boolean = false,
    splitByBroadcaster: Boolean = _uiState.value.settings.smartBranching,
  ) {
    viewModelScope.launch {
      _uiState.update { it.copy(isImporting = true) }
      when (
        val result = repository.importFromUrl(
          rawUrl = url,
          customName = name,
          group = group,
          customUserAgent = userAgent,
          customReferer = referer,
          smartBranching = splitByBroadcaster,
        )
      ) {
        is ImportUrlResult.ImportedPlaylist -> {
          mergeImportedSource(result.source, result.channels, replaceList)
          _toastMessage.tryEmit("Đã thêm ${result.channels.size} kênh (${result.source.name})")
          if (!result.source.epgUrl.isNullOrBlank()) {
            loadEpgFromUrl(result.source.epgUrl, silent = true)
          }
        }

        is ImportUrlResult.AddedSingleChannel -> {
          val updatedChannels = listOf(result.channel) + _uiState.value.channels
          val updatedPlaylists = ensureManualSource(_uiState.value.playlists, updatedChannels)
          _uiState.update {
            it.copy(
              channels = updatedChannels,
              playlists = updatedPlaylists,
              selectedChannelId = result.channel.id,
              showSettings = false,
            )
          }
          repository.saveChannels(updatedChannels)
          repository.savePlaylists(updatedPlaylists)
          playerManager.playChannel(result.channel, autoPlay = true)
          _toastMessage.tryEmit("Đã thêm kênh: ${result.channel.name}")
        }

        is ImportUrlResult.Error -> {
          _toastMessage.tryEmit(result.message)
        }
      }
      _uiState.update { it.copy(isImporting = false) }
    }
  }

  fun importM3uText(content: String, fileName: String = "Tệp .M3U", replaceList: Boolean = false) {
    viewModelScope.launch {
      val sourceId = UUID.randomUUID().toString()
      val parsed = M3uParser.parseWithMetadata(
        content = content,
        playlistId = sourceId,
        smartBranching = _uiState.value.settings.smartBranching,
      )
      if (parsed.channels.isEmpty()) {
        _toastMessage.tryEmit("Không tìm thấy kênh hợp lệ trong tệp .M3U")
        return@launch
      }
      val source = PlaylistSource(
        id = sourceId,
        name = fileName.substringBeforeLast('.').ifBlank { "Tệp .M3U" },
        url = null,
        epgUrl = parsed.epgUrl,
        channelCount = parsed.channels.size,
        updatedAt = System.currentTimeMillis(),
      )
      mergeImportedSource(source, parsed.channels, replaceList)
      _toastMessage.tryEmit("Đã nhập ${parsed.channels.size} kênh từ ${source.name}")
      if (!parsed.epgUrl.isNullOrBlank()) {
        loadEpgFromUrl(parsed.epgUrl, silent = true)
      }
    }
  }

  fun refreshPlaylistSource(source: PlaylistSource) {
    val url = source.url
    if (url.isNullOrBlank()) {
      _toastMessage.tryEmit("Nguồn tệp cục bộ không có link trực tuyến để làm mới")
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(refreshingPlaylistId = source.id) }
      when (
        val res = repository.importFromUrl(
          rawUrl = url,
          customName = source.name,
          group = "",
          smartBranching = _uiState.value.settings.smartBranching,
          existingSourceId = source.id,
        )
      ) {
        is ImportUrlResult.ImportedPlaylist -> {
          val oldByUrl = _uiState.value.channels.filter { it.playlistId == source.id }.associateBy { it.streamUrl }
          val refreshedChannels = res.channels.map { ch ->
            val old = oldByUrl[ch.streamUrl]
            if (old != null) ch.copy(isFavorite = old.isFavorite, lastWatchedAt = old.lastWatchedAt) else ch
          }
          val otherChannels = _uiState.value.channels.filterNot { it.playlistId == source.id }
          val merged = refreshedChannels + otherChannels
          val updatedPlaylists = _uiState.value.playlists.map { p ->
            if (p.id == source.id) res.source else p
          }
          _uiState.update {
            it.copy(
              channels = merged,
              playlists = updatedPlaylists,
              refreshingPlaylistId = null,
            )
          }
          repository.saveChannels(merged)
          repository.savePlaylists(updatedPlaylists)
          _toastMessage.tryEmit("Đã cập nhật ${refreshedChannels.size} kênh cho ${source.name}")
        }

        is ImportUrlResult.Error -> {
          _uiState.update { it.copy(refreshingPlaylistId = null) }
          _toastMessage.tryEmit(res.message)
        }

        is ImportUrlResult.AddedSingleChannel -> {
          _uiState.update { it.copy(refreshingPlaylistId = null) }
        }
      }
    }
  }

  fun deletePlaylistSource(sourceId: String) {
    val remainingChannels = _uiState.value.channels.filterNot { it.playlistId == sourceId }
    val remainingPlaylists = _uiState.value.playlists.filterNot { it.id == sourceId }
    val activeStillExists = remainingChannels.any { it.id == _uiState.value.selectedChannelId }
    val nextSelected = if (activeStillExists) _uiState.value.selectedChannelId else remainingChannels.firstOrNull()?.id

    _uiState.update {
      it.copy(
        channels = remainingChannels,
        playlists = remainingPlaylists,
        selectedPlaylistId = if (it.selectedPlaylistId == sourceId) null else it.selectedPlaylistId,
        selectedChannelId = nextSelected,
        selectedCategory = TurboUiState.CATEGORY_ALL,
      )
    }
    viewModelScope.launch {
      repository.saveChannels(remainingChannels)
      repository.savePlaylists(remainingPlaylists)
    }
    if (!activeStillExists) {
      val next = remainingChannels.firstOrNull()
      if (next != null) playerManager.playChannel(next, autoPlay = true) else playerManager.stopPlayback()
    }
    _toastMessage.tryEmit("Đã xóa nguồn M3U")
  }

  fun clearAllChannels() {
    stopHealthScan()
    playerManager.stopPlayback()
    _uiState.update {
      it.copy(
        channels = emptyList(),
        playlists = emptyList(),
        selectedPlaylistId = null,
        selectedChannelId = null,
        selectedCategory = TurboUiState.CATEGORY_ALL,
        searchQuery = "",
        isFullscreen = false,
        isFullscreenDrawerOpen = false,
      )
    }
    viewModelScope.launch { repository.clearChannels() }
    _toastMessage.tryEmit("Đã xóa toàn bộ danh sách M3U")
  }

  fun restoreBundledDefaultPlaylist(replaceList: Boolean = false) {
    viewModelScope.launch {
      _uiState.update { it.copy(isImporting = true) }
      val (sources, channels) = repository.loadBundledDefaultBundle(
        smartBranching = _uiState.value.settings.smartBranching,
      )
      if (channels.isEmpty()) {
        _toastMessage.tryEmit("Không tìm thấy danh sách mặc định tích hợp trong ứng dụng")
      } else {
        val existingChannels = if (replaceList) emptyList() else _uiState.value.channels
        val existingPlaylists = if (replaceList) emptyList() else _uiState.value.playlists
        val existingUrls = existingChannels.map { it.streamUrl }.toSet()
        val fresh = if (replaceList) channels else channels.filterNot { it.streamUrl in existingUrls }
        val mergedChannels = if (replaceList) channels else (fresh + existingChannels)
        val mergedPlaylists = syncPlaylistCounts(
          sources + existingPlaylists.filterNot { ex -> sources.any { it.id == ex.id } },
          mergedChannels,
        )
        val firstPlayable = fresh.firstOrNull() ?: channels.firstOrNull()

        _uiState.update {
          it.copy(
            channels = mergedChannels,
            playlists = mergedPlaylists,
            selectedChannelId = it.selectedChannelId ?: firstPlayable?.id,
            selectedCategory = TurboUiState.CATEGORY_ALL,
          )
        }
        repository.saveChannels(mergedChannels)
        repository.savePlaylists(mergedPlaylists)
        if (_uiState.value.activeChannel != null && firstPlayable != null && existingChannels.isEmpty()) {
          translationCoordinator.onChannelChanged(firstPlayable.name, firstPlayable.group, firstPlayable.playlistId)
          playerManager.playChannel(firstPlayable, autoPlay = true)
        }
        _toastMessage.tryEmit("Đã nạp danh sách mặc định tích hợp sẵn (${channels.size} kênh)")
      }
      _uiState.update { it.copy(isImporting = false) }
    }
  }

  fun importFromLocalFilePath(filePath: String, replaceList: Boolean = false) {
    viewModelScope.launch {
      _uiState.update { it.copy(isImporting = true) }
      repository.readLocalFileText(filePath)
        .onSuccess { (fileName, content) ->
          importM3uText(content, fileName = fileName, replaceList = replaceList)
        }
        .onFailure { err ->
          _toastMessage.tryEmit(err.localizedMessage ?: "Không đọc được tệp cục bộ")
        }
      _uiState.update { it.copy(isImporting = false) }
    }
  }

  // Auto-Discovery: Public IPTV Catalog, Global Search & Live Stream Filter
  fun importDiscoveryPreset(item: DiscoveryCatalogItem) {
    viewModelScope.launch {
      _discoveryState.update { it.copy(importingPresetId = item.id, errorMessage = null) }
      when (
        val res = repository.importFromUrl(
          rawUrl = item.url,
          customName = item.title,
          group = "",
          smartBranching = _uiState.value.settings.smartBranching,
        )
      ) {
        is ImportUrlResult.ImportedPlaylist -> {
          mergeImportedSource(res.source, res.channels, replaceList = false)
          _toastMessage.tryEmit("Đã thêm ${res.channels.size} kênh từ ${item.title}")
        }

        is ImportUrlResult.AddedSingleChannel -> {
          addSingleDiscoveredChannel(res.channel, playImmediately = false)
        }

        is ImportUrlResult.Error -> {
          _discoveryState.update { it.copy(errorMessage = res.message) }
          _toastMessage.tryEmit(res.message)
        }
      }
      _discoveryState.update { it.copy(importingPresetId = null) }
    }
  }

  fun openDiscoveryPreview(item: DiscoveryCatalogItem) {
    stopDiscoveryScan()
    _discoveryState.update {
      it.copy(
        previewTitle = item.title,
        previewUrl = item.url,
        previewChannels = emptyList(),
        isLoadingPreview = true,
        errorMessage = null,
      )
    }
    viewModelScope.launch {
      discoveryService.fetchPresetChannels(
        item = item,
        smartBranching = _uiState.value.settings.smartBranching,
      ).onSuccess { channels ->
        _discoveryState.update {
          it.copy(
            previewChannels = channels,
            isLoadingPreview = false,
          )
        }
      }.onFailure { err ->
        _discoveryState.update {
          it.copy(
            isLoadingPreview = false,
            errorMessage = err.localizedMessage ?: "Không tải được danh sách kênh",
          )
        }
      }
    }
  }

  fun closeDiscoveryPreview() {
    stopDiscoveryScan()
    _discoveryState.update {
      it.copy(
        previewTitle = null,
        previewUrl = null,
        previewChannels = emptyList(),
        isLoadingPreview = false,
        errorMessage = null,
      )
    }
  }

  fun updateDiscoverySearchQuery(query: String) {
    _discoveryState.update { it.copy(searchQuery = query) }
  }

  fun searchGlobalIptv(query: String) {
    val trimmed = query.trim()
    stopDiscoveryScan()
    _discoveryState.update { it.copy(searchQuery = trimmed, errorMessage = null) }
    if (trimmed.isBlank()) {
      _discoveryState.update { it.copy(searchResults = emptyList(), isSearching = false) }
      return
    }
    discoverySearchJob?.cancel()
    discoverySearchJob = viewModelScope.launch {
      _discoveryState.update { it.copy(isSearching = true, isLoadingIndex = true) }
      discoveryService.searchGlobalChannels(trimmed, maxResults = 100)
        .onSuccess { results ->
          _discoveryState.update {
            it.copy(
              searchResults = results,
              isSearching = false,
              isLoadingIndex = false,
            )
          }
        }
        .onFailure { err ->
          _discoveryState.update {
            it.copy(
              isSearching = false,
              isLoadingIndex = false,
              errorMessage = err.localizedMessage ?: "Không kết nối được kho kênh IPTV toàn cầu",
            )
          }
        }
    }
  }

  fun scanDiscoveryDisplayedLive(limit: Int = 40) {
    val cur = _discoveryState.value
    val isPreview = cur.previewTitle != null
    val sourceList = if (isPreview) cur.previewChannels else cur.searchResults
    val targets = sourceList.take(limit)
    if (targets.isEmpty()) return

    discoveryScanJob?.cancel()
    _discoveryState.update {
      it.copy(
        isScanningLive = true,
        scannedCount = 0,
        scanTotal = targets.size,
        onlineFoundCount = 0,
      )
    }

    discoveryScanJob = viewModelScope.launch {
      var checked = 0
      var online = 0
      repository.healthChecker.scanAll(targets, concurrency = 10) { chId, health ->
        checked++
        if (health == ChannelHealth.ONLINE) online++
        val snapChecked = checked
        val snapOnline = online
        _discoveryState.update { st ->
          if (isPreview) {
            st.copy(
              previewChannels = st.previewChannels.map { if (it.id == chId) it.copy(healthStatus = health) else it },
              scannedCount = snapChecked,
              onlineFoundCount = snapOnline,
            )
          } else {
            st.copy(
              searchResults = st.searchResults.map { if (it.id == chId) it.copy(healthStatus = health) else it },
              scannedCount = snapChecked,
              onlineFoundCount = snapOnline,
            )
          }
        }
      }
      _discoveryState.update { it.copy(isScanningLive = false) }
      _toastMessage.tryEmit("Quét xong $checked kênh • Tìm thấy $online kênh đang sống")
    }
  }

  fun stopDiscoveryScan() {
    discoveryScanJob?.cancel()
    discoveryScanJob = null
    if (_discoveryState.value.isScanningLive) {
      _discoveryState.update { it.copy(isScanningLive = false) }
    }
  }

  fun addSingleDiscoveredChannel(channel: Channel, playImmediately: Boolean = false) {
    val existing = _uiState.value.channels.firstOrNull { it.streamUrl == channel.streamUrl }
    if (existing != null) {
      if (playImmediately) {
        _uiState.update { it.copy(showSettings = false, isFullscreenDrawerOpen = false) }
        selectChannel(existing, showZapOsd = true)
      } else {
        _toastMessage.tryEmit("Kênh ${existing.name} đã có trong danh sách")
      }
      return
    }

    val newChannel = channel.copy(
      id = UUID.randomUUID().toString(),
      playlistId = "discovered",
      group = M3uParser.inferGroup(channel.name, channel.group, _uiState.value.settings.smartBranching),
    )
    val updatedChannels = listOf(newChannel) + _uiState.value.channels
    val hasDiscoveredSrc = _uiState.value.playlists.any { it.id == "discovered" }
    val basePlaylists = if (hasDiscoveredSrc) {
      _uiState.value.playlists
    } else {
      listOf(PlaylistSource(id = "discovered", name = "Kho IPTV đã thêm", url = null)) + _uiState.value.playlists
    }
    val updatedPlaylists = syncPlaylistCounts(basePlaylists, updatedChannels)

    _uiState.update {
      it.copy(
        channels = updatedChannels,
        playlists = updatedPlaylists,
        selectedChannelId = if (playImmediately || it.selectedChannelId == null) newChannel.id else it.selectedChannelId,
        showSettings = if (playImmediately) false else it.showSettings,
        isFullscreenDrawerOpen = if (playImmediately) false else it.isFullscreenDrawerOpen,
      )
    }
    viewModelScope.launch {
      repository.saveChannels(updatedChannels)
      repository.savePlaylists(updatedPlaylists)
    }
    if (playImmediately) {
      translationCoordinator.onChannelChanged(newChannel.name, newChannel.group, newChannel.playlistId)
      playerManager.playChannel(newChannel, autoPlay = true)
      _toastMessage.tryEmit("Đang phát: ${newChannel.name}")
    } else {
      _toastMessage.tryEmit("Đã thêm kênh: ${newChannel.name}")
    }
  }

  fun addAllDiscoveredChannels(onlyOnline: Boolean) {
    val cur = _discoveryState.value
    val isPreview = cur.previewTitle != null
    val rawList = if (isPreview) cur.previewChannels else cur.searchResults
    val chosen = if (onlyOnline) {
      rawList.filter { it.healthStatus == ChannelHealth.ONLINE }
    } else {
      rawList
    }
    if (chosen.isEmpty()) {
      _toastMessage.tryEmit("Không có kênh phù hợp để thêm")
      return
    }
    val sourceId = UUID.randomUUID().toString()
    val srcName = when {
      !cur.previewTitle.isNullOrBlank() -> if (onlyOnline) "${cur.previewTitle} (Kênh sống)" else cur.previewTitle
      cur.searchQuery.isNotBlank() -> "Tìm: ${cur.searchQuery}"
      else -> "Kho IPTV tự động"
    }
    val normalized = M3uParser.applyBroadcasterSplitting(
      chosen.map { ch ->
        ch.copy(
          id = UUID.randomUUID().toString(),
          playlistId = sourceId,
          group = M3uParser.inferGroup(ch.name, ch.group, _uiState.value.settings.smartBranching),
        )
      },
      enabled = _uiState.value.settings.smartBranching,
    )
    val src = PlaylistSource(
      id = sourceId,
      name = srcName,
      url = if (isPreview && !onlyOnline) cur.previewUrl else null,
      channelCount = normalized.size,
      updatedAt = System.currentTimeMillis(),
    )
    viewModelScope.launch {
      mergeImportedSource(src, normalized, replaceList = false)
      _toastMessage.tryEmit("Đã thêm ${normalized.size} kênh vào \"$srcName\"")
    }
  }

  // Health Checker (Live / Dead Channel Scanner)
  fun startHealthScan() {
    val targets = _uiState.value.scopedChannels
    if (targets.isEmpty()) {
      _toastMessage.tryEmit("Không có kênh nào để kiểm tra")
      return
    }
    healthScanJob?.cancel()
    _uiState.update {
      it.copy(
        healthScan = HealthScanProgress(
          isScanning = true,
          checkedCount = 0,
          totalCount = targets.size,
          onlineCount = 0,
          offlineCount = 0,
        ),
      )
    }

    healthScanJob = viewModelScope.launch {
      val statusMap = mutableMapOf<String, ChannelHealth>()
      var checked = 0
      var online = 0
      var offline = 0

      repository.healthChecker.scanAll(targets, concurrency = 8) { id, health ->
        synchronized(statusMap) {
          statusMap[id] = health
          checked++
          if (health == ChannelHealth.ONLINE) online++ else if (health == ChannelHealth.OFFLINE) offline++
          val snapshotChecked = checked
          val snapshotOnline = online
          val snapshotOffline = offline
          _uiState.update { state ->
            state.copy(
              channels = state.channels.map { ch ->
                if (ch.id == id) ch.copy(healthStatus = health) else ch
              },
              healthScan = state.healthScan.copy(
                checkedCount = snapshotChecked,
                onlineCount = snapshotOnline,
                offlineCount = snapshotOffline,
              ),
            )
          }
        }
      }

      val finalChannels = _uiState.value.channels
      repository.saveChannels(finalChannels)
      _uiState.update { state ->
        state.copy(healthScan = state.healthScan.copy(isScanning = false))
      }
      _toastMessage.tryEmit("Quét xong: $online sống • $offline lỗi")
    }
  }

  fun stopHealthScan() {
    healthScanJob?.cancel()
    healthScanJob = null
    if (_uiState.value.healthScan.isScanning) {
      _uiState.update { it.copy(healthScan = it.healthScan.copy(isScanning = false)) }
      viewModelScope.launch { repository.saveChannels(_uiState.value.channels) }
      _toastMessage.tryEmit("Đã dừng quét kênh")
    }
  }

  fun removeDeadChannels() {
    val before = _uiState.value.channels.size
    val alive = _uiState.value.channels.filter { it.healthStatus != ChannelHealth.OFFLINE }
    val removed = before - alive.size
    if (removed <= 0) {
      _toastMessage.tryEmit("Không có kênh lỗi nào để xóa")
      return
    }
    val updatedPlaylists = syncPlaylistCounts(_uiState.value.playlists, alive)
    val activeExists = alive.any { it.id == _uiState.value.selectedChannelId }
    _uiState.update {
      it.copy(
        channels = alive,
        playlists = updatedPlaylists,
        selectedChannelId = if (activeExists) it.selectedChannelId else alive.firstOrNull()?.id,
      )
    }
    viewModelScope.launch {
      repository.saveChannels(alive)
      repository.savePlaylists(updatedPlaylists)
    }
    if (!activeExists) {
      val next = alive.firstOrNull()
      if (next != null) playerManager.playChannel(next, autoPlay = true) else playerManager.stopPlayback()
    }
    _toastMessage.tryEmit("Đã dọn sạch $removed kênh lỗi")
  }

  // XMLTV EPG
  fun loadEpgFromUrl(epgUrl: String, silent: Boolean = false) {
    val trimmed = epgUrl.trim()
    if (trimmed.isBlank()) {
      updateSettings { it.copy(epgUrl = "") }
      _uiState.update { it.copy(epgIndex = emptyMap(), epgProgramCount = 0) }
      if (!silent) _toastMessage.tryEmit("Đã xóa nguồn EPG")
      return
    }
    updateSettings { it.copy(epgUrl = trimmed) }
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingEpg = true) }
      repository.fetchEpg(trimmed).onSuccess { index ->
        val totalPrograms = index.values.sumOf { it.size }
        _uiState.update {
          it.copy(
            epgIndex = index,
            epgProgramCount = totalPrograms,
            isLoadingEpg = false,
          )
        }
        if (!silent) _toastMessage.tryEmit("Đã tải lịch EPG ($totalPrograms chương trình)")
        // Refresh active Match Finder ranking immediately with newly loaded EPG data
        val mfCur = _matchFinderState.value.result
        if (mfCur != null) {
          val stateNow = _uiState.value
          val preset = FootballMatchFinderService.resolveKnownTeam(mfCur.query)
          val aliases = FootballMatchFinderService.expandEpgSearchTerms(mfCur.query)
          val rescored = FootballMatchFinderService.matchChannelsInCatalog(
            teamName = mfCur.teamName,
            aliases = aliases,
            clubKeywords = preset?.clubChannelKeywords.orEmpty(),
            fixture = mfCur.fixtures.getOrNull(mfCur.selectedFixtureIndex),
            catalog = stateNow.channels.ifEmpty { stateNow.scopedChannels },
            epgIndex = index,
          )
          _matchFinderState.update { it.copy(result = mfCur.copy(candidates = rescored)) }
        }
      }.onFailure { err ->
        _uiState.update { it.copy(isLoadingEpg = false) }
        if (!silent) _toastMessage.tryEmit("Không tải được EPG: ${err.localizedMessage}")
      }
    }
  }

  fun buildExportM3uContent(): String {
    return M3uParser.export(_uiState.value.channels, _uiState.value.settings.epgUrl.takeIf { it.isNotBlank() })
  }

  // =========================================================================
  // IN-APP OTA UPDATE (GitHub Releases: ledinhtien219/iptv-pro)
  // =========================================================================

  fun updateAutoCheckUpdates(enabled: Boolean) {
    updateSettings { it.copy(autoCheckUpdates = enabled) }
    _toastMessage.tryEmit(
      if (enabled) "Đã bật tự kiểm tra bản cập nhật mới" else "Đã tắt tự kiểm tra cập nhật khi mở app",
    )
  }

  fun checkForAppUpdate(silent: Boolean = false) {
    if (_updateState.value.isChecking || _updateState.value.isDownloading) {
      if (!silent && _updateState.value.availableRelease != null) {
        _updateState.update { it.copy(showUpdateDialog = true) }
      }
      return
    }
    updateCheckJob?.cancel()
    updateCheckJob = viewModelScope.launch {
      _updateState.update {
        it.copy(
          isChecking = true,
          errorMessage = null,
          statusMessage = if (silent) it.statusMessage else "Đang kiểm tra trên GitHub...",
        )
      }
      when (val result = appUpdateManager.checkForUpdate()) {
        is UpdateCheckResult.UpdateAvailable -> {
          val rel = result.release
          val skipped = _uiState.value.settings.skippedUpdateVersion
          val shouldAutoPopup = !silent || (!rel.versionName.equals(skipped, ignoreCase = true) && !_uiState.value.isInPipMode)
          _updateState.update {
            it.copy(
              isChecking = false,
              availableRelease = rel,
              showUpdateDialog = shouldAutoPopup,
              statusMessage = "Có bản mới v${rel.versionName}",
              errorMessage = null,
              lastCheckedAtMs = System.currentTimeMillis(),
            )
          }
          if (!silent) {
            _toastMessage.tryEmit("Đã tìm thấy bản mới IPTV PRO v${rel.versionName}")
          }
        }

        is UpdateCheckResult.UpToDate -> {
          _updateState.update {
            it.copy(
              isChecking = false,
              availableRelease = null,
              statusMessage = result.message,
              errorMessage = null,
              lastCheckedAtMs = System.currentTimeMillis(),
            )
          }
          if (!silent) {
            _toastMessage.tryEmit(result.message)
          }
        }

        is UpdateCheckResult.Error -> {
          _updateState.update {
            it.copy(
              isChecking = false,
              statusMessage = if (silent) it.statusMessage else null,
              errorMessage = if (silent) null else result.message,
              lastCheckedAtMs = System.currentTimeMillis(),
            )
          }
          if (!silent) {
            _toastMessage.tryEmit(result.message)
          }
        }
      }
    }
  }

  fun openOrCheckUpdate() {
    val cur = _updateState.value
    if (cur.availableRelease != null) {
      _updateState.update { it.copy(showUpdateDialog = true) }
    } else {
      checkForAppUpdate(silent = false)
    }
  }

  fun dismissUpdateDialog() {
    _updateState.update { it.copy(showUpdateDialog = false) }
  }

  fun skipCurrentUpdateVersion() {
    val version = _updateState.value.availableRelease?.versionName ?: return
    updateSettings { it.copy(skippedUpdateVersion = version) }
    _updateState.update { it.copy(showUpdateDialog = false) }
    _toastMessage.tryEmit("Đã bỏ qua nhắc cập nhật v$version")
  }

  fun startUpdateDownload() {
    val state = _updateState.value
    val release = state.availableRelease ?: return
    if (state.isDownloading) return

    // If APK was already downloaded and still exists, install immediately
    val existing = state.downloadedApkPath?.let { File(it) }
    if (existing != null && existing.exists() && existing.length() > 512L * 1024L) {
      _installApkEvent.tryEmit(existing)
      return
    }

    updateDownloadJob?.cancel()
    updateDownloadJob = viewModelScope.launch {
      _updateState.update {
        it.copy(
          isDownloading = true,
          downloadProgress = 0f,
          downloadedBytes = 0L,
          totalBytes = release.apkSizeBytes,
          errorMessage = null,
          statusMessage = "Đang tải v${release.versionName}...",
        )
      }
      runCatching {
        appUpdateManager.downloadApk(release) { downloaded, total, fraction ->
          _updateState.update {
            it.copy(
              downloadedBytes = downloaded,
              totalBytes = total,
              downloadProgress = fraction,
              statusMessage = if (total > 0L) {
                "Đang tải ${(fraction * 100f).toInt()}%"
              } else {
                "Đang tải ${AppUpdateManager.formatBytes(downloaded)}"
              },
            )
          }
        }
      }.onSuccess { apkFile ->
        _updateState.update {
          it.copy(
            isDownloading = false,
            downloadProgress = 1f,
            downloadedApkPath = apkFile.absolutePath,
            statusMessage = "Đã tải xong v${release.versionName}",
            errorMessage = null,
          )
        }
        _installApkEvent.tryEmit(apkFile)
      }.onFailure { err ->
        if (err is kotlinx.coroutines.CancellationException) {
          _updateState.update {
            it.copy(
              isDownloading = false,
              downloadProgress = 0f,
              statusMessage = "Đã hủy tải bản cập nhật",
            )
          }
        } else {
          val msg = err.localizedMessage ?: "Tải bản cập nhật thất bại"
          _updateState.update {
            it.copy(
              isDownloading = false,
              errorMessage = msg,
              statusMessage = "Có bản mới v${release.versionName}",
            )
          }
          _toastMessage.tryEmit(msg)
        }
      }
    }
  }

  fun cancelUpdateDownload() {
    updateDownloadJob?.cancel()
    updateDownloadJob = null
    _updateState.update {
      it.copy(
        isDownloading = false,
        downloadProgress = 0f,
      )
    }
  }

  fun triggerInstallDownloadedApk() {
    val path = _updateState.value.downloadedApkPath ?: return
    val file = File(path)
    if (file.exists()) {
      _installApkEvent.tryEmit(file)
    } else {
      _updateState.update { it.copy(downloadedApkPath = null) }
      startUpdateDownload()
    }
  }

  fun notifyMessage(msg: String) {
    _toastMessage.tryEmit(msg)
  }

  private fun updateSettings(transform: (PlayerSettings) -> PlayerSettings) {
    val updated = transform(_uiState.value.settings)
    _uiState.update { it.copy(settings = updated) }
    playerManager.applySettings(updated)
    multiViewManager.updatePlaybackPreferences(
      hardwareDecoding = updated.hardwareDecoding,
      autoReconnect = updated.autoReconnect,
    )
    viewModelScope.launch { repository.saveSettings(updated) }
  }

  private suspend fun mergeImportedSource(
    source: PlaylistSource,
    imported: List<Channel>,
    replaceList: Boolean,
  ) {
    val existingChannels = if (replaceList) emptyList() else _uiState.value.channels
    val existingPlaylists = if (replaceList) emptyList() else _uiState.value.playlists

    // Deduplicate same URL if already present
    val existingUrls = existingChannels.map { it.streamUrl }.toSet()
    val fresh = if (replaceList) imported else imported.filterNot { it.streamUrl in existingUrls }
    val updatedChannels = if (replaceList) imported else (fresh + existingChannels)
    val finalSource = source.copy(channelCount = fresh.size)
    val updatedPlaylists = listOf(finalSource) + existingPlaylists.filterNot { it.id == source.id }
    val firstPlayable = fresh.firstOrNull() ?: imported.firstOrNull()

    _uiState.update {
      it.copy(
        channels = updatedChannels,
        playlists = syncPlaylistCounts(updatedPlaylists, updatedChannels),
        selectedChannelId = firstPlayable?.id ?: it.selectedChannelId,
        selectedCategory = TurboUiState.CATEGORY_ALL,
      )
    }
    repository.saveChannels(updatedChannels)
    repository.savePlaylists(syncPlaylistCounts(updatedPlaylists, updatedChannels))
    if (firstPlayable != null) {
      playerManager.playChannel(firstPlayable, autoPlay = true)
    }
  }

  private fun ensureManualSource(
    playlists: List<PlaylistSource>,
    channels: List<Channel>,
  ): List<PlaylistSource> {
    val hasManual = playlists.any { it.id == "manual" }
    val base = if (hasManual) {
      playlists
    } else {
      playlists + PlaylistSource(id = "manual", name = "Kênh thêm thủ công", url = null)
    }
    return syncPlaylistCounts(base, channels)
  }

  private fun syncPlaylistCounts(
    playlists: List<PlaylistSource>,
    channels: List<Channel>,
  ): List<PlaylistSource> {
    val counts = channels.groupingBy { it.playlistId }.eachCount()
    return playlists
      .map { it.copy(channelCount = counts[it.id] ?: 0) }
      .filter { it.channelCount > 0 || !it.url.isNullOrBlank() }
  }

  private fun detectTvOrBoxDevice(app: Application): Boolean {
    val uiModeManager = app.getSystemService(Application.UI_MODE_SERVICE) as? UiModeManager
    val modeType = uiModeManager?.currentModeType ?: Configuration.UI_MODE_TYPE_NORMAL
    val isTvUiMode = modeType == Configuration.UI_MODE_TYPE_TELEVISION
    val isCarUiMode = modeType == Configuration.UI_MODE_TYPE_CAR
    val pm = app.packageManager
    val noTouchscreen = !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
    val hasLeanback = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    val hasTelephony = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    val config = app.resources.configuration
    val metrics = app.resources.displayMetrics
    val isWideScreen = metrics.widthPixels > metrics.heightPixels
    val hasBattery = runCatching {
      val intent = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
      intent?.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true) ?: true
    }.getOrDefault(true)
    val isGenericBox = !hasTelephony && config.smallestScreenWidthDp >= 600 && isWideScreen
    val isBatteryLessBox = !hasBattery && isWideScreen
    return isTvUiMode || isCarUiMode || noTouchscreen || hasLeanback || isGenericBox || isBatteryLessBox
  }

  override fun onCleared() {
    super.onCleared()
    healthScanJob?.cancel()
    discoveryScanJob?.cancel()
    discoverySearchJob?.cancel()
    sleepTimerJob?.cancel()
    tvNumberZapJob?.cancel()
    updateCheckJob?.cancel()
    updateDownloadJob?.cancel()
    multiViewManager.releaseAll()
    translationCoordinator.release()
    playerManager.release()
  }
}
