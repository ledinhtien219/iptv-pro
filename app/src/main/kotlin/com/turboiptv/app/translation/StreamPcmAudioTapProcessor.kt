package com.turboiptv.app.translation

import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/**
 * Zero-stutter Media3 AudioProcessor that passes original audio untouched to speakers while
 * optionally tapping a 16kHz mono 16-bit PCM stream into a ParcelFileDescriptor pipe
 * for Android 13+ direct stream speech recognition (RecognizerIntent.EXTRA_AUDIO_SOURCE).
 */
@OptIn(UnstableApi::class)
class StreamPcmAudioTapProcessor : BaseAudioProcessor() {

  companion object {
    const val TARGET_SAMPLE_RATE = 16_000
    const val TARGET_CHANNEL_COUNT = 1
  }

  private val capturing = AtomicBoolean(false)
  // Compact 8-chunk (~160ms) buffer ensures zero accumulated audio lag during live TV translation
  private val pcmQueue = ArrayBlockingQueue<ByteArray>(8)
  private val tappedBytesTotal = AtomicLong(0L)

  @Volatile
  private var pipeWriteFd: ParcelFileDescriptor? = null

  @Volatile
  private var writerThread: Thread? = null

  private var resampleAccumulator: Double = 0.0

  fun isCapturing(): Boolean = capturing.get()
  fun totalTappedBytes(): Long = tappedBytesTotal.get()

  /**
   * Opens a fresh ParcelFileDescriptor read-end pipe fed continuously with 16kHz mono PCM16
   * directly from the active ExoPlayer audio stream.
   */
  @Synchronized
  fun startCaptureAndOpenReadPipe(): ParcelFileDescriptor? {
    stopCapture()
    return runCatching {
      val pipe = ParcelFileDescriptor.createPipe()
      val readFd = pipe[0]
      val writeFd = pipe[1]
      pipeWriteFd = writeFd
      pcmQueue.clear()
      tappedBytesTotal.set(0L)
      capturing.set(true)
      Log.d("TurboTranslate", "AudioTap: started PCM16 pipe capture")

      writerThread = thread(
        start = true,
        isDaemon = true,
        name = "TurboIptvPcmPipeWriter",
      ) {
        var out: OutputStream? = null
        var written = 0L
        try {
          out = ParcelFileDescriptor.AutoCloseOutputStream(writeFd)
          while (capturing.get() && !Thread.currentThread().isInterrupted) {
            val chunk = pcmQueue.take()
            out.write(chunk)
            out.flush()
            written += chunk.size
          }
        } catch (e: Exception) {
          Log.d("TurboTranslate", "AudioTap writer ended after $written bytes: ${e.javaClass.simpleName}")
        } finally {
          runCatching { out?.close() }
        }
      }
      readFd
    }.getOrNull()
  }

  /**
   * Starts streaming raw 16kHz mono PCM16 byte chunks directly to an AI translation engine
   * (Gemini Live WebSocket or Groq Whisper) on a dedicated background thread.
   * Works on ALL Android versions (API 24+) without hardware microphone or RECORD_AUDIO permission!
   */
  @Synchronized
  fun startRawPcmCapture(onChunk: (ByteArray) -> Unit) {
    stopCapture()
    pcmQueue.clear()
    tappedBytesTotal.set(0L)
    capturing.set(true)
    Log.d("TurboTranslate", "AudioTap: started direct AI PCM16 stream capture")

    writerThread = thread(
      start = true,
      isDaemon = true,
      name = "TurboIptvAiPcmTap",
    ) {
      var delivered = 0L
      try {
        while (capturing.get() && !Thread.currentThread().isInterrupted) {
          val chunk = pcmQueue.take()
          onChunk(chunk)
          delivered += chunk.size
        }
      } catch (e: Exception) {
        Log.d("TurboTranslate", "AudioTap AI consumer ended after $delivered bytes: ${e.javaClass.simpleName}")
      }
    }
  }

  @Synchronized
  fun stopCapture() {
    capturing.set(false)
    pcmQueue.clear()
    writerThread?.interrupt()
    writerThread = null
    runCatching { pipeWriteFd?.close() }
    pipeWriteFd = null
  }

