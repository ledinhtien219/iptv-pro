package com.turboiptv.app.translation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.Collections
import java.util.LinkedHashMap
import java.util.concurrent.TimeUnit

data class TranslationResult(
  val translatedText: String,
  val detectedSourceLang: String = "",
)

/**
 * Ultra-low-latency online translator (persistent HTTP/2 Google Translate GTX with MyMemory fallback)
 * plus LRU caching for near-zero-delay real-time IPTV subtitle & voiceover translation.
 */
class LiveTranslatorService(baseClient: OkHttpClient) {

  private val client: OkHttpClient = baseClient.newBuilder()
    .connectionPool(ConnectionPool(4, 5, TimeUnit.MINUTES))
    .connectTimeout(3, TimeUnit.SECONDS)
    .readTimeout(3, TimeUnit.SECONDS)
    .callTimeout(4, TimeUnit.SECONDS)
    .build()

  /**
   * Silently pre-warms DNS + TLS HTTP/2 connection so the very first translated sentence has minimal RTT.
   */
  suspend fun warmUpConnection() = withContext(Dispatchers.IO) {
    runCatching {
      val req = Request.Builder()
        .url("https://translate.googleapis.com/translate_a/single?client=gtx&sl=en&tl=vi&dt=t&q=ok")
        .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/130.0 Mobile Safari/537.36")
        .get()
        .build()
      client.newCall(req).execute().use { /* keep-alive pool primed */ }
    }
  }

  private val json = Json { ignoreUnknownKeys = true }

  // Thread-safe LRU cache of 400 recent phrases
  private val cache: MutableMap<String, TranslationResult> = Collections.synchronizedMap(
    object : LinkedHashMap<String, TranslationResult>(128, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TranslationResult>?): Boolean {
        return size > 400
      }
    },
  )

  suspend fun translateToVietnamese(
    text: String,
    sourceLangCode: String = "auto",
  ): Result<TranslationResult> = translate(text, sourceLangCode = sourceLangCode, targetLangCode = "vi")

  suspend fun translate(
    text: String,
    sourceLangCode: String = "auto",
    targetLangCode: String = "vi",
  ): Result<TranslationResult> = withContext(Dispatchers.IO) {
    val cleaned = sanitizeCaptionText(text)
    if (cleaned.isBlank()) {
      return@withContext Result.success(TranslationResult(""))
    }

    // Short-circuit if source and target are explicitly the same
    if (sourceLangCode != "auto" && sourceLangCode.equals(targetLangCode, ignoreCase = true)) {
      return@withContext Result.success(TranslationResult(cleaned, sourceLangCode))
    }

    // If auto-detecting to Vietnamese and text clearly already contains Vietnamese diacritics, return immediately
    if (targetLangCode.equals("vi", ignoreCase = true) && sourceLangCode == "auto" && looksVietnamese(cleaned)) {
      return@withContext Result.success(TranslationResult(cleaned, "vi"))
    }

    val cacheKey = "$sourceLangCode->$targetLangCode|$cleaned"
    cache[cacheKey]?.let { return@withContext Result.success(it) }

    // 1. Primary fast endpoint (translate.googleapis.com GTX)
    val primary = translateViaGoogleGtx(cleaned, sourceLangCode, targetLangCode)
    if (primary.isSuccess) {
      val res = primary.getOrThrow()
      if (res.translatedText.isNotBlank()) {
        cache[cacheKey] = res
        return@withContext Result.success(res)
      }
    }

    // 2. Fallback endpoint (MyMemory free API)
    val fallback = translateViaMyMemory(cleaned, sourceLangCode, targetLangCode)
    if (fallback.isSuccess) {
      val res = fallback.getOrThrow()
      if (res.translatedText.isNotBlank()) {
        cache[cacheKey] = res
        return@withContext Result.success(res)
      }
    }

    primary
  }

  private fun translateViaGoogleGtx(
    text: String,
    sl: String,
    tl: String,
  ): Result<TranslationResult> = runCatching {
    val encoded = URLEncoder.encode(text, "UTF-8")
    val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=$sl&tl=$tl&dt=t&q=$encoded"
    val req = Request.Builder()
      .url(url)
      .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/130.0 Mobile Safari/537.36")
      .get()
      .build()

    client.newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) error("HTTP ${resp.code}")
      val body = resp.body?.string().orEmpty()
      parseGoogleGtxResponse(body)
    }
  }

  private fun translateViaMyMemory(
    text: String,
    sl: String,
    tl: String,
  ): Result<TranslationResult> = runCatching {
    val pairSource = if (sl == "auto") "en" else sl
    val encoded = URLEncoder.encode(text, "UTF-8")
    val url = "https://api.mymemory.translated.net/get?q=$encoded&langpair=$pairSource|$tl"
    val req = Request.Builder().url(url).get().build()
    client.newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) error("HTTP ${resp.code}")
      val body = resp.body?.string().orEmpty()
      val root = json.parseToJsonElement(body).jsonObject
      val translated = root["responseData"]
        ?.let { it as? JsonObject }
        ?.get("translatedText")
        ?.jsonPrimitive
        ?.content
        ?.trim()
        .orEmpty()
      TranslationResult(translatedText = translated, detectedSourceLang = pairSource)
    }
  }

  internal fun parseGoogleGtxResponse(rawJson: String): TranslationResult {
    val root = json.parseToJsonElement(rawJson).jsonArray
    val segments = root.getOrNull(0) as? JsonArray ?: return TranslationResult("")
    val sb = StringBuilder()
    for (el in segments) {
      val seg = el as? JsonArray ?: continue
      val piece = seg.getOrNull(0)?.jsonPrimitive?.content
      if (!piece.isNullOrEmpty()) {
        sb.append(piece)
      }
    }
    val detected = runCatching { root.getOrNull(2)?.jsonPrimitive?.content.orEmpty() }.getOrDefault("")
    return TranslationResult(
      translatedText = sb.toString().trim(),
      detectedSourceLang = detected,
    )
  }

  companion object {
    // Strictly Vietnamese-unique characters & stacked/hook/dot-below diacritics:
    // deliberately excludes basic Latin accents (á, é, í, ó, ú, à, è, ê, ô, ù, ã, õ) shared by Spanish/French/Portuguese/Italian!
    private val vietnameseSpecificChars = Regex(
      "[ăơưđĂƠƯĐảạằắẳẵặầấẩẫậẻẽẹềếểễệỉĩịỏọồốổỗộờớởỡợủũụừứửữựỷỹỵẢẠẰẮẲẴẶẦẤẨẪẬẺẼẸỀẾỂỄỆỈĨỊỎỌỒỐỔỖỘỜỚỞỠỢỦŨỤỪỨỬỮỰỶỸỴ]",
    )

    fun sanitizeCaptionText(raw: String): String {
      return raw
        .replace(Regex("<[^>]+>"), "")
        .replace(Regex("""\[[^\]]*]"""), " ")
        .replace(Regex("\\s+"), " ")
        .replace(Regex("\\s+([,.!?;:])"), "$1")
        .trim()
    }

    fun looksVietnamese(text: String): Boolean {
      return vietnameseSpecificChars.containsMatchIn(text)
    }
  }
}
