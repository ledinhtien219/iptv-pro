package com.turboiptv.app

import android.Manifest
import android.app.PictureInPictureParams
import android.app.SearchManager
import android.app.UiModeManager
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.speech.RecognizerIntent
import android.util.Rational
import android.view.KeyEvent
import android.view.OrientationEventListener
import android.view.Surface as AndroidSurface
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.turboiptv.app.ui.TurboIptvViewModel
import com.turboiptv.app.ui.discovery.IptvDiscoveryDialog
import com.turboiptv.app.ui.discovery.MatchFinderDialog
import com.turboiptv.app.ui.main.MainScreen
import com.turboiptv.app.ui.player.MultiViewScreen
import com.turboiptv.app.ui.settings.AppUpdateDialog
import com.turboiptv.app.ui.settings.SettingsScreen
import com.turboiptv.app.ui.theme.TurboBgDeep
import com.turboiptv.app.ui.theme.TurboIPTVTheme
import java.io.File

class MainActivity : ComponentActivity() {

  private val viewModel: TurboIptvViewModel by viewModels()
  private var isFullscreenActive: Boolean = false
  private var lastBackPressedMs: Long = 0L
  private var pendingInstallApkFile: File? = null

  // Tracks temporary orientation lock requested by button tap (fullscreen <-> portrait),
  // automatically releasing back to sensor when the user physically rotates to match it.
  private enum class OrientationLock { NONE, LANDSCAPE, PORTRAIT }
  private var activeOrientationLock: OrientationLock = OrientationLock.NONE
  private var orientationLockAppliedAtMs: Long = 0L
  private var orientationEventListener: OrientationEventListener? = null

