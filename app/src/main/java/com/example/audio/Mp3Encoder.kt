package com.example.audio

import de.sciss.jump3r.lowlevel.LameEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.sound.sampled.AudioFormat
import kotlin.coroutines.coroutineContext
import kotlin.math.min

/**
 * Pure-Kotlin/Java LAME MP3 encoder using de.sciss:jump3r with ID3v2.3 audiobook tags.
 * Zero quotas, zero length limits.
 */
class Mp3Encoder {

    suspend fun encodeMonoPcmToMp3(
        samplesMono: ShortArray,
        sampleRateHz: Int,
        bitrateKbps: Int,
        outputFile: File,
        title: String,
        author: String,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        outputFile.parentFile?.mkdirs()

        // Supported standard MPEG-1 / MPEG-2 sample rates for LAME
        val targetRate = normalizeSampleRateForMp3(sampleRateHz)
        val pcmSamples = if (targetRate != sampleRateHz) {
            resampleLinear(samplesMono, sampleRateHz, targetRate)
        } else {
            samplesMono
        }

        val audioFormat = AudioFormat(
            targetRate.toFloat(),
            16,
            1,
            true,
            false
        )

        val encoder = LameEncoder(
            audioFormat,
            bitrateKbps,
            LameEncoder.CHANNEL_MODE_MONO,
            LameEncoder.QUALITY_HIGHEST,
            false
        )

        val id3Header = buildId3v23Header(
            title = title,
            artist = author,
            album = "VoxLivre Studio • Livre Audio",
            genre = "Audiobook"
        )

        val pcmByteBuffer = ByteArray(encoder.getPCMBufferSize().coerceAtLeast(4096))
        val mp3Buffer = ByteArray(encoder.getMP3BufferSize().coerceAtLeast(16384))

        FileOutputStream(outputFile).use { fos ->
            fos.write(id3Header)

            val totalSamples = pcmSamples.size
            var sampleOffset = 0
            val chunkSampleCount = pcmByteBuffer.size / 2

            while (sampleOffset < totalSamples) {
                coroutineContext.ensureActive()
                val count = min(chunkSampleCount, totalSamples - sampleOffset)
                val byteLen = count * 2

                val bb = ByteBuffer.wrap(pcmByteBuffer, 0, byteLen).order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until count) {
                    bb.putShort(pcmSamples[sampleOffset + i])
                }

                val encoded = encoder.encodeBuffer(pcmByteBuffer, 0, byteLen, mp3Buffer)
                if (encoded > 0) {
                    fos.write(mp3Buffer, 0, encoded)
                }

                sampleOffset += count
                if (totalSamples > 0) {
                    onProgress(min(0.95f, sampleOffset.toFloat() / totalSamples.toFloat()))
                }
            }

            val finalBytes = encoder.encodeFinish(mp3Buffer)
            if (finalBytes > 0) {
                fos.write(mp3Buffer, 0, finalBytes)
            }
            fos.flush()
        }

        encoder.close()
        onProgress(1f)
        outputFile
    }

    private fun normalizeSampleRateForMp3(rate: Int): Int = when {
        rate >= 46000 -> 48000
        rate >= 38000 -> 44100
        rate >= 28000 -> 32000
        rate >= 23000 -> 24000
        rate >= 19000 -> 22050
        else -> 16000
    }

    private fun resampleLinear(input: ShortArray, fromRate: Int, toRate: Int): ShortArray {
        if (input.isEmpty() || fromRate <= 0 || toRate <= 0 || fromRate == toRate) return input
        val ratio = fromRate.toDouble() / toRate.toDouble()
        val outLen = ((input.size.toDouble() / ratio)).toInt().coerceAtLeast(1)
        val out = ShortArray(outLen)
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, input.lastIndex)
            val idx1 = (idx0 + 1).coerceIn(0, input.lastIndex)
            val frac = (srcPos - idx0).toFloat()
            val sample = input[idx0] * (1f - frac) + input[idx1] * frac
            out[i] = sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun buildId3v23Header(
        title: String,
        artist: String,
        album: String,
        genre: String
    ): ByteArray {
        val frames = ByteArrayOutputStream()
        writeTextFrame(frames, "TIT2", title)
        writeTextFrame(frames, "TPE1", artist)
        writeTextFrame(frames, "TALB", album)
        writeTextFrame(frames, "TCON", genre)

        val frameBytes = frames.toByteArray()
        val header = ByteArray(10 + frameBytes.size)
        header[0] = 'I'.code.toByte()
        header[1] = 'D'.code.toByte()
        header[2] = '3'.code.toByte()
        header[3] = 3 // ID3v2.3
        header[4] = 0
        header[5] = 0
        // Synchsafe 28-bit size
        val size = frameBytes.size
        header[6] = ((size shr 21) and 0x7F).toByte()
        header[7] = ((size shr 14) and 0x7F).toByte()
        header[8] = ((size shr 7) and 0x7F).toByte()
        header[9] = (size and 0x7F).toByte()
        System.arraycopy(frameBytes, 0, header, 10, frameBytes.size)
        return header
    }

    private fun writeTextFrame(out: ByteArrayOutputStream, frameId: String, text: String) {
        val utf16Bytes = text.toByteArray(Charsets.UTF_16) // Includes BOM
        val payloadSize = 1 + utf16Bytes.size
        out.write(frameId.toByteArray(Charsets.US_ASCII), 0, 4)
        out.write((payloadSize shr 24) and 0xFF)
        out.write((payloadSize shr 16) and 0xFF)
        out.write((payloadSize shr 8) and 0xFF)
        out.write(payloadSize and 0xFF)
        out.write(0)
        out.write(0)
        out.write(1) // UTF-16 with BOM encoding flag
        out.write(utf16Bytes)
    }
}
