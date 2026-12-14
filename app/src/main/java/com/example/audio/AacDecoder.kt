package com.example.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.SourceAudioPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class DecodedPcmAudio(
    val samplesMono: ShortArray,
    val sampleRateHz: Int,
    val originalChannels: Int,
    val durationMs: Long,
    val codecLabel: String
)

class AacDecoder(private val context: Context) {

    suspend fun inspectAudio(uri: Uri): SourceAudioPreview = withContext(Dispatchers.IO) {
        val (name, size) = queryDisplayNameAndSize(uri)
        if (name.endsWith(".wav", ignoreCase = true)) {
            val wavInfo = inspectWavHeader(uri)
            if (wavInfo != null) {
                return@withContext SourceAudioPreview(
                    uriString = uri.toString(),
                    displayName = name,
                    fileSizeBytes = size,
                    durationMs = wavInfo.first,
                    sampleRateHz = wavInfo.second,
                    channels = wavInfo.third,
                    codecLabel = "PCM WAV"
                )
            }
        }

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            val audioTrackIndex = findAudioTrack(extractor)
                ?: throw IllegalArgumentException("Aucune piste audio détectée dans ce fichier.")
            val format = extractor.getTrackFormat(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: "audio/mp4a-latm"
            val sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44100
            val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 1
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else 0L

            SourceAudioPreview(
                uriString = uri.toString(),
                displayName = name,
                fileSizeBytes = size,
                durationMs = max(0L, durationUs / 1000L),
                sampleRateHz = sampleRate,
                channels = channels,
                codecLabel = when {
                    mime.contains("mp4a", true) || name.endsWith(".aac", true) -> "AAC-LC"
                    mime.contains("mpeg", true) -> "MP3"
                    mime.contains("opus", true) -> "OPUS"
                    mime.contains("vorbis", true) -> "OGG"
                    else -> mime.substringAfter('/').uppercase()
                }
            )
        } finally {
            extractor.release()
        }
    }

