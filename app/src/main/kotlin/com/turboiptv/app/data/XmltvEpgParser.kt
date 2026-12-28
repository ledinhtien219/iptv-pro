package com.turboiptv.app.data

import com.turboiptv.app.model.Channel
import com.turboiptv.app.model.ChannelEpgStatus
import com.turboiptv.app.model.EpgProgram
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.BufferedInputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream
import javax.xml.parsers.SAXParserFactory

object XmltvEpgParser {

  private const val WINDOW_PAST_MS = 3 * 60 * 60 * 1000L
  private const val WINDOW_FUTURE_MS = 14 * 60 * 60 * 1000L

  fun parse(rawStream: InputStream, nowMs: Long = System.currentTimeMillis()): Map<String, List<EpgProgram>> {
    val buffered = BufferedInputStream(rawStream, 8192)
    buffered.mark(2)
    val b0 = buffered.read()
    val b1 = buffered.read()
    buffered.reset()

    val isGzip = (b0 == 0x1F && b1 == 0x8B)
    val input = if (isGzip) GZIPInputStream(buffered) else buffered

    val minEnd = nowMs - WINDOW_PAST_MS
    val maxStart = nowMs + WINDOW_FUTURE_MS

    val programsByKey = mutableMapOf<String, MutableList<EpgProgram>>()
    val displayNamesByChannelId = mutableMapOf<String, MutableSet<String>>()

    val handler = object : DefaultHandler() {
      private var inChannel = false
      private var channelTagId: String? = null
      private var inProgramme = false
      private var currentChannelId: String? = null
      private var currentStartMs = 0L
      private var currentEndMs = 0L
      private var currentTitle = ""
      private var currentDesc = ""
      private var captureTag: String? = null
      private val textBuf = StringBuilder()

      override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
        val tag = (localName?.takeIf { it.isNotBlank() } ?: qName.orEmpty()).lowercase(Locale.ROOT)
        when (tag) {
          "channel" -> {
            inChannel = true
            channelTagId = attributes?.getValue("id")?.trim()
          }

          "display-name" -> {
            if (inChannel && !channelTagId.isNullOrBlank()) {
              captureTag = "display-name"
              textBuf.setLength(0)
            }
          }

          "programme" -> {
            val ch = attributes?.getValue("channel")?.trim()
            val start = parseXmltvTime(attributes?.getValue("start"))
            val stop = parseXmltvTime(attributes?.getValue("stop"))
            if (!ch.isNullOrBlank() && start > 0L && stop > start && stop >= minEnd && start <= maxStart) {
              inProgramme = true
              currentChannelId = ch
              currentStartMs = start
              currentEndMs = stop
              currentTitle = ""
              currentDesc = ""
            } else {
              inProgramme = false
            }
          }

          "title" -> {
            if (inProgramme && currentTitle.isEmpty()) {
              captureTag = "title"
              textBuf.setLength(0)
            }
          }

          "desc" -> {
            if (inProgramme && currentDesc.isEmpty()) {
              captureTag = "desc"
              textBuf.setLength(0)
            }
          }
        }
      }

      override fun characters(ch: CharArray?, start: Int, length: Int) {
        if (captureTag != null && ch != null) {
          textBuf.append(ch, start, length)
        }
      }

      override fun endElement(uri: String?, localName: String?, qName: String?) {
        val tag = (localName?.takeIf { it.isNotBlank() } ?: qName.orEmpty()).lowercase(Locale.ROOT)
        when (tag) {
          "display-name" -> {
            val id = channelTagId
            if (captureTag == "display-name" && !id.isNullOrBlank()) {
              val dn = textBuf.toString().trim()
              if (dn.isNotBlank()) {
                displayNamesByChannelId.getOrPut(id) { mutableSetOf() }.add(normalizeKey(dn))
              }
            }
            captureTag = null
          }

          "title" -> {
            if (captureTag == "title") {
              currentTitle = textBuf.toString().trim()
            }
            captureTag = null
          }

          "desc" -> {
            if (captureTag == "desc") {
              currentDesc = textBuf.toString().trim()
            }
            captureTag = null
          }

          "channel" -> {
            inChannel = false
            channelTagId = null
          }

          "programme" -> {
            val chId = currentChannelId
            if (inProgramme && !chId.isNullOrBlank() && currentTitle.isNotBlank()) {
              val prog = EpgProgram(
                channelId = chId,
                title = currentTitle,
                description = currentDesc,
                startTimeMs = currentStartMs,
                endTimeMs = currentEndMs,
              )
              val primaryKey = normalizeKey(chId)
              programsByKey.getOrPut(primaryKey) { mutableListOf() }.add(prog)
              displayNamesByChannelId[chId]?.forEach { aliasKey ->
                if (aliasKey != primaryKey) {
                  programsByKey.getOrPut(aliasKey) { mutableListOf() }.add(prog)
                }
              }
            }
            inProgramme = false
            currentChannelId = null
          }
        }
      }
    }

