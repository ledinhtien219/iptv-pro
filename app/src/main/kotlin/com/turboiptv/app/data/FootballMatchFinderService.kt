package com.turboiptv.app.data

import com.turboiptv.app.model.Channel
import com.turboiptv.app.model.ChannelHealth
import com.turboiptv.app.model.EpgProgram
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class FreeEpgPreset(
  val id: String,
  val label: String,
  val subtitle: String,
  val url: String,
)

data class FootballTeamPreset(
  val shortLabel: String,
  val canonicalName: String,
  val sportsDbId: String,
  val aliases: List<String>,
  val clubChannelKeywords: List<String> = emptyList(),
)

data class MatchFixtureInfo(
  val eventId: String,
  val title: String,
  val homeTeam: String,
  val awayTeam: String,
  val league: String,
  val kickoffEpochMs: Long,
  val tvStations: List<String> = emptyList(),
  val isLiveNow: Boolean = false,
  val scoreText: String? = null,
) {
  fun localKickoffDisplay(nowMs: Long = System.currentTimeMillis()): String {
    if (kickoffEpochMs <= 0L) return "Chưa rõ giờ"
    val fmt = SimpleDateFormat("HH:mm • dd/MM", Locale.getDefault())
    val timeStr = fmt.format(Date(kickoffEpochMs))
    val diffMs = kickoffEpochMs - nowMs
    return when {
      isLiveNow || diffMs in (-2 * 60 * 60 * 1000L)..0L -> "ĐANG DIỄN RA • $timeStr"
      diffMs in 1L..(24 * 60 * 60 * 1000L) -> {
        val totalMin = (diffMs / 60_000L).coerceAtLeast(1L)
        val hours = totalMin / 60
        val mins = totalMin % 60
        val countdown = if (hours > 0) "còn ${hours}g${mins}p" else "còn ${mins} phút"
        "$timeStr ($countdown)"
      }
      else -> timeStr
    }
  }
}

enum class MatchChannelReasonType {
  EPG_EXACT,
  BROADCASTER_MATCH,
  CLUB_CHANNEL,
  LEAGUE_RIGHTS,
  SPORTS_FALLBACK,
}

data class MatchedChannelCandidate(
  val channel: Channel,
  val score: Int,
  val reasonType: MatchChannelReasonType,
  val reasonLabel: String,
)

data class MatchFinderResult(
  val query: String,
  val teamName: String,
  val fixtures: List<MatchFixtureInfo>,
  val selectedFixtureIndex: Int = 0,
  val candidates: List<MatchedChannelCandidate>,
  val notice: String? = null,
)

/**
 * Finds live & upcoming football matches for any club/national team (supporting Vietnamese shortcuts like "MU", "MC", "Barca", "VN")
 * via TheSportsDB free public API (no API key required), and cross-matches them against:
 * 1) Loaded XMLTV EPG program schedules
 * 2) Official TV broadcaster listings (lookuptv.php)
 * 3) Club channels + League broadcast rights present in the user's own IPTV channel catalog.
 */
