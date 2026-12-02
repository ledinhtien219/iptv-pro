package com.turboiptv.app.data

import com.turboiptv.app.model.Channel
import com.turboiptv.app.model.SourceLanguage
import com.turboiptv.app.model.TargetLanguage
import com.turboiptv.app.translation.GeminiLiveTranslationEngine
import com.turboiptv.app.translation.GroqWhisperTranslationEngine
import com.turboiptv.app.translation.LiveTranslationCoordinator
import com.turboiptv.app.translation.LiveTranslatorService
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class M3uParserTest {

  @Test
  fun parseStandardM3uPlaylist_extractsHeadersEpgAndSmartBranches() {
    val sample = """
      #EXTM3U url-tvg="https://epg.example.com/vn.xml.gz"
      #EXTINF:-1 tvg-id="VTV3.vn@HD" tvg-logo="https://img.example.com/vtv3.png" group-title="Undefined",VTV3 HD (1080p)
      #EXTVLCOPT:http-user-agent=CustomAgent/2.0
      #EXTVLCOPT:http-referrer=https://vtvgo.vn/
      https://stream.example.com/vtv3/index.m3u8
      #EXTINF:-1 group-title="Undefined",SCTV14 (720p)
      https://stream.example.com/sctv14/master.m3u8|Referer=https://sctv.vn&User-Agent=PipeUA/1.0
    """.trimIndent()

    val parsed = M3uParser.parseWithMetadata(sample, smartBranching = true)
    assertEquals("https://epg.example.com/vn.xml.gz", parsed.epgUrl)
    assertEquals(2, parsed.channels.size)

    val ch1 = parsed.channels[0]
    assertEquals("VTV3 HD (1080p)", ch1.name)
    assertEquals("VTV3.vn@HD", ch1.tvgId)
    assertEquals("VTV", ch1.group)
    assertEquals("CustomAgent/2.0", ch1.userAgent)
    assertEquals("https://vtvgo.vn/", ch1.referer)

    val ch2 = parsed.channels[1]
    assertEquals("SCTV", ch2.group)
    assertEquals("https://stream.example.com/sctv14/master.m3u8", ch2.streamUrl)
    assertEquals("PipeUA/1.0", ch2.userAgent)
    assertEquals("https://sctv.vn", ch2.referer)
  }

  @Test
  fun exportAndReparse_roundTripsChannelsAndHeaders() {
    val sampleChannels = listOf(
      Channel(
        id = "ch1",
        name = "VTV1 HD",
        streamUrl = "https://example.com/vtv1.m3u8",
        group = "VTV",
        tvgId = "VTV1.vn",
        userAgent = "TurboUA/1.0",
        referer = "https://vtv.vn/",
      ),
      Channel(
        id = "ch2",
        name = "HTV7 HD",
        streamUrl = "https://example.com/htv7.m3u8",
        group = "HTV & HTVC",
      ),
    )
    val exported = M3uParser.export(sampleChannels, epgUrl = "https://example.com/epg.xml")
    assertTrue(exported.startsWith("#EXTM3U"))

    val reparsed = M3uParser.parseWithMetadata(exported)
    assertEquals("https://example.com/epg.xml", reparsed.epgUrl)
    assertEquals(2, reparsed.channels.size)
    assertEquals("https://vtv.vn/", reparsed.channels[0].referer)
    assertEquals("TurboUA/1.0", reparsed.channels[0].userAgent)
  }

  @Test
  fun xmltvParser_parsesActiveProgramAndMatchesChannel() {
    val nowMs = XmltvEpgParser.parseXmltvTime("20261126100000 +0700")
    val xml = """
      <?xml version="1.0" encoding="UTF-8"?>
      <tv>
        <channel id="VTV3.vn">
          <display-name>VTV3 HD</display-name>
        </channel>
        <programme start="20261126093000 +0700" stop="20261126110000 +0700" channel="VTV3.vn">
          <title>Đường lên đỉnh Olympia</title>
        </programme>
      </tv>
    """.trimIndent()

    val index = XmltvEpgParser.parse(ByteArrayInputStream(xml.toByteArray()), nowMs = nowMs)
    val ch = Channel(id = "1", name = "VTV3 HD (720p)", streamUrl = "https://x.m3u8", tvgId = "VTV3.vn@HD")
    val status = XmltvEpgParser.findStatusForChannel(ch, index, nowMs = nowMs)
    assertNotNull(status?.current)
    assertEquals("Đường lên đỉnh Olympia", status?.current?.title)
  }

  @Test
  fun voiceChannelMatcher_matchesVietnameseSpokenQueriesAndNumbers() {
    val list = listOf(
      Channel(id = "1", name = "VTV1 HD (720p)", streamUrl = "https://1.m3u8"),
      Channel(id = "2", name = "VTV3 HD (720p)", streamUrl = "https://2.m3u8"),
      Channel(id = "3", name = "HTV7 (720p)", streamUrl = "https://3.m3u8"),
      Channel(id = "4", name = "An Ninh TV HD (1080p)", streamUrl = "https://4.m3u8"),
    )

    assertEquals("2", VoiceChannelMatcher.findBestMatch("mở kênh VTV ba", list)?.id)
    assertEquals("1", VoiceChannelMatcher.findBestMatch("vê tê vê một", list)?.id)
    assertEquals("3", VoiceChannelMatcher.findBestMatch("bật HTV 7 trên TurboIPTV", list)?.id)
    assertEquals("4", VoiceChannelMatcher.findBestMatch("xem an ninh", list)?.id)
    assertEquals("3", VoiceChannelMatcher.findBestMatch("kênh số 3", list)?.id)
  }

  @Test
  fun liveTranslator_parsesGoogleGtxResponseAndSanitizesCaptions() {
    val service = LiveTranslatorService(OkHttpClient())
    val gtxPayload = """
      [[["Chào mừng đến với IPTV PRO! ","Welcome to IPTV PRO! ",null,null,10],["Dịch thuật đang chạy.","Translation is running.",null,null,10]],null,"en"]
    """.trimIndent()

    val res = service.parseGoogleGtxResponse(gtxPayload)
    assertEquals("Chào mừng đến với IPTV PRO! Dịch thuật đang chạy.", res.translatedText)
    assertEquals("en", res.detectedSourceLang)

    val cleaned = LiveTranslatorService.sanitizeCaptionText("<i>[Music]</i>  Hello   <b>World</b>!  ")
    assertEquals("Hello World!", cleaned)

    assertTrue(LiveTranslatorService.looksVietnamese("Xin chào các bạn đang xem truyền hình"))
    assertFalse(LiveTranslatorService.looksVietnamese("Breaking news from London tonight"))

    val longSpeech = (1..25).joinToString(" ") { "word$it" }
    val windowed = LiveTranslationCoordinator.tailWindowForCaption(longSpeech, maxWords = 10)
    assertTrue(windowed.startsWith("…"))
    assertTrue(windowed.endsWith("word25"))
    assertFalse(windowed.contains("word1 "))
  }

  @Test
  fun iptvDiscovery_filtersGlobalChannelsAndValidatesPresets() {
    assertTrue(IptvDiscoveryService.catalogPresets.size >= 15)
    assertEquals(
      IptvDiscoveryService.catalogPresets.size,
      IptvDiscoveryService.catalogPresets.map { it.id }.distinct().size,
    )
    assertTrue(IptvDiscoveryService.catalogPresets.all { it.url.startsWith("https://") })

    val sample = listOf(
      Channel(id = "1", name = "FIFA+ (720p) [Geo-blocked]", streamUrl = "https://a.m3u8", group = "Sports", resolutionBadge = "720p"),
      Channel(id = "2", name = "FIFA+ (1080p)", streamUrl = "https://b.m3u8", group = "Sports", resolutionBadge = "1080p"),
      Channel(id = "3", name = "Real Madrid TV (1080p)", streamUrl = "https://c.m3u8", group = "Sports", resolutionBadge = "1080p"),
    )
    val matches = IptvDiscoveryService.filterGlobalChannels(sample, "fifa")
    assertEquals(2, matches.size)
    // Non-geo-blocked 1080p channel must rank first
    assertEquals("2", matches[0].id)
  }

  @Test
  fun smartBroadcasterSplitting_splitsInternationalAndAutoClustersUnknownNetworks() {
    val sample = listOf(
      Channel(id = "1", name = "FIFA+ (1080p)", streamUrl = "https://1.m3u8", group = "Thể thao"),
      Channel(id = "2", name = "Eurosport 1 (1080p)", streamUrl = "https://2.m3u8", group = "Thể thao"),
      Channel(id = "3", name = "beIN SPORTS XTRA (1080p)", streamUrl = "https://3.m3u8", group = "Thể thao"),
      Channel(id = "4", name = "MUTV (720p)", streamUrl = "https://4.m3u8", group = "Thể thao"),
      Channel(id = "5", name = "Bicolor+ Sport 1", streamUrl = "https://5.m3u8", group = "Thể thao"),
      Channel(id = "6", name = "Bicolor+ Sport 2", streamUrl = "https://6.m3u8", group = "Thể thao"),
      Channel(id = "7", name = "Bicolor+ Sport 3", streamUrl = "https://7.m3u8", group = "Thể thao"),
      Channel(id = "8", name = "Random Indie Cup", streamUrl = "https://8.m3u8", group = "Thể thao"),
    )

    val split = M3uParser.applyBroadcasterSplitting(sample, enabled = true)
    assertEquals("FIFA+", split[0].group)
    assertEquals("Eurosport", split[1].group)
    assertEquals("beIN Sports", split[2].group)
    assertEquals("CLB Bóng đá", split[3].group)
    // 3+ channels with same custom brand prefix automatically form their own broadcaster branch
    assertEquals("Bicolor+", split[4].group)
    assertEquals("Bicolor+", split[5].group)
    assertEquals("Bicolor+", split[6].group)
    // Single isolated channel stays neatly in generic bucket
    assertEquals("Thể thao", split[7].group)

    // Curated 5 football branches must NEVER be overwritten by smart broadcaster splitting
    val curated = listOf(
      Channel(id = "c1", name = "beIN Sports 1 France (720p)", streamUrl = "https://c1.m3u8", group = "Giải Hàng Đầu Châu Âu"),
      Channel(id = "c2", name = "Real Madrid TV (1080p)", streamUrl = "https://c2.m3u8", group = "Chuyên Bóng Đá & CLB"),
      Channel(id = "c3", name = "VTV3 HD (720p)", streamUrl = "https://c3.m3u8", group = "Bóng Đá Việt Nam"),
    )
    val preserved = M3uParser.applyBroadcasterSplitting(curated, enabled = true)
    assertEquals("Giải Hàng Đầu Châu Âu", preserved[0].group)
    assertEquals("Chuyên Bóng Đá & CLB", preserved[1].group)
    assertEquals("Bóng Đá Việt Nam", preserved[2].group)
  }

  @Test
  fun autoTranslationRouting_routesVietnameseToEnglishAndForeignToVietnamese() {
    // Vietnamese channels -> auto listen vi-VN and translate to English
    assertEquals(
      TargetLanguage.ENGLISH,
      LiveTranslationCoordinator.resolveAutoTargetLanguage(TargetLanguage.AUTO, "VTV1 HD (720p)", "VTV"),
    )
    assertEquals(
      "vi-VN",
      LiveTranslationCoordinator.resolveAutoSpeechLocale(SourceLanguage.AUTO, "HTV7 HD", "HTV & HTVC"),
    )

    // Foreign sports / international channels -> auto detect language and translate to Vietnamese
    assertEquals(
      TargetLanguage.VIETNAMESE,
      LiveTranslationCoordinator.resolveAutoTargetLanguage(TargetLanguage.AUTO, "MUTV (720p)", "CLB Bóng đá"),
    )
    assertEquals(
      "es-ES",
      LiveTranslationCoordinator.resolveAutoSpeechLocale(SourceLanguage.AUTO, "beIN SPORTS XTRA en Espanol (1080p)", "beIN Sports"),
    )
    assertEquals(
      TargetLanguage.VIETNAMESE,
      LiveTranslationCoordinator.resolveAutoTargetLanguage(TargetLanguage.AUTO, "Asian Food Network", "Quốc tế VN"),
    )

    // Spanish / French / Portuguese / Italian diacritics must NEVER be misdetected as Vietnamese!
    assertFalse(LiveTranslatorService.looksVietnamese("el árbitro después de la asistencia al bar"))
    assertFalse(LiveTranslatorService.looksVietnamese("Téléfoot Cinéma français à Paris"))
    assertFalse(LiveTranslatorService.looksVietnamese("Futebol São Paulo televisão"))
    assertTrue(LiveTranslatorService.looksVietnamese("Đài truyền hình Việt Nam trực tiếp"))
    assertEquals(
      TargetLanguage.VIETNAMESE,
      LiveTranslationCoordinator.resolveAutoTargetLanguage(TargetLanguage.AUTO, "beIN SPORTS XTRA en Español", "beIN Sports"),
    )
    assertEquals(
      "es-ES",
      LiveTranslationCoordinator.resolveAutoSpeechLocale(SourceLanguage.AUTO, "beIN SPORTS XTRA en Español", "beIN Sports"),
    )
  }

  @Test
  fun aiEngines_wavHeaderVadAndGeminiSetupFrameAreValid() {
    // 1. Groq WAV header wrapper produces valid 44-byte RIFF/WAVE header for 16kHz mono PCM16
    val pcm = ByteArray(640) { idx -> if (idx % 2 == 0) 0x00 else 0x10 } // non-zero amplitude (~4096)
    val wav = GroqWhisperTranslationEngine.wrapPcm16kMonoAsWav(pcm)
    assertEquals(44 + pcm.size, wav.size)
    assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
    assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
    assertEquals("fmt ", String(wav, 12, 4, Charsets.US_ASCII))
    assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))

    // 2. VAD RMS distinguishes silence vs speech
    assertEquals(0.0, GroqWhisperTranslationEngine.computePcm16Rms(ByteArray(320)), 0.01)
    assertTrue(GroqWhisperTranslationEngine.computePcm16Rms(pcm) > 1000.0)

    // 3. Whisper language normalization & hallucination filtering
    assertEquals("es", GroqWhisperTranslationEngine.normalizeWhisperLanguageCode("Spanish"))
    assertEquals("vi", GroqWhisperTranslationEngine.normalizeWhisperLanguageCode("Vietnamese"))
    assertTrue(GroqWhisperTranslationEngine.isLikelyWhisperHallucination("Thank you for watching."))
    assertFalse(GroqWhisperTranslationEngine.isLikelyWhisperHallucination("Mbappe scores from the penalty spot"))

    // 4. Gemini Live WebSocket setup JSON includes model, AUDIO modality, outputAudioTranscription, and channel context
    val setupJson = GeminiLiveTranslationEngine.buildSetupFrame(
      modelName = GeminiLiveTranslationEngine.LIVE_MODEL_CANDIDATES.first(),
      cfg = GeminiLiveTranslationEngine.SessionConfig(
        apiKey = "test-key",
        channelName = "beIN SPORTS XTRA",
        channelGroup = "beIN Sports",
        sourceHint = "Auto-detect foreign language",
        targetLanguage = TargetLanguage.VIETNAMESE,
        playNativeAudio = true,
        showSubtitles = true,
      ),
    )
    assertTrue(setupJson.contains("gemini-2.5-flash-native-audio"))
    assertTrue(setupJson.contains("outputAudioTranscription"))
    assertTrue(setupJson.contains("NO_INTERRUPTION"))
    assertTrue(setupJson.contains("\"disabled\":true"))
    assertTrue(setupJson.contains("\"thinkingBudget\":0"))
    assertTrue(setupJson.contains("beIN SPORTS XTRA"))
    assertTrue(setupJson.contains("Tiếng Việt"))

    // 5. Overlap word deduplication prevents repeated boundary words between Groq Whisper chunks
    assertEquals(
      "scores a brilliant goal in the top corner",
      GroqWhisperTranslationEngine.dedupeOverlapWords(
        "Mbappe takes the ball and",
        "the ball and scores a brilliant goal in the top corner",
      ),
    )

    // 6. Speech phrase deduplication prevents repeating identical or tail-overlapping voiceover sentences
    assertTrue(
      LiveTranslationCoordinator.isDuplicateSpeechPhrase(
        "Bàn thắng tuyệt đẹp của Mbappe!",
        "bàn thắng tuyệt đẹp của mbappe",
      ),
    )
    assertFalse(
      LiveTranslationCoordinator.isDuplicateSpeechPhrase(
        "Bàn thắng tuyệt đẹp của Mbappe",
        "Trọng tài đang kiểm tra VAR",
      ),
    )
  }
}
