package com.example.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Generates a real ADTS .aac sample file with alternating Female and Male vocal segments
 * (using device TTS if available, or clean formant vocal synthesis fallback) so users can
 * test the AAC -> MP3 audiobook mastering workflow immediately.
 */
class SampleAacGenerator(
    private val context: Context,
    private val aacDecoder: AacDecoder
) {

    suspend fun generateDemoDialogueAac(
        multiVoiceSynthesizer: MultiVoiceAudiobookSynthesizer
    ): File = withContext(Dispatchers.IO) {
        val sampleDir = File(context.filesDir, "samples").apply { mkdirs() }
        val outFile = File(sampleDir, "dialogue_femme_homme_demo.aac")

        val sampleRate = 22050
        val pcmSamples = try {
            val wav1 = multiVoiceSynthesizer.synthesizeSingleUtteranceToWav(
                text = "Chapitre un. Le vent tombait doucement sur les toits d'ardoise tandis que la bibliothèque s'illuminait.",
                isFemale = true,
                rate = 0.96f
            )
            val wav2 = multiVoiceSynthesizer.synthesizeSingleUtteranceToWav(
                text = "Est-ce vraiment ici que le manuscrit a été conservé pendant tout ce temps, demanda-t-il à voix basse ?",
                isFemale = false,
                rate = 0.94f
            )
            val wav3 = multiVoiceSynthesizer.synthesizeSingleUtteranceToWav(
                text = "Oui, répondit-elle avec calme. Écoute le silence entre chaque page, il ne contient que nos voix.",
                isFemale = true,
                rate = 0.97f
            )

            val d1 = wav1?.let { aacDecoder.decodeWavFileToMono(it) }
            val d2 = wav2?.let { aacDecoder.decodeWavFileToMono(it) }
            val d3 = wav3?.let { aacDecoder.decodeWavFileToMono(it) }
            wav1?.delete()
            wav2?.delete()
            wav3?.delete()

            if (d1 != null && d2 != null && d3 != null) {
                val targetRate = d1.sampleRateHz
                val pause = ShortArray((targetRate * 0.55f).toInt())
                val longPause = ShortArray((targetRate * 1.55f).toInt())
                val merged = d1.samplesMono + pause + resampleIfNeeded(d2.samplesMono, d2.sampleRateHz, targetRate) + longPause + resampleIfNeeded(d3.samplesMono, d3.sampleRateHz, targetRate)
                encodeMonoPcmToAdtsAac(merged, targetRate, outFile)
                return@withContext outFile
            }
            synthesizeFormantDialogueFallback(sampleRate)
        } catch (_: Exception) {
            synthesizeFormantDialogueFallback(sampleRate)
        }

        encodeMonoPcmToAdtsAac(pcmSamples, sampleRate, outFile)
        outFile
    }

    private fun resampleIfNeeded(samples: ShortArray, fromRate: Int, toRate: Int): ShortArray {
        if (fromRate == toRate || fromRate <= 0 || toRate <= 0) return samples
        val ratio = fromRate.toDouble() / toRate.toDouble()
        val outLen = (samples.size / ratio).toInt().coerceAtLeast(1)
        return ShortArray(outLen) { i ->
            val idx = (i * ratio).toInt().coerceIn(0, samples.lastIndex)
            samples[idx]
        }
    }

    private fun synthesizeFormantDialogueFallback(sampleRate: Int): ShortArray {
        // Synthesizes distinct Female (F0 ~215 Hz) and Male (F0 ~118 Hz) speech-like vowel cadences
        val seg1 = synthesizeSyllableCadence(sampleRate, durationSec = 2.6f, basePitchHz = 216f)
        val pause1 = ShortArray((sampleRate * 0.5f).toInt())
        val seg2 = synthesizeSyllableCadence(sampleRate, durationSec = 2.8f, basePitchHz = 118f)
        val longPause = ShortArray((sampleRate * 1.6f).toInt())
        val seg3 = synthesizeSyllableCadence(sampleRate, durationSec = 2.4f, basePitchHz = 212f)
        return seg1 + pause1 + seg2 + longPause + seg3
    }

    private fun synthesizeSyllableCadence(
        sampleRate: Int,
        durationSec: Float,
        basePitchHz: Float
    ): ShortArray {
        val total = (sampleRate * durationSec).toInt()
        val out = ShortArray(total)
        var phase = 0.0
        for (i in 0 until total) {
            val t = i.toFloat() / sampleRate
            // Syllable envelope at ~3.8 Hz
            val env = (0.5f + 0.5f * sin(2f * PI.toFloat() * 3.8f * t)) *
                (1f - exp(-t * 14f)) *
                (1f - exp(-(durationSec - t).coerceAtLeast(0f) * 14f))
            val pitch = basePitchHz * (1f + 0.06f * sin(2f * PI.toFloat() * 1.7f * t))
            phase += 2.0 * PI * pitch / sampleRate
            val fundamental = sin(phase)
            val formant2 = 0.55 * sin(phase * 2.0) + 0.30 * sin(phase * 3.0)
            val s = ((fundamental + formant2) * 0.35 * env).toFloat()
            out[i] = (s * 24000f).coerceIn(-32767f, 32767f).toInt().toShort()
        }
        return out
    }

    private fun encodeMonoPcmToAdtsAac(samples: ShortArray, sampleRate: Int, outFile: File) {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 96_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        encoder.start()

        val freqIdx = adtsFreqIndex(sampleRate)
        val bufferInfo = MediaCodec.BufferInfo()

        FileOutputStream(outFile).use { fos ->
            val totalSamples = samples.size
            var sampleOffset = 0
            var inputDone = false
            var outputDone = false
            val timeoutUs = 10_000L

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = encoder.dequeueInputBuffer(timeoutUs)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            if (sampleOffset >= totalSamples) {
                                encoder.queueInputBuffer(
                                    inIdx, 0, 0,
                                    (sampleOffset * 1_000_000L) / sampleRate,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                val maxSamplesInBuf = inBuf.remaining() / 2
                                val count = minOf(1024, maxSamplesInBuf, totalSamples - sampleOffset)
                                val bb = ByteBuffer.allocate(count * 2).order(ByteOrder.LITTLE_ENDIAN)
                                for (i in 0 until count) {
                                    bb.putShort(samples[sampleOffset + i])
                                }
                                inBuf.put(bb.array())
                                val ptsUs = (sampleOffset * 1_000_000L) / sampleRate
                                encoder.queueInputBuffer(inIdx, 0, count * 2, ptsUs, 0)
                                sampleOffset += count
                            }
                        }
                    }
                }

                val outIdx = encoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
                if (outIdx >= 0) {
                    val outBuf = encoder.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0 &&
                        (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                    ) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val aacData = ByteArray(bufferInfo.size)
                        outBuf.get(aacData)
                        val adtsHeader = createAdtsHeader(aacData.size + 7, freqIdx, 1)
                        fos.write(adtsHeader)
                        fos.write(aacData)
                    }
                    encoder.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }
        }

        encoder.stop()
        encoder.release()
    }

    private fun createAdtsHeader(packetLen: Int, freqIdx: Int, chanCfg: Int): ByteArray {
        val profile = 2 // AAC LC
        return byteArrayOf(
            0xFF.toByte(),
            0xF9.toByte(),
            (((profile - 1) shl 6) + (freqIdx shl 2) + (chanCfg shr 2)).toByte(),
            (((chanCfg and 3) shl 6) + (packetLen shr 11)).toByte(),
            ((packetLen and 0x7FF) shr 3).toByte(),
            (((packetLen and 7) shl 5) + 0x1F).toByte(),
            0xFC.toByte()
        )
    }

    private fun adtsFreqIndex(sampleRate: Int): Int = when (sampleRate) {
        96000 -> 0
        88200 -> 1
        64000 -> 2
        48000 -> 3
        44100 -> 4
        32000 -> 5
        24000 -> 6
        22050 -> 7
        16000 -> 8
        12000 -> 9
        11025 -> 10
        8000 -> 11
        else -> 7
    }
}
