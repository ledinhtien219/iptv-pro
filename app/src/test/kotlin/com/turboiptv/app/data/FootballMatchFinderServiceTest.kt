package com.turboiptv.app.data

import com.turboiptv.app.model.Channel
import com.turboiptv.app.model.ChannelHealth
import com.turboiptv.app.model.EpgProgram
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FootballMatchFinderServiceTest {

  private val sampleCatalog = listOf(
    Channel(id = "mutv", name = "MUTV (720p)", streamUrl = "https://ex.com/mutv.m3u8", group = "Chuyên Bóng Đá & CLB"),
    Channel(id = "bein1", name = "beIN Sports 1 France (720p)", streamUrl = "https://ex.com/bein1.m3u8", group = "Giải Hàng Đầu Châu Âu", healthStatus = ChannelHealth.ONLINE),
    Channel(id = "sky", name = "Sky Sports Premier League", streamUrl = "https://ex.com/sky.m3u8", group = "Giải Hàng Đầu Châu Âu"),
    Channel(id = "music", name = "ON Music (1080p)", streamUrl = "https://ex.com/music.m3u8", group = "ON / VTVcab"),
    Channel(id = "c1", name = "360 C1 Châu Âu", streamUrl = "https://ex.com/c1.m3u8", group = "Bóng Đá Việt Nam"),
  )

  @Test
  fun resolveKnownTeam_understandsVietnameseAndEnglishShortcuts() {
    assertEquals("Manchester United", FootballMatchFinderService.resolveKnownTeam("MU")?.canonicalName)
    assertEquals("Manchester United", FootballMatchFinderService.resolveKnownTeam("man utd")?.canonicalName)
    assertEquals("Manchester United", FootballMatchFinderService.resolveKnownTeam("Quỷ đỏ")?.canonicalName)
    assertEquals("Vietnam", FootballMatchFinderService.resolveKnownTeam("Việt Nam")?.canonicalName)
    assertEquals("Barcelona", FootballMatchFinderService.resolveKnownTeam("Barca")?.canonicalName)
  }

  @Test
  fun findMatchingProgram_matchesMuWithoutFalsePositiveOnMusic() {
    val now = 1_700_000_000_000L
    val epgIndex = mapOf(
      XmltvEpgParser.normalizeKey("beIN Sports 1 France") to listOf(
        EpgProgram("bein1", "Premier League Live: Man United vs Sunderland", "", now - 10_000L, now + 3_600_000L),
      ),
      XmltvEpgParser.normalizeKey("ON Music") to listOf(
        EpgProgram("music", "Top 40 Music Hits", "Pop music video", now - 10_000L, now + 3_600_000L),
      ),
    )

    val terms = FootballMatchFinderService.expandEpgSearchTerms("MU")
    assertNotNull(XmltvEpgParser.findMatchingProgram(sampleCatalog[1], epgIndex, terms, now))
    assertNull(XmltvEpgParser.findMatchingProgram(sampleCatalog[3], epgIndex, terms, now))
  }

  @Test
  fun matchChannelsInCatalog_prioritizesEpgThenBroadcasterThenClubThenLeague() {
    val now = 1_700_000_000_000L
    val fixture = MatchFixtureInfo(
      eventId = "2494170",
      title = "Manchester United vs Sunderland",
      homeTeam = "Manchester United",
      awayTeam = "Sunderland",
      league = "English Premier League",
      kickoffEpochMs = now + 1_800_000L,
      tvStations = listOf("Sky Sports Premier League"),
    )
    val epgIndex = mapOf(
      XmltvEpgParser.normalizeKey("beIN Sports 1 France") to listOf(
        EpgProgram("bein1", "Live: Manchester United vs Sunderland", "", now - 5_000L, now + 5_000_000L),
      ),
    )

    val preset = FootballMatchFinderService.resolveKnownTeam("MU")!!
    val ranked = FootballMatchFinderService.matchChannelsInCatalog(
      teamName = preset.canonicalName,
      aliases = FootballMatchFinderService.expandEpgSearchTerms("MU"),
      clubKeywords = preset.clubChannelKeywords,
      fixture = fixture,
      catalog = sampleCatalog,
      epgIndex = epgIndex,
      nowMs = now,
    )

    assertEquals("bein1", ranked[0].channel.id)
    assertEquals(MatchChannelReasonType.EPG_EXACT, ranked[0].reasonType)
    assertEquals("sky", ranked[1].channel.id)
    assertEquals(MatchChannelReasonType.BROADCASTER_MATCH, ranked[1].reasonType)
    assertEquals("mutv", ranked[2].channel.id)
    assertEquals(MatchChannelReasonType.CLUB_CHANNEL, ranked[2].reasonType)
  }

  @Test
  fun matchChannelsInCatalog_doesNotFalseMatchStanSportToUzbekistanOrTurkmenistan() {
    val catalogWithStans = sampleCatalog + listOf(
      Channel(id = "uzb", name = "Sport (Uzbekistan) (1080p)", streamUrl = "https://ex.com/uzb.m3u8", group = "Bóng Đá Châu Á & Ả Rập"),
      Channel(id = "tkm", name = "Turkmenistan Sport (406p)", streamUrl = "https://ex.com/tkm.m3u8", group = "Bóng Đá Châu Á & Ả Rập"),
    )
    val fixture = MatchFixtureInfo(
      eventId = "2494170",
      title = "Manchester United vs Sunderland",
      homeTeam = "Manchester United",
      awayTeam = "Sunderland",
      league = "English Premier League",
      kickoffEpochMs = 1_700_000_000_000L,
      tvStations = listOf("Sky Sport 3 NZ", "Stan Sport AU"),
    )
    val preset = FootballMatchFinderService.resolveKnownTeam("MU")!!
    val ranked = FootballMatchFinderService.matchChannelsInCatalog(
      teamName = preset.canonicalName,
      aliases = FootballMatchFinderService.expandEpgSearchTerms("MU"),
      clubKeywords = preset.clubChannelKeywords,
      fixture = fixture,
      catalog = catalogWithStans,
      epgIndex = emptyMap(),
    )
    // Top channels must be beIN Sports & MUTV, NOT Uzbekistan/Turkmenistan!
    assertEquals("bein1", ranked[0].channel.id)
    assertEquals("mutv", ranked[1].channel.id)
  }
}
