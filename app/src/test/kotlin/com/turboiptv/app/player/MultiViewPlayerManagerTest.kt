package com.turboiptv.app.player

import com.turboiptv.app.model.Channel
import com.turboiptv.app.model.MultiViewFitMode
import com.turboiptv.app.model.MultiViewLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MultiViewPlayerManagerTest {

  private val sampleCatalog = listOf(
    Channel(id = "ch1", name = "360 Bundesliga", streamUrl = "https://example.com/1.m3u8", group = "Bóng Đá Việt Nam"),
    Channel(id = "ch2", name = "360 C1 Châu Âu", streamUrl = "https://example.com/2.m3u8", group = "Bóng Đá Việt Nam"),
    Channel(id = "ch3", name = "360 C2 Châu Âu", streamUrl = "https://example.com/3.m3u8", group = "Bóng Đá Việt Nam"),
    Channel(id = "ch4", name = "beIN Sports 1 France", streamUrl = "https://example.com/4.m3u8", group = "Giải Hàng Đầu Châu Âu"),
    // Duplicate URL in another branch should be skipped when auto-filling
    Channel(id = "ch1_dup", name = "360 Bundesliga (dup)", streamUrl = "https://example.com/1.m3u8", group = "VTV"),
  )

  @Test
  fun resolveSlotChannels_autoFillsThreeDistinctChannelsForSplit3() {
    val result = MultiViewPlayerManager.resolveSlotChannels(
      targetLayout = MultiViewLayout.SPLIT_3,
      currentSlots = List(4) { null },
      activeChannel = sampleCatalog[1],
      catalog = sampleCatalog,
    )
    assertEquals("ch2", result[0]?.id)
    assertEquals("ch1", result[1]?.id)
    assertEquals("ch3", result[2]?.id)
    assertNull(result[3])
  }

  @Test
  fun resolveSlotChannels_preservesExistingSlotsWhenExpandingFrom2To4() {
    val existing = listOf(sampleCatalog[3], sampleCatalog[0], null, null)
    val result = MultiViewPlayerManager.resolveSlotChannels(
      targetLayout = MultiViewLayout.SPLIT_4,
      currentSlots = existing,
      activeChannel = sampleCatalog[1],
      catalog = sampleCatalog,
    )
    assertEquals("ch4", result[0]?.id)
    assertEquals("ch1", result[1]?.id)
    assertEquals("ch2", result[2]?.id)
    assertEquals("ch3", result[3]?.id)
    assertEquals(4, result.mapNotNull { it?.streamUrl }.distinct().size)
  }

  @Test
  fun resolveSlotChannels_restoresSavedComboWhileKeepingActiveChannelInSlot0() {
    val savedCombo = listOf(sampleCatalog[3], sampleCatalog[2], sampleCatalog[0])
    val result = MultiViewPlayerManager.resolveSlotChannels(
      targetLayout = MultiViewLayout.SPLIT_3,
      currentSlots = List(4) { null },
      activeChannel = sampleCatalog[1],
      catalog = sampleCatalog,
      savedSlotChannels = savedCombo,
    )
    // Slot 0 keeps activeChannel (ch2), slots 1 & 2 restore saved combo (ch4, ch3) before touching catalog!
    assertEquals("ch2", result[0]?.id)
    assertEquals("ch4", result[1]?.id)
    assertEquals("ch3", result[2]?.id)
    assertNull(result[3])
  }

  @Test
  fun reconnectDelayMsForAttempt_follows3s6s12sSchedule() {
    assertEquals(3000L, MultiViewPlayerManager.reconnectDelayMsForAttempt(1))
    assertEquals(6000L, MultiViewPlayerManager.reconnectDelayMsForAttempt(2))
    assertEquals(12000L, MultiViewPlayerManager.reconnectDelayMsForAttempt(3))
    assertEquals(12000L, MultiViewPlayerManager.reconnectDelayMsForAttempt(99))
  }

  @Test
  fun multiViewFitMode_cyclesFillZoomFit() {
    assertEquals(MultiViewFitMode.ZOOM, MultiViewFitMode.FILL.next())
    assertEquals(MultiViewFitMode.FIT, MultiViewFitMode.ZOOM.next())
    assertEquals(MultiViewFitMode.FILL, MultiViewFitMode.FIT.next())
  }
}