    val saxParser = SAXParserFactory.newInstance().newSAXParser()
    saxParser.parse(input, handler)
    return programsByKey.mapValues { (_, list) -> list.sortedBy { it.startTimeMs } }
  }

  fun findStatusForChannel(
    channel: Channel,
    epgIndex: Map<String, List<EpgProgram>>,
    nowMs: Long = System.currentTimeMillis(),
  ): ChannelEpgStatus? {
    val programs = programsForChannel(channel, epgIndex) ?: return null
    val current = programs.firstOrNull { it.isActiveAt(nowMs) }
    val next = programs.firstOrNull { it.startTimeMs >= (current?.endTimeMs ?: nowMs) }
    return if (current != null || next != null) ChannelEpgStatus(current, next) else null
  }

  /**
   * Returns all indexed EPG programs for [channel] (within the parsed time window).
   */
  fun programsForChannel(
    channel: Channel,
    epgIndex: Map<String, List<EpgProgram>>,
  ): List<EpgProgram>? {
    if (epgIndex.isEmpty()) return null
    val candidates = buildList {
      channel.tvgId?.takeIf { it.isNotBlank() }?.let {
        add(normalizeKey(it))
        add(normalizeKey(it.substringBefore('@')))
        add(normalizeKey(it.substringBefore('.')))
      }
      add(normalizeKey(channel.name))
      val cleanName = channel.name
        .replace(Regex("""\([^)]*\)"""), "")
        .replace(Regex("""\[[^\]]*]"""), "")
        .replace(Regex("""\b(HD|FHD|SD|4K|UHD|1080p|720p|480p)\b""", RegexOption.IGNORE_CASE), "")
      add(normalizeKey(cleanName))
    }.distinct()

    return candidates.firstNotNullOfOrNull { epgIndex[it] }
  }

  /**
   * Searches current and upcoming EPG program titles/descriptions of [channel] for any of [searchTerms].
   * Prioritizes currently airing programs over upcoming ones.
   */
  fun findMatchingProgram(
    channel: Channel,
    epgIndex: Map<String, List<EpgProgram>>,
    searchTerms: List<String>,
    nowMs: Long = System.currentTimeMillis(),
  ): EpgProgram? {
    if (epgIndex.isEmpty() || searchTerms.isEmpty()) return null
    val programs = programsForChannel(channel, epgIndex) ?: return null
    val normalizedTerms = searchTerms
      .map { it.trim().lowercase(Locale.ROOT) }
      .filter { it.length >= 2 }
      .distinct()
    if (normalizedTerms.isEmpty()) return null

    fun matches(prog: EpgProgram): Boolean {
      val hay = "${prog.title} ${prog.description}".lowercase(Locale.ROOT)
      return normalizedTerms.any { term ->
        if (term.length <= 3) {
          // Short team codes like "mu" or "mc" require word boundaries so we don't match "music"
          Regex("""\b${Regex.escape(term)}\b""").containsMatchIn(hay)
        } else {
          hay.contains(term)
        }
      }
    }

    // Prefer a currently airing match first, then the earliest upcoming match
    val activeMatch = programs.firstOrNull { it.isActiveAt(nowMs) && matches(it) }
    if (activeMatch != null) return activeMatch
    return programs.firstOrNull { it.endTimeMs >= nowMs && matches(it) }
  }

  fun normalizeKey(raw: String): String {
    return raw.lowercase(Locale.ROOT)
      .replace(Regex("""[^a-z0-9]"""), "")
  }

  fun parseXmltvTime(raw: String?): Long {
    if (raw.isNullOrBlank()) return 0L
    val trimmed = raw.trim()
    val formats = listOf(
      "yyyyMMddHHmmss Z",
      "yyyyMMddHHmmssZ",
      "yyyyMMddHHmmss",
    )
    for (pattern in formats) {
      try {
        val sdf = SimpleDateFormat(pattern, Locale.US).apply {
          timeZone = TimeZone.getTimeZone("UTC")
        }
        val date = sdf.parse(trimmed)
        if (date != null) return date.time
      } catch (_: Exception) {
      }
    }
    return 0L
  }
}