  private val isNaturalLandscapeDisplay: Boolean by lazy {
    val metrics = resources.displayMetrics
    @Suppress("DEPRECATION")
    val rotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      display?.rotation ?: AndroidSurface.ROTATION_0
    } else {
      windowManager.defaultDisplay.rotation
    }
    if (rotation == AndroidSurface.ROTATION_0 || rotation == AndroidSurface.ROTATION_180) {
      metrics.widthPixels > metrics.heightPixels
    } else {
      metrics.heightPixels > metrics.widthPixels
    }
  }

  private val hasPhysicalBattery: Boolean by lazy {
    runCatching {
      val batteryIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
      batteryIntent?.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true) ?: true
    }.getOrDefault(true)
  }

  /**
   * True on Android TV, Google TV, HDMI TV Boxes (Amlogic/Rockchip/Allwinner/FPT/Mi Box/TX3/X96)
   * and CarPlay / Android Auto AI Boxes (Zestech, Vietmap, Carlinkit...) — NEVER true on regular phones!
   */
  private val isLandscapeBoxDevice: Boolean by lazy {
    val uiModeManager = getSystemService(UI_MODE_SERVICE) as? UiModeManager
    val modeType = uiModeManager?.currentModeType ?: Configuration.UI_MODE_TYPE_NORMAL
    val isTvUiMode = modeType == Configuration.UI_MODE_TYPE_TELEVISION
    val isCarUiMode = modeType == Configuration.UI_MODE_TYPE_CAR
    val noTouchscreen = !packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
    val hasLeanback = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    val hasTelephony = packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    val smallestWidthDp = resources.configuration.smallestScreenWidthDp
    val isBatteryLessLandscapeBox = !hasPhysicalBattery && isNaturalLandscapeDisplay
    val isGenericHdmiBox = !hasTelephony && smallestWidthDp >= 600 && isNaturalLandscapeDisplay
    isTvUiMode || isCarUiMode || noTouchscreen || hasLeanback || isBatteryLessLandscapeBox || isGenericHdmiBox
  }

  /**
   * Remote-first TV / TV Box (auto-enters pure fullscreen and uses TV remote double-Back to exit).
   * Car Android Boxes with touchscreen stay Landscape by default via [isLandscapeBoxDevice] while still
   * letting drivers tap to exit fullscreen into the 2-column horizontal dashboard.
   */
  private val isTvOrBoxDevice: Boolean by lazy {
    val uiModeManager = getSystemService(UI_MODE_SERVICE) as? UiModeManager
    val isTvUiMode = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    val noTouchscreen = !packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
    val hasLeanback = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    val hasTelephony = packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    val smallestWidthDp = resources.configuration.smallestScreenWidthDp
    val isBatteryLessTvBox = !hasPhysicalBattery && !hasTelephony && isNaturalLandscapeDisplay
    val isGenericHdmiBox = !hasTelephony && smallestWidthDp >= 600 && isNaturalLandscapeDisplay
    isTvUiMode || noTouchscreen || hasLeanback || isBatteryLessTvBox || isGenericHdmiBox
  }

  private fun isSystemAutoRotateEnabled(): Boolean {
    return runCatching {
      Settings.System.getInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 1
    }.getOrDefault(true)
  }

  private fun setupPhoneOrientationListener() {
    if (isLandscapeBoxDevice) return
    orientationEventListener = object : OrientationEventListener(this) {
      override fun onOrientationChanged(orientation: Int) {
        if (orientation == ORIENTATION_UNKNOWN) return
        if (activeOrientationLock == OrientationLock.NONE) return
        if (!isSystemAutoRotateEnabled()) return
        // Brief settle period after programmatic button rotation so we don't ping-pong immediately
        if (System.currentTimeMillis() - orientationLockAppliedAtMs < 900L) return

        val physicallyPortrait = orientation <= 35 || orientation >= 325 || (orientation in 145..215)
        val physicallyLandscape = (orientation in 55..125) || (orientation in 235..305)

        val matched = (activeOrientationLock == OrientationLock.LANDSCAPE && physicallyLandscape) ||
          (activeOrientationLock == OrientationLock.PORTRAIT && physicallyPortrait)
        if (matched) {
          activeOrientationLock = OrientationLock.NONE
          requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
      }
    }.also { listener ->
      if (listener.canDetectOrientation()) listener.enable()
    }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
    )
    WindowCompat.setDecorFitsSystemWindows(window, false)
    configureDisplayCutoutMode()
    // Default immediately to Landscape on Android TV, TV Box & Car Android Box from frame 1!
    if (isLandscapeBoxDevice) {
      requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }
    setupPhoneOrientationListener()
    handleIncomingIntent(intent)

    setContent {
      TurboIPTVTheme {
        val uiState by viewModel.uiState.collectAsState()
        val playbackState by viewModel.playbackState.collectAsState()
        val translationState by viewModel.translationState.collectAsState()
        val discoveryState by viewModel.discoveryState.collectAsState()
        val matchFinderState by viewModel.matchFinderState.collectAsState()
        val updateState by viewModel.updateState.collectAsState()
        val multiViewState by viewModel.multiViewState.collectAsState()
        val multiViewPlayers by viewModel.multiViewPlayers.collectAsState()
        val player by viewModel.playerManager.playerFlow.collectAsState()
        var showDiscoveryDialog by remember { mutableStateOf(false) }
        var showMatchFinderDialog by remember { mutableStateOf(false) }

        // Microphone permission launcher for live speech translation fallback (Android <= 12 or Mic mode)
        val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
          contract = ActivityResultContracts.RequestPermission(),
        ) { granted ->
          viewModel.onMicPermissionResult(granted)
        }

        // Keep Android 12+ auto-PiP synced with active playback state
        LaunchedEffect(playbackState.isPlaying, uiState.showSettings, uiState.activeChannel) {
          updateAutoPipParams(shouldAutoEnter = playbackState.isPlaying && !uiState.showSettings && uiState.activeChannel != null)
        }

        // Legacy Android <= 10 storage permission launcher for TV Box local file browser
        val legacyStoragePermissionLauncher = rememberLauncherForActivityResult(
          contract = ActivityResultContracts.RequestPermission(),
        ) { granted ->
          if (granted) {
            viewModel.notifyMessage("Đã cấp quyền đọc tệp • Hãy bấm Làm mới")
          } else {
            viewModel.notifyMessage("Chưa được cấp quyền đọc bộ nhớ")
          }
        }

        // In-app Vietnamese Voice Channel Search (works on both Phone and Android TV remote Mic!)
        val voiceSearchLauncher = rememberLauncherForActivityResult(
          contract = ActivityResultContracts.StartActivityForResult(),
        ) { result ->
          if (result.resultCode == RESULT_OK) {
            val spoken = result.data
              ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
              ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
              viewModel.playChannelByVoiceQuery(spoken, openFullscreen = uiState.isFullscreen)
            }
          }
        }

        fun launchVoiceSearch() {
          val voiceIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Nói tên kênh (VD: VTV1, HTV7, SCTV14)...")
          }
          runCatching {
            voiceSearchLauncher.launch(voiceIntent)
          }.onFailure {
            viewModel.notifyMessage("Thiết bị chưa cài dịch vụ nhận dạng giọng nói Google")
          }
        }

        // System SAF file picker (used as optional fallback when user chooses "Mở trình chọn hệ thống")
        val importM3uLauncher = rememberLauncherForActivityResult(
          contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
          if (uri != null) {
            runCatching {
              val fileName = resolveDisplayName(uri) ?: "Tệp .M3U"
              val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
              fileName to text
            }.onSuccess { (fileName, text) ->
              if (!text.isNullOrBlank()) {
                viewModel.importM3uText(text, fileName = fileName)
              } else {
                viewModel.notifyMessage("Tệp trống hoặc không đọc được")
              }
            }.onFailure {
              viewModel.notifyMessage("Không thể đọc tệp .M3U: ${it.localizedMessage}")
            }
          }
        }

        fun launchSystemFilePickerSafe() {
          runCatching {
            importM3uLauncher.launch(arrayOf("*/*"))
          }.onFailure {
            viewModel.notifyMessage("Box TV không hỗ trợ trình chọn hệ thống — hãy dùng trình duyệt thư mục tích hợp")
          }
        }

        // Export playlist as .M3U file (with automatic local Download fallback on Android TV Boxes without SAF)
        val exportM3uLauncher = rememberLauncherForActivityResult(
          contract = ActivityResultContracts.CreateDocument("audio/x-mpegurl"),
        ) { uri ->
          if (uri != null) {
            runCatching {
              contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                writer.write(viewModel.buildExportM3uContent())
              }
            }.onSuccess {
              viewModel.notifyMessage("Đã xuất danh sách kênh (.m3u)")
            }.onFailure {
              viewModel.notifyMessage("Xuất danh sách thất bại: ${it.localizedMessage}")
            }
          }
        }

        fun launchExportSafe() {
          val launched = runCatching {
            exportM3uLauncher.launch("IPTV_PRO_playlist.m3u")
          }.isSuccess
          if (!launched) {
            // Direct local write fallback for Android TV Boxes lacking DocumentsUI
            runCatching {
              val targetDir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir
              val outFile = File(targetDir, "IPTV_PRO_playlist.m3u")
              outFile.writeText(viewModel.buildExportM3uContent())
              outFile.absolutePath
            }.onSuccess { path ->
              viewModel.notifyMessage("Đã lưu danh sách tại: $path")
            }.onFailure { err ->
              viewModel.notifyMessage("Không xuất được tệp: ${err.localizedMessage}")
            }
          }
        }

        // On Android TV / TV Box, always stay in pure Fullscreen whenever channels exist and Settings/Multi-View are closed
        LaunchedEffect(isTvOrBoxDevice, uiState.showSettings, multiViewState.isActive, uiState.channels.isNotEmpty(), uiState.isFullscreen) {
          if (isTvOrBoxDevice && !uiState.showSettings && !multiViewState.isActive && uiState.channels.isNotEmpty() && !uiState.isFullscreen) {
            viewModel.setFullscreen(true)
          }
        }

        // Apply fullscreen mode & YouTube-style orientation lock ONLY on mode changes
        // (NEVER key on isLandscapeNow here, or rotating to Portrait immediately wipes the Portrait lock!)
        LaunchedEffect(
          uiState.isFullscreen,
          uiState.showSettings,
          uiState.settings.autoRotateFullscreen,
          uiState.isInPipMode,
          multiViewState.isActive,
        ) {
          if (multiViewState.isActive && !uiState.isInPipMode) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            configureDisplayCutoutMode()
            if (isLandscapeBoxDevice) {
              requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
              activeOrientationLock = OrientationLock.NONE
              requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
          } else {
            val effectiveFullscreen = uiState.isFullscreen && !uiState.showSettings && !uiState.isInPipMode
            isFullscreenActive = effectiveFullscreen
            if (!uiState.isInPipMode) {
              applyFullscreenMode(
                fullscreen = effectiveFullscreen,
                autoRotateLandscape = uiState.settings.autoRotateFullscreen,
                isSettingsOpen = uiState.showSettings,
              )
            }
          }
        }

        // Dedicated immersive bar sync for Multi-View Portrait <-> Landscape rotation (never touches orientation lock)
        val isLandscapeNow = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        LaunchedEffect(multiViewState.isActive, isLandscapeNow, uiState.isInPipMode) {
          if (multiViewState.isActive && !uiState.isInPipMode) {
            val multiViewImmersive = isLandscapeNow || isLandscapeBoxDevice
            isFullscreenActive = multiViewImmersive
            configureDisplayCutoutMode()
            if (multiViewImmersive) {
              hideSystemBarsImmersive()
              window.decorView.post {
                if (isFullscreenActive) hideSystemBarsImmersive()
              }
            } else {
              showSystemBars()
            }
          }
        }

        // Toast notifications
        LaunchedEffect(Unit) {
          viewModel.toastMessage.collect { msg ->
            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
          }
        }

        // Launch Android APK installer when OTA update download completes
        LaunchedEffect(Unit) {
          viewModel.installApkEvent.collect { apkFile ->
            installDownloadedApk(apkFile)
          }
        }

        // Hardware/Gesture Back navigation:
        // -1) Close Match Finder overlay first if open
        // 0) Close Multi-View channel picker or exit Multi-View back to 1-screen
        // 1) Close Fullscreen Drawer if open
        // 2) Close Settings if open (returning straight to Fullscreen on TV or if opened from Fullscreen)
        // 3) In Fullscreen: on TV/Box stay in Fullscreen (double-Back to exit); on Phone return to Portrait list!
        BackHandler(enabled = showMatchFinderDialog) {
          showMatchFinderDialog = false
        }
        BackHandler(enabled = !showMatchFinderDialog && multiViewState.isActive) {
          when {
            multiViewState.swapSourceSlotIndex != null -> viewModel.cancelMultiViewSwap()
            multiViewState.pickingForSlotIndex != null -> viewModel.closeMultiViewChannelPicker()
            else -> {
              if (!isTvOrBoxDevice && resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
                viewModel.setFullscreen(false)
              }
              viewModel.exitMultiView()
            }
          }
        }
        BackHandler(enabled = !multiViewState.isActive && uiState.isFullscreenDrawerOpen) {
          viewModel.setFullscreenDrawerOpen(false)
        }
        BackHandler(enabled = !multiViewState.isActive && uiState.showSettings) {
          viewModel.closeSettings(forceFullscreenOnTv = isTvOrBoxDevice)
        }
        BackHandler(enabled = !multiViewState.isActive && uiState.isFullscreen && !uiState.isFullscreenDrawerOpen && !uiState.showSettings) {
          if (isTvOrBoxDevice) {
            val now = System.currentTimeMillis()
            if (now - lastBackPressedMs < 2000L) {
              finish()
            } else {
              lastBackPressedMs = now
              viewModel.notifyMessage("Nhấn Back lần nữa để thoát • Bấm OK để chọn kênh / Cài đặt")
            }
          } else {
            viewModel.setFullscreen(false)
          }
        }

        Surface(
          modifier = Modifier.fillMaxSize(),
          color = TurboBgDeep,
        ) {
          @OptIn(ExperimentalComposeUiApi::class)
          Box(modifier = Modifier.fillMaxSize()) {
          val activeScreenKey = when {
            multiViewState.isActive && !uiState.isInPipMode -> "multiview"
            uiState.showSettings && !uiState.isInPipMode -> "settings"
            else -> "main"
          }
          Box(
            modifier = Modifier
              .fillMaxSize()
              .focusProperties { canFocus = !showMatchFinderDialog },
          ) {
          AnimatedContent(
            targetState = activeScreenKey,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "main_settings_multiview_nav",
          ) { screenKey ->
            when (screenKey) {
              "multiview" -> {
                MultiViewScreen(
                  multiViewState = multiViewState,
                  players = multiViewPlayers,
                  allChannels = uiState.scopedChannels.ifEmpty { uiState.channels },
                  categories = uiState.categories,
                  fitMode = uiState.settings.multiViewFitMode,
                  isTvOrBox = isTvOrBoxDevice,
                  onSelectLayout = viewModel::setMultiViewLayout,
                  onSelectAudioSlot = viewModel::selectMultiViewAudioSlot,
                  onToggleMuteAll = viewModel::toggleMultiViewMuteAll,
                  onCycleFitMode = viewModel::cycleMultiViewFitMode,
                  onOpenChannelPicker = viewModel::openMultiViewChannelPicker,
                  onCloseChannelPicker = viewModel::closeMultiViewChannelPicker,
                  onPickChannelForSlot = viewModel::pickMultiViewSlotChannel,
                  onSwapSlotAction = viewModel::handleMultiViewSwapAction,
                  onCancelSwap = viewModel::cancelMultiViewSwap,
                  onPromoteSlotToFullscreen = viewModel::promoteMultiViewSlotToFullscreen,
                  onRetrySlot = viewModel::retryMultiViewSlot,
                  onExitMultiView = {
                    if (!isTvOrBoxDevice && resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
                      viewModel.setFullscreen(false)
                    }
                    viewModel.exitMultiView()
                  },
                )
              }

              "settings" -> {
              SettingsScreen(
                settings = uiState.settings,
                playlists = uiState.playlists,
                channelCount = uiState.channels.size,
                deadChannelCount = uiState.deadChannelCount,
                healthScan = uiState.healthScan,
                sleepTimerRemainingSec = uiState.sleepTimerRemainingSec,
                epgProgramCount = uiState.epgProgramCount,
                isLoadingEpg = uiState.isLoadingEpg,
                isImporting = uiState.isImporting,
                refreshingPlaylistId = uiState.refreshingPlaylistId,
                translationState = translationState,
                updateState = updateState,
                onClose = { viewModel.closeSettings(forceFullscreenOnTv = isTvOrBoxDevice) },
                onOpenDiscovery = { showDiscoveryDialog = true },
                onAddUrlSubmit = viewModel::addChannelOrM3uUrl,
                onImportLocalFilePath = viewModel::importFromLocalFilePath,
                onPasteM3uText = { content, name, replace ->
                  viewModel.importM3uText(content, fileName = name, replaceList = replace)
                },
                onOpenSystemFilePicker = ::launchSystemFilePickerSafe,
                onRequestLegacyStoragePermission = {
                  legacyStoragePermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                },
                onExportPlaylistClick = ::launchExportSafe,
                onRestoreBundledDefault = { viewModel.restoreBundledDefaultPlaylist(replaceList = false) },
                onRefreshPlaylist = viewModel::refreshPlaylistSource,
                onDeletePlaylist = viewModel::deletePlaylistSource,
                onStartHealthScan = viewModel::startHealthScan,
                onStopHealthScan = viewModel::stopHealthScan,
                onRemoveDeadChannels = viewModel::removeDeadChannels,
                onClearPlaylist = viewModel::clearAllChannels,
                onSelectTurboMode = viewModel::updateTurboMode,
                onToggleHardwareDecoding = viewModel::updateHardwareDecoding,
                onToggleAutoReconnect = viewModel::updateAutoReconnect,
                onToggleSmartBranching = viewModel::updateSmartBranching,
                onToggleHideDeadChannels = viewModel::updateHideDeadChannels,
                onSelectAbrLimit = viewModel::updateAbrLimit,
                onSelectAspectRatio = viewModel::updateAspectRatio,
                onSetSleepTimerMinutes = viewModel::setSleepTimerMinutes,
                onToggleShowHud = viewModel::updateShowHud,
                onToggleAutoRotateFullscreen = viewModel::updateAutoRotateFullscreen,
                onSaveEpgUrl = { url -> viewModel.loadEpgFromUrl(url, silent = false) },
                onUpdateTranslationSettings = viewModel::updateTranslationSettings,
                onRequestMicPermission = {
                  recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onTestTranslation = viewModel::testLiveTranslation,
                onToggleAutoCheckUpdates = viewModel::updateAutoCheckUpdates,
                onCheckAppUpdate = viewModel::openOrCheckUpdate,
              )
              }

              else -> {
                MainScreen(
                  uiState = uiState,
                  playbackState = playbackState,
                  translationState = translationState,
                  player = player,
                  onSelectChannel = { ch -> viewModel.selectChannel(ch) },
                  onPrevChannel = viewModel::zapPreviousChannel,
                  onNextChannel = viewModel::zapNextChannel,
                  onToggleFavorite = viewModel::toggleFavorite,
                  onUpdateChannelDetails = viewModel::updateChannelDetails,
                  onDeleteChannel = viewModel::deleteChannel,
                  onSelectCategory = viewModel::selectCategory,
                  onSelectPlaylistFilter = viewModel::selectPlaylistFilter,
                  onSearchQueryChange = viewModel::updateSearchQuery,
                  onVoiceSearchClick = ::launchVoiceSearch,
                  onOpenSettings = viewModel::openSettings,
                  onOpenDiscovery = { showDiscoveryDialog = true },
                  onOpenMatchFinder = { showMatchFinderDialog = true },
                  onOpenMultiView = { viewModel.openMultiView() },
                  onStopHealthScan = viewModel::stopHealthScan,
                  onDrawerOpenChange = viewModel::setFullscreenDrawerOpen,
                  onTogglePlayPause = viewModel.playerManager::togglePlayPause,
                  onStop = viewModel.playerManager::stopPlayback,
                  onRetry = viewModel.playerManager::retryCurrentChannel,
                  onCancelReconnect = viewModel.playerManager::cancelReconnect,
                  onSeekFraction = viewModel.playerManager::seekToFraction,
                  onSelectQuality = viewModel::selectQuality,
                  onSelectAudioTrack = viewModel::selectAudioTrack,
                  onSelectSubtitleTrack = viewModel::selectSubtitleTrack,
                  onToggleMute = viewModel.playerManager::toggleMute,
                  onSetMuted = viewModel.playerManager::setMuted,
                  onToggleFullscreen = {
                    if (isTvOrBoxDevice && uiState.isFullscreen) {
                      viewModel.setFullscreenDrawerOpen(true)
                    } else {
                      viewModel.toggleFullscreen()
                    }
                  },
                  onEnterPip = ::enterPipModeIfSupported,
                  onCycleAspectRatio = viewModel::cycleAspectRatio,
                  onSetSleepTimerMinutes = viewModel::setSleepTimerMinutes,
                  onUpdateTranslationSettings = viewModel::updateTranslationSettings,
                  onRequestMicPermission = {
                    recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                  },
                  onTestTranslation = viewModel::testLiveTranslation,
                )
              }
            }
          }
          }

          if (showDiscoveryDialog) {
            val existingUrls = remember(uiState.channels) {
              uiState.channels.map { it.streamUrl }.toSet()
            }
            IptvDiscoveryDialog(
              state = discoveryState,
              existingUrls = existingUrls,
              onImportPreset = viewModel::importDiscoveryPreset,
              onOpenPreview = viewModel::openDiscoveryPreview,
              onClosePreview = viewModel::closeDiscoveryPreview,
              onSearchQueryChange = viewModel::updateDiscoverySearchQuery,
              onTriggerSearch = viewModel::searchGlobalIptv,
              onScanDisplayedLive = { viewModel.scanDiscoveryDisplayedLive(limit = 40) },
              onStopScan = viewModel::stopDiscoveryScan,
              onAddSingleChannel = { ch, playNow ->
                viewModel.addSingleDiscoveredChannel(ch, playImmediately = playNow)
                if (playNow) showDiscoveryDialog = false
              },
              onAddAllDisplayed = viewModel::addAllDiscoveredChannels,
              onDismiss = { showDiscoveryDialog = false },
            )
          }

          if (showMatchFinderDialog && !uiState.isInPipMode) {
            MatchFinderDialog(
              state = matchFinderState,
              epgProgramCount = uiState.epgProgramCount,
              isLoadingEpg = uiState.isLoadingEpg,
              onSearchTeam = viewModel::searchFootballMatch,
              onSelectFixtureIndex = viewModel::selectMatchFinderFixture,
              onPlayChannel = { ch ->
                showMatchFinderDialog = false
                viewModel.selectChannel(ch)
                viewModel.setFullscreen(true)
              },
              onOpenMultiViewScan = { candidates ->
                showMatchFinderDialog = false
                viewModel.openMultiViewWithChannels(candidates)
              },
              onLoadEpgPreset = viewModel::loadFreeEpgPreset,
              onDismiss = { showMatchFinderDialog = false },
            )
          }

          if (updateState.showUpdateDialog && updateState.availableRelease != null && !uiState.isInPipMode) {
            AppUpdateDialog(
              state = updateState,
              onDownloadAndInstall = viewModel::startUpdateDownload,
              onInstallDownloaded = viewModel::triggerInstallDownloadedApk,
              onCancelDownload = viewModel::cancelUpdateDownload,
              onOpenReleasePage = { url -> openUrlInBrowser(url) },
              onSkipVersion = viewModel::skipCurrentUpdateVersion,
              onDismiss = viewModel::dismissUpdateDialog,
            )
          }
          }
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleIncomingIntent(intent)
  }

  private fun handleIncomingIntent(intent: Intent?) {
    if (intent == null) return
    val action = intent.action
    val query = when (action) {
      MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH,
      Intent.ACTION_SEARCH,
      -> intent.getStringExtra(SearchManager.QUERY)

      Intent.ACTION_VIEW -> {
        val data = intent.data
        if (data?.scheme.equals("turboiptv", ignoreCase = true)) {
          data?.getQueryParameter("channel") ?: data?.getQueryParameter("q") ?: data?.lastPathSegment
        } else {
          null
        }
      }

      else -> null
    }

    if (!query.isNullOrBlank()) {
      viewModel.playChannelByVoiceQuery(query, openFullscreen = true)
    }
  }

  // Crisp 1-Press Android TV / TV Box Remote Control Support
  override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
    val mvState = viewModel.multiViewState.value
    if (mvState.isActive) {
      val isFirstPress = (event?.repeatCount ?: 0) == 0
      if (mvState.pickingForSlotIndex == null && isFirstPress) {
        val slotNumber = when (keyCode) {
          KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_NUMPAD_1 -> 1
          KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_NUMPAD_2 -> 2
          KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_NUMPAD_3 -> 3
          KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_NUMPAD_4 -> 4
          else -> -1
        }
        if (slotNumber in 1..mvState.layout.slotCount) {
          viewModel.selectMultiViewAudioSlotByNumber(slotNumber)
          return true
        }
        when (keyCode) {
          KeyEvent.KEYCODE_VOLUME_MUTE,
          KeyEvent.KEYCODE_M -> {
            viewModel.toggleMultiViewMuteAll()
            return true
          }
          KeyEvent.KEYCODE_MENU,
          KeyEvent.KEYCODE_INFO,
          KeyEvent.KEYCODE_GUIDE -> {
            viewModel.wakeMultiViewControls()
            return true
          }
          KeyEvent.KEYCODE_DPAD_UP,
          KeyEvent.KEYCODE_DPAD_DOWN,
          KeyEvent.KEYCODE_DPAD_LEFT,
          KeyEvent.KEYCODE_DPAD_RIGHT -> {
            viewModel.wakeMultiViewControls()
          }
        }
      }
      return super.onKeyDown(keyCode, event)
    }
    val state = viewModel.uiState.value
    val isFirstPress = (event?.repeatCount ?: 0) == 0

    // Number keys 0-9 for classic TV channel-number zapping (when not inside Settings)
    if (!state.showSettings && !state.isInPipMode) {
      val digit = when (keyCode) {
        KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_NUMPAD_0 -> 0
        KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_NUMPAD_1 -> 1
        KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_NUMPAD_2 -> 2
        KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_NUMPAD_3 -> 3
        KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_NUMPAD_4 -> 4
        KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_NUMPAD_5 -> 5
        KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_NUMPAD_6 -> 6
        KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_NUMPAD_7 -> 7
        KeyEvent.KEYCODE_8, KeyEvent.KEYCODE_NUMPAD_8 -> 8
        KeyEvent.KEYCODE_9, KeyEvent.KEYCODE_NUMPAD_9 -> 9
        else -> -1
      }
      if (digit in 0..9 && (state.isFullscreen || state.searchQuery.isEmpty())) {
        viewModel.onTvNumberDigit(digit)
        return true
      }
    }

    when (keyCode) {
      KeyEvent.KEYCODE_CHANNEL_UP,
      KeyEvent.KEYCODE_PAGE_UP,
      -> {
        viewModel.zapNextChannel()
        return true
      }

      KeyEvent.KEYCODE_CHANNEL_DOWN,
      KeyEvent.KEYCODE_PAGE_DOWN,
      -> {
        viewModel.zapPreviousChannel()
        return true
      }

      KeyEvent.KEYCODE_DPAD_UP -> {
        if (state.isFullscreen && !state.isFullscreenDrawerOpen && !state.showSettings) {
          viewModel.zapNextChannel()
          return true
        }
      }

      KeyEvent.KEYCODE_DPAD_DOWN -> {
        if (state.isFullscreen && !state.isFullscreenDrawerOpen && !state.showSettings) {
          viewModel.zapPreviousChannel()
          return true
        }
      }

      KeyEvent.KEYCODE_DPAD_CENTER,
      KeyEvent.KEYCODE_ENTER,
      KeyEvent.KEYCODE_NUMPAD_ENTER,
      KeyEvent.KEYCODE_DPAD_LEFT,
      -> {
        if (isFirstPress && state.isFullscreen && !state.isFullscreenDrawerOpen && !state.showSettings) {
          viewModel.setFullscreenDrawerOpen(true)
          return true
        }
      }

      KeyEvent.KEYCODE_MENU,
      KeyEvent.KEYCODE_SETTINGS,
      -> {
        if (isFirstPress && !state.showSettings) {
          viewModel.openSettings()
          return true
        }
      }

      KeyEvent.KEYCODE_INFO -> {
        if (isFirstPress && state.isFullscreen) {
          viewModel.toggleFullscreenDrawer()
          return true
        }
      }

      KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
        if (isFirstPress) viewModel.playerManager.togglePlayPause()
        return true
      }

      KeyEvent.KEYCODE_MEDIA_STOP -> {
        if (isFirstPress) viewModel.playerManager.stopPlayback()
        return true
      }
    }
    return super.onKeyDown(keyCode, event)
  }

  override fun onUserLeaveHint() {
    super.onUserLeaveHint()
    if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S) {
      val state = viewModel.uiState.value
      if (viewModel.playbackState.value.isPlaying && !state.showSettings && state.activeChannel != null) {
        enterPipModeIfSupported()
      }
    }
  }

  override fun onPictureInPictureModeChanged(
    isInPictureInPictureMode: Boolean,
    newConfig: Configuration,
  ) {
    super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
    viewModel.setPipMode(isInPictureInPictureMode)
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (hasFocus && isFullscreenActive) {
      hideSystemBarsImmersive()
    }
  }

  override fun onResume() {
    super.onResume()
    viewModel.multiViewManager.resumeFromLifecycle()
    if (isFullscreenActive) {
      window.decorView.post {
        if (isFullscreenActive) hideSystemBarsImmersive()
      }
    }
    val pendingApk = pendingInstallApkFile
    if (pendingApk != null && pendingApk.exists() && viewModel.appUpdateManager.canRequestPackageInstalls()) {
      pendingInstallApkFile = null
      launchApkInstallerIntent(pendingApk)
    }
  }

  private fun installDownloadedApk(apkFile: File) {
    if (!apkFile.exists()) {
      viewModel.notifyMessage("Không tìm thấy tệp APK đã tải")
      return
    }
    if (!viewModel.appUpdateManager.canRequestPackageInstalls()) {
      pendingInstallApkFile = apkFile
      viewModel.notifyMessage("Hãy bật 'Cho phép cài ứng dụng từ nguồn này' rồi quay lại")
      runCatching {
        startActivity(viewModel.appUpdateManager.buildInstallPermissionSettingsIntent())
      }.onFailure {
        // Some Android TV boxes don't ship the unknown-sources settings screen; try direct install anyway
        pendingInstallApkFile = null
        launchApkInstallerIntent(apkFile)
      }
      return
    }
    launchApkInstallerIntent(apkFile)
  }

  private fun launchApkInstallerIntent(apkFile: File) {
    runCatching {
      startActivity(viewModel.appUpdateManager.buildInstallApkIntent(apkFile))
    }.onFailure { err ->
      viewModel.notifyMessage("Không mở được trình cài đặt APK: ${err.localizedMessage}")
    }
  }

  private fun openUrlInBrowser(url: String) {
    runCatching {
      val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      startActivity(intent)
    }.onFailure {
      viewModel.notifyMessage("Không mở được trình duyệt cho: $url")
    }
  }

  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)

    // Smooth YouTube-style physical rotation sync on Phones (Portrait <-> Landscape Fullscreen)
    val state = viewModel.uiState.value
    val isPhoneDevice = !isLandscapeBoxDevice && newConfig.smallestScreenWidthDp < 600
    var targetFullscreen = state.isFullscreen
    if (isPhoneDevice) {
      if (!viewModel.multiViewState.value.isActive && !state.showSettings && !state.isInPipMode && state.settings.autoRotateFullscreen) {
        when (newConfig.orientation) {
          Configuration.ORIENTATION_LANDSCAPE -> {
            if (!state.isFullscreen && activeOrientationLock != OrientationLock.PORTRAIT) {
              targetFullscreen = true
              viewModel.setFullscreen(true)
            }
          }
          Configuration.ORIENTATION_PORTRAIT -> {
            if (state.isFullscreen && activeOrientationLock != OrientationLock.LANDSCAPE) {
              targetFullscreen = false
              viewModel.setFullscreen(false)
            }
          }
        }
      }
    }

    if (viewModel.multiViewState.value.isActive && !state.isInPipMode) {
      isFullscreenActive = (newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE) || isTvOrBoxDevice
    } else if (!state.showSettings && !state.isInPipMode) {
      isFullscreenActive = targetFullscreen
    }

    configureDisplayCutoutMode()
    if (isFullscreenActive) {
      hideSystemBarsImmersive()
      window.decorView.post {
        if (isFullscreenActive) hideSystemBarsImmersive()
      }
    } else {
      showSystemBars()
    }
    window.decorView.requestApplyInsets()
  }

  override fun onDestroy() {
    orientationEventListener?.disable()
    orientationEventListener = null
    super.onDestroy()
  }

  override fun onStop() {
    super.onStop()
    val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
    if (!inPip) {
      viewModel.playerManager.pauseForLifecycle()
      viewModel.multiViewManager.pauseForLifecycle()
    }
  }

  private fun enterPipModeIfSupported() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
      viewModel.notifyMessage("Thiết bị không hỗ trợ Picture-in-Picture")
      return
    }
    runCatching {
      val params = PictureInPictureParams.Builder()
        .setAspectRatio(Rational(16, 9))
        .build()
      enterPictureInPictureMode(params)
    }.onFailure {
      viewModel.notifyMessage("Không thể bật chế độ PiP trên thiết bị này")
    }
  }

  private fun updateAutoPipParams(shouldAutoEnter: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      runCatching {
        val params = PictureInPictureParams.Builder()
          .setAspectRatio(Rational(16, 9))
          .setAutoEnterEnabled(shouldAutoEnter)
          .build()
        setPictureInPictureParams(params)
      }
    }
  }

  private fun resolveDisplayName(uri: Uri): String? {
    return runCatching {
      contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
      }
    }.getOrNull()
  }

  private fun configureDisplayCutoutMode() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      window.attributes = window.attributes.apply {
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
      }
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      window.attributes = window.attributes.apply {
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
      }
    }
  }

  private fun applyFullscreenMode(
    fullscreen: Boolean,
    autoRotateLandscape: Boolean,
    isSettingsOpen: Boolean = false,
  ) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    configureDisplayCutoutMode()

    val isPhoneDevice = !isLandscapeBoxDevice && resources.configuration.smallestScreenWidthDp < 600
    val currentOrientation = resources.configuration.orientation

    if (isLandscapeBoxDevice) {
      requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    if (fullscreen) {
      window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      hideSystemBarsImmersive()
      window.decorView.post {
        if (isFullscreenActive) hideSystemBarsImmersive()
      }
      if (autoRotateLandscape && isPhoneDevice) {
        if (currentOrientation != Configuration.ORIENTATION_LANDSCAPE) {
          // User tapped Fullscreen while in Portrait: smoothly rotate to Landscape
          // (OrientationEventListener will unlock back to sensor once device is physically rotated)
          activeOrientationLock = OrientationLock.LANDSCAPE
          orientationLockAppliedAtMs = System.currentTimeMillis()
          requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else if (activeOrientationLock != OrientationLock.LANDSCAPE) {
          // Already physically in Landscape: stay unlocked so rotating back to Portrait exits fullscreen cleanly
          activeOrientationLock = OrientationLock.NONE
          requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
      }
    } else {
      window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      showSystemBars()
      if (isPhoneDevice) {
        if (!isSettingsOpen && currentOrientation == Configuration.ORIENTATION_LANDSCAPE) {
          // User tapped Back / Exit Fullscreen while in Landscape: ALWAYS cleanly return phone to Portrait
          // and hold Portrait until the user physically turns upright (OrientationEventListener) or taps Fullscreen!
          activeOrientationLock = OrientationLock.PORTRAIT
          orientationLockAppliedAtMs = System.currentTimeMillis()
          requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else if (activeOrientationLock != OrientationLock.PORTRAIT) {
          activeOrientationLock = OrientationLock.NONE
          requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
      }
    }
  }

  @Suppress("DEPRECATION")
  private fun hideSystemBarsImmersive() {
    val controller = WindowInsetsControllerCompat(window, window.decorView)
    controller.systemBarsBehavior =
      WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller.hide(WindowInsetsCompat.Type.systemBars())

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
      window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
      window.decorView.systemUiVisibility = (
        android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
          or android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
          or android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
          or android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
          or android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
          or android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
        )
    }
  }

  @Suppress("DEPRECATION")
  private fun showSystemBars() {
    val controller = WindowInsetsControllerCompat(window, window.decorView)
    controller.show(WindowInsetsCompat.Type.systemBars())
    controller.isAppearanceLightStatusBars = false
    controller.isAppearanceLightNavigationBars = false

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
      window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
      window.decorView.systemUiVisibility = android.view.View.SYSTEM_UI_FLAG_VISIBLE
    }
  }
}
