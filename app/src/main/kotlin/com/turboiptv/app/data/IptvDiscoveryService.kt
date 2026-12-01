package com.turboiptv.app.data

import com.turboiptv.app.model.Channel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class DiscoverySection {
  CATEGORY,
  COUNTRY,
}

data class DiscoveryCatalogItem(
  val id: String,
  val title: String,
  val subtitle: String,
  val badge: String,
  val url: String,
  val section: DiscoverySection,
)

/**
 * Auto-discovery service for official, publicly accessible open-source IPTV playlists
 * (iptv-org categories, countries, languages, global index & Free-TV/IPTV).
 */
class IptvDiscoveryService(baseClient: OkHttpClient) {

  private val client: OkHttpClient = baseClient.newBuilder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(25, TimeUnit.SECONDS)
    .callTimeout(35, TimeUnit.SECONDS)
    .followRedirects(true)
    .followSslRedirects(true)
    .build()

  private val indexMutex = Mutex()
  @Volatile
  private var cachedGlobalIndex: List<Channel>? = null

  private val presetCache = mutableMapOf<String, List<Channel>>()

  suspend fun fetchPresetChannels(
    item: DiscoveryCatalogItem,
    smartBranching: Boolean = true,
    forceRefresh: Boolean = false,
  ): Result<List<Channel>> = withContext(Dispatchers.IO) {
    if (!forceRefresh) {
      synchronized(presetCache) { presetCache[item.id] }?.let { cached ->
        return@withContext Result.success(cached)
      }
    }
    runCatching {
      val body = downloadText(item.url)
      val parsed = M3uParser.parseWithMetadata(
        content = body,
        playlistId = "discover_${item.id}",
        smartBranching = smartBranching,
      )
      val ranked = rankChannelsForPlayback(parsed.channels)
      synchronized(presetCache) { presetCache[item.id] = ranked }
      ranked
    }
  }

  suspend fun ensureGlobalIndexLoaded(
    forceRefresh: Boolean = false,
  ): Result<List<Channel>> = withContext(Dispatchers.IO) {
    if (!forceRefresh) {
      cachedGlobalIndex?.let { return@withContext Result.success(it) }
    }
    indexMutex.withLock {
      if (!forceRefresh) {
        cachedGlobalIndex?.let { return@withContext Result.success(it) }
      }
      runCatching {
        val body = downloadText(GLOBAL_INDEX_URL)
        val parsed = M3uParser.parseWithMetadata(
          content = body,
          playlistId = "discover_global",
          smartBranching = false,
        )
        val list = parsed.channels
        cachedGlobalIndex = list
        list
      }
    }
  }

  suspend fun searchGlobalChannels(
    query: String,
    maxResults: Int = 100,
  ): Result<List<Channel>> {
    val indexResult = ensureGlobalIndexLoaded()
    return indexResult.map { all ->
      filterGlobalChannels(all, query, maxResults)
    }
  }

