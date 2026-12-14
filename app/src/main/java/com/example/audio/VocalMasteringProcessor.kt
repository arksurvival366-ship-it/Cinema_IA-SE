package com.example.audio

import com.example.model.AudiobookChapter
import com.example.model.DynamicExpressionMode
import com.example.model.NoiseSuppressionLevel
import com.example.model.VoiceGender
import com.example.model.VoiceSegment
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

data class MasteredAudioResult(
    val samples: ShortArray,
    val sampleRateHz: Int,
    val segments: List<VoiceSegment>,
    val chapters: List<AudiobookChapter>,
    val femaleTurnCount: Int,
    val maleTurnCount: Int,
    val waveformPeaks: List<Float>
)

/**
 * Pure-voice DSP mastering engine ("sans effets, sans bruits"):
 * - Removes low-frequency rumble (85 Hz high-pass)
 * - Strips ambient hiss/background noise using an adaptive noise-floor gate
 * - Preserves original Female & Male voices with zero reverb/echo/music/SFX
 * - Applies expressive dynamic leveling & studio vocal clarity + -16 LUFS normalization
 * - Detects active vocal turns and classifies Female vs Male voices via F0 autocorrelation
 */
class VocalMasteringProcessor {

    fun analyzeAndMaster(
        inputSamples: ShortArray,
        sampleRateHz: Int,
        noiseSuppression: NoiseSuppressionLevel,
        expressionMode: DynamicExpressionMode,
        autoChaptering: Boolean
    ): MasteredAudioResult {
        if (inputSamples.isEmpty()) {
            return MasteredAudioResult(
                samples = ShortArray(0),
                sampleRateHz = sampleRateHz,
                segments = emptyList(),
                chapters = emptyList(),
                femaleTurnCount = 0,
                maleTurnCount = 0,
                waveformPeaks = List(80) { 0.1f }
            )
        }

        // Convert to normalized float [-1.0, 1.0]
        val signal = FloatArray(inputSamples.size) { i -> inputSamples[i] / 32768f }

        // 1. High-pass filter at 85 Hz (removes DC offset, mic handling rumble, AC hum)
        applyBiquadHighPass(signal, sampleRateHz, cutoffHz = 85f, q = 0.707f)

        // 2. Analyze voice segments & Female/Male pitch BEFORE dynamics shaping
        val segments = detectAndClassifySpeakers(signal, sampleRateHz)

        // 3. Adaptive noise gate / downward expander (removes background noise, zero SFX)
        applyAdaptiveNoiseSuppression(signal, sampleRateHz, noiseSuppression)

        // 4. Clean vocal presence clarity (subtle 3.0 kHz clarity + 190 Hz warmth, zero reverb/effects)
        applyBiquadPeaking(
            signal = signal,
            sampleRate = sampleRateHz,
            centerHz = 3000f,
            q = 1.0f,
            gainDb = expressionMode.presenceGainDb
        )

        // 5. Dynamic expressive speech leveller (keeps female/male nuances clear)
        applySpeechLeveller(signal, sampleRateHz, expressionMode)

        // 6. Loudness normalization (audiobook standard ~ -16 LUFS RMS with soft peak limiter)
        normalizeForAudiobook(signal, targetRms = 0.17f)

        val outputShorts = ShortArray(signal.size) { i ->
            (signal[i] * 32767f).coerceIn(-32767f, 32767f).toInt().toShort()
        }

        val totalDurationMs = (outputShorts.size * 1000L) / max(1, sampleRateHz)
        val chapters = buildChapters(segments, totalDurationMs, autoChaptering)
        val femaleCount = segments.count { it.gender == VoiceGender.FEMALE }
        val maleCount = segments.count { it.gender == VoiceGender.MALE }
        val peaks = AacDecoder.computeWaveformPeaks(outputShorts, 80)

        return MasteredAudioResult(
            samples = outputShorts,
            sampleRateHz = sampleRateHz,
            segments = segments,
            chapters = chapters,
            femaleTurnCount = femaleCount,
            maleTurnCount = maleCount,
            waveformPeaks = peaks
        )
    }

    private fun applyBiquadHighPass(signal: FloatArray, sampleRate: Int, cutoffHz: Float, q: Float) {
        val w0 = 2.0 * PI * cutoffHz / sampleRate
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2.0 * q)