class FootballMatchFinderService(
  private val okHttpClientProvider: () -> OkHttpClient,
) {
  private val json = Json { ignoreUnknownKeys = true }

  suspend fun findMatchAndChannels(
    rawQuery: String,
    catalog: List<Channel>,
    epgIndex: Map<String, List<EpgProgram>>,
    nowMs: Long = System.currentTimeMillis(),
  ): MatchFinderResult = withContext(Dispatchers.IO) {
    val cleaned = rawQuery.trim()
    val preset = resolveKnownTeam(cleaned)

    var resolvedName = preset?.canonicalName ?: cleaned
    var teamId = preset?.sportsDbId
    val aliases = buildSearchAliases(cleaned, preset)

    var apiNotice: String? = null
    if (teamId == null && cleaned.isNotBlank()) {
      val searched = searchTeamOnSportsDb(cleaned)
      if (searched != null) {
        teamId = searched.first
        resolvedName = searched.second
      }
    }

    val fixtures = if (!teamId.isNullOrBlank()) {
      val fetched = fetchTeamFixtures(teamId, nowMs)
      if (fetched.isEmpty()) {
        apiNotice = "Chưa có lịch trận sắp tới từ TheSportsDB • Đang lọc theo EPG & nhóm kênh bóng đá"
      }
      fetched
    } else {
      apiNotice = "Không tìm thấy mã đội bóng trên lịch online • Đang lọc theo EPG & kênh trong app"
      emptyList()
    }

    val primaryFixture = fixtures.firstOrNull()
    val candidates = matchChannelsInCatalog(
      teamName = resolvedName,
      aliases = aliases,
      clubKeywords = preset?.clubChannelKeywords.orEmpty(),
      fixture = primaryFixture,
      catalog = catalog,
      epgIndex = epgIndex,
      nowMs = nowMs,
    )

    MatchFinderResult(
      query = cleaned,
      teamName = resolvedName,
      fixtures = fixtures,
      selectedFixtureIndex = 0,
      candidates = candidates,
      notice = apiNotice,
    )
  }

  private fun searchTeamOnSportsDb(query: String): Pair<String, String>? {
    return runCatching {
      val encoded = URLEncoder.encode(query, "UTF-8")
      val url = "$SPORTSDB_BASE/searchteams.php?t=$encoded"
      val obj = fetchJsonObject(url) ?: return null
      val teams = obj["teams"] as? JsonArray ?: return null
      val soccerTeam = teams.firstOrNull { el ->
        val sport = el.jsonObject["strSport"]?.jsonPrimitive?.contentOrNull.orEmpty()
        sport.equals("Soccer", ignoreCase = true) || sport.equals("Football", ignoreCase = true)
      }?.jsonObject ?: teams.firstOrNull()?.jsonObject ?: return null

      val id = soccerTeam["idTeam"]?.jsonPrimitive?.contentOrNull ?: return null
      val name = soccerTeam["strTeam"]?.jsonPrimitive?.contentOrNull ?: query
      id to name
    }.getOrNull()
  }

  private fun fetchTeamFixtures(teamId: String, nowMs: Long): List<MatchFixtureInfo> {
    val rawEvents = mutableListOf<JsonObject>()

    // 1. Upcoming fixtures
    runCatching {
      val nextObj = fetchJsonObject("$SPORTSDB_BASE/eventsnext.php?id=$teamId")
      val arr = nextObj?.get("events") as? JsonArray
      arr?.forEach { el ->
        (el as? JsonObject)?.let { rawEvents.add(it) }
      }
    }

    // 2. Recent fixtures (catches matches currently live that already rolled off eventsnext!)
    runCatching {
      val lastObj = fetchJsonObject("$SPORTSDB_BASE/eventslast.php?id=$teamId")
      val arr = lastObj?.get("results") as? JsonArray
      arr?.forEach { el ->
        val obj = el as? JsonObject ?: return@forEach
        val kickoff = parseSportsDbKickoffMs(obj)
        // Include only if it kicked off within the last 3 hours (potentially still live or just ended)
        if (kickoff > 0L && nowMs - kickoff in 0L..(3 * 60 * 60 * 1000L)) {
          rawEvents.add(0, obj)
        }
      }
    }

    val parsed = rawEvents
      .distinctBy { it["idEvent"]?.jsonPrimitive?.contentOrNull.orEmpty() }
      .mapNotNull { obj -> parseFixtureObject(obj, nowMs) }
      .sortedBy { if (it.isLiveNow) Long.MIN_VALUE else it.kickoffEpochMs }
      .take(4)

    // Enrich top 2 fixtures with international TV broadcasters via lookuptv.php
    return parsed.mapIndexed { idx, fixture ->
      if (idx < 2 && fixture.eventId.isNotBlank()) {
        val tvList = fetchEventTvStations(fixture.eventId)
        val mergedTv = (fixture.tvStations + tvList).map { it.trim() }.filter { it.isNotBlank() }.distinct()
        fixture.copy(tvStations = mergedTv)
      } else {
        fixture
      }
    }
  }

  private fun fetchEventTvStations(eventId: String): List<String> {
    return runCatching {
      val obj = fetchJsonObject("$SPORTSDB_BASE/lookuptv.php?id=$eventId") ?: return emptyList()
      val arr = obj["tvevent"] as? JsonArray ?: return emptyList()
      arr.mapNotNull { el ->
        val tv = el as? JsonObject ?: return@mapNotNull null
        val ch = tv["strChannel"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (ch.isBlank()) null else ch
      }.distinct()
    }.getOrDefault(emptyList())
  }

  private fun parseFixtureObject(obj: JsonObject, nowMs: Long): MatchFixtureInfo? {
    val eventId = obj["idEvent"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val title = obj["strEvent"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    if (title.isBlank()) return null

    val home = obj["strHomeTeam"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    val away = obj["strAwayTeam"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    val league = obj["strLeague"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    val kickoff = parseSportsDbKickoffMs(obj)
    val tvRaw = obj["strTVStation"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    val tvStations = tvRaw.split(',', ';', '/').map { it.trim() }.filter { it.isNotBlank() }

    val statusStr = obj["strStatus"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    val homeScore = obj["intHomeScore"]?.jsonPrimitive?.contentOrNull
    val awayScore = obj["intAwayScore"]?.jsonPrimitive?.contentOrNull
    val scoreText = if (!homeScore.isNullOrBlank() && !awayScore.isNullOrBlank()) {
      "$homeScore - $awayScore"
    } else {
      null
    }

    val isLiveByStatus = statusStr.contains("1H", true) ||
      statusStr.contains("2H", true) ||
      statusStr.contains("HT", true) ||
      statusStr.contains("LIVE", true) ||
      statusStr.contains("ET", true) ||
      statusStr.contains("PEN", true)
    val isLiveByWindow = kickoff > 0L && nowMs in kickoff..(kickoff + 135 * 60 * 1000L) &&
      !statusStr.equals("Match Finished", true) &&
      !statusStr.equals("FT", true)

    return MatchFixtureInfo(
      eventId = eventId,
      title = title,
      homeTeam = home,
      awayTeam = away,
      league = league,
      kickoffEpochMs = kickoff,
      tvStations = tvStations,
      isLiveNow = isLiveByStatus || isLiveByWindow,
      scoreText = scoreText,
    )
  }

  private fun parseSportsDbKickoffMs(obj: JsonObject): Long {
    val timestamp = obj["strTimestamp"]?.jsonPrimitive?.contentOrNull?.trim()
    if (!timestamp.isNullOrBlank()) {
      val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss",
      )
      for (pat in patterns) {
        runCatching {
          val sdf = SimpleDateFormat(pat, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
          val d = sdf.parse(timestamp)
          if (d != null) return d.time
        }
      }
    }

    val dateStr = obj["dateEvent"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    val timeStr = obj["strTime"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "00:00:00" }
    if (dateStr.isBlank()) return 0L
    val combined = "$dateStr ${timeStr.substringBefore('+')}"
    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
      timeZone = TimeZone.getTimeZone("UTC")
    }
    return runCatching { sdf.parse(combined)?.time ?: 0L }.getOrDefault(0L)
  }

  private fun fetchJsonObject(url: String): JsonObject? {
    val req = Request.Builder()
      .url(url)
      .header("User-Agent", IptvRepository.DEFAULT_USER_AGENT)
      .build()
    okHttpClientProvider().newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) return null
      val body = resp.body?.string().orEmpty()
      if (body.isBlank() || !body.trimStart().startsWith("{")) return null
      return json.parseToJsonElement(body).jsonObject
    }
  }

  companion object {
    private const val SPORTSDB_BASE = "https://www.thesportsdb.com/api/v1/json/123"

    val FREE_EPG_PRESETS: List<FreeEpgPreset> = listOf(
      FreeEpgPreset(
        id = "vn",
        label = "EPG Việt Nam",
        subtitle = "VTV, HTV, ON Sports, K+ (222 KB • siêu nhanh)",
        url = "https://epgshare01.online/epgshare01/epg_ripper_VN1.xml.gz",
      ),
      FreeEpgPreset(
        id = "uk",
        label = "EPG Anh (UK)",
        subtitle = "Sky Sports, TNT Sports, MUTV, BBC (Ngoại Hạng Anh)",
        url = "https://epgshare01.online/epgshare01/epg_ripper_UK1.xml.gz",
      ),
      FreeEpgPreset(
        id = "fr",
        label = "EPG Pháp (beIN)",
        subtitle = "beIN Sports France, Canal+, Eurosport (C1/C2/Top 5)",
        url = "https://epgshare01.online/epgshare01/epg_ripper_FR1.xml.gz",
      ),
      FreeEpgPreset(
        id = "es",
        label = "EPG Tây Ban Nha",
        subtitle = "DAZN, Movistar LaLiga, Real Madrid TV",
        url = "https://epgshare01.online/epgshare01/epg_ripper_ES1.xml.gz",
      ),
    )

    val POPULAR_TEAMS: List<FootballTeamPreset> = listOf(
      FootballTeamPreset(
        shortLabel = "MU",
        canonicalName = "Manchester United",
        sportsDbId = "133612",
        aliases = listOf("mu", "m.u", "man u", "man utd", "man united", "manchester united", "mun", "quy do"),
        clubChannelKeywords = listOf("mutv"),
      ),
      FootballTeamPreset(
        shortLabel = "Arsenal",
        canonicalName = "Arsenal",
        sportsDbId = "133604",
        aliases = listOf("ars", "arsenal", "phao thu"),
      ),
      FootballTeamPreset(
        shortLabel = "Man City",
        canonicalName = "Manchester City",
        sportsDbId = "133613",
        aliases = listOf("mc", "man city", "manchester city", "mci"),
      ),
      FootballTeamPreset(
        shortLabel = "Liverpool",
        canonicalName = "Liverpool",
        sportsDbId = "133602",
        aliases = listOf("liv", "liverpool", "lfc", "the kop"),
        clubChannelKeywords = listOf("lfctv"),
      ),
      FootballTeamPreset(
        shortLabel = "Chelsea",
        canonicalName = "Chelsea",
        sportsDbId = "133610",
        aliases = listOf("che", "chelsea", "the blues"),
        clubChannelKeywords = listOf("chelsea tv"),
      ),
      FootballTeamPreset(
        shortLabel = "Real Madrid",
        canonicalName = "Real Madrid",
        sportsDbId = "133738",
        aliases = listOf("real", "real madrid", "rma", "ken ken"),
        clubChannelKeywords = listOf("real madrid tv"),
      ),
      FootballTeamPreset(
        shortLabel = "Barca",
        canonicalName = "Barcelona",
        sportsDbId = "133739",
        aliases = listOf("barca", "barcelona", "fcb"),
        clubChannelKeywords = listOf("barca"),
      ),
      FootballTeamPreset(
        shortLabel = "Bayern",
        canonicalName = "Bayern Munich",
        sportsDbId = "133664",
        aliases = listOf("bayern", "bayern munich", "bayern munchen"),
      ),
      FootballTeamPreset(
        shortLabel = "Tottenham",
        canonicalName = "Tottenham Hotspur",
        sportsDbId = "133616",
        aliases = listOf("tot", "spurs", "tottenham", "tottenham hotspur"),
      ),
      FootballTeamPreset(
        shortLabel = "PSG",
        canonicalName = "Paris SG",
        sportsDbId = "133714",
        aliases = listOf("psg", "paris", "paris saint germain", "paris sg"),
      ),
      FootballTeamPreset(
        shortLabel = "Inter",
        canonicalName = "Inter",
        sportsDbId = "133681",
        aliases = listOf("inter", "inter milan", "internazionale"),
      ),
      FootballTeamPreset(
        shortLabel = "Việt Nam",
        canonicalName = "Vietnam",
        sportsDbId = "134510",
        aliases = listOf("vn", "viet nam", "vietnam", "doi tuyen viet nam"),
      ),
    )

    fun normalizeSearch(raw: String): String {
      val decomposed = Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
      return decomposed
        .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
        .replace('đ', 'd')
        .replace(Regex("""\s+"""), " ")
        .trim()
    }

    fun resolveKnownTeam(rawQuery: String): FootballTeamPreset? {
      val q = normalizeSearch(rawQuery)
      if (q.isBlank()) return null
      return POPULAR_TEAMS.firstOrNull { team ->
        team.aliases.any { alias -> q == alias || q.contains(alias) && alias.length >= 4 } ||
          normalizeSearch(team.canonicalName) == q ||
          normalizeSearch(team.shortLabel) == q
      }
    }

    /**
     * Expands shorthand queries (e.g. "mu") into all useful EPG search terms (e.g. ["mu", "manchester united", "man utd", "man united", "mun"]).
     */
    fun expandEpgSearchTerms(rawQuery: String): List<String> {
      val preset = resolveKnownTeam(rawQuery)
      return buildSearchAliases(rawQuery, preset)
    }

    private fun buildSearchAliases(rawQuery: String, preset: FootballTeamPreset?): List<String> {
      return buildList {
        val q = rawQuery.trim().lowercase(Locale.ROOT)
        if (q.isNotBlank()) add(q)
        if (preset != null) {
          add(preset.canonicalName.lowercase(Locale.ROOT))
          addAll(preset.aliases)
        }
      }.distinct()
    }

    /**
     * Ranks channels in the user's catalog by likelihood of broadcasting the given match:
     * 1) Exact XMLTV EPG hit on team/opponent name
     * 2) Match against TheSportsDB TV broadcaster names
     * 3) Official club channel (e.g. MUTV, Real Madrid TV)
     * 4) League broadcast-rights heuristics (EPL, C1, C2, C3, Bundesliga, La Liga, Serie A, Vietnam...)
     */
    fun matchChannelsInCatalog(
      teamName: String,
      aliases: List<String>,
      clubKeywords: List<String>,
      fixture: MatchFixtureInfo?,
      catalog: List<Channel>,
      epgIndex: Map<String, List<EpgProgram>>,
      nowMs: Long = System.currentTimeMillis(),
    ): List<MatchedChannelCandidate> {
      val uniqueChannels = catalog.distinctBy { it.streamUrl }
      if (uniqueChannels.isEmpty()) return emptyList()

      val epgTerms = buildList {
        addAll(aliases)
        if (teamName.isNotBlank()) add(teamName.lowercase(Locale.ROOT))
        fixture?.homeTeam?.takeIf { it.isNotBlank() }?.let { add(it.lowercase(Locale.ROOT)) }
        fixture?.awayTeam?.takeIf { it.isNotBlank() }?.let { add(it.lowercase(Locale.ROOT)) }
      }.distinct()

      val broadcasterTokens = fixture?.tvStations.orEmpty()
        .mapNotNull { station ->
          val clean = station.trim()
          // Remove only trailing country codes & resolution tags, keeping brand+sport words intact (e.g. "Stan Sport", "Sky Sport 3")
          val stripped = normalizeSearch(
            clean
              .replace(Regex("""\b(UK|US|USA|NZ|AU|CA|DE|FR|ES|IT|MENA|HD|4K|UHD|SD|TV)\b""", RegexOption.IGNORE_CASE), "")
              .replace(Regex("""\s+"""), " ")
              .trim(),
          )
          val fullNorm = normalizeSearch(clean)
          val matchPhrase = if (stripped.length >= 5) stripped else fullNorm
          if (matchPhrase.length >= 4) clean to matchPhrase else null
        }

      val leagueRules = leagueKeywordsFor(fixture?.league.orEmpty(), teamName)
      val results = mutableListOf<MatchedChannelCandidate>()

      for (ch in uniqueChannels) {
        val chNameLower = normalizeSearch(ch.name)
        val chGroupLower = normalizeSearch(ch.group)
        val isFootballBranch = chGroupLower.contains("bong da") ||
          chGroupLower.contains("giai hang dau") ||
          chGroupLower.contains("the thao") ||
          chGroupLower.contains("sport")

        var bestScore = 0
        var bestType = MatchChannelReasonType.SPORTS_FALLBACK
        var bestReason = ""

        // Layer 1: Exact XMLTV EPG program hit
        val epgHit = XmltvEpgParser.findMatchingProgram(ch, epgIndex, epgTerms, nowMs)
        if (epgHit != null) {
          val liveBoost = if (epgHit.isActiveAt(nowMs)) 25 else 0
          bestScore = 120 + liveBoost
          bestType = MatchChannelReasonType.EPG_EXACT
          val prefix = if (epgHit.isActiveAt(nowMs)) "Đang chiếu" else epgHit.timeRangeText()
          bestReason = "EPG ($prefix): ${epgHit.title}"
        }

        // Layer 2: Official TV Broadcaster match from lookuptv.php (word-boundary safe!)
        if (bestScore < 100 && broadcasterTokens.isNotEmpty()) {
          val matchedStation = broadcasterTokens.firstOrNull { (full, phrase) ->
            val fullNorm = normalizeSearch(full)
            val fullRegex = Regex("""\b${Regex.escape(fullNorm)}\b""")
            val phraseRegex = Regex("""\b${Regex.escape(phrase)}\b""")
            fullRegex.containsMatchIn(chNameLower) || phraseRegex.containsMatchIn(chNameLower)
          }
          if (matchedStation != null) {
            bestScore = 90
            bestType = MatchChannelReasonType.BROADCASTER_MATCH
            bestReason = "Đài phát sóng: ${matchedStation.first}"
          }
        }

        // Layer 3: Official Club channel (e.g. MUTV, Real Madrid TV)
        if (bestScore < 85 && clubKeywords.isNotEmpty()) {
          val matchedClub = clubKeywords.firstOrNull { kw -> chNameLower.contains(kw) }
          if (matchedClub != null) {
            bestScore = 85
            bestType = MatchChannelReasonType.CLUB_CHANNEL
            bestReason = "Kênh chính thức CLB ($teamName)"
          }
        }

        // Layer 4: League broadcast rights heuristic
        if (bestScore < 75 && leagueRules.isNotEmpty()) {
          val matchedRule = leagueRules.firstOrNull { (kw, _) -> chNameLower.contains(kw) }
          if (matchedRule != null) {
            bestScore = matchedRule.second
            bestType = MatchChannelReasonType.LEAGUE_RIGHTS
            val leagueDisplay = fixture?.league?.takeIf { it.isNotBlank() } ?: "Bóng đá quốc tế"
            bestReason = "Bản quyền / Phát giải $leagueDisplay"
          }
        }

        // Layer 5: Football channels fallback so user always has live channels ready to scan in 4-screen Multi-View
        if (bestScore == 0 && isFootballBranch) {
          bestScore = when {
            chGroupLower.contains("bong da viet nam") -> 35
            chGroupLower.contains("giai hang dau chau au") -> 32
            else -> 25
          }
          bestType = MatchChannelReasonType.SPORTS_FALLBACK
          bestReason = "Kênh thể thao (${ch.group})"
        }

        if (bestScore > 0) {
          // Boost confirmed LIVE & Favorite channels; penalize known OFFLINE
          val statusAdjust = when (ch.healthStatus) {
            ChannelHealth.ONLINE -> 18
            ChannelHealth.OFFLINE -> -40
            ChannelHealth.UNKNOWN -> 0
          }
          val favBoost = if (ch.isFavorite) 12 else 0
          val finalScore = (bestScore + statusAdjust + favBoost).coerceAtLeast(1)
          results.add(
            MatchedChannelCandidate(
              channel = ch,
              score = finalScore,
              reasonType = bestType,
              reasonLabel = bestReason,
            ),
          )
        }
      }

      return results
        .sortedWith(compareByDescending<MatchedChannelCandidate> { it.score }.thenBy { it.channel.name })
        .take(24)
    }

    private fun leagueKeywordsFor(leagueRaw: String, teamName: String): List<Pair<String, Int>> {
      val lg = normalizeSearch(leagueRaw)
      val tm = normalizeSearch(teamName)
      return when {
        lg.contains("premier league") || lg.contains("english") -> listOf(
          "k+sport" to 74,
          "k+ sport" to 74,
          "bein sports 1" to 72,
          "bein sports" to 68,
          "match! premier" to 70,
          "setanta" to 68,
          "sky sports" to 68,
          "tnt sports" to 66,
          "usa network" to 66,
          "nbc" to 64,
          "espn" to 62,
          "on sports" to 58,
          "360" to 52,
        )
        lg.contains("champions league") -> listOf(
          "360 c1" to 76,
          "bein sports 1" to 72,
          "bein sports" to 68,
          "cbs sports golazo" to 68,
          "tnt sports" to 68,
          "dazn" to 65,
          "espn" to 62,
          "setanta" to 60,
        )
        lg.contains("europa league") -> listOf(
          "360 c2" to 76,
          "bein sports" to 70,
          "cbs sports golazo" to 68,
          "tnt sports" to 68,
          "dazn" to 64,
          "espn" to 60,
        )
        lg.contains("conference league") -> listOf(
          "360 c3" to 76,
          "bein sports" to 68,
          "cbs sports golazo" to 66,
          "tnt sports" to 66,
        )
        lg.contains("bundesliga") -> listOf(
          "360 bundesliga" to 78,
          "on sports" to 68,
          "espn" to 64,
          "bein sports" to 62,
          "setanta" to 60,
          "sky" to 58,
        )
        lg.contains("la liga") || lg.contains("laliga") || lg.contains("spanish") -> listOf(
          "sctv" to 72,
          "espn" to 68,
          "bein sports" to 68,
          "dazn" to 66,
          "setanta" to 62,
        )
        lg.contains("serie a") || lg.contains("italian") -> listOf(
          "on sports" to 74,
          "cbs sports golazo" to 68,
          "tnt sports" to 66,
          "dazn" to 66,
          "bein sports" to 64,
          "setanta" to 62,
        )
        lg.contains("ligue 1") || lg.contains("french") -> listOf(
          "on sports" to 72,
          "bein sports" to 72,
          "dazn" to 64,
        )
        lg.contains("fa cup") || lg.contains("efl") || lg.contains("carabao") -> listOf(
          "bein sports" to 70,
          "espn" to 68,
          "sky sports" to 68,
          "tnt sports" to 66,
          "on sports" to 62,
          "vtv" to 58,
        )
        tm.contains("vietnam") || lg.contains("afc") || lg.contains("aff") || lg.contains("asian") || lg.contains("world cup") -> listOf(
          "vtv5" to 78,
          "vtv2" to 76,
          "vtv6" to 74,
          "vtv3" to 72,
          "360 the thao" to 70,
          "htv sports" to 68,
          "on sports" to 68,
          "fifa+" to 62,
        )
        else -> listOf(
          "360 c1" to 64,
          "360 bundesliga" to 62,
          "bein sports" to 64,
          "on sports" to 60,
          "espn" to 58,
          "setanta" to 56,
          "tnt sports" to 56,
        )
      }
    }
  }
}
