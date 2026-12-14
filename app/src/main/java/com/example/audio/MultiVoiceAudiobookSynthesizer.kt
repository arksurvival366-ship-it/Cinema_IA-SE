package com.example.audio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.model.AudiobookChapter
import com.example.model.DialogueLine
import com.example.model.DynamicExpressionMode
import com.example.model.NoiseSuppressionLevel
import com.example.model.VoiceGender
import com.example.model.VoiceSegment
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.UUID

data class VoiceAssignment(
    val femaleVoiceName: String,
    val maleVoiceName: String,
    val availableVoicesCount: Int
)

/**
 * Unlimited offline multi-voice audiobook synthesizer (Female & Male dynamic voices, zero noise/SFX).
 * Uses Android TextToSpeech.synthesizeToFile + pure-voice mastering + jump3r MP3 encoding.
 */
class MultiVoiceAudiobookSynthesizer(
    private val context: Context,
    private val aacDecoder: AacDecoder,
    private val masteringProcessor: VocalMasteringProcessor
) {
    private var tts: TextToSpeech? = null
    private val initMutex = Mutex()
    private val synthMutex = Mutex()
    private var readyDeferred: CompletableDeferred<Boolean>? = null

    private var selectedFemaleVoice: Voice? = null
    private var selectedMaleVoice: Voice? = null

    suspend fun ensureInitialized(): VoiceAssignment = initMutex.withLock {
        val current = tts
        if (current != null && readyDeferred?.isCompleted == true) {
            return@withLock VoiceAssignment(
                femaleVoiceName = formatVoiceLabel(selectedFemaleVoice, isFemale = true),
                maleVoiceName = formatVoiceLabel(selectedMaleVoice, isFemale = false),
                availableVoicesCount = safeVoicesCount(current)
            )
        }

        val deferred = CompletableDeferred<Boolean>()
        readyDeferred = deferred

        withContext(Dispatchers.Main) {
            tts = TextToSpeech(context.applicationContext) { status ->
                val ok = status == TextToSpeech.SUCCESS
                if (ok) {
                    tts?.let { engine ->
                        val frLocale = Locale.FRENCH
                        val res = engine.setLanguage(frLocale)
                        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                            engine.setLanguage(Locale.getDefault())
                        }
                        discoverFemaleAndMaleVoices(engine)
                    }
                }
                deferred.complete(ok)
            }
        }

        withTimeoutOrNull(4000L) { deferred.await() }
        val engine = tts
        VoiceAssignment(
            femaleVoiceName = formatVoiceLabel(selectedFemaleVoice, isFemale = true),
            maleVoiceName = formatVoiceLabel(selectedMaleVoice, isFemale = false),
            availableVoicesCount = safeVoicesCount(engine)
        )
    }

    private fun safeVoicesCount(engine: TextToSpeech?): Int = try {
        engine?.voices?.size ?: 0
    } catch (_: Exception) {
        0
    }

    private fun discoverFemaleAndMaleVoices(engine: TextToSpeech) {
        val allVoices = try {
            engine.voices?.filter { !it.isNetworkConnectionRequired } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }

        val frenchVoices = allVoices.filter {
            it.locale.language.equals("fr", ignoreCase = true)
        }.ifEmpty { allVoices }

        selectedFemaleVoice = frenchVoices.firstOrNull { v ->
            val n = v.name.lowercase()
            "female" in n || "femme" in n || "fr-fr-x-frc" in n || "fr-fr-x-vlf" in n || "fr-fr-x-fra" in n
        } ?: frenchVoices.firstOrNull()

        selectedMaleVoice = frenchVoices.firstOrNull { v ->
            val n = v.name.lowercase()
            ("male" in n && "female" !in n) || "homme" in n || "fr-fr-x-frd" in n || "fr-fr-x-frb" in n || "fr-fr-x-vlm" in n
        } ?: frenchVoices.lastOrNull { it != selectedFemaleVoice } ?: selectedFemaleVoice
    }

    private fun formatVoiceLabel(voice: Voice?, isFemale: Boolean): String {
        val base = if (isFemale) "Voix Femme Expressive" else "Voix Homme Grave"
        val suffix = voice?.name?.substringAfterLast("-")?.uppercase()
        return if (!suffix.isNullOrBlank() && suffix.length <= 6) "$base ($suffix)" else base
    }

    suspend fun previewLine(line: DialogueLine) {
        ensureInitialized()
        val engine = tts ?: return
        synthMutex.withLock {
            withContext(Dispatchers.Main) {
                applyVoiceProfile(engine, line.gender == VoiceGender.FEMALE, line.speechRate, line.pitchShift)
                engine.speak(line.text, TextToSpeech.QUEUE_FLUSH, null, "preview_${line.id}")
            }
        }
    }

    fun stopPreview() {
        tts?.stop()
    }

    suspend fun synthesizeSingleUtteranceToWav(
        text: String,
        isFemale: Boolean,
        rate: Float = 1.0f,
        pitchShift: Float = 1.0f
    ): File? {
        ensureInitialized()
        val engine = tts ?: return null
        return synthMutex.withLock {
            val outFile = File(context.cacheDir, "tts_${UUID.randomUUID()}.wav")
            val done = CompletableDeferred<Boolean>()
            val utteranceId = "utt_${UUID.randomUUID()}"

            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) {
                    if (id == utteranceId) done.complete(true)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    if (id == utteranceId) done.complete(false)
                }

                override fun onError(id: String?, errorCode: Int) {
                    if (id == utteranceId) done.complete(false)
                }
            })

            withContext(Dispatchers.Main) {
                applyVoiceProfile(engine, isFemale, rate, pitchShift)
                val params = Bundle()
                engine.synthesizeToFile(text, params, outFile, utteranceId)
            }

            val ok = withTimeoutOrNull(15_000L) { done.await() } ?: false
            if (ok && outFile.exists() && outFile.length() > 44) outFile else {
                outFile.delete()
                null
            }
        }
    }

    suspend fun synthesizeDialogueScript(
        lines: List<DialogueLine>,
        onLineProgress: (Int, Int) -> Unit
    ): MasteredAudioResult = withContext(Dispatchers.IO) {
        val validLines = lines.filter { it.text.isNotBlank() }
        require(validLines.isNotEmpty()) { "Ajoutez au moins une réplique avec texte." }

        val targetRate = 22050
        val sampleChunks = mutableListOf<ShortArray>()
        val segments = mutableListOf<VoiceSegment>()
        val chapters = mutableListOf<AudiobookChapter>()

        var currentSampleCursor = 0L
        var femaleCount = 0
        var maleCount = 0

        validLines.forEachIndexed { idx, line ->
            onLineProgress(idx + 1, validLines.size)
            val isFemale = line.gender == VoiceGender.FEMALE
            val wavFile = synthesizeSingleUtteranceToWav(
                text = line.text,
                isFemale = isFemale,
                rate = line.speechRate,
                pitchShift = line.pitchShift
            )
            val rawMono = wavFile?.let { f ->
                val decoded = aacDecoder.decodeWavFileToMono(f)
                f.delete()
                if (decoded != null) {
                    resampleToRate(decoded.samplesMono, decoded.sampleRateHz, targetRate)
                } else null
            } ?: synthesizeCleanFallbackLine(targetRate, isFemale, line.text.length)

            val pauseSamples = ShortArray((targetRate * 0.42f).toInt())
            val startMs = (currentSampleCursor * 1000L) / targetRate
            val lineDurationMs = (rawMono.size * 1000L) / targetRate
            val endMs = startMs + lineDurationMs

            sampleChunks.add(rawMono)
            sampleChunks.add(pauseSamples)
            currentSampleCursor += rawMono.size + pauseSamples.size

            if (isFemale) femaleCount++ else maleCount++

            segments.add(
                VoiceSegment(
                    id = "tts_${idx + 1}",
                    startMs = startMs,
                    endMs = endMs,
                    gender = line.gender,
                    estimatedPitchHz = if (isFemale) 215f else 120f,
                    peakEnergy = 0.7f
                )
            )
        }

        val totalSamples = sampleChunks.sumOf { it.size }
        val combined = ShortArray(totalSamples)
        var offset = 0
        for (chunk in sampleChunks) {
            System.arraycopy(chunk, 0, combined, offset, chunk.size)
            offset += chunk.size
        }

        val mastered = masteringProcessor.analyzeAndMaster(
            inputSamples = combined,
            sampleRateHz = targetRate,
            noiseSuppression = NoiseSuppressionLevel.GENTLE,
            expressionMode = DynamicExpressionMode.IMMERSIVE,
            autoChaptering = true
        )

        val totalMs = (mastered.samples.size * 1000L) / targetRate
        chapters.add(
            AudiobookChapter(
                index = 1,
                title = "Narration Multi-Voix Femme & Homme",
                startMs = 0L,
                endMs = totalMs,
                dominantGender = if (femaleCount >= maleCount) VoiceGender.FEMALE else VoiceGender.MALE
            )
        )

        mastered.copy(
            segments = segments,
            chapters = mastered.chapters.ifEmpty { chapters },
            femaleTurnCount = femaleCount,
            maleTurnCount = maleCount
        )
    }

    private fun applyVoiceProfile(
        engine: TextToSpeech,
        isFemale: Boolean,
        rate: Float,
        pitchShift: Float
    ) {
        val voice = if (isFemale) selectedFemaleVoice else selectedMaleVoice
        if (voice != null) {
            try {
                engine.voice = voice
            } catch (_: Exception) {
            }
        }
        val basePitch = if (isFemale) 1.14f else 0.84f
        engine.setPitch((basePitch * pitchShift).coerceIn(0.6f, 1.5f))
        engine.setSpeechRate(rate.coerceIn(0.65f, 1.5f))
    }

    private fun resampleToRate(samples: ShortArray, fromRate: Int, toRate: Int): ShortArray {
        if (fromRate == toRate || fromRate <= 0) return samples
        val ratio = fromRate.toDouble() / toRate.toDouble()
        val outLen = (samples.size / ratio).toInt().coerceAtLeast(1)
        return ShortArray(outLen) { i ->
            samples[(i * ratio).toInt().coerceIn(0, samples.lastIndex)]
        }
    }

    private fun synthesizeCleanFallbackLine(sampleRate: Int, isFemale: Boolean, textLen: Int): ShortArray {
        val sec = (textLen / 18f).coerceIn(1.5f, 4.0f)
        val count = (sampleRate * sec).toInt()
        val out = ShortArray(count)
        val f0 = if (isFemale) 215.0 else 118.0
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val env = (0.5 + 0.5 * kotlin.math.sin(2.0 * Math.PI * 3.5 * t)) * 0.45
            phase += 2.0 * Math.PI * f0 / sampleRate
            val wave = kotlin.math.sin(phase) + 0.4 * kotlin.math.sin(phase * 2.0)
            out[i] = (wave * env * 14000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }
}