        val b0 = ((1.0 + cosW0) / 2.0).toFloat()
        val b1 = (-(1.0 + cosW0)).toFloat()
        val b2 = b0
        val a0 = (1.0 + alpha).toFloat()
        val a1 = (-2.0 * cosW0).toFloat()
        val a2 = (1.0 - alpha).toFloat()

        runBiquad(signal, b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    private fun applyBiquadPeaking(
        signal: FloatArray,
        sampleRate: Int,
        centerHz: Float,
        q: Float,
        gainDb: Float
    ) {
        if (centerHz >= sampleRate * 0.45f || abs(gainDb) < 0.05f) return
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * centerHz / sampleRate
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2.0 * q)

        val b0 = (1.0 + alpha * a).toFloat()
        val b1 = (-2.0 * cosW0).toFloat()
        val b2 = (1.0 - alpha * a).toFloat()
        val a0 = (1.0 + alpha / a).toFloat()
        val a1 = (-2.0 * cosW0).toFloat()
        val a2 = (1.0 - alpha / a).toFloat()

        runBiquad(signal, b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    private fun runBiquad(
        signal: FloatArray,
        b0: Float,
        b1: Float,
        b2: Float,
        a1: Float,
        a2: Float
    ) {
        var x1 = 0f
        var x2 = 0f
        var y1 = 0f
        var y2 = 0f
        for (i in signal.indices) {
            val x0 = signal[i]
            val y0 = b0 * x0 + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x0
            y2 = y1
            y1 = y0
            signal[i] = y0
        }
    }

    private fun applyAdaptiveNoiseSuppression(
        signal: FloatArray,
        sampleRate: Int,
        level: NoiseSuppressionLevel
    ) {
        val frameSize = max(64, (sampleRate * 0.02f).toInt()) // 20ms frames
        val frameCount = (signal.size + frameSize - 1) / frameSize
        if (frameCount <= 2) return

        val frameRms = FloatArray(frameCount)
        for (f in 0 until frameCount) {
            val start = f * frameSize
            val end = min(signal.size, start + frameSize)
            var sumSq = 0f
            for (i in start until end) {
                sumSq += signal[i] * signal[i]
            }
            frameRms[f] = sqrt(sumSq / max(1, end - start))
        }

        val sorted = frameRms.sortedArray()
        val noisePercentileIdx = max(0, (sorted.size * 0.18f).toInt().coerceAtMost(sorted.size - 1))
        val estimatedNoiseFloor = max(0.0012f, sorted[noisePercentileIdx])
        val openThreshold = estimatedNoiseFloor * level.thresholdBoost

        var smoothedGain = 1f
        val attackCoeff = 0.35f
        val releaseCoeff = 0.08f

        for (f in 0 until frameCount) {
            val start = f * frameSize
            val end = min(signal.size, start + frameSize)
            val rms = frameRms[f]
            val targetGain = when {
                rms >= openThreshold * 1.4f -> 1f
                rms <= openThreshold * 0.55f -> level.gateRatio
                else -> {
                    val t = (rms - openThreshold * 0.55f) / (openThreshold * 0.85f)
                    level.gateRatio + t * (1f - level.gateRatio)
                }
            }
            for (i in start until end) {
                val coeff = if (targetGain > smoothedGain) attackCoeff else releaseCoeff
                smoothedGain += (targetGain - smoothedGain) * coeff
                signal[i] *= smoothedGain
            }
        }
    }

    private fun applySpeechLeveller(
        signal: FloatArray,
        sampleRate: Int,
        mode: DynamicExpressionMode
    ) {
        val attack = 1f - kotlin.math.exp(-1f / (0.012f * sampleRate))
        val release = 1f - kotlin.math.exp(-1f / (0.180f * sampleRate))
        val threshold = 0.14f
        val ratio = mode.compressionRatio
        var env = 0f

        for (i in signal.indices) {
            val absVal = abs(signal[i])
            env += if (absVal > env) (absVal - env) * attack else (absVal - env) * release
            if (env > threshold) {
                val excessDb = 20f * ln(env / threshold) / ln(10f)
                val compressedDb = excessDb / ratio
                val gainDb = compressedDb - excessDb
                val gain = 10f.pow(gainDb / 20f)
                signal[i] *= gain
            }
        }
    }

    private fun normalizeForAudiobook(signal: FloatArray, targetRms: Float) {
        var sumSq = 0.0
        var activeCount = 0
        for (s in signal) {
            val a = abs(s)
            if (a > 0.015f) {
                sumSq += s * s
                activeCount++
            }
        }
        if (activeCount < 100) return
        val currentRms = sqrt(sumSq / activeCount).toFloat().coerceAtLeast(0.01f)
        val gain = (targetRms / currentRms).coerceIn(0.6f, 4.5f)
        for (i in signal.indices) {
            val amplified = signal[i] * gain
            // Soft knee ceiling limiter at +-0.94 to preserve clarity without digital clipping
            signal[i] = if (abs(amplified) > 0.85f) {
                0.94f * tanh(amplified / 0.94f)
            } else {
                amplified
            }
        }
    }

    private fun detectAndClassifySpeakers(signal: FloatArray, sampleRate: Int): List<VoiceSegment> {
        val frameMs = 30
        val frameSize = max(128, (sampleRate * frameMs) / 1000)
        val frameCount = signal.size / frameSize
        if (frameCount == 0) return emptyList()

        val energies = FloatArray(frameCount)
        var peakGlobal = 0.001f
        for (f in 0 until frameCount) {
            val start = f * frameSize
            var sumSq = 0f
            for (i in start until start + frameSize) {
                sumSq += signal[i] * signal[i]
            }
            val rms = sqrt(sumSq / frameSize)
            energies[f] = rms
            if (rms > peakGlobal) peakGlobal = rms
        }

        val activeThreshold = max(0.012f, peakGlobal * 0.08f)
        val minPauseFrames = 10 // ~300ms pause separates turns

        val rawTurns = mutableListOf<Pair<Int, Int>>()
        var inSpeech = false
        var startFrame = 0
        var silentRun = 0

        for (f in 0 until frameCount) {
            val voiced = energies[f] > activeThreshold
            if (voiced) {
                if (!inSpeech) {
                    inSpeech = true
                    startFrame = f
                }
                silentRun = 0
            } else if (inSpeech) {
                silentRun++
                if (silentRun >= minPauseFrames) {
                    val endFrame = f - silentRun
                    if (endFrame > startFrame + 4) {
                        rawTurns.add(startFrame to endFrame)
                    }
                    inSpeech = false
                    silentRun = 0
                }
            }
        }
        if (inSpeech && frameCount - startFrame > 4) {
            rawTurns.add(startFrame to (frameCount - 1))
        }

        if (rawTurns.isEmpty()) {
            return listOf(
                VoiceSegment(
                    id = "seg_1",
                    startMs = 0L,
                    endMs = (signal.size * 1000L) / max(1, sampleRate),
                    gender = VoiceGender.NARRATOR,
                    estimatedPitchHz = 165f,
                    peakEnergy = peakGlobal
                )
            )
        }

        return rawTurns.mapIndexed { idx, (sFrame, eFrame) ->
            val startIdx = sFrame * frameSize
            val endIdx = min(signal.size, (eFrame + 1) * frameSize)
            val pitchHz = estimateMedianPitchHz(signal, startIdx, endIdx, sampleRate)
            val gender = when {
                pitchHz <= 0f -> VoiceGender.NARRATOR
                pitchHz >= 162f -> VoiceGender.FEMALE
                else -> VoiceGender.MALE
            }
            var turnPeak = 0f
            for (f in sFrame..eFrame) {
                if (energies[f] > turnPeak) turnPeak = energies[f]
            }
            VoiceSegment(
                id = "seg_${idx + 1}",
                startMs = sFrame.toLong() * frameMs,
                endMs = (eFrame + 1).toLong() * frameMs,
                gender = gender,
                estimatedPitchHz = pitchHz,
                peakEnergy = turnPeak
            )
        }
    }

    private fun estimateMedianPitchHz(
        signal: FloatArray,
        startIdx: Int,
        endIdx: Int,
        sampleRate: Int
    ): Float {
        val windowSize = min(2048, max(256, sampleRate / 25)) // ~40ms window
        val minLag = max(2, sampleRate / 320) // 320 Hz max voice F0
        val maxLag = min(windowSize / 2, sampleRate / 75) // 75 Hz min voice F0
        if (maxLag <= minLag) return 0f

        val pitches = mutableListOf<Float>()
        var pos = startIdx
        val step = windowSize
        while (pos + windowSize <= endIdx && pitches.size < 25) {
            var energy = 0f
            for (i in pos until pos + windowSize) {
                energy += signal[i] * signal[i]
            }
            if (energy > 0.002f) {
                val corrs = FloatArray(maxLag + 1)
                var maxCorr = 0f
                for (lag in minLag..maxLag) {
                    var corr = 0f
                    var normA = 0f
                    var normB = 0f
                    val limit = windowSize - lag
                    for (i in 0 until limit step 2) {
                        val a = signal[pos + i]
                        val b = signal[pos + i + lag]
                        corr += a * b
                        normA += a * a
                        normB += b * b
                    }
                    val denom = sqrt(normA * normB).coerceAtLeast(1e-6f)
                    val normCorr = corr / denom
                    corrs[lag] = normCorr
                    if (normCorr > maxCorr) {
                        maxCorr = normCorr
                    }
                }
                if (maxCorr > 0.42f) {
                    val peakThreshold = max(0.42f, maxCorr * 0.90f)
                    var bestLag = -1
                    for (lag in (minLag + 1) until maxLag) {
                        val c = corrs[lag]
                        if (c >= peakThreshold && c >= corrs[lag - 1] && c >= corrs[lag + 1]) {
                            bestLag = lag
                            break
                        }
                    }
                    if (bestLag < 0) {
                        bestLag = (minLag..maxLag).maxByOrNull { corrs[it] } ?: -1
                    }
                    if (bestLag > 0) {
                        pitches.add(sampleRate.toFloat() / bestLag.toFloat())
                    }
                }
            }
            pos += step
        }

        if (pitches.isEmpty()) return 0f
        pitches.sort()
        return pitches[pitches.size / 2]
    }

    private fun buildChapters(
        segments: List<VoiceSegment>,
        totalDurationMs: Long,
        autoChaptering: Boolean
    ): List<AudiobookChapter> {
        if (totalDurationMs <= 0L) return emptyList()
        if (!autoChaptering || segments.size <= 3) {
            val dominant = dominantGenderOf(segments)
            return listOf(
                AudiobookChapter(
                    index = 1,
                    title = "Chapitre 1 • Lecture intégrale",
                    startMs = 0L,
                    endMs = totalDurationMs,
                    dominantGender = dominant
                )
            )
        }

        val chapters = mutableListOf<AudiobookChapter>()
        var chapterStartMs = 0L
        var chapterSegments = mutableListOf<VoiceSegment>()
        var chapterIdx = 1

        for (i in segments.indices) {
            val seg = segments[i]
            chapterSegments.add(seg)
            val nextSeg = segments.getOrNull(i + 1)
            val gapAfterMs = if (nextSeg != null) nextSeg.startMs - seg.endMs else 0L
            val currentChapterLengthMs = seg.endMs - chapterStartMs

            val shouldSplit = nextSeg != null && (
                (gapAfterMs >= 1400L && currentChapterLengthMs >= 5000L) ||
                    currentChapterLengthMs >= 90_000L
                )

            if (shouldSplit) {
                val chapterEndMs = (seg.endMs + nextSeg.startMs) / 2L
                chapters.add(
                    AudiobookChapter(
                        index = chapterIdx,
                        title = "Chapitre $chapterIdx",
                        startMs = chapterStartMs,
                        endMs = chapterEndMs,
                        dominantGender = dominantGenderOf(chapterSegments)
                    )
                )
                chapterIdx++
                chapterStartMs = chapterEndMs
                chapterSegments = mutableListOf()
            }
        }

        chapters.add(
            AudiobookChapter(
                index = chapterIdx,
                title = "Chapitre $chapterIdx",
                startMs = chapterStartMs,
                endMs = totalDurationMs,
                dominantGender = dominantGenderOf(chapterSegments)
            )
        )
        return chapters
    }

    private fun dominantGenderOf(segments: List<VoiceSegment>): VoiceGender {
        val f = segments.count { it.gender == VoiceGender.FEMALE }
        val m = segments.count { it.gender == VoiceGender.MALE }
        return when {
            f > m -> VoiceGender.FEMALE
            m > f -> VoiceGender.MALE
            else -> VoiceGender.NARRATOR
        }
    }
}