  override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
    resampleAccumulator = 0.0
    Log.d(
      "TurboTranslate",
      "AudioTap onConfigure: rate=${inputAudioFormat.sampleRate} ch=${inputAudioFormat.channelCount} enc=${inputAudioFormat.encoding}",
    )
    return if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT || inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) {
      inputAudioFormat
    } else {
      AudioProcessor.AudioFormat.NOT_SET
    }
  }

  override fun queueInput(inputBuffer: ByteBuffer) {
    val position = inputBuffer.position()
    val limit = inputBuffer.limit()
    val size = limit - position
    if (size <= 0) return

    // Copy passthrough buffer untouched for Media3 AudioSink playback
    val outBuffer = replaceOutputBuffer(size)
    outBuffer.put(inputBuffer)
    outBuffer.flip()

    // If capture is active, tap & downsample to 16kHz mono 16-bit PCM without ever blocking audio thread
    if (capturing.get() && (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT || inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT)) {
      val srcRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
      val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
      val readView = outBuffer.asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN)
      readView.position(0)
      readView.limit(size)

      val pcmChunk = if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) {
        downmixFloatAndResampleTo16kMono(readView, srcRate, channels)
      } else {
        downmixAndResampleTo16kMono(readView, srcRate, channels)
      }
      if (pcmChunk.isNotEmpty()) {
        tappedBytesTotal.addAndGet(pcmChunk.size.toLong())
        if (!pcmQueue.offer(pcmChunk)) {
          // Drop oldest chunk so ExoPlayer audio playback NEVER blocks
          pcmQueue.poll()
          pcmQueue.offer(pcmChunk)
        }
      }
    }
  }

  @Suppress("OVERRIDE_DEPRECATION")
  override fun onFlush() {
    resampleAccumulator = 0.0
  }

  override fun onReset() {
    resampleAccumulator = 0.0
  }

  private fun downmixAndResampleTo16kMono(
    buffer: ByteBuffer,
    srcRate: Int,
    channels: Int,
  ): ByteArray {
    val bytesPerFrame = channels * 2
    val totalFrames = buffer.remaining() / bytesPerFrame
    if (totalFrames <= 0) return ByteArray(0)

    val ratio = srcRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
    val estimatedOutSamples = ((totalFrames / ratio).toInt() + 2).coerceAtLeast(1)
    val outBytes = ByteArray(estimatedOutSamples * 2)
    var outIdx = 0

    var srcFrame = resampleAccumulator
    while (srcFrame < totalFrames && outIdx + 1 < outBytes.size) {
      val frameIdx = srcFrame.toInt().coerceIn(0, totalFrames - 1)
      val byteOffset = frameIdx * bytesPerFrame

      var sum = 0
      for (ch in 0 until channels) {
        sum += buffer.getShort(byteOffset + ch * 2).toInt()
      }
      val monoSample = (sum / channels).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
      outBytes[outIdx++] = (monoSample and 0xFF).toByte()
      outBytes[outIdx++] = ((monoSample shr 8) and 0xFF).toByte()

      srcFrame += ratio
    }
    resampleAccumulator = (srcFrame - totalFrames).coerceAtLeast(0.0)

    return if (outIdx == outBytes.size) outBytes else outBytes.copyOf(outIdx)
  }

  private fun downmixFloatAndResampleTo16kMono(
    buffer: ByteBuffer,
    srcRate: Int,
    channels: Int,
  ): ByteArray {
    val bytesPerFrame = channels * 4
    val totalFrames = buffer.remaining() / bytesPerFrame
    if (totalFrames <= 0) return ByteArray(0)

    val ratio = srcRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
    val estimatedOutSamples = ((totalFrames / ratio).toInt() + 2).coerceAtLeast(1)
    val outBytes = ByteArray(estimatedOutSamples * 2)
    var outIdx = 0

    var srcFrame = resampleAccumulator
    while (srcFrame < totalFrames && outIdx + 1 < outBytes.size) {
      val frameIdx = srcFrame.toInt().coerceIn(0, totalFrames - 1)
      val byteOffset = frameIdx * bytesPerFrame

      var sum = 0f
      for (ch in 0 until channels) {
        sum += buffer.getFloat(byteOffset + ch * 4)
      }
      val normalized = (sum / channels).coerceIn(-1f, 1f)
      val monoSample = (normalized * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
      outBytes[outIdx++] = (monoSample and 0xFF).toByte()
      outBytes[outIdx++] = ((monoSample shr 8) and 0xFF).toByte()

      srcFrame += ratio
    }
    resampleAccumulator = (srcFrame - totalFrames).coerceAtLeast(0.0)

    return if (outIdx == outBytes.size) outBytes else outBytes.copyOf(outIdx)
  }
}