    suspend fun decodeToMonoPcm(
        uri: Uri,
        onProgress: (Float) -> Unit = {}
    ): DecodedPcmAudio = withContext(Dispatchers.IO) {
        val (name, _) = queryDisplayNameAndSize(uri)
        if (name.endsWith(".wav", ignoreCase = true)) {
            decodeWavIfValid(uri)?.let {
                onProgress(1f)
                return@withContext it
            }
        }

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val trackIndex = findAudioTrack(extractor)
                ?: throw IllegalArgumentException("Impossible de trouver une piste audio AAC valide.")
            extractor.selectTrack(trackIndex)

            val inputFormat = extractor.getTrackFormat(trackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalArgumentException("Type MIME audio manquant.")
            val expectedDurationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(MediaFormat.KEY_DURATION)
            } else 0L

            var sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44100
            var channelCount = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 1

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val pcmByteStream = ByteArrayOutputStream(65536)
            var inputEos = false
            var outputEos = false
            val timeoutUs = 10_000L

            while (!outputEos) {
                coroutineContext.ensureActive()

                if (!inputEos) {
                    val inIndex = codec.dequeueInputBuffer(timeoutUs)
                    if (inIndex >= 0) {
                        val inBuffer = codec.getInputBuffer(inIndex)
                        if (inBuffer != null) {
                            val sampleSize = extractor.readSampleData(inBuffer, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(
                                    inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputEos = true
                            } else {
                                val pts = extractor.sampleTime
                                codec.queueInputBuffer(inIndex, 0, sampleSize, pts, 0)
                                extractor.advance()
                                if (expectedDurationUs > 0L && pts >= 0L) {
                                    onProgress(min(0.95f, pts.toFloat() / expectedDurationUs.toFloat()))
                                }
                            }
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFormat = codec.outputFormat
                        if (outFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                    outIndex >= 0 -> {
                        val outBuffer = codec.getOutputBuffer(outIndex)
                        if (outBuffer != null && bufferInfo.size > 0) {
                            outBuffer.position(bufferInfo.offset)
                            outBuffer.limit(bufferInfo.offset + bufferInfo.size)
                            val chunk = ByteArray(bufferInfo.size)
                            outBuffer.get(chunk)
                            pcmByteStream.write(chunk)
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputEos = true
                        }
                    }
                }
            }

            onProgress(1f)
            val rawBytes = pcmByteStream.toByteArray()
            val monoSamples = downmixLittleEndian16BitToMono(rawBytes, channelCount)
            val durationMs = if (sampleRate > 0) {
                (monoSamples.size * 1000L) / sampleRate
            } else 0L

            DecodedPcmAudio(
                samplesMono = monoSamples,
                sampleRateHz = sampleRate,
                originalChannels = channelCount,
                durationMs = durationMs,
                codecLabel = if (mime.contains("mp4a", true)) "AAC-LC" else mime.substringAfter('/').uppercase()
            )
        } finally {
            try {
                codec?.stop()
            } catch (_: Exception) {
            }
            try {
                codec?.release()
            } catch (_: Exception) {
            }
            extractor.release()
        }
    }

    fun decodeWavFileToMono(file: File): DecodedPcmAudio? {
        if (!file.exists()) return null
        FileInputStream(file).use { fis ->
            val bytes = fis.readBytes()
            return parseWavBytes(bytes)
        }
    }

    private fun decodeWavIfValid(uri: Uri): DecodedPcmAudio? {
        context.contentResolver.openInputStream(uri)?.use { input ->
            return parseWavBytes(input.readBytes())
        }
        return null
    }

    private fun parseWavBytes(bytes: ByteArray): DecodedPcmAudio? {
        if (bytes.size < 44) return null
        if (String(bytes, 0, 4) != "RIFF" || String(bytes, 8, 4) != "WAVE") return null

        var offset = 12
        var channels = 1
        var sampleRate = 22050
        var bitsPerSample = 16
        var dataStart = -1
        var dataSize = 0

        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        while (offset + 8 <= bytes.size) {
            val chunkId = String(bytes, offset, 4)
            val chunkSize = bb.getInt(offset + 4)
            val bodyStart = offset + 8
            if (chunkId == "fmt " && chunkSize >= 16 && bodyStart + 16 <= bytes.size) {
                channels = bb.getShort(bodyStart + 2).toInt() and 0xFFFF
                sampleRate = bb.getInt(bodyStart + 4)
                bitsPerSample = bb.getShort(bodyStart + 14).toInt() and 0xFFFF
            } else if (chunkId == "data") {
                dataStart = bodyStart
                dataSize = min(chunkSize, bytes.size - bodyStart)
                break
            }
            offset = bodyStart + max(0, chunkSize) + (chunkSize and 1)
        }

        if (dataStart < 0 || dataSize <= 0 || bitsPerSample != 16) return null
        val pcmBytes = bytes.copyOfRange(dataStart, dataStart + dataSize)
        val mono = downmixLittleEndian16BitToMono(pcmBytes, max(1, channels))
        val durationMs = if (sampleRate > 0) (mono.size * 1000L) / sampleRate else 0L
        return DecodedPcmAudio(
            samplesMono = mono,
            sampleRateHz = sampleRate,
            originalChannels = channels,
            durationMs = durationMs,
            codecLabel = "WAV PCM"
        )
    }

    private fun inspectWavHeader(uri: Uri): Triple<Long, Int, Int>? {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val header = ByteArray(44)
            val read = input.read(header)
            if (read < 44) return null
            if (String(header, 0, 4) != "RIFF" || String(header, 8, 4) != "WAVE") return null
            val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            val channels = bb.getShort(22).toInt() and 0xFFFF
            val sampleRate = bb.getInt(24)
            val byteRate = bb.getInt(28)
            val dataSize = bb.getInt(40)
            val durationMs = if (byteRate > 0) (dataSize * 1000L) / byteRate else 0L
            return Triple(durationMs, sampleRate, channels)
        }
        return null
    }

    private fun downmixLittleEndian16BitToMono(bytes: ByteArray, channels: Int): ShortArray {
        val ch = max(1, channels)
        val totalSamples = bytes.size / 2
        val frameCount = totalSamples / ch
        val out = ShortArray(frameCount)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frameCount) {
            var sum = 0
            for (c in 0 until ch) {
                sum += bb.getShort((i * ch + c) * 2).toInt()
            }
            out[i] = (sum / ch).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun findAudioTrack(extractor: MediaExtractor): Int? {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return i
        }
        return null
    }

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "audio.aac"
        var size = 0L
        if (uri.scheme == "file") {
            val f = File(uri.path ?: "")
            if (f.exists()) {
                name = f.name
                size = f.length()
            }
            return name to size
        }
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) {
                    name = cursor.getString(nameIdx) ?: name
                }
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    size = cursor.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }

    companion object {
        fun computeWaveformPeaks(samples: ShortArray, barCount: Int = 80): List<Float> {
            if (samples.isEmpty() || barCount <= 0) return List(barCount) { 0.1f }
            val step = max(1, samples.size / barCount)
            val peaks = MutableList(barCount) { 0f }
            var globalMax = 1f
            for (b in 0 until barCount) {
                val start = b * step
                val end = min(samples.size, start + step)
                var maxAmp = 0f
                for (i in start until end) {
                    val v = abs(samples[i].toFloat())
                    if (v > maxAmp) maxAmp = v
                }
                peaks[b] = maxAmp
                if (maxAmp > globalMax) globalMax = maxAmp
            }
            return peaks.map { (it / globalMax).coerceIn(0.08f, 1f) }
        }
    }
}
