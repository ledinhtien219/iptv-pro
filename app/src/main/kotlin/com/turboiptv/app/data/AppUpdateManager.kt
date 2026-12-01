package com.turboiptv.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.turboiptv.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class AppReleaseInfo(
  val versionName: String,
  val tagName: String,
  val title: String,
  val changelog: String,
  val apkDownloadUrl: String?,
  val apkFileName: String,
  val apkSizeBytes: Long,
  val releasePageUrl: String,
  val publishedAt: String = "",
)

sealed class UpdateCheckResult {
  data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckResult()
  data class UpToDate(val latestVersion: String?, val message: String) : UpdateCheckResult()
  data class Error(val message: String) : UpdateCheckResult()
}

data class AppUpdateUiState(
  val isChecking: Boolean = false,
  val availableRelease: AppReleaseInfo? = null,
  val showUpdateDialog: Boolean = false,
  val isDownloading: Boolean = false,
  val downloadProgress: Float = 0f,
  val downloadedBytes: Long = 0L,
  val totalBytes: Long = 0L,
  val downloadedApkPath: String? = null,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
  val lastCheckedAtMs: Long = 0L,
)

class AppUpdateManager(
  private val context: Context,
  private val okHttpClientProvider: () -> OkHttpClient,
) {
  companion object {
    const val GITHUB_OWNER = "ledinhtien219"
    const val GITHUB_REPO = "iptv-pro"
    const val GITHUB_REPO_SLUG = "$GITHUB_OWNER/$GITHUB_REPO"
    const val GITHUB_RELEASES_WEB_URL = "https://github.com/$GITHUB_REPO_SLUG/releases"
    private const val API_LATEST_URL = "https://api.github.com/repos/$GITHUB_REPO_SLUG/releases/latest"
    private const val API_RELEASES_LIST_URL = "https://api.github.com/repos/$GITHUB_REPO_SLUG/releases?per_page=5"
    private const val LATEST_WEB_REDIRECT_URL = "https://github.com/$GITHUB_REPO_SLUG/releases/latest"
    private const val MIN_VALID_APK_BYTES = 512L * 1024L

    /**
     * Parses a GitHub release tag or version string (e.g. "v2.10", "IPTV_PRO_v2.10.1", "2.10-beta")
     * into numeric version segments for accurate semantic comparison (2.10 > 2.9).
     */
    fun parseVersionSegments(raw: String): List<Int> {
      val trimmed = raw.trim()
      val match = Regex("""(\d+(?:\.\d+)*)""").find(trimmed) ?: return emptyList()
      return match.groupValues[1]
        .split('.')
        .mapNotNull { it.toIntOrNull() }
    }

    /**
     * Returns > 0 if [remoteVersion] is newer than [currentVersion], 0 if equal, < 0 if older.
     */
    fun compareVersions(remoteVersion: String, currentVersion: String): Int {
      val r = parseVersionSegments(remoteVersion)
      val c = parseVersionSegments(currentVersion)
      if (r.isEmpty() || c.isEmpty()) {
        return remoteVersion.trim().lowercase().compareTo(currentVersion.trim().lowercase())
      }
      val maxLen = maxOf(r.size, c.size)
      for (i in 0 until maxLen) {
        val rv = r.getOrElse(i) { 0 }
        val cv = c.getOrElse(i) { 0 }
        if (rv != cv) return rv.compareTo(cv)
      }
      return 0
    }

    fun isRemoteNewer(remoteVersion: String, currentVersion: String = BuildConfig.VERSION_NAME): Boolean {
      return compareVersions(remoteVersion, currentVersion) > 0
    }

    fun normalizeVersionLabel(tagOrName: String): String {
      val segments = parseVersionSegments(tagOrName)
      return if (segments.isNotEmpty()) {
        segments.joinToString(".")
      } else {
        tagOrName.trim().removePrefix("v").removePrefix("V")
      }
    }

    /**
     * Parses a GitHub Release JSON object into [AppReleaseInfo], picking the best .apk asset.
     */
    fun parseGitHubReleaseJson(jsonText: String): AppReleaseInfo? {
      val obj = runCatching { Json.parseToJsonElement(jsonText).jsonObject }.getOrNull() ?: return null
      return parseReleaseObject(obj)
    }

    fun parseGitHubReleasesArrayJson(jsonText: String): AppReleaseInfo? {
      val arr = runCatching { Json.parseToJsonElement(jsonText).jsonArray }.getOrNull() ?: return null
      for (el in arr) {
        val obj = runCatching { el.jsonObject }.getOrNull() ?: continue
        if (obj["draft"]?.jsonPrimitive?.booleanOrNull == true) continue
        val parsed = parseReleaseObject(obj)
        if (parsed != null) return parsed
      }
      return null
    }

    private fun parseReleaseObject(obj: JsonObject): AppReleaseInfo? {
      val tagName = obj["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
      val releaseName = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
      if (tagName.isBlank() && releaseName.isBlank()) return null

      val rawVersion = tagName.ifBlank { releaseName }
      val versionName = normalizeVersionLabel(rawVersion)
      val title = releaseName.ifBlank { "IPTV PRO v$versionName" }
      val changelog = obj["body"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
      val htmlUrl = obj["html_url"]?.jsonPrimitive?.contentOrNull?.ifBlank { GITHUB_RELEASES_WEB_URL }
        ?: GITHUB_RELEASES_WEB_URL
      val publishedAt = obj["published_at"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()

      val assets = obj["assets"] as? JsonArray
      var bestApkUrl: String? = null
      var bestApkName = "IPTV_PRO_v$versionName.apk"
      var bestApkSize = 0L
      var bestScore = Int.MIN_VALUE

      if (assets != null) {
        val supportedAbis = Build.SUPPORTED_ABIS ?: emptyArray()
        for (el in assets) {
          val asset = el as? JsonObject ?: continue
          val name = asset["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
          val downloadUrl = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
          val size = asset["size"]?.jsonPrimitive?.longOrNull ?: 0L
          if (!name.endsWith(".apk", ignoreCase = true) || downloadUrl.isBlank()) continue

          val lower = name.lowercase()
          var score = 10
          if (lower.contains("iptv") || lower.contains("turbo")) score += 20
          if (lower.contains("universal") || lower.contains("release")) score += 10
          if (lower.contains("debug")) score -= 30
          if (lower.contains("x86") && !supportedAbis.any { it.contains("x86") }) score -= 25

          if (score > bestScore) {
            bestScore = score
            bestApkUrl = downloadUrl
            bestApkName = name
            bestApkSize = size
          }
        }
      }

      return AppReleaseInfo(
        versionName = versionName,
        tagName = tagName.ifBlank { "v$versionName" },
        title = title,
        changelog = changelog,
        apkDownloadUrl = bestApkUrl,
        apkFileName = bestApkName,
        apkSizeBytes = bestApkSize,
        releasePageUrl = htmlUrl,
        publishedAt = publishedAt,
      )
    }

    fun formatBytes(bytes: Long): String {
      if (bytes <= 0L) return ""
      val mb = bytes / (1024.0 * 1024.0)
      return if (mb >= 1.0) {
        String.format("%.2f MB", mb)
      } else {
        String.format("%.0f KB", bytes / 1024.0)
      }
    }
  }

  private val apiClient: OkHttpClient by lazy {
    okHttpClientProvider().newBuilder()
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(20, TimeUnit.SECONDS)
      .followRedirects(true)
      .build()
  }

  private val downloadClient: OkHttpClient by lazy {
    okHttpClientProvider().newBuilder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(60, TimeUnit.SECONDS)
      .followRedirects(true)
      .build()
  }

  suspend fun checkForUpdate(currentVersion: String = BuildConfig.VERSION_NAME): UpdateCheckResult =
    withContext(Dispatchers.IO) {
      try {
        val release = fetchLatestRelease()
          ?: return@withContext UpdateCheckResult.UpToDate(
            latestVersion = null,
            message = "Chưa có bản phát hành nào trên GitHub (hiện tại v$currentVersion)",
          )

        if (isRemoteNewer(release.versionName, currentVersion)) {
          UpdateCheckResult.UpdateAvailable(release)
        } else {
          UpdateCheckResult.UpToDate(
            latestVersion = release.versionName,
            message = "Bạn đang dùng bản mới nhất (v$currentVersion)",
          )
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (e: Exception) {
        UpdateCheckResult.Error(
          "Không kiểm tra được cập nhật: ${e.localizedMessage ?: "Lỗi kết nối mạng"}",
        )
      }
    }

  private fun fetchLatestRelease(): AppReleaseInfo? {
    val latestReq = Request.Builder()
      .url(API_LATEST_URL)
      .header("Accept", "application/vnd.github+json")
      .header("User-Agent", "IPTV-PRO/${BuildConfig.VERSION_NAME}")
      .build()

    apiClient.newCall(latestReq).execute().use { resp ->
      when (resp.code) {
        200 -> {
          val body = resp.body?.string().orEmpty()
          return parseGitHubReleaseJson(body)
        }
        404 -> {
          // Repo exists with no "latest" release yet (or only pre-releases) — try releases list
          return fetchFromReleasesList()
        }
        403, 429 -> {
          // GitHub API anonymous rate-limit fallback via web redirect (no API quota used!)
          return fetchViaWebRedirectFallback()
        }
        else -> {
          throw IllegalStateException("GitHub HTTP ${resp.code}")
        }
      }
    }
  }

  private fun fetchFromReleasesList(): AppReleaseInfo? {
    val listReq = Request.Builder()
      .url(API_RELEASES_LIST_URL)
      .header("Accept", "application/vnd.github+json")
      .header("User-Agent", "IPTV-PRO/${BuildConfig.VERSION_NAME}")
      .build()
    apiClient.newCall(listReq).execute().use { resp ->
      if (resp.code == 404) return null
      if (!resp.isSuccessful) return null
      val body = resp.body?.string().orEmpty()
      return parseGitHubReleasesArrayJson(body)
    }
  }

  private fun fetchViaWebRedirectFallback(): AppReleaseInfo? {
    val noRedirectClient = apiClient.newBuilder().followRedirects(false).build()
    val req = Request.Builder()
      .url(LATEST_WEB_REDIRECT_URL)
      .header("User-Agent", "IPTV-PRO/${BuildConfig.VERSION_NAME}")
      .build()
    noRedirectClient.newCall(req).execute().use { resp ->
      val location = resp.header("Location") ?: return null
      val tagMatch = Regex("""/releases/tag/([^/?#]+)""").find(location) ?: return null
      val tag = Uri.decode(tagMatch.groupValues[1])
      val versionName = normalizeVersionLabel(tag)
      return AppReleaseInfo(
        versionName = versionName,
        tagName = tag,
        title = "IPTV PRO v$versionName",
        changelog = "Phát hiện phiên bản mới trên GitHub Releases.",
        apkDownloadUrl = null,
        apkFileName = "IPTV_PRO_v$versionName.apk",
        apkSizeBytes = 0L,
        releasePageUrl = location,
      )
    }
  }

  suspend fun downloadApk(
    release: AppReleaseInfo,
    onProgress: (downloadedBytes: Long, totalBytes: Long, fraction: Float) -> Unit,
  ): File = withContext(Dispatchers.IO) {
    val apkUrl = release.apkDownloadUrl
      ?: throw IllegalStateException("Bản phát hành chưa đính kèm tệp .apk")

    val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
    // Clean stale APKs from previous updates
    updatesDir.listFiles()?.forEach { old ->
      runCatching { old.delete() }
    }

    val safeFileName = release.apkFileName
      .replace(Regex("[^a-zA-Z0-9._-]"), "_")
      .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
    val partFile = File(updatesDir, "$safeFileName.part")
    val finalFile = File(updatesDir, safeFileName)

    val req = Request.Builder()
      .url(apkUrl)
      .header("User-Agent", "IPTV-PRO/${BuildConfig.VERSION_NAME}")
      .build()

    try {
      downloadClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) {
          throw IllegalStateException("Tải APK thất bại (HTTP ${resp.code})")
        }
        val body = resp.body ?: throw IllegalStateException("Phản hồi tải APK trống")
        val contentLength = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
        val buffer = ByteArray(16 * 1024)
        var downloaded = 0L
        var lastEmitMs = 0L

        body.byteStream().use { input ->
          FileOutputStream(partFile).use { output ->
            while (true) {
              coroutineContext.ensureActive()
              val read = input.read(buffer)
              if (read == -1) break
              output.write(buffer, 0, read)
              downloaded += read

              val now = System.currentTimeMillis()
              if (now - lastEmitMs >= 120L || (contentLength > 0L && downloaded >= contentLength)) {
                lastEmitMs = now
                val fraction = if (contentLength > 0L) {
                  (downloaded.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f)
                } else {
                  0f
                }
                onProgress(downloaded, contentLength, fraction)
              }
            }
            output.flush()
          }
        }

        if (downloaded < MIN_VALID_APK_BYTES || !isValidZipApkHeader(partFile)) {
          partFile.delete()
          throw IllegalStateException("Tệp tải về không phải APK hợp lệ")
        }

        if (finalFile.exists()) finalFile.delete()
        if (!partFile.renameTo(finalFile)) {
          partFile.copyTo(finalFile, overwrite = true)
          partFile.delete()
        }
        onProgress(downloaded, contentLength.coerceAtLeast(downloaded), 1f)
        finalFile
      }
    } catch (ce: CancellationException) {
      partFile.delete()
      throw ce
    } catch (e: Exception) {
      partFile.delete()
      throw e
    }
  }

  private fun isValidZipApkHeader(file: File): Boolean {
    if (!file.exists() || file.length() < 4L) return false
    return runCatching {
      file.inputStream().use { stream ->
        val header = ByteArray(4)
        stream.read(header) == 4 &&
          header[0] == 0x50.toByte() && // 'P'
          header[1] == 0x4B.toByte() && // 'K'
          header[2] == 0x03.toByte() &&
          header[3] == 0x04.toByte()
      }
    }.getOrDefault(false)
  }

  fun canRequestPackageInstalls(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(true)
    } else {
      true
    }
  }

  fun buildInstallPermissionSettingsIntent(): Intent {
    return Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
      data = Uri.parse("package:${context.packageName}")
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  }

  fun buildInstallApkIntent(apkFile: File): Intent {
    val apkUri = FileProvider.getUriForFile(
      context,
      "${context.packageName}.fileprovider",
      apkFile,
    )
    return Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(apkUri, "application/vnd.android.package-archive")
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
  }
}
