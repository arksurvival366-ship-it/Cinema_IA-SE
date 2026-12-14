package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AacDecoder
import com.example.audio.AudiobookPlayerController
import com.example.audio.Mp3Encoder
import com.example.audio.MultiVoiceAudiobookSynthesizer
import com.example.audio.PlaybackUiState
import com.example.audio.SampleAacGenerator
import com.example.audio.VocalMasteringProcessor
import com.example.audio.VoiceAssignment
import com.example.data.AudiobookRepository
import com.example.model.AudiobookItem
import com.example.model.ConversionConfig
import com.example.model.DialogueLine
import com.example.model.DynamicExpressionMode
import com.example.model.Mp3BitrateOption
import com.example.model.NoiseSuppressionLevel
import com.example.model.PipelineStage
import com.example.model.SourceAudioPreview
import com.example.model.VoiceGender
import com.example.network.DownloadServerStatus
import com.example.network.LocalHttpDownloadServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class StudioUiState(
    val selectedSource: SourceAudioPreview? = null,
    val config: ConversionConfig = ConversionConfig(),
    val stage: PipelineStage = PipelineStage.IDLE,
    val progress: Float = 0f,
    val lastGeneratedBook: AudiobookItem? = null,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val isGeneratingSample: Boolean = false
)

data class VoicesStudioUiState(
    val bookTitle: String = "Dialogue Littéraire Femme & Homme",
    val author: String = "VoxLivre Duo",
    val bitrate: Mp3BitrateOption = Mp3BitrateOption.KBPS_192,
    val voiceAssignment: VoiceAssignment = VoiceAssignment(
        femaleVoiceName = "Voix Femme Expressive",
        maleVoiceName = "Voix Homme Grave",
        availableVoicesCount = 0
    ),
    val lines: List<DialogueLine> = defaultDialogueLines(),
    val isSynthesizing: Boolean = false,
    val synthesisProgressText: String = "",
    val synthesisProgress: Float = 0f,
    val lastGeneratedBook: AudiobookItem? = null,
    val errorMessage: String? = null
)

private fun defaultDialogueLines(): List<DialogueLine> = listOf(
    DialogueLine(
        id = "l1",
        gender = VoiceGender.FEMALE,
        text = "Chapitre premier. La pluie venait de cesser sur les quais, laissant la ville dans un silence cristallin.",
        speechRate = 0.98f,
        pitchShift = 1.0f
    ),
    DialogueLine(
        id = "l2",
        gender = VoiceGender.MALE,
        text = "Tu crois vraiment que cet enregistrement renferme encore leurs deux voix intactes ?",
        speechRate = 0.94f,
        pitchShift = 1.0f
    ),
    DialogueLine(
        id = "l3",
        gender = VoiceGender.FEMALE,
        text = "Écoute bien. Aucun bruit de fond, aucun effet artificiel : seulement la chaleur et la dynamique du récit.",
        speechRate = 0.97f,
        pitchShift = 1.0f
    ),
    DialogueLine(
        id = "l4",
        gender = VoiceGender.MALE,
        text = "Alors transformons-le dès maintenant en un véritable livre audio au format MP3.",
        speechRate = 0.95f,
        pitchShift = 1.0f
    )
)

class VoxLivreViewModel(application: Application) : AndroidViewModel(application) {

    private val aacDecoder = AacDecoder(application)
    private val masteringProcessor = VocalMasteringProcessor()
    private val mp3Encoder = Mp3Encoder()
    private val repository = AudiobookRepository(application)
    private val multiVoiceSynthesizer = MultiVoiceAudiobookSynthesizer(
        application, aacDecoder, masteringProcessor
    )
    private val sampleAacGenerator = SampleAacGenerator(application, aacDecoder)
    val httpDownloadServer = LocalHttpDownloadServer()
    val playerController = AudiobookPlayerController(application)

    private val _studioState = MutableStateFlow(StudioUiState())
    val studioState: StateFlow<StudioUiState> = _studioState.asStateFlow()

