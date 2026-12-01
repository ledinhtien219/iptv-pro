package com.turboiptv.app.data

import com.turboiptv.app.model.Channel
import java.text.Normalizer
import java.util.Locale

object VoiceChannelMatcher {

  private val fillerWords = listOf(
    "mo kenh",
    "bat kenh",
    "xem kenh",
    "chuyen kenh",
    "phat kenh",
    "kenh so",
    "kenh",
    "mo",
    "bat",
    "xem",
    "phat",
    "tren iptv pro",
    "iptv pro",
    "tren turboiptv",
    "tren turbo iptv",
    "turboiptv",
    "tivi",
    "tv",
  )

  private val vietnameseDigits = listOf(
    "muoi lam" to "15",
    "muoi bon" to "14",
    "muoi ba" to "13",
    "muoi hai" to "12",
    "muoi mot" to "11",
    "muoi" to "10",
    "chin" to "9",
    "tam" to "8",
    "bay" to "7",
    "sau" to "6",
    "nam" to "5",
    "bon" to "4",
    "tu" to "4",
    "ba" to "3",
    "hai" to "2",
    "mot" to "1",
    "khong" to "0",
  )

  /**
   * Matches a spoken or typed Vietnamese channel query (e.g. "mở kênh VTV một", "HTV 7", "an ninh", "số 3")
   * against the available channel list.
   */
  fun findBestMatch(query: String, channels: List<Channel>): Channel? {
    if (query.isBlank() || channels.isEmpty()) return null

    val cleaned = normalizeSpokenVietnamese(query)
    if (cleaned.isBlank()) return null

    // 1. Check direct channel number request ("so 5", "kenh 12", or pure digits "3")
    val pureNumber = cleaned.removePrefix("so ").trim().toIntOrNull()
    if (pureNumber != null && pureNumber in 1..channels.size) {
      return channels[pureNumber - 1]
    }

    val compactQuery = cleaned.replace(" ", "")
    val queryTokens = cleaned.split(" ").filter { it.isNotBlank() }

    var bestChannel: Channel? = null
    var bestScore = 0

    for (ch in channels) {
      val normName = stripDiacritics(ch.name)
        .replace(Regex("""\([^)]*\)"""), " ")
        .replace(Regex("""\[[^\]]*]"""), " ")
        .replace(Regex("""[^a-z0-9+ ]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
      val compactName = normName.replace(" ", "")
      val shortName = normName
        .replace(Regex("""\b(hd|fhd|sd|4k|uhd)\b"""), "")
        .replace(Regex("""\s+"""), " ")
        .trim()
      val compactShort = shortName.replace(" ", "")

      val score = when {
        compactShort == compactQuery || compactName == compactQuery -> 1000
        compactShort.startsWith(compactQuery) && compactQuery.length >= 2 -> 850 - (compactShort.length - compactQuery.length)
        compactName.startsWith(compactQuery) && compactQuery.length >= 2 -> 800 - (compactName.length - compactQuery.length)
        normName.contains(cleaned) && cleaned.length >= 2 -> 700 - (normName.length - cleaned.length)
        compactName.contains(compactQuery) && compactQuery.length >= 2 -> 650 - (compactName.length - compactQuery.length)
        else -> {
          val matchedTokens = queryTokens.count { token ->
            token.length >= 2 && (normName.contains(token) || compactName.contains(token))
          }
          if (matchedTokens > 0 && matchedTokens == queryTokens.size) {
            500 + matchedTokens * 30 - normName.length
          } else if (matchedTokens > 0) {
            matchedTokens * 120 - normName.length
          } else {
            0
          }
        }
      }

      if (score > bestScore) {
        bestScore = score
        bestChannel = ch
      }
    }

    return if (bestScore >= 120) bestChannel else null
  }

  fun normalizeSpokenVietnamese(raw: String): String {
    var s = stripDiacritics(raw)
      .replace(Regex("""[^a-z0-9+ ]"""), " ")
      .replace(Regex("""\s+"""), " ")
      .trim()

    // Common phonetic pronunciations in Vietnamese speech recognition
    s = s
      .replace(Regex("""\bve te ve\b"""), "vtv")
      .replace(Regex("""\bhat te ve\b"""), "htv")
      .replace(Regex("""\bes xe te ve\b"""), "sctv")
      .replace(Regex("""\bve te xe\b"""), "vtc")
      .replace(Regex("""\bka cong\b"""), "k+")

    // Replace Vietnamese spoken numbers
    for ((word, digit) in vietnameseDigits) {
      s = s.replace(Regex("""\b$word\b"""), digit)
    }

    // Remove leading/trailing voice command filler words (except "tv" if query is something like "an ninh tv")
    for (filler in fillerWords) {
      if (filler == "tv") continue
      s = s.replace(Regex("""\b$filler\b"""), " ")
    }

    // Merge letter-prefix + space + digits: "vtv 3" -> "vtv3", "htv 7" -> "htv7", "sctv 14" -> "sctv14"
    s = s.replace(Regex("""\b(vtv|htv|htvc|sctv|vtc|thvl)\s+(\d+)\b"""), "$1$2")
    return s.replace(Regex("""\s+"""), " ").trim()
  }

  private fun stripDiacritics(input: String): String {
    val normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
    return normalized
      .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
      .replace('đ', 'd')
      .replace('Đ', 'D')
      .lowercase(Locale.ROOT)
  }
}
