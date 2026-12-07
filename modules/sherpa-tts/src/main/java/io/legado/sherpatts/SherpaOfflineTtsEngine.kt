package io.legado.sherpatts

import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * In-process offline Sherpa-ONNX TTS engine wrapper using the bundled Piper xiao_ya model.
 */
object SherpaOfflineTtsEngine {
    const val DEFAULT_HTTP_TTS_ID = -200L
    const val DEFAULT_HTTP_TTS_NAME = "0.小雅（内置离线）"
    const val SCHEME = "sherpa://"
    const val DEFAULT_MODEL_DIR = "vits-piper-zh_CN-xiao_ya-medium"
    const val DEFAULT_URL = "$SCHEME$DEFAULT_MODEL_DIR"

    private const val DEFAULT_SAMPLE_RATE = 22050
    private const val SILENT_DURATION_MS = 150
    private const val DEFAULT_THREADS = 2

    private val initLock = Any()
    private val inferenceLock = Any()

    @Volatile
    private var ttsInstance: OfflineTts? = null

    fun isSherpaUrl(url: String?): Boolean =
        url?.trim()?.startsWith(SCHEME, ignoreCase = true) == true

    fun mapSpeedSetting(speedSetting: Int?): Float {
        val raw = ((speedSetting ?: 5) + 5) / 10f
        return raw.coerceIn(0.5f, 2.0f)
    }

    fun synthesizeToWavBytes(
        context: Context,
        text: String,
        speedSetting: Int? = 5,
        sid: Int = 0,
    ): ByteArray {
        val cleanedText = text.trim()
        val tts = getOrCreateTts(context.applicationContext)
        val sampleRate = runCatching { tts.sampleRate() }
            .getOrDefault(DEFAULT_SAMPLE_RATE)
            .takeIf { it > 0 } ?: DEFAULT_SAMPLE_RATE

        if (cleanedText.isEmpty()) {
            return silentWav(sampleRate)
        }

        val speed = mapSpeedSetting(speedSetting)
        val audio = synchronized(inferenceLock) {
            tts.generate(text = cleanedText, sid = sid, speed = speed)
        }
        val effectiveRate = audio.sampleRate.takeIf { it > 0 } ?: sampleRate
        if (audio.samples.isEmpty()) {
            return silentWav(effectiveRate)
        }
        return encodePcm16Wav(audio.samples, effectiveRate)
    }

    private fun getOrCreateTts(appContext: Context): OfflineTts {
        ttsInstance?.let { return it }
        return synchronized(initLock) {
            ttsInstance?.let { return@synchronized it }
            val config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = "$DEFAULT_MODEL_DIR/zh_CN-xiao_ya-medium.onnx",
                        lexicon = "$DEFAULT_MODEL_DIR/lexicon.txt",
                        tokens = "$DEFAULT_MODEL_DIR/tokens.txt",
                    ),
                    numThreads = DEFAULT_THREADS,
                    debug = false,
                    provider = "cpu",
                ),
                ruleFsts = "$DEFAULT_MODEL_DIR/phone.fst," +
                    "$DEFAULT_MODEL_DIR/date.fst," +
                    "$DEFAULT_MODEL_DIR/number.fst",
            )
            OfflineTts(
                assetManager = appContext.assets,
                config = config,
            ).also { ttsInstance = it }
        }
    }

    private fun silentWav(sampleRate: Int): ByteArray {
        val sampleCount = (sampleRate * SILENT_DURATION_MS / 1000).coerceAtLeast(1)
        return encodePcm16Wav(FloatArray(sampleCount), sampleRate)
    }

    internal fun encodePcm16Wav(samples: FloatArray, sampleRate: Int): ByteArray {
        val safeRate = sampleRate.coerceAtLeast(8000)
        val numChannels = 1
        val bitsPerSample = 16
        val byteRate = safeRate * numChannels * bitsPerSample / 8
        val blockAlign = numChannels * bitsPerSample / 8
        val dataSize = samples.size * blockAlign
        val riffChunkSize = 36 + dataSize

        val out = ByteArrayOutputStream(44 + dataSize)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put(byteArrayOf('R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte()))
        header.putInt(riffChunkSize)
        header.put(byteArrayOf('W'.code.toByte(), 'A'.code.toByte(), 'V'.code.toByte(), 'E'.code.toByte()))
        header.put(byteArrayOf('f'.code.toByte(), 'm'.code.toByte(), 't'.code.toByte(), ' '.code.toByte()))
        header.putInt(16)
        header.putShort(1.toShort())
        header.putShort(numChannels.toShort())
        header.putInt(safeRate)
        header.putInt(byteRate)
        header.putShort(blockAlign.toShort())
        header.putShort(bitsPerSample.toShort())
        header.put(byteArrayOf('d'.code.toByte(), 'a'.code.toByte(), 't'.code.toByte(), 'a'.code.toByte()))
        header.putInt(dataSize)
        out.write(header.array())

        val pcmBuffer = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (sample in samples) {
            val clamped = sample.coerceIn(-1.0f, 1.0f)
            val pcm = (clamped * 32767.0f).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            pcmBuffer.putShort(pcm.toShort())
        }
        out.write(pcmBuffer.array())
        return out.toByteArray()
    }
}
