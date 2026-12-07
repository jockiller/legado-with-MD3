package io.legado.sherpatts

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SherpaOfflineTtsEngineTest {
    @Test
    fun `isSherpaUrl matches case-insensitive sherpa scheme`() {
        assertTrue(SherpaOfflineTtsEngine.isSherpaUrl("sherpa://vits-piper-zh_CN-xiao_ya-medium"))
        assertTrue(SherpaOfflineTtsEngine.isSherpaUrl("  SHERPA://vits-piper-zh_CN-xiao_ya-medium "))
        assertFalse(SherpaOfflineTtsEngine.isSherpaUrl("https://example.com/tts"))
        assertFalse(SherpaOfflineTtsEngine.isSherpaUrl(null))
    }

    @Test
    fun `mapSpeedSetting maps default 5 to 1x and clamps bounds`() {
        assertEquals(1.0f, SherpaOfflineTtsEngine.mapSpeedSetting(null), 0.0001f)
        assertEquals(1.0f, SherpaOfflineTtsEngine.mapSpeedSetting(5), 0.0001f)
        assertEquals(0.5f, SherpaOfflineTtsEngine.mapSpeedSetting(-10), 0.0001f)
        assertEquals(2.0f, SherpaOfflineTtsEngine.mapSpeedSetting(30), 0.0001f)
        assertEquals(1.5f, SherpaOfflineTtsEngine.mapSpeedSetting(10), 0.0001f)
    }

    @Test
    fun `encodePcm16Wav writes valid header and clamps samples`() {
        val wav = SherpaOfflineTtsEngine.encodePcm16Wav(
            samples = floatArrayOf(-2.0f, 0.0f, 2.0f),
            sampleRate = 22050,
        )
        assertEquals(44 + 6, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(wav, 12, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))

        val buf = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(36 + 6, buf.getInt(4))
        assertEquals(1, buf.getShort(20).toInt())
        assertEquals(1, buf.getShort(22).toInt())
        assertEquals(22050, buf.getInt(24))
        assertEquals(6, buf.getInt(40))
        assertEquals(-32767, buf.getShort(44).toInt())
        assertEquals(0, buf.getShort(46).toInt())
        assertEquals(32767, buf.getShort(48).toInt())
    }

    @Test
    fun `buildProviderConfigContent disables intra and inter op thread spinning`() {
        val content = SherpaOfflineTtsEngine.buildProviderConfigContent()
        assertTrue(content.contains("SessionConfig.session.intra_op.allow_spinning=0"))
        assertTrue(content.contains("SessionConfig.session.inter_op.allow_spinning=0"))
    }

    @Test
    fun `resolveProvider writes readable ORT config when cacheDir is provided`() {
        assertEquals("cpu", SherpaOfflineTtsEngine.resolveProvider(null))
        val tempDir = createTempDirectory("sherpa-ort-test").toFile()
        try {
            val resolved = SherpaOfflineTtsEngine.resolveProvider(tempDir)
            assertTrue(resolved.startsWith("cpu:"))
            val configFile = File(resolved.removePrefix("cpu:"))
            assertTrue(configFile.isFile)
            assertEquals(SherpaOfflineTtsEngine.buildProviderConfigContent(), configFile.readText())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `release is safe when engine has not been initialized`() {
        SherpaOfflineTtsEngine.release()
    }
}