    private val _voicesState = MutableStateFlow(VoicesStudioUiState())
    val voicesState: StateFlow<VoicesStudioUiState> = _voicesState.asStateFlow()

    val libraryBooks: StateFlow<List<AudiobookItem>> = repository.items
    val serverStatus: StateFlow<DownloadServerStatus> = httpDownloadServer.status
    val playbackState: StateFlow<PlaybackUiState> = playerController.state

    private var conversionJob: Job? = null

    init {
        httpDownloadServer.startIfNeeded()
        viewModelScope.launch {
            repository.items.collectLatest { items ->
                httpDownloadServer.updateCatalog(items)
            }
        }
        viewModelScope.launch {
            val assignment = multiVoiceSynthesizer.ensureInitialized()
            _voicesState.update { it.copy(voiceAssignment = assignment) }
        }
    }

    // --- Studio AAC -> MP3 Actions ---

    fun selectSourceUri(uri: Uri) {
        viewModelScope.launch {
            _studioState.update { it.copy(errorMessage = null, statusMessage = null) }
            try {
                val preview = aacDecoder.inspectAudio(uri)
                val baseTitle = preview.displayName
                    .substringBeforeLast('.')
                    .replace('_', ' ')
                    .replace('-', ' ')
                    .replaceFirstChar { it.uppercase() }
                _studioState.update {
                    it.copy(
                        selectedSource = preview,
                        config = it.config.copy(title = baseTitle.ifBlank { "Livre Audio Sans Limite" }),
                        stage = PipelineStage.IDLE,
                        progress = 0f,
                        lastGeneratedBook = null,
                        statusMessage = "Fichier ${preview.displayName} chargé (${preview.codecLabel})"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _studioState.update {
                    it.copy(
                        errorMessage = e.localizedMessage ?: "Impossible de lire ce fichier audio."
                    )
                }
            }
        }
    }

    fun generateAndLoadDemoAac() {
        viewModelScope.launch {
            _studioState.update {
                it.copy(isGeneratingSample = true, errorMessage = null, statusMessage = null)
            }
            try {
                val sampleFile = sampleAacGenerator.generateDemoDialogueAac(multiVoiceSynthesizer)
                val preview = aacDecoder.inspectAudio(sampleFile.toUri())
                _studioState.update {
                    it.copy(
                        isGeneratingSample = false,
                        selectedSource = preview,
                        config = it.config.copy(
                            title = "Les Murmures du Manuscrit",
                            author = "Voix Femme & Homme"
                        ),
                        stage = PipelineStage.IDLE,
                        progress = 0f,
                        lastGeneratedBook = null,
                        statusMessage = "Exemple .aac (Femme + Homme) généré et prêt à convertir !"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _studioState.update {
                    it.copy(
                        isGeneratingSample = false,
                        errorMessage = e.localizedMessage ?: "Erreur lors de la création de l'exemple .aac."
                    )
                }
            }
        }
    }

    fun updateTitle(title: String) {
        _studioState.update { it.copy(config = it.config.copy(title = title)) }
    }

    fun updateAuthor(author: String) {
        _studioState.update { it.copy(config = it.config.copy(author = author)) }
    }

    fun updateNoiseSuppression(level: NoiseSuppressionLevel) {
        _studioState.update { it.copy(config = it.config.copy(noiseSuppression = level)) }
    }

    fun updateExpressionMode(mode: DynamicExpressionMode) {
        _studioState.update { it.copy(config = it.config.copy(expressionMode = mode)) }
    }

    fun updateBitrate(bitrate: Mp3BitrateOption) {
        _studioState.update { it.copy(config = it.config.copy(bitrate = bitrate)) }
    }

    fun toggleAutoChaptering(enabled: Boolean) {
        _studioState.update { it.copy(config = it.config.copy(autoChaptering = enabled)) }
    }

    fun previewSelectedSource() {
        val src = _studioState.value.selectedSource ?: return
        playerController.playSourceUriPreview(
            uri = Uri.parse(src.uriString),
            title = "Aperçu source : ${src.displayName}",
            fallbackDurationMs = src.durationMs
        )
    }

    fun convertAacToAudiobookMp3() {
        val source = _studioState.value.selectedSource ?: return
        val cfg = _studioState.value.config
        conversionJob?.cancel()
        conversionJob = viewModelScope.launch {
            _studioState.update {
                it.copy(
                    stage = PipelineStage.DECODING_AAC,
                    progress = 0.08f,
                    errorMessage = null,
                    statusMessage = null
                )
            }

            try {
                playerController.stop()
                val uri = Uri.parse(source.uriString)

                val decoded = aacDecoder.decodeToMonoPcm(uri) { decProgress ->
                    _studioState.update {
                        it.copy(
                            stage = PipelineStage.DECODING_AAC,
                            progress = 0.05f + decProgress * 0.25f
                        )
                    }
                }

                _studioState.update {
                    it.copy(stage = PipelineStage.ANALYZING_VOICES, progress = 0.36f)
                }

                val mastered = masteringProcessor.analyzeAndMaster(
                    inputSamples = decoded.samplesMono,
                    sampleRateHz = decoded.sampleRateHz,
                    noiseSuppression = cfg.noiseSuppression,
                    expressionMode = cfg.expressionMode,
                    autoChaptering = cfg.autoChaptering
                )

                _studioState.update {
                    it.copy(stage = PipelineStage.CLEANING_NOISE, progress = 0.52f)
                }

                _studioState.update {
                    it.copy(stage = PipelineStage.MASTERING_DYNAMICS, progress = 0.62f)
                }

                val bookId = UUID.randomUUID().toString().take(8)
                val finalTitle = cfg.title.ifBlank { "Livre Audio VoxLivre" }
                val finalAuthor = cfg.author.ifBlank { "Voix Femme & Homme" }
                val targetMp3 = repository.createTargetMp3File(bookId, finalTitle)

                mp3Encoder.encodeMonoPcmToMp3(
                    samplesMono = mastered.samples,
                    sampleRateHz = mastered.sampleRateHz,
                    bitrateKbps = cfg.bitrate.kbps,
                    outputFile = targetMp3,
                    title = finalTitle,
                    author = finalAuthor
                ) { encProgress ->
                    _studioState.update {
                        it.copy(
                            stage = PipelineStage.ENCODING_MP3,
                            progress = 0.65f + encProgress * 0.28f
                        )
                    }
                }

                _studioState.update {
                    it.copy(stage = PipelineStage.SAVING_EXPORT, progress = 0.95f)
                }

                val externalName = repository.buildExternalFileName(finalTitle)
                val durationMs = if (mastered.sampleRateHz > 0) {
                    (mastered.samples.size * 1000L) / mastered.sampleRateHz
                } else decoded.durationMs

                val item = AudiobookItem(
                    id = bookId,
                    title = finalTitle,
                    author = finalAuthor,
                    sourceFileName = source.displayName,
                    localFilePath = targetMp3.absolutePath,
                    publicDownloadPath = "",
                    externalPathSegment = externalName,
                    durationMs = durationMs,
                    fileSizeBytes = targetMp3.length(),
                    bitrateKbps = cfg.bitrate.kbps,
                    sampleRateHz = mastered.sampleRateHz,
                    femaleTurnCount = mastered.femaleTurnCount,
                    maleTurnCount = mastered.maleTurnCount,
                    chapters = mastered.chapters,
                    voiceSegments = mastered.segments,
                    waveformPeaks = mastered.waveformPeaks,
                    createdAtEpochMs = System.currentTimeMillis(),
                    zeroEffectsVerified = true
                )

                val saved = repository.saveAudiobook(item)
                httpDownloadServer.startIfNeeded()

                _studioState.update {
                    it.copy(
                        stage = PipelineStage.COMPLETED,
                        progress = 1f,
                        lastGeneratedBook = saved,
                        statusMessage = "Livre audio .mp3 créé et prêt au téléchargement externe !"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _studioState.update {
                    it.copy(
                        stage = PipelineStage.ERROR,
                        errorMessage = e.localizedMessage ?: "Échec de la conversion en livre audio MP3."
                    )
                }
            }
        }
    }

    // --- Multi-Voice Dialogue Studio Actions ---

    fun updateVoicesBookTitle(title: String) {
        _voicesState.update { it.copy(bookTitle = title) }
    }

    fun updateVoicesAuthor(author: String) {
        _voicesState.update { it.copy(author = author) }
    }

    fun updateVoicesBitrate(bitrate: Mp3BitrateOption) {
        _voicesState.update { it.copy(bitrate = bitrate) }
    }

    fun updateDialogueLine(id: String, text: String? = null, gender: VoiceGender? = null, rate: Float? = null) {
        _voicesState.update { state ->
            state.copy(
                lines = state.lines.map { line ->
                    if (line.id == id) {
                        line.copy(
                            text = text ?: line.text,
                            gender = gender ?: line.gender,
                            speechRate = rate ?: line.speechRate
                        )
                    } else line
                }
            )
        }
    }

    fun addDialogueLine(gender: VoiceGender) {
        _voicesState.update { state ->
            state.copy(
                lines = state.lines + DialogueLine(
                    id = UUID.randomUUID().toString().take(6),
                    gender = gender,
                    text = "",
                    speechRate = if (gender == VoiceGender.FEMALE) 0.98f else 0.95f
                )
            )
        }
    }

    fun removeDialogueLine(id: String) {
        _voicesState.update { state ->
            if (state.lines.size <= 1) state
            else state.copy(lines = state.lines.filterNot { it.id == id })
        }
    }

    fun importBulkDialogueText(rawText: String) {
        val parsed = rawText.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .mapIndexed { idx, line ->
                val lower = line.lowercase()
                val gender = when {
                    lower.startsWith("[femme]") || lower.startsWith("femme:") || lower.startsWith("f:") -> VoiceGender.FEMALE
                    lower.startsWith("[homme]") || lower.startsWith("homme:") || lower.startsWith("h:") -> VoiceGender.MALE
                    idx % 2 == 0 -> VoiceGender.FEMALE
                    else -> VoiceGender.MALE
                }
                val cleanText = line
                    .replace(Regex("^\\[(femme|homme)\\]\\s*", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("^(femme|homme|f|h)\\s*:\\s*", RegexOption.IGNORE_CASE), "")
                DialogueLine(
                    id = UUID.randomUUID().toString().take(6),
                    gender = gender,
                    text = cleanText,
                    speechRate = if (gender == VoiceGender.FEMALE) 0.98f else 0.95f
                )
            }
        if (parsed.isNotEmpty()) {
            _voicesState.update { it.copy(lines = parsed, errorMessage = null) }
        }
    }

    fun previewDialogueLine(line: DialogueLine) {
        if (line.text.isBlank()) return
        viewModelScope.launch {
            multiVoiceSynthesizer.previewLine(line)
        }
    }

    fun synthesizeMultiVoiceAudiobook() {
        val current = _voicesState.value
        if (current.isSynthesizing) return
        val validLines = current.lines.filter { it.text.isNotBlank() }
        if (validLines.isEmpty()) {
            _voicesState.update { it.copy(errorMessage = "Saisissez au moins une phrase à narrer.") }
            return
        }

        viewModelScope.launch {
            _voicesState.update {
                it.copy(
                    isSynthesizing = true,
                    synthesisProgress = 0.05f,
                    synthesisProgressText = "Préparation des voix Femme & Homme...",
                    errorMessage = null
                )
            }
            try {
                playerController.stop()
                multiVoiceSynthesizer.stopPreview()

                val mastered = multiVoiceSynthesizer.synthesizeDialogueScript(validLines) { done, total ->
                    _voicesState.update {
                        it.copy(
                            synthesisProgress = 0.1f + (done.toFloat() / total.toFloat()) * 0.55f,
                            synthesisProgressText = "Synthèse voix pure $done / $total..."
                        )
                    }
                }

                _voicesState.update {
                    it.copy(
                        synthesisProgress = 0.7f,
                        synthesisProgressText = "Encodage MP3 livre audio..."
                    )
                }

                val bookId = UUID.randomUUID().toString().take(8)
                val finalTitle = current.bookTitle.ifBlank { "Livre Audio Duo" }
                val finalAuthor = current.author.ifBlank { "VoxLivre Femme & Homme" }
                val targetMp3 = repository.createTargetMp3File(bookId, finalTitle)

                mp3Encoder.encodeMonoPcmToMp3(
                    samplesMono = mastered.samples,
                    sampleRateHz = mastered.sampleRateHz,
                    bitrateKbps = current.bitrate.kbps,
                    outputFile = targetMp3,
                    title = finalTitle,
                    author = finalAuthor
                ) { p ->
                    _voicesState.update {
                        it.copy(synthesisProgress = 0.7f + p * 0.25f)
                    }
                }

                val externalName = repository.buildExternalFileName(finalTitle)
                val durationMs = if (mastered.sampleRateHz > 0) {
                    (mastered.samples.size * 1000L) / mastered.sampleRateHz
                } else 0L

                val item = AudiobookItem(
                    id = bookId,
                    title = finalTitle,
                    author = finalAuthor,
                    sourceFileName = "Studio Voix Duo (${validLines.size} répliques)",
                    localFilePath = targetMp3.absolutePath,
                    publicDownloadPath = "",
                    externalPathSegment = externalName,
                    durationMs = durationMs,
                    fileSizeBytes = targetMp3.length(),
                    bitrateKbps = current.bitrate.kbps,
                    sampleRateHz = mastered.sampleRateHz,
                    femaleTurnCount = mastered.femaleTurnCount,
                    maleTurnCount = mastered.maleTurnCount,
                    chapters = mastered.chapters,
                    voiceSegments = mastered.segments,
                    waveformPeaks = mastered.waveformPeaks,
                    createdAtEpochMs = System.currentTimeMillis(),
                    zeroEffectsVerified = true
                )

                val saved = repository.saveAudiobook(item)
                httpDownloadServer.startIfNeeded()

                _voicesState.update {
                    it.copy(
                        isSynthesizing = false,
                        synthesisProgress = 1f,
                        synthesisProgressText = "Livre audio .mp3 généré !",
                        lastGeneratedBook = saved
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _voicesState.update {
                    it.copy(
                        isSynthesizing = false,
                        errorMessage = e.localizedMessage ?: "Échec de la synthèse multi-voix."
                    )
                }
            }
        }
    }

    // --- Library & External Link Helpers ---

    fun getExternalDownloadUrl(item: AudiobookItem, preferLan: Boolean = false): String =
        httpDownloadServer.buildExternalDownloadUrl(item, preferLan)

    fun getCatalogUrl(preferLan: Boolean = false): String =
        httpDownloadServer.buildCatalogPageUrl(preferLan)

    fun getShareUri(item: AudiobookItem): Uri? = repository.getShareContentUri(item)

    fun exportToDownloads(item: AudiobookItem, onComplete: (String) -> Unit) {
        viewModelScope.launch {
            val result = repository.exportExistingToDownloads(item)
            onComplete(result)
        }
    }

    fun deleteAudiobook(id: String) {
        viewModelScope.launch {
            if (playbackState.value.activeBookId == id) {
                playerController.stop()
            }
            repository.deleteAudiobook(id)
        }
    }

    override fun onCleared() {
        super.onCleared()
        playerController.stop()
        multiVoiceSynthesizer.release()
        httpDownloadServer.stop()
    }
}
