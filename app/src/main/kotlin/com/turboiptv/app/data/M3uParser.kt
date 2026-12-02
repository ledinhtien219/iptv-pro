package com.turboiptv.app.data

import com.turboiptv.app.model.Channel
import java.net.URLDecoder
import java.util.UUID

data class ParsedM3uPlaylist(
  val channels: List<Channel>,
  val epgUrl: String? = null,
)

object M3uParser {
  private val attrRegex = Regex("""([a-zA-Z0-9_-]+)="([^"]*)"""")

  private val vtvRegex = Regex("""^VTV\d""", RegexOption.IGNORE_CASE)
  private val htvRegex = Regex("""^(HTVC?\b|HTV\d|HTV\s)""", RegexOption.IGNORE_CASE)
  private val onRegex = Regex("""^(ON\s|VTVcab)""", RegexOption.IGNORE_CASE)
  private val sctvRegex = Regex("""^SCTV""", RegexOption.IGNORE_CASE)
  private val kplusRegex = Regex("""^K\+""", RegexOption.IGNORE_CASE)
  private val centralRegex = Regex("""^(An Ninh TV|ANTV|QPVN|Vietnam Today|Quoc Hoi|VOV|VTC\d)""", RegexOption.IGNORE_CASE)
  private val localRegex = Regex(
    """^(Vinh Long|THVL|Can Tho|Dong Nai|Da Nang|HanoiTV|Ha Noi|Binh Thuan|Ca Mau|Cao Bang|Dien Bien|Dong Thap|Gia Lai|Ha Tinh|Hung Yen|Lang Son|Nghe An|Quang Nam|Tay Ninh|Thai Nguyen|Tien Giang|Hai Phong|Quang Ninh|Khanh Hoa|Lam Dong|Long An|Binh Duong|Binh Dinh|Bac Ninh|Bac Giang|Nam Dinh|Thanh Hoa|Thua Thien|Kien Giang|An Giang|Soc Trang|Tra Vinh|Ben Tre|Hau Giang|Bac Lieu|Ninh Binh|Phu Tho|Lao Cai|Son La|Yen Bai|Hoa Binh|Dak Lak|Dak Nong|Kon Tum|Quang Binh|Quang Tri|Quang Ngai|Phu Yen|Ninh Thuan|Binh Phuoc|Ba Ria)""",
    RegexOption.IGNORE_CASE,
  )
  private val intlVnRegex = Regex("""(Vietnam|TVB Vietnam|HBO|Cinemax|AXN|Warner|Discovery|Cartoon Network|Disney)""", RegexOption.IGNORE_CASE)
  private val overseasRegex = Regex("""(ABHP|GEB|Brian TV|VBS TV|Hmong|Lao|Thai|Tea TV|SBTN|VietFace|Little Saigon)""", RegexOption.IGNORE_CASE)

  // International sports, football & global broadcast networks
  private val fifaRegex = Regex("""^FIFA\+""", RegexOption.IGNORE_CASE)
  private val beinRegex = Regex("""^beIN\b""", RegexOption.IGNORE_CASE)
  private val eurosportRegex = Regex("""^Eurosport\b""", RegexOption.IGNORE_CASE)
  private val espnRegex = Regex("""^ESPN\b""", RegexOption.IGNORE_CASE)
  private val daznRegex = Regex("""^DAZN\b""", RegexOption.IGNORE_CASE)
  private val foxSportsRegex = Regex("""^FOX\s*Sports?\b""", RegexOption.IGNORE_CASE)
  private val skySportsRegex = Regex("""^Sky\s*Sport""", RegexOption.IGNORE_CASE)
  private val tntSportsRegex = Regex("""^TNT\s*Sport""", RegexOption.IGNORE_CASE)
  private val cbsGolazoRegex = Regex("""^(CBS\s*Sports|Golazo)""", RegexOption.IGNORE_CASE)
  private val canalPlusRegex = Regex("""^Canal\+""", RegexOption.IGNORE_CASE)
  private val plutoRegex = Regex("""^Pluto\b""", RegexOption.IGNORE_CASE)
  private val redBullRegex = Regex("""^Red\s*Bull\b""", RegexOption.IGNORE_CASE)
  private val elevenSportsRegex = Regex("""^Eleven\s*Sports?\b""", RegexOption.IGNORE_CASE)
  private val clubTvRegex = Regex("""^(Real Madrid|MUTV|Barca|FC Bayern|Bayern|Chelsea|Liverpool|Man City|Arsenal|Juventus|Milan|Inter)\b""", RegexOption.IGNORE_CASE)
  private val sport5Regex = Regex("""^5(Gold|Live|Max|Plus|Sport|Stars)\b""", RegexOption.IGNORE_CASE)
  private val primaSportRegex = Regex("""^Prima\s*Sport""", RegexOption.IGNORE_CASE)
  private val arenaSportRegex = Regex("""^Arena\s*Sport""", RegexOption.IGNORE_CASE)
  private val trtSporRegex = Regex("""^(TRT\s*Spor|A\s*Spor)\b""", RegexOption.IGNORE_CASE)
  private val setantaRegex = Regex("""^Setanta\b""", RegexOption.IGNORE_CASE)
  private val sonySportsRegex = Regex("""^Sony\s*(Sports?|Ten|Six)\b""", RegexOption.IGNORE_CASE)
  private val cctvRegex = Regex("""^(CCTV|CGTN)\b""", RegexOption.IGNORE_CASE)
  private val bbcRegex = Regex("""^BBC\b""", RegexOption.IGNORE_CASE)
  private val cnnRegex = Regex("""^CNN\b""", RegexOption.IGNORE_CASE)
  private val nhkRegex = Regex("""^NHK\b""", RegexOption.IGNORE_CASE)
  private val koreaNetRegex = Regex("""^(KBS|MBC|SBS|Arirang|YTN)\b""", RegexOption.IGNORE_CASE)
  private val arabSportsRegex = Regex("""^(Al Jazeera|Al Kass|Dubai Sports|Abu Dhabi Sports|KSA Sports|Sharjah Sports|Al Iraqia)""", RegexOption.IGNORE_CASE)
  private val tvsRegex = Regex("""^TVS\b""", RegexOption.IGNORE_CASE)
  private val combatSportsRegex = Regex("""^(FightBox|UFC|WWE|Boxing|MMA|Combat|Strongman)\b""", RegexOption.IGNORE_CASE)

  private val genericBrandStopWords = setOf(
    "the", "live", "hd", "fhd", "uhd", "4k", "tv", "channel", "sport", "sports",
    "world", "super", "max", "pro", "free", "all", "my", "new", "best", "top",
    "club", "video", "stream", "online", "network", "play", "plus", "go", "one",
    "golf", "tennis", "football", "soccer", "racing", "motor", "formula", "cricket",
  )

  val CURATED_PRESERVED_GROUPS = setOf(
    "Bóng Đá Việt Nam",
    "Giải Hàng Đầu Châu Âu",
    "Chuyên Bóng Đá & CLB",
    "Bóng Đá Châu Mỹ",
    "Bóng Đá Châu Á & Ả Rập",
  )

  fun parseWithMetadata(
    content: String,
    fallbackName: String? = null,
    playlistId: String = "manual",
    smartBranching: Boolean = true,
  ): ParsedM3uPlaylist {
    val lines = content
      .replace("\r\n", "\n")
      .replace("\r", "\n")
      .lines()
      .map { it.trim() }
      .filter { it.isNotEmpty() }

    if (lines.isEmpty()) return ParsedM3uPlaylist(emptyList(), null)

    // Extract EPG URL from #EXTM3U header if present
    var discoveredEpgUrl: String? = null
    val headerLine = lines.firstOrNull { it.startsWith("#EXTM3U", ignoreCase = true) }
    if (headerLine != null) {
      val headerAttrs = attrRegex.findAll(headerLine).associate {
        it.groupValues[1].lowercase() to it.groupValues[2].trim()
      }
      discoveredEpgUrl = (headerAttrs["url-tvg"] ?: headerAttrs["x-tvg-url"] ?: headerAttrs["tvg-url"])
        ?.split(",")
        ?.firstOrNull { it.isNotBlank() }
        ?.trim()
    }

    val hasExtInf = lines.any { it.startsWith("#EXTINF", ignoreCase = true) }
    if (!hasExtInf) {
      val directUrls = lines.filter { isStreamUrl(it.substringBefore('|')) }
      if (directUrls.isEmpty()) return ParsedM3uPlaylist(emptyList(), discoveredEpgUrl)
      val list = directUrls.mapIndexed { idx, rawLine ->
        val (cleanUrl, pipeHeaders) = splitPipeHeaders(rawLine)
        val name = if (directUrls.size == 1 && !fallbackName.isNullOrBlank()) {
          fallbackName
        } else {
          guessNameFromUrl(cleanUrl, idx + 1)
        }
        val group = inferGroup(name, null, smartBranching)
        Channel(
          id = UUID.randomUUID().toString(),
          name = name,
          streamUrl = cleanUrl,
          group = group,
          headerSubtitle = "$group • Trực tiếp",
          resolutionBadge = inferResolution(name),
          isLive = !isVodUrl(cleanUrl),
          logoCode = makeLogoCode(name),
          userAgent = pipeHeaders["user-agent"],
          referer = pipeHeaders["referer"] ?: pipeHeaders["referrer"],
          origin = pipeHeaders["origin"],
          playlistId = playlistId,
        )
      }
      return ParsedM3uPlaylist(applyBroadcasterSplitting(list, smartBranching), discoveredEpgUrl)
    }

    val channels = mutableListOf<Channel>()
    var pendingName: String? = null
    var pendingLogo: String? = null
    var pendingGroup: String? = null
    var pendingTvgId: String? = null
    var pendingUserAgent: String? = null
    var pendingReferer: String? = null
    var pendingOrigin: String? = null

    for (line in lines) {
      when {
        line.startsWith("#EXTINF", ignoreCase = true) -> {
          val attrs = attrRegex.findAll(line).associate {
            it.groupValues[1].lowercase() to it.groupValues[2].trim()
          }
          pendingLogo = attrs["tvg-logo"]?.takeIf { it.isNotBlank() }
          pendingGroup = attrs["group-title"]?.takeIf { it.isNotBlank() }
          pendingTvgId = attrs["tvg-id"]?.takeIf { it.isNotBlank() }
          val commaIdx = line.lastIndexOf(',')
          val rawTitle = if (commaIdx >= 0 && commaIdx < line.length - 1) {
            line.substring(commaIdx + 1).trim()
          } else {
            attrs["tvg-name"].orEmpty().trim()
          }
          pendingName = rawTitle.ifBlank { "Kênh IPTV ${channels.size + 1}" }
          pendingUserAgent = null
          pendingReferer = null
          pendingOrigin = null
        }

        line.startsWith("#EXTVLCOPT:http-user-agent=", ignoreCase = true) -> {
          pendingUserAgent = line.substringAfter("=", "").trim().takeIf { it.isNotBlank() }
        }

        line.startsWith("#EXTVLCOPT:http-referrer=", ignoreCase = true) ||
          line.startsWith("#EXTVLCOPT:http-referer=", ignoreCase = true) -> {
          pendingReferer = line.substringAfter("=", "").trim().takeIf { it.isNotBlank() }
        }

        line.startsWith("#EXTVLCOPT:http-origin=", ignoreCase = true) -> {
          pendingOrigin = line.substringAfter("=", "").trim().takeIf { it.isNotBlank() }
        }

        line.startsWith("#KODIPROP:inputstream.adaptive.stream_headers=", ignoreCase = true) -> {
          val rawHeaders = line.substringAfter("=", "")
          val parsedHeaders = parseHeaderQuery(rawHeaders)
          if (pendingUserAgent == null) pendingUserAgent = parsedHeaders["user-agent"]
          if (pendingReferer == null) pendingReferer = parsedHeaders["referer"] ?: parsedHeaders["referrer"]
          if (pendingOrigin == null) pendingOrigin = parsedHeaders["origin"]
        }

        line.startsWith("#") -> Unit

        isStreamUrl(line.substringBefore('|')) -> {
          val (cleanUrl, pipeHeaders) = splitPipeHeaders(line)
          val name = pendingName ?: guessNameFromUrl(cleanUrl, channels.size + 1)
          val normalizedGroup = inferGroup(name, pendingGroup, smartBranching)
          val res = inferResolution(name)
          val isLive = !isVodUrl(cleanUrl) && !normalizedGroup.equals("Phim", ignoreCase = true)
          channels += Channel(
            id = UUID.randomUUID().toString(),
            name = name,
            streamUrl = cleanUrl,
            group = normalizedGroup,
            headerSubtitle = if (isLive) "$normalizedGroup • Trực tiếp" else "$normalizedGroup • Phim",
            resolutionBadge = res,
            isLive = isLive,
            logoUrl = pendingLogo,
            logoCode = makeLogoCode(name),
            userAgent = pendingUserAgent ?: pipeHeaders["user-agent"],
            referer = pendingReferer ?: pipeHeaders["referer"] ?: pipeHeaders["referrer"],
            origin = pendingOrigin ?: pipeHeaders["origin"],
            tvgId = pendingTvgId,
            playlistId = playlistId,
          )
          pendingName = null
          pendingLogo = null
          pendingGroup = null
          pendingTvgId = null
          pendingUserAgent = null
          pendingReferer = null
          pendingOrigin = null
        }
      }
    }

    return ParsedM3uPlaylist(applyBroadcasterSplitting(channels, smartBranching), discoveredEpgUrl)
  }

  fun parse(
    content: String,
    fallbackName: String? = null,
    playlistId: String = "manual",
    smartBranching: Boolean = true,
  ): List<Channel> = parseWithMetadata(content, fallbackName, playlistId, smartBranching).channels

  fun export(channels: List<Channel>, epgUrl: String? = null): String = buildString {
    if (!epgUrl.isNullOrBlank()) {
      appendLine("""#EXTM3U url-tvg="$epgUrl"""")
    } else {
      appendLine("#EXTM3U")
    }
    for (ch in channels) {
      val idPart = ch.tvgId?.takeIf { it.isNotBlank() }?.let { """ tvg-id="$it"""" }.orEmpty()
      val logoPart = ch.logoUrl?.takeIf { it.isNotBlank() }?.let { """ tvg-logo="$it"""" }.orEmpty()
      val groupPart = """ group-title="${ch.group.replace("\"", "'")}""""
      appendLine("""#EXTINF:-1$idPart$logoPart$groupPart,${ch.name}""")
      if (!ch.userAgent.isNullOrBlank()) {
        appendLine("#EXTVLCOPT:http-user-agent=${ch.userAgent}")
      }
      if (!ch.referer.isNullOrBlank()) {
        appendLine("#EXTVLCOPT:http-referrer=${ch.referer}")
      }
      if (!ch.origin.isNullOrBlank()) {
        appendLine("#EXTVLCOPT:http-origin=${ch.origin}")
      }
      appendLine(ch.streamUrl)
    }
  }

  fun isHlsMediaPlaylist(content: String): Boolean {
    return content.contains("#EXT-X-STREAM-INF", ignoreCase = true) ||
      content.contains("#EXT-X-TARGETDURATION", ignoreCase = true) ||
      (content.contains("#EXTINF:", ignoreCase = true) && content.contains("#EXT-X-VERSION", ignoreCase = true))
  }

  fun isStreamUrl(line: String): Boolean {
    val lower = line.trim().lowercase()
    return lower.startsWith("http://") ||
      lower.startsWith("https://") ||
      lower.startsWith("rtsp://") ||
      lower.startsWith("rtmp://") ||
      lower.startsWith("udp://")
  }

  fun inferResolution(text: String): String {
    val upper = text.uppercase()
    return when {
      upper.contains("4K") || upper.contains("UHD") || upper.contains("2160") || upper.contains("1440P") -> "4K"
      upper.contains("1080") || upper.contains("1082") || upper.contains("FHD") || upper.contains("50FPS") -> "1080p"
      upper.contains("720") -> "720p"
      upper.contains("576") || upper.contains("540") -> "540p"
      upper.contains("480P") || upper.contains("406P") || upper.contains("360P") || upper.contains("240P") || Regex("""\bSD\b""").containsMatchIn(upper) -> "480p"
      Regex("""\bHD\b""").containsMatchIn(upper) -> "1080p"
      else -> "HD"
    }
  }

  fun inferGroup(
    name: String,
    rawGroup: String?,
    smartBranching: Boolean = true,
  ): String {
    val cleanedRaw = rawGroup?.trim()
    if (!cleanedRaw.isNullOrBlank() && cleanedRaw in CURATED_PRESERVED_GROUPS) {
      return cleanedRaw
    }
    if (smartBranching) {
      classifyBroadcaster(name)?.let { return it }
    }

    val cleaned = rawGroup?.trim()
    if (!cleaned.isNullOrBlank() &&
      !cleaned.equals("undefined", ignoreCase = true) &&
      !cleaned.equals("uncategorized", ignoreCase = true) &&
      !cleaned.equals("none", ignoreCase = true) &&
      !cleaned.equals("null", ignoreCase = true)
    ) {
      val lower = cleaned.lowercase()
      return when {
        lower.contains("phim") || lower.contains("movie") || lower.contains("vod") || lower.contains("cine") -> "Phim"
        lower.contains("thể thao") || lower.contains("sport") -> "Thể thao"
        lower.contains("trực tiếp") || lower.contains("live") -> "Trực tiếp"
        else -> cleaned.substringBefore(';').trim().ifBlank { "Trực tiếp" }
      }
    }

    val lowerName = name.lowercase()
    return when {
      lowerName.contains("phim") || lowerName.contains("movie") || lowerName.contains("hbo") || lowerName.contains("cine") -> "Phim"
      lowerName.contains("sport") || lowerName.contains("thể thao") || lowerName.contains("bóng đá") -> "Thể thao"
      else -> "Trực tiếp"
    }
  }

  /**
   * Splits a batch of channels into clean broadcaster branches:
   * 1. Known Vietnamese & International networks (VTV, HTV, FIFA+, beIN Sports, Eurosport, ESPN, DAZN...)
   * 2. Auto-detects any recurring broadcaster prefix (>= 3 channels sharing the same brand name)
   *    in newly imported custom M3U playlists.
   */
  fun applyBroadcasterSplitting(
    channels: List<Channel>,
    enabled: Boolean = true,
  ): List<Channel> {
    if (!enabled || channels.isEmpty()) return channels

    // Pass 1: apply known Vietnamese + International broadcaster mapping (preserving curated football branches)
    val pass1 = channels.map { ch ->
      if (ch.group in CURATED_PRESERVED_GROUPS) {
        ch
      } else {
        val known = classifyBroadcaster(ch.name)
        if (known != null) {
          ch.copy(
            group = known,
            headerSubtitle = if (ch.isLive) "$known • Trực tiếp" else "$known • Phim",
          )
        } else {
          ch
        }
      }
    }

    // Pass 2: for channels still in generic buckets, auto-cluster recurring network prefixes (>= 3 channels)
    val genericGroups = setOf("Thể thao", "Trực tiếp", "Phim", "Giải trí", "Undefined", "")
    val prefixCounts = mutableMapOf<String, Int>()
    val prefixDisplay = mutableMapOf<String, String>()

    pass1.forEach { ch ->
      if (ch.group in genericGroups) {
        val brand = extractAutoBrandPrefix(ch.name)
        if (brand != null) {
          val key = brand.lowercase()
          prefixCounts[key] = (prefixCounts[key] ?: 0) + 1
          prefixDisplay.putIfAbsent(key, brand)
        }
      }
    }

    val promotedBrands = prefixCounts.filterValues { it >= 3 }.keys
    if (promotedBrands.isEmpty()) return pass1

    return pass1.map { ch ->
      if (ch.group in genericGroups) {
        val brand = extractAutoBrandPrefix(ch.name)
        val key = brand?.lowercase()
        if (key != null && key in promotedBrands) {
          val display = prefixDisplay[key] ?: brand
          ch.copy(
            group = display,
            headerSubtitle = if (ch.isLive) "$display • Trực tiếp" else "$display • Phim",
          )
        } else {
          ch
        }
      } else {
        ch
      }
    }
  }

  fun classifyBroadcaster(name: String): String? {
    val trimmed = name.trim()
    return when {
      // Vietnamese networks
      vtvRegex.containsMatchIn(trimmed) -> "VTV"
      htvRegex.containsMatchIn(trimmed) -> "HTV & HTVC"
      onRegex.containsMatchIn(trimmed) -> "ON / VTVcab"
      sctvRegex.containsMatchIn(trimmed) -> "SCTV"
      kplusRegex.containsMatchIn(trimmed) -> "K+"
      centralRegex.containsMatchIn(trimmed) -> "Trung ương"
      localRegex.containsMatchIn(trimmed) -> "Địa phương"
      intlVnRegex.containsMatchIn(trimmed) -> "Quốc tế VN"
      overseasRegex.containsMatchIn(trimmed) -> "Hải ngoại & Khác"

      // International football / sports / news networks
      fifaRegex.containsMatchIn(trimmed) -> "FIFA+"
      beinRegex.containsMatchIn(trimmed) -> "beIN Sports"
      clubTvRegex.containsMatchIn(trimmed) -> "CLB Bóng đá"
      cbsGolazoRegex.containsMatchIn(trimmed) -> "CBS / Golazo"
      eurosportRegex.containsMatchIn(trimmed) -> "Eurosport"
      espnRegex.containsMatchIn(trimmed) -> "ESPN"
      daznRegex.containsMatchIn(trimmed) -> "DAZN"
      foxSportsRegex.containsMatchIn(trimmed) -> "FOX Sports"
      skySportsRegex.containsMatchIn(trimmed) -> "Sky Sports"
      tntSportsRegex.containsMatchIn(trimmed) -> "TNT Sports"
      canalPlusRegex.containsMatchIn(trimmed) -> "Canal+"
      plutoRegex.containsMatchIn(trimmed) -> "Pluto TV"
      redBullRegex.containsMatchIn(trimmed) -> "Red Bull TV"
      elevenSportsRegex.containsMatchIn(trimmed) -> "Eleven Sports"
      sport5Regex.containsMatchIn(trimmed) -> "5Sport"
      primaSportRegex.containsMatchIn(trimmed) -> "Prima Sport"
      arenaSportRegex.containsMatchIn(trimmed) -> "Arena Sport"
      trtSporRegex.containsMatchIn(trimmed) -> "TRT Spor"
      setantaRegex.containsMatchIn(trimmed) -> "Setanta"
      sonySportsRegex.containsMatchIn(trimmed) -> "Sony Sports"
      cctvRegex.containsMatchIn(trimmed) -> "CCTV"
      bbcRegex.containsMatchIn(trimmed) -> "BBC"
      cnnRegex.containsMatchIn(trimmed) -> "CNN"
      nhkRegex.containsMatchIn(trimmed) -> "NHK"
      koreaNetRegex.containsMatchIn(trimmed) -> "Hàn Quốc TV"
      arabSportsRegex.containsMatchIn(trimmed) -> "Thể thao Ả Rập"
      tvsRegex.containsMatchIn(trimmed) -> "TVS"
      combatSportsRegex.containsMatchIn(trimmed) -> "Võ thuật"
      else -> null
    }
  }

  fun classifyVietnameseBranch(name: String): String? = classifyBroadcaster(name)

  private fun extractAutoBrandPrefix(channelName: String): String? {
    val clean = channelName
      .replace(Regex("""\([^)]*\)"""), " ")
      .replace(Regex("""\[[^\]]*]"""), " ")
      .trim()
    val tokens = clean.split(Regex("""[\s\-:|/]+""")).filter { it.isNotBlank() }
    if (tokens.isEmpty()) return null

    val first = tokens[0]
    val firstLower = first.lowercase()
    if (first.length < 3 || first.all { it.isDigit() } || firstLower in genericBrandStopWords) {
      return null
    }
    // Strip trailing channel numbers like "Sport1" -> keep "Sport1" if specific, or "FPT1" -> "FPT"
    val baseWord = first.replace(Regex("""\d+$"""), "")
    val chosen = if (baseWord.length >= 3 && baseWord.lowercase() !in genericBrandStopWords) baseWord else first
    if (chosen.lowercase() in genericBrandStopWords) return null
    return chosen
  }

  private fun splitPipeHeaders(rawUrl: String): Pair<String, Map<String, String>> {
    val pipeIdx = rawUrl.indexOf('|')
    if (pipeIdx <= 0) return rawUrl.trim() to emptyMap()
    val url = rawUrl.substring(0, pipeIdx).trim()
    val headerPart = rawUrl.substring(pipeIdx + 1)
    return url to parseHeaderQuery(headerPart)
  }

  private fun parseHeaderQuery(raw: String): Map<String, String> {
    val map = mutableMapOf<String, String>()
    raw.split('&').forEach { pair ->
      val idx = pair.indexOf('=')
      if (idx > 0) {
        val k = pair.substring(0, idx).trim().lowercase()
        val v = runCatching { URLDecoder.decode(pair.substring(idx + 1).trim(), "UTF-8") }
          .getOrDefault(pair.substring(idx + 1).trim())
        if (v.isNotBlank()) map[k] = v
      }
    }
    return map
  }

  private fun isVodUrl(url: String): Boolean {
    val lower = url.lowercase().substringBefore('?')
    return lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".avi") || lower.endsWith(".mov")
  }

  private fun guessNameFromUrl(url: String, index: Int): String {
    val segment = url.substringBefore('?').substringAfterLast('/').substringBeforeLast('.')
    return if (segment.length in 2..36 && !segment.equals("index", true) && !segment.equals("master", true) && !segment.equals("playlist", true)) {
      segment.replace('_', ' ').replace('-', ' ').trim()
    } else {
      "Kênh IPTV #$index"
    }
  }

  fun makeLogoCode(name: String): String {
    val words = name.uppercase()
      .replace(Regex("[^A-Z0-9+ ]"), " ")
      .split(Regex("\\s+"))
      .filter { it.isNotBlank() }
    return when {
      words.isEmpty() -> "TV"
      words[0].length <= 5 -> words[0]
      else -> words[0].take(4)
    }
  }
}
