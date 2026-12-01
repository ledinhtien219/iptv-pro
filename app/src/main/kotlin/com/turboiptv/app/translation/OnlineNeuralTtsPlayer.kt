package com.turboiptv.app.translation

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Lightweight zero-config online TTS fallback (natural speech MP3 via MediaPlayer).
 * Automatically activates on Android TV / TV Boxes that lack offline Vietnamese or target-language
 * TextToSpeech voice packs, ensuring voiceover works reliably on every device.
 */
class OnlineNeuralTtsPlayer(
  private val context: Context,
  baseClient: OkHttpClient,
  private val scope: CoroutineScope,
) {

  private val client: OkHttpClient = baseClient.newBuilder()
    .connectionPool(ConnectionPool(2, 5, TimeUnit.MINUTES))
    .connectTimeout(4, TimeUnit.SECONDS)
    .readTimeout(5, TimeUnit.SECONDS)
    .callTimeout(6, TimeUnit.SECONDS)
    .build()

  private val playerLock = Any()
  private var mediaPlayer: MediaPlayer? = null
  private var activeFile: File? = null
  private var fetchJob: Job? = null

  fun speak(
    text: String,
    langCode: String,
    speechRate: Float,
    onStart: () -> Unit,
    onDone: () -> Unit,
  ) {
    stop()
    val trimmed = text.trim().take(180)
    if (trimmed.isBlank()) {
      onDone()
      return
    }
    fetchJob = scope.launch {
      val mp3File = fetchTtsAudioFile(trimmed, langCode)
      if (mp3File == null) {
        onDone()
        return@launch
      }
      playFile(mp3File, speechRate, onStart, onDone)
    }
  }

  fun stop() {
    fetchJob?.cancel()
    fetchJob = null
    synchronized(playerLock) {
      runCatching { mediaPlayer?.stop() }
      runCatching { mediaPlayer?.release() }
      mediaPlayer = null
      runCatching { activeFile?.delete() }
      activeFile = null
    }
  }

  private suspend fun fetchTtsAudioFile(text: String, langCode: String): File? = withContext(Dispatchers.IO) {
    runCatching {
      val tl = langCode.substringBefore('-').ifBlank { "vi" }
      val encoded = URLEncoder.encode(text, "UTF-8")
      val url = "https://translate.googleapis.com/translate_tts?ie=UTF-8&client=tw-ob&tl=$tl&q=$encoded"
      val req = Request.Builder()
        .url(url)
        .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/130.0 Mobile Safari/537.36")
        .get()
        .build()

      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) {
          Log.w("TurboTranslate", "OnlineTTS HTTP ${resp.code}")
          return@use null
        }
        val bytes = resp.body?.bytes() ?: return@use null
        if (bytes.size < 256) return@use null
        val out = File.createTempFile("iptv_tts_", ".mp3", context.cacheDir)
        out.writeBytes(bytes)
        out
      }
    }.getOrNull()
  }

  private fun playFile(
    file: File,
    speechRate: Float,
    onStart: () -> Unit,
    onDone: () -> Unit,
  ) {
    synchronized(playerLock) {
      runCatching { mediaPlayer?.release() }
      runCatching { activeFile?.delete() }
      activeFile = file

      val mp = MediaPlayer()
      mediaPlayer = mp
      runCatching {
        mp.setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build(),
        )
        mp.setDataSource(file.absolutePath)
        mp.setOnPreparedListener { ready ->
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
              ready.playbackParams = PlaybackParams().setSpeed(speechRate.coerceIn(0.8f, 1.6f))
            }
          }
          onStart()
          ready.start()
        }
        mp.setOnCompletionListener {
          cleanupPlayer(mp, file)
          onDone()
        }
        mp.setOnErrorListener { _, _, _ ->
          cleanupPlayer(mp, file)
          onDone()
          true
        }
        mp.prepareAsync()
      }.onFailure {
        cleanupPlayer(mp, file)
        onDone()
      }
    }
  }

  private fun cleanupPlayer(mp: MediaPlayer, file: File) {
    synchronized(playerLock) {
      if (mediaPlayer === mp) {
        mediaPlayer = null
      }
      runCatching { mp.release() }
      runCatching { file.delete() }
      if (activeFile === file) {
        activeFile = null
      }
    }
  }
}
