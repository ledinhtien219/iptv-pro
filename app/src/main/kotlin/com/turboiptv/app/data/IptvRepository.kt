package com.turboiptv.app.data

import android.content.Context
import com.turboiptv.app.model.Channel
import com.turboiptv.app.model.EpgProgram
import com.turboiptv.app.model.PlayerSettings
import com.turboiptv.app.model.PlaylistSource
import com.turboiptv.app.model.SourceLanguage
import com.turboiptv.app.model.TargetLanguage
import com.turboiptv.app.model.TranslationSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed interface ImportUrlResult {
  data class ImportedPlaylist(
    val source: PlaylistSource,
    val channels: List<Channel>,
  ) : ImportUrlResult

  data class AddedSingleChannel(val channel: Channel) : ImportUrlResult
  data class Error(val message: String) : ImportUrlResult
}

class IptvRepository(context: Context) {
  private val appContext = context.applicationContext
  private val channelsFile = File(appContext.filesDir, "turbo_channels.json")
  private val playlistsFile = File(appContext.filesDir, "turbo_playlists.json")
  private val settingsFile = File(appContext.filesDir, "turbo_settings.json")
  private val quickBootChannelFile = File(appContext.filesDir, "turbo_quick_channel.json")

  private val json = Json {
    ignoreUnknownKeys = true
    prettyPrint = false
    encodeDefaults = true
  }

  val okHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(12, TimeUnit.SECONDS)
      .readTimeout(18, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .build()
  }

  val healthChecker: ChannelHealthChecker by lazy { ChannelHealthChecker(okHttpClient) }

  /**
   * Ultra-fast (~1ms) single-channel boot cache so Android TV starts playing video
   * immediately without waiting to parse all 416 channels from disk.
   */
  suspend fun loadQuickBootChannel(): Channel? = withContext(Dispatchers.IO) {
    runCatching {
      if (quickBootChannelFile.exists()) {
        json.decodeFromString<Channel>(quickBootChannelFile.readText())
      } else {
        null
      }
    }.getOrNull()
  }

  suspend fun saveQuickBootChannel(channel: Channel) = withContext(Dispatchers.IO) {
    runCatching {
      quickBootChannelFile.writeText(json.encodeToString(channel))
    }
  }

  suspend fun loadChannels(): List<Channel> = withContext(Dispatchers.IO) {
    if (channelsFile.exists()) {
      runCatching {
        val raw = channelsFile.readText()
        val parsed = json.decodeFromString<List<Channel>>(raw)
        val cleaned = parsed.filterNot { it.id in LEGACY_DEMO_CHANNEL_IDS }
        if (cleaned.size != parsed.size) {
          saveChannels(cleaned)
        }
        return@withContext cleaned
      }
    }
    // First-time install: automatically load full pre-bundled 417-channel package (VN + International Sports)
    val (defaultPlaylists, defaultChannels) = loadBundledDefaultBundle(smartBranching = true)
    if (defaultChannels.isNotEmpty()) {
      saveChannels(defaultChannels)
      savePlaylists(defaultPlaylists)
    }
    defaultChannels
  }

  suspend fun loadBundledDefaultBundle(
    smartBranching: Boolean = true,
  ): Pair<List<PlaylistSource>, List<Channel>> = withContext(Dispatchers.IO) {
    val bundled = runCatching {
      val chRaw = appContext.assets.open(BUNDLED_DEFAULT_CHANNELS_ASSET).bufferedReader().use { it.readText() }
      val plRaw = appContext.assets.open(BUNDLED_DEFAULT_PLAYLISTS_ASSET).bufferedReader().use { it.readText() }
      var channels = json.decodeFromString<List<Channel>>(chRaw)
      val playlists = json.decodeFromString<List<PlaylistSource>>(plRaw)
      if (smartBranching) {
        channels = M3uParser.applyBroadcasterSplitting(channels, enabled = true)
      }
      if (channels.isNotEmpty()) playlists to channels else null
    }.getOrNull()

    if (bundled != null) {
      return@withContext bundled
    }

    val (fallbackSource, fallbackChannels) = loadBundledDefaultPlaylist(smartBranching = smartBranching)
    listOf(fallbackSource) to fallbackChannels
  }

  suspend fun loadBundledDefaultPlaylist(
    smartBranching: Boolean = true,
  ): Pair<PlaylistSource, List<Channel>> = withContext(Dispatchers.IO) {
    val content = runCatching {
      appContext.assets.open(BUNDLED_DEFAULT_ASSET).bufferedReader().use { it.readText() }
    }.getOrDefault("")
    val parsed = M3uParser.parseWithMetadata(
      content = content,
      playlistId = BUNDLED_DEFAULT_PLAYLIST_ID,
      smartBranching = smartBranching,
    )
    val source = PlaylistSource(
      id = BUNDLED_DEFAULT_PLAYLIST_ID,
      name = "VIE Tổng hợp (Mặc định)",
      url = null,
      epgUrl = parsed.epgUrl,
      channelCount = parsed.channels.size,
      updatedAt = System.currentTimeMillis(),
    )
    source to parsed.channels
  }