  private fun downloadText(url: String): String {
    val req = Request.Builder()
      .url(url)
      .header("User-Agent", IptvRepository.DEFAULT_USER_AGENT)
      .get()
      .build()
    client.newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) {
        error("Không tải được kho kênh (HTTP ${resp.code})")
      }
      return resp.body?.string().orEmpty()
    }
  }

  companion object {
    const val GLOBAL_INDEX_URL = "https://iptv-org.github.io/iptv/index.m3u"

    val quickSearchSuggestions: List<String> = listOf(
      "FIFA+",
      "beIN SPORTS XTRA",
      "Golazo",
      "Real Madrid",
      "TRT Spor",
      "Red Bull",
      "BBC",
      "CNN",
      "NHK",
      "KBS",
      "VTV",
    )

    val catalogPresets: List<DiscoveryCatalogItem> = listOf(
      // CATEGORIES
      DiscoveryCatalogItem(
        id = "cat_sports",
        title = "Thể thao & Bóng đá Quốc tế",
        subtitle = "FIFA+, beIN SPORTS XTRA, CBS Golazo, Real Madrid TV, TRT Spor, Red Bull TV...",
        badge = "HOT",
        url = "https://iptv-org.github.io/iptv/categories/sports.m3u",
        section = DiscoverySection.CATEGORY,
      ),
      DiscoveryCatalogItem(
        id = "cat_movies",
        title = "Phim điện ảnh Quốc tế",
        subtitle = "Kênh phim hành động, kinh điển, chiếu rạp miễn phí (FTA/FAST)",
        badge = "PHIM",
        url = "https://iptv-org.github.io/iptv/categories/movies.m3u",
        section = DiscoverySection.CATEGORY,
      ),
      DiscoveryCatalogItem(
        id = "cat_news",
        title = "Tin tức Quốc tế 24/7",
        subtitle = "BBC, CNN, Al Jazeera, France 24, NHK World, DW, Sky News...",
        badge = "NEWS",
        url = "https://iptv-org.github.io/iptv/categories/news.m3u",
        section = DiscoverySection.CATEGORY,
      ),
      DiscoveryCatalogItem(
        id = "cat_entertainment",
        title = "Giải trí Tổng hợp",
        subtitle = "Truyền hình giải trí, gameshow, TV show đa quốc gia",
        badge = "TV",
        url = "https://iptv-org.github.io/iptv/categories/entertainment.m3u",
        section = DiscoverySection.CATEGORY,
      ),
      DiscoveryCatalogItem(
        id = "cat_music",
        title = "Âm nhạc & Hòa nhạc",
        subtitle = "Kênh ca nhạc US-UK, K-Pop, EDM, hòa nhạc trực tiếp 24/7",
        badge = "MUSIC",
        url = "https://iptv-org.github.io/iptv/categories/music.m3u",
        section = DiscoverySection.CATEGORY,
      ),
      DiscoveryCatalogItem(
        id = "cat_kids",
        title = "Thiếu nhi",
        subtitle = "Chương trình thiếu nhi & giáo dục miễn phí toàn cầu",
        badge = "KIDS",
        url = "https://iptv-org.github.io/iptv/categories/kids.m3u",
        section = DiscoverySection.CATEGORY,
      ),
      DiscoveryCatalogItem(
        id = "cat_animation",
        title = "Hoạt hình & Anime",
        subtitle = "Kênh hoạt hình, anime chiếu liên tục",
        badge = "ANIME",
        url = "https://iptv-org.github.io/iptv/categories/animation.m3u",
        section = DiscoverySection.CATEGORY,
      ),
      DiscoveryCatalogItem(
        id = "cat_documentary",
        title = "Khoa học & Tài liệu",
        subtitle = "Khám phá thiên nhiên, lịch sử, không gian, công nghệ",
        badge = "DOC",
        url = "https://iptv-org.github.io/iptv/categories/documentary.m3u",
        section = DiscoverySection.CATEGORY,
      ),
      DiscoveryCatalogItem(
        id = "cat_freetv_global",
        title = "Free-TV Toàn cầu (Đã lọc)",
        subtitle = "2.200+ kênh FTA chính thống tuyển chọn chất lượng cao",
        badge = "PRO",
        url = "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8",
        section = DiscoverySection.CATEGORY,
      ),

      // COUNTRIES / LANGUAGES
      DiscoveryCatalogItem(
        id = "country_vn",
        title = "Việt Nam (Bản cập nhật Online)",
        subtitle = "VTV, HTV, SCTV, địa phương cập nhật trực tuyến mới nhất",
        badge = "VN",
        url = "https://iptv-org.github.io/iptv/languages/vie.m3u",
        section = DiscoverySection.COUNTRY,
      ),
      DiscoveryCatalogItem(
        id = "country_us",
        title = "Hoa Kỳ (US)",
        subtitle = "Tin tức, thể thao, phim ảnh, giải trí tiếng Anh Mỹ",
        badge = "US",
        url = "https://iptv-org.github.io/iptv/countries/us.m3u",
        section = DiscoverySection.COUNTRY,
      ),
      DiscoveryCatalogItem(
        id = "country_uk",
        title = "Vương quốc Anh (UK)",
        subtitle = "Truyền hình Anh Quốc, tin tức & thể thao",
        badge = "UK",
        url = "https://iptv-org.github.io/iptv/countries/uk.m3u",
        section = DiscoverySection.COUNTRY,
      ),
      DiscoveryCatalogItem(
        id = "country_kr",
        title = "Hàn Quốc (Korea)",
        subtitle = "KBS, Arirang, YTN, giải trí & K-Pop Hàn Quốc",
        badge = "KR",
        url = "https://iptv-org.github.io/iptv/countries/kr.m3u",
        section = DiscoverySection.COUNTRY,
      ),
      DiscoveryCatalogItem(
        id = "country_jp",
        title = "Nhật Bản (Japan)",
        subtitle = "NHK, tin tức, văn hóa & giải trí Nhật Bản",
        badge = "JP",
        url = "https://iptv-org.github.io/iptv/countries/jp.m3u",
        section = DiscoverySection.COUNTRY,
      ),
      DiscoveryCatalogItem(
        id = "country_cn",
        title = "Trung Quốc (China)",
        subtitle = "CCTV, CGTN, phim & truyền hình Hoa ngữ",
        badge = "CN",
        url = "https://iptv-org.github.io/iptv/countries/cn.m3u",
        section = DiscoverySection.COUNTRY,
      ),
      DiscoveryCatalogItem(
        id = "country_th",
        title = "Thái Lan (Thailand)",
        subtitle = "Truyền hình trực tiếp & giải trí Thái Lan",
        badge = "TH",
        url = "https://iptv-org.github.io/iptv/countries/th.m3u",
        section = DiscoverySection.COUNTRY,
      ),
      DiscoveryCatalogItem(
        id = "country_fr",
        title = "Pháp (France)",
        subtitle = "France 24, TV5, thể thao & điện ảnh Pháp",
        badge = "FR",
        url = "https://iptv-org.github.io/iptv/countries/fr.m3u",
        section = DiscoverySection.COUNTRY,
      ),
      DiscoveryCatalogItem(
        id = "country_de",
        title = "Đức (Germany)",
        subtitle = "DW, ZDF, thể thao & truyền hình Đức",
        badge = "DE",
        url = "https://iptv-org.github.io/iptv/countries/de.m3u",
        section = DiscoverySection.COUNTRY,
      ),
      DiscoveryCatalogItem(
        id = "country_es",
        title = "Tây Ban Nha (Spain)",
        subtitle = "Real Madrid TV, bóng đá & kênh tiếng Tây Ban Nha",
        badge = "ES",
        url = "https://iptv-org.github.io/iptv/countries/es.m3u",
        section = DiscoverySection.COUNTRY,
      ),
      DiscoveryCatalogItem(
        id = "country_ru",
        title = "Nga (Russia)",
        subtitle = "Kênh truyền hình, tin tức & thể thao tiếng Nga",
        badge = "RU",
        url = "https://iptv-org.github.io/iptv/countries/ru.m3u",
        section = DiscoverySection.COUNTRY,
      ),
    )

    fun filterGlobalChannels(
      channels: List<Channel>,
      rawQuery: String,
      maxResults: Int = 100,
    ): List<Channel> {
      val tokens = normalizeText(rawQuery)
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
      if (tokens.isEmpty()) return emptyList()

      val matched = channels.asSequence()
        .mapNotNull { ch ->
          val normName = normalizeText(ch.name)
          val normGroup = normalizeText(ch.group)
          val combined = "$normName $normGroup"
          if (!tokens.all { combined.contains(it) }) return@mapNotNull null

          var score = 0
          val fullQuery = tokens.joinToString(" ")
          if (normName == fullQuery) score += 200
          else if (normName.startsWith(fullQuery)) score += 120
          else if (normName.contains(fullQuery)) score += 80
          else score += 40

          // Strongly penalize geo-blocked or non-24/7 feeds so working streams rise to the top
          val lower = ch.name.lowercase(Locale.ROOT)
          if (lower.contains("geo-blocked")) score -= 70
          if (lower.contains("not 24/7")) score -= 35
          if (ch.resolutionBadge.contains("1080", true) || ch.resolutionBadge.contains("4K", true)) score += 18
          else if (ch.resolutionBadge.contains("720", true)) score += 10
          if (!ch.logoUrl.isNullOrBlank()) score += 5

          ch to score
        }
        .sortedByDescending { it.second }
        .map { it.first }
        .distinctBy { it.streamUrl }
        .take(maxResults)
        .toList()

      return matched
    }

    internal fun rankChannelsForPlayback(channels: List<Channel>): List<Channel> {
      return channels.sortedByDescending { ch ->
        val lower = ch.name.lowercase(Locale.ROOT)
        var score = 0
        if (lower.contains("geo-blocked")) score -= 80
        if (lower.contains("not 24/7")) score -= 35
        if (ch.resolutionBadge.contains("1080", true) || ch.resolutionBadge.contains("4K", true)) score += 20
        else if (ch.resolutionBadge.contains("720", true)) score += 12
        if (!ch.logoUrl.isNullOrBlank()) score += 5
        score
      }
    }

    private fun normalizeText(input: String): String {
      val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
      return decomposed
        .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        .replace('đ', 'd')
        .replace('Đ', 'd')
        .lowercase(Locale.ROOT)
        .trim()
    }
  }
}
