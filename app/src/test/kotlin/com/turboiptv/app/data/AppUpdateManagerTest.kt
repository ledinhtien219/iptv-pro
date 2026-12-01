package com.turboiptv.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {

  @Test
  fun compareVersions_handlesSemanticMultiDigitNumbers() {
    assertTrue(AppUpdateManager.isRemoteNewer("2.10", "2.9"))
    assertTrue(AppUpdateManager.isRemoteNewer("v2.10", "2.9"))
    assertTrue(AppUpdateManager.isRemoteNewer("IPTV_PRO_v2.11", "2.10"))
    assertTrue(AppUpdateManager.isRemoteNewer("2.10.1", "2.10"))
    assertTrue(AppUpdateManager.isRemoteNewer("v3.0", "2.10"))

    assertFalse(AppUpdateManager.isRemoteNewer("2.10", "2.10"))
    assertFalse(AppUpdateManager.isRemoteNewer("v2.10", "2.10"))
    assertFalse(AppUpdateManager.isRemoteNewer("2.9", "2.10"))
    assertFalse(AppUpdateManager.isRemoteNewer("2.10.0", "2.10"))
  }

  @Test
  fun parseGitHubReleaseJson_selectsBestReleaseApkAsset() {
    val json = """
      {
        "tag_name": "v2.11",
        "name": "IPTV PRO v2.11",
        "body": "- Cập nhật 40 kênh bóng đá mới\n- Tối ưu AI dịch thuật",
        "html_url": "https://github.com/ledinhtien219/iptv-pro/releases/tag/v2.11",
        "published_at": "2026-12-01T10:00:00Z",
        "assets": [
          {
            "name": "changelog.txt",
            "size": 1200,
            "browser_download_url": "https://github.com/ledinhtien219/iptv-pro/releases/download/v2.11/changelog.txt"
          },
          {
            "name": "app-debug.apk",
            "size": 24000000,
            "browser_download_url": "https://github.com/ledinhtien219/iptv-pro/releases/download/v2.11/app-debug.apk"
          },
          {
            "name": "IPTV_PRO_v2.11.apk",
            "size": 4123456,
            "browser_download_url": "https://github.com/ledinhtien219/iptv-pro/releases/download/v2.11/IPTV_PRO_v2.11.apk"
          }
        ]
      }
    """.trimIndent()

    val info = AppUpdateManager.parseGitHubReleaseJson(json)
    assertNotNull(info)
    assertEquals("2.11", info!!.versionName)
    assertEquals("v2.11", info.tagName)
    assertEquals("IPTV_PRO_v2.11.apk", info.apkFileName)
    assertEquals(4123456L, info.apkSizeBytes)
    assertEquals(
      "https://github.com/ledinhtien219/iptv-pro/releases/download/v2.11/IPTV_PRO_v2.11.apk",
      info.apkDownloadUrl,
    )
    assertTrue(info.changelog.contains("40 kênh bóng đá"))
  }

  @Test
  fun parseGitHubReleasesArrayJson_skipsDraftAndHandlesMissingApk() {
    val json = """
      [
        {
          "tag_name": "v2.12",
          "name": "Draft release",
          "draft": true,
          "assets": []
        },
        {
          "tag_name": "v2.11",
          "name": "IPTV PRO v2.11",
          "draft": false,
          "body": "Ghi chú bản mới",
          "html_url": "https://github.com/ledinhtien219/iptv-pro/releases/tag/v2.11",
          "assets": []
        }
      ]
    """.trimIndent()

    val info = AppUpdateManager.parseGitHubReleasesArrayJson(json)
    assertNotNull(info)
    assertEquals("2.11", info!!.versionName)
    assertNull(info.apkDownloadUrl)
    assertEquals("https://github.com/ledinhtien219/iptv-pro/releases/tag/v2.11", info.releasePageUrl)
  }
}
