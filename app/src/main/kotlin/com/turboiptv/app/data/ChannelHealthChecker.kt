package com.turboiptv.app.data

import com.turboiptv.app.model.Channel
import com.turboiptv.app.model.ChannelHealth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class ChannelHealthChecker(baseClient: OkHttpClient) {
  private val checkClient: OkHttpClient = baseClient.newBuilder()
    .connectTimeout(5, TimeUnit.SECONDS)
    .readTimeout(5, TimeUnit.SECONDS)
    .writeTimeout(5, TimeUnit.SECONDS)
    .callTimeout(7, TimeUnit.SECONDS)
    .followRedirects(true)
    .followSslRedirects(true)
    .build()

  suspend fun checkChannel(channel: Channel): ChannelHealth = withContext(Dispatchers.IO) {
    val url = channel.streamUrl.trim()
    if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
      return@withContext ChannelHealth.UNKNOWN
    }

    fun buildReq(method: String): Request {
      val builder = Request.Builder()
        .url(url)
        .header("User-Agent", channel.userAgent ?: IptvRepository.DEFAULT_USER_AGENT)
      if (!channel.referer.isNullOrBlank()) {
        builder.header("Referer", channel.referer)
      }
      if (!channel.origin.isNullOrBlank()) {
        builder.header("Origin", channel.origin)
      }
      if (method == "HEAD") {
        builder.head()
      } else {
        builder.header("Range", "bytes=0-1023")
        builder.get()
      }
      return builder.build()
    }

    // Try lightweight GET range (some IPTV servers reject HEAD with 405/403)
    runCatching {
      checkClient.newCall(buildReq("GET")).execute().use { resp ->
        if (resp.isSuccessful || resp.code == 206) {
          return@withContext ChannelHealth.ONLINE
        }
        if (resp.code == 416) {
          return@withContext ChannelHealth.ONLINE
        }
      }
    }

    // Fallback to plain GET (read headers only, immediately close body)
    runCatching {
      val plain = Request.Builder()
        .url(url)
        .header("User-Agent", channel.userAgent ?: IptvRepository.DEFAULT_USER_AGENT)
        .apply {
          if (!channel.referer.isNullOrBlank()) header("Referer", channel.referer)
          if (!channel.origin.isNullOrBlank()) header("Origin", channel.origin)
        }
        .get()
        .build()
      checkClient.newCall(plain).execute().use { resp ->
        if (resp.isSuccessful) return@withContext ChannelHealth.ONLINE
      }
    }

    ChannelHealth.OFFLINE
  }

  suspend fun scanAll(
    channels: List<Channel>,
    concurrency: Int = 8,
    onChannelChecked: (channelId: String, health: ChannelHealth) -> Unit,
  ) = coroutineScope {
    val semaphore = Semaphore(concurrency)
    channels.map { ch ->
      async(Dispatchers.IO) {
        semaphore.withPermit {
          val status = checkChannel(ch)
          onChannelChecked(ch.id, status)
        }
      }
    }.awaitAll()
  }
}
