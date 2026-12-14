package com.example.model

import kotlinx.serialization.Serializable

@Serializable
enum class VoiceGender(val labelFr: String) {
    FEMALE("Voix Femme"),
    MALE("Voix Homme"),
    NARRATOR("Narration")
}

@Serializable
enum class NoiseSuppressionLevel(
    val labelFr: String,
    val descriptionFr: String,
    val gateRatio: Float,
    val thresholdBoost: Float
) {
    GENTLE("Doux", "Préserve l'air naturel tout en réduisant le souffle", 0.35f, 1.3f),
    STUDIO("Studio", "Suppression active du bruit de fond, voix cristalline", 0.12f, 1.8f),
    MAXIMUM("Silence Pur", "Isolation vocale stricte, aucun bruit ambiant", 0.04f, 2.3f)
}

@Serializable
enum class DynamicExpressionMode(
    val labelFr: String,
    val descriptionFr: String,
    val compressionRatio: Float,
    val presenceGainDb: Float
) {
    NATURAL("Dynamique Naturelle", "Conserve la respiration et les nuances d'origine", 1.8f, 1.5f),
    IMMERSIVE("Livre Audio Immersif", "Présence chaleureuse et clarté constante femme/homme", 2.8f, 2.8f)
}

@Serializable
enum class Mp3BitrateOption(val kbps: Int, val labelFr: String) {
    KBPS_128(128, "128 kbps • Standard"),
    KBPS_192(192, "192 kbps • Studio"),
    KBPS_320(320, "320 kbps • Master Hi-Fi")
}

@Serializable
data class VoiceSegment(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val gender: VoiceGender,
    val estimatedPitchHz: Float,
    val peakEnergy: Float
)

@Serializable
data class AudiobookChapter(
    val index: Int,
    val title: String,
    val startMs: Long,
    val endMs: Long,
    val dominantGender: VoiceGender
)

@Serializable
data class AudiobookItem(
    val id: String,
    val title: String,
    val author: String,
    val sourceFileName: String,
    val localFilePath: String,
    val publicDownloadPath: String,
    val externalPathSegment: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val femaleTurnCount: Int,
    val maleTurnCount: Int,
    val chapters: List<AudiobookChapter>,
    val voiceSegments: List<VoiceSegment>,
    val waveformPeaks: List<Float>,
    val createdAtEpochMs: Long,
    val zeroEffectsVerified: Boolean = true
)

@Serializable
data class DialogueLine(
    val id: String,
    val gender: VoiceGender,
    val text: String,
    val speechRate: Float = 1.0f,
    val pitchShift: Float = 1.0f
)

data class ConversionConfig(
    val title: String = "Livre Audio Sans Limite",
    val author: String = "Voix Femme & Homme",
    val noiseSuppression: NoiseSuppressionLevel = NoiseSuppressionLevel.STUDIO,
    val expressionMode: DynamicExpressionMode = DynamicExpressionMode.IMMERSIVE,
    val bitrate: Mp3BitrateOption = Mp3BitrateOption.KBPS_192,
    val autoChaptering: Boolean = true,
    val preserveOriginalVoices: Boolean = true,
    val zeroSoundEffects: Boolean = true
)

enum class PipelineStage(val labelFr: String) {
    IDLE("Prêt"),
    DECODING_AAC("Décodage du flux .aac..."),
    ANALYZING_VOICES("Détection dynamique voix Femme & Homme..."),
    CLEANING_NOISE("Nettoyage spectral sans effets ni bruits..."),
    MASTERING_DYNAMICS("Mastering immersif de la dynamique vocale..."),
    ENCODING_MP3("Encodage véritable livre audio .mp3..."),
    SAVING_EXPORT("Publication & lien de téléchargement externe..."),
    COMPLETED("Livre audio .mp3 prêt !"),
    ERROR("Erreur de traitement")
}

data class SourceAudioPreview(
    val uriString: String,
    val displayName: String,
    val fileSizeBytes: Long,
    val durationMs: Long,
    val sampleRateHz: Int,
    val channels: Int,
    val codecLabel: String
)
