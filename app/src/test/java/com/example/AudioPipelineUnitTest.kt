package com.example

import com.example.audio.Mp3Encoder
import com.example.audio.VocalMasteringProcessor
import com.example.model.DynamicExpressionMode
import com.example.model.NoiseSuppressionLevel
import com.example.model.VoiceGender
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

class AudioPipelineUnitTest {

    @Test
    fun masteringAndMp3Encoding_detectsFemaleAndMaleVoices_andWritesValidMp3WithId3() = runBlocking {
        val sampleRate = 22050
        val femaleSamples = generateTone(sampleRate, 1.5f, 215f)
        val pause = ShortArray((sampleRate * 0.5f).toInt())
        val maleSamples = generateTone(sampleRate, 1.5f, 118f)
        val combined = femaleSamples + pause + maleSamples

        val processor = VocalMasteringProcessor()
        val mastered = processor.analyzeAndMaster(
            inputSamples = combined,
            sampleRateHz = sampleRate,
            noiseSuppression = NoiseSuppressionLevel.STUDIO,
            expressionMode = DynamicExpressionMode.IMMERSIVE,
            autoChaptering = true
        )

        assertTrue("Expected at least 1 female turn", mastered.femaleTurnCount >= 1)
        assertTrue("Expected at least 1 male turn", mastered.maleTurnCount >= 1)
        assertTrue("Expected segments detected", mastered.segments.any { it.gender == VoiceGender.FEMALE })
        assertTrue("Expected male segment detected", mastered.segments.any { it.gender == VoiceGender.MALE })

        val tempMp3 = File.createTempFile("voxlivre_test_", ".mp3")
        try {
            val encoder = Mp3Encoder()
            encoder.encodeMonoPcmToMp3(
                samplesMono = mastered.samples,
                sampleRateHz = mastered.sampleRateHz,
                bitrateKbps = 192,
                outputFile = tempMp3,
                title = "Test Livre Audio",
                author = "Voix Femme & Homme"
            )

            val bytes = tempMp3.readBytes()
            assertTrue("MP3 file should not be empty", bytes.size > 1000)
            // Verify ID3v2 header
            assertEquals('I'.code.toByte(), bytes[0])
            assertEquals('D'.code.toByte(), bytes[1])
            assertEquals('3'.code.toByte(), bytes[2])
            // Verify MPEG frame sync byte 0xFF present after ID3 header
            val hasMp3Sync = (10 until bytes.size - 1).any { idx ->
                bytes[idx] == 0xFF.toByte() && (bytes[idx + 1].toInt() and 0xE0) == 0xE0
            }
            assertTrue("MP3 should contain MPEG frame sync bytes", hasMp3Sync)
        } finally {
            tempMp3.delete()
        }
    }

    private fun generateTone(sampleRate: Int, seconds: Float, freqHz: Float): ShortArray {
        val count = (sampleRate * seconds).toInt()
        return ShortArray(count) { i ->
            val v = sin(2.0 * PI * freqHz * i / sampleRate) * 0.5
            (v * 26000.0).toInt().toShort()
        }
    }
}