  suspend fun readLocalFileText(filePath: String): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
    runCatching {
      val file = File(filePath.trim())
      require(file.exists() && file.isFile) { "Không tìm thấy tệp: ${file.absolutePath}" }
      require(file.canRead()) { "Chưa có quyền đọc tệp này. Hãy cấp quyền truy cập tệp trên Box." }
      file.name to file.readText()
    }
  }

  suspend fun saveChannels(channels: List<Channel>) = withContext(Dispatchers.IO) {
    runCatching {
      channelsFile.writeText(json.encodeToString(channels))
    }
  }

  suspend fun loadPlaylists(): List<PlaylistSource> = withContext(Dispatchers.IO) {
    runCatching {
      if (playlistsFile.exists()) {
        return@withContext json.decodeFromString<List<PlaylistSource>>(playlistsFile.readText())
      }
    }
    emptyList()
  }

  suspend fun savePlaylists(playlists: List<PlaylistSource>) = withContext(Dispatchers.IO) {
    runCatching {
      playlistsFile.writeText(json.encodeToString(playlists))
    }
  }

  suspend fun clearChannels() = withContext(Dispatchers.IO) {
    runCatching {
      channelsFile.writeText("[]")
      playlistsFile.writeText("[]")
    }
  }

  suspend fun loadSettings(): PlayerSettings = withContext(Dispatchers.IO) {
    runCatching {
      if (settingsFile.exists()) {
        val loaded = json.decodeFromString<PlayerSettings>(settingsFile.readText())
        if (!loaded.translation.autoDirectionMigrated) {
          val migrated = loaded.copy(
            translation = loaded.translation.copy(
              sourceLanguage = SourceLanguage.AUTO,
              targetLanguage = TargetLanguage.AUTO,
              speechRate = loaded.translation.speechRate.coerceAtLeast(1.2f),
              autoDirectionMigrated = true,
            ),
          )
          saveSettings(migrated)
          return@withContext migrated
        }
        return@withContext loaded
      }
    }
    PlayerSettings(
      bundledCatalogVersion = CURRENT_BUNDLED_CATALOG_VERSION,
      translation = TranslationSettings(autoDirectionMigrated = true),
    )
  }

  suspend fun saveSettings(settings: PlayerSettings) = withContext(Dispatchers.IO) {
    runCatching {
      settingsFile.writeText(json.encodeToString(settings))
    }
  }

  suspend fun importFromUrl(
    rawUrl: String,
    customName: String,
    group: String,
    customUserAgent: String = "",
    customReferer: String = "",
    smartBranching: Boolean = true,
    existingSourceId: String? = null,
  ): ImportUrlResult = withContext(Dispatchers.IO) {
    val url = rawUrl.trim()
    if (!M3uParser.isStreamUrl(url)) {
      return@withContext ImportUrlResult.Error("Đường dẫn không hợp lệ. Vui lòng nhập link http:// hoặc https://")
    }

    val lowerUrl = url.lowercase().substringBefore('?')
    val looksLikePlaylist = lowerUrl.endsWith(".m3u") ||
      lowerUrl.endsWith(".txt") ||
      lowerUrl.contains("playlist") ||
      lowerUrl.contains("get.php")
    val looksLikeDirectMedia = lowerUrl.endsWith(".mp4") ||
      lowerUrl.endsWith(".mpd") ||
      lowerUrl.endsWith(".ts") ||
      lowerUrl.endsWith(".mkv")

    val ua = customUserAgent.trim().ifBlank { DEFAULT_USER_AGENT }
    val ref = customReferer.trim().takeIf { it.isNotBlank() }

    if (!looksLikeDirectMedia && (looksLikePlaylist || (lowerUrl.endsWith(".m3u8") && customName.isBlank()) || existingSourceId != null)) {
      try {
        val request = Request.Builder()
          .url(url)
          .header("User-Agent", ua)
          .apply { if (ref != null) header("Referer", ref) }
          .build()
        okHttpClient.newCall(request).execute().use { response ->
          if (response.isSuccessful) {
            val body = response.body?.string().orEmpty()
            val isHlsManifest = M3uParser.isHlsMediaPlaylist(body)
            if (!isHlsManifest && body.contains("#EXTINF", ignoreCase = true)) {
              val sourceId = existingSourceId ?: UUID.randomUUID().toString()
              val parsed = M3uParser.parseWithMetadata(
                content = body,
                fallbackName = customName.takeIf { it.isNotBlank() },
                playlistId = sourceId,
                smartBranching = smartBranching,
              )
              if (parsed.channels.isNotEmpty()) {
                val appliedChannels = parsed.channels.map { ch ->
                  ch.copy(
                    userAgent = ch.userAgent ?: customUserAgent.trim().takeIf { it.isNotBlank() },
                    referer = ch.referer ?: ref,
                  )
                }
                val sourceTitle = customName.trim().ifBlank { guessPlaylistName(url) }
                val source = PlaylistSource(
                  id = sourceId,
                  name = sourceTitle,
                  url = url,
                  epgUrl = parsed.epgUrl,
                  channelCount = appliedChannels.size,
                  updatedAt = System.currentTimeMillis(),
                )
                return@withContext ImportUrlResult.ImportedPlaylist(source, appliedChannels)
              }
            }
          } else if (existingSourceId != null) {
            return@withContext ImportUrlResult.Error("Không tải được nguồn M3U (HTTP ${response.code})")
          }
        }
      } catch (e: Exception) {
        if (existingSourceId != null) {
          return@withContext ImportUrlResult.Error("Lỗi làm mới M3U: ${e.localizedMessage ?: "Không kết nối được"}")
        }
      }
    }

    val name = customName.trim().ifBlank {
      url.substringBefore('?').substringAfterLast('/').substringBeforeLast('.')
        .replace('_', ' ').replace('-', ' ')
        .takeIf { it.length in 2..36 && !it.equals("index", true) && !it.equals("master", true) }
        ?: "Kênh IPTV Mới"
    }
    val res = M3uParser.inferResolution(name)
    val resolvedGroup = group.ifBlank { M3uParser.inferGroup(name, null, smartBranching) }
    val channel = Channel(
      id = UUID.randomUUID().toString(),
      name = name,
      streamUrl = url,
      group = resolvedGroup,
      headerSubtitle = "$resolvedGroup • Trực tiếp",
      resolutionBadge = res,
      isLive = resolvedGroup != "Phim",
      logoCode = M3uParser.makeLogoCode(name),
      userAgent = customUserAgent.trim().takeIf { it.isNotBlank() },
      referer = ref,
      playlistId = "manual",
    )
    ImportUrlResult.AddedSingleChannel(channel)
  }

  suspend fun fetchEpg(epgUrl: String): Result<Map<String, List<EpgProgram>>> = withContext(Dispatchers.IO) {
    runCatching {
      val trimmed = epgUrl.trim()
      require(trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
        "URL EPG không hợp lệ"
      }
      val req = Request.Builder()
        .url(trimmed)
        .header("User-Agent", DEFAULT_USER_AGENT)
        .build()
      okHttpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) {
          error("Lỗi tải EPG (HTTP ${resp.code})")
        }
        val stream = resp.body?.byteStream() ?: error("EPG trả về dữ liệu trống")
        XmltvEpgParser.parse(stream)
      }
    }
  }

  private fun guessPlaylistName(url: String): String {
    val file = url.substringBefore('?').substringAfterLast('/').substringBeforeLast('.')
    return when {
      file.isBlank() || file.equals("playlist", true) || file.equals("index", true) ->
        url.substringAfter("://").substringBefore('/')
      else -> file.uppercase()
    }
  }

  companion object {
    const val DEFAULT_USER_AGENT = "TurboIPTV/2.0 (Linux; Android 15) Media3/ExoPlayer"
    const val BUNDLED_DEFAULT_ASSET = "default_iptv.m3u"
    const val BUNDLED_DEFAULT_CHANNELS_ASSET = "default_channels.json"
    const val BUNDLED_DEFAULT_PLAYLISTS_ASSET = "default_playlists.json"
    const val BUNDLED_DEFAULT_PLAYLIST_ID = "bundled-vie-default"
    const val BUNDLED_FOOTBALL_PLAYLIST_ID = "bundled-football-live"
    const val CURRENT_BUNDLED_CATALOG_VERSION = 3

    val LEGACY_BUNDLED_PLAYLIST_IDS = setOf(
      BUNDLED_DEFAULT_PLAYLIST_ID,
      BUNDLED_FOOTBALL_PLAYLIST_ID,
      "c08dc262-cb5f-4e19-a788-e550f6ef254d",
    )

    private val LEGACY_DEMO_CHANNEL_IDS = setOf(
      "vtv3-hd",
      "vtv5-hd",
      "ksport1-hd",
      "htv-sport-hd",
      "vtc3-hd",
      "hbo-hd",
      "kcine-hd",
    )
  }
}
