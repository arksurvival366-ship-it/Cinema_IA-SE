package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.PlaybackUiState
import com.example.model.AudiobookItem
import com.example.model.DynamicExpressionMode
import com.example.model.Mp3BitrateOption
import com.example.model.NoiseSuppressionLevel
import com.example.model.PipelineStage
import com.example.ui.StudioUiState
import com.example.ui.components.DualVoiceWaveform
import com.example.ui.components.ExternalDownloadLinksBox
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.copyTextToClipboard
import com.example.ui.components.formatDurationMs
import com.example.ui.components.formatFileSize
import com.example.ui.components.openExternalUrlInBrowser
import com.example.ui.components.shareMp3File
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.BurnishedGoldDark
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.ErrorCoralContainer
import com.example.ui.theme.FemaleRose
import com.example.ui.theme.FemaleRoseContainer
import com.example.ui.theme.MaleCyan
import com.example.ui.theme.MaleCyanContainer
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PureEmerald
import com.example.ui.theme.PureEmeraldContainer
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.WarmIvory

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioScreen(
    uiState: StudioUiState,
    playback: PlaybackUiState,
    onSelectUri: (Uri) -> Unit,
    onGenerateDemoAac: () -> Unit,
    onPreviewSource: () -> Unit,
    onTitleChange: (String) -> Unit,
    onAuthorChange: (String) -> Unit,
    onNoiseLevelChange: (NoiseSuppressionLevel) -> Unit,
    onExpressionModeChange: (DynamicExpressionMode) -> Unit,
    onBitrateChange: (Mp3BitrateOption) -> Unit,
    onAutoChapterToggle: (Boolean) -> Unit,
    onConvertClick: () -> Unit,
    onPlayBook: (AudiobookItem) -> Unit,
    getExternalUrl: (AudiobookItem, Boolean) -> String,
    getShareUri: (AudiobookItem) -> Uri?,
    onExportDownloads: (AudiobookItem) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onSelectUri(uri)
        }
    }

    val isProcessing = uiState.stage != PipelineStage.IDLE &&
        uiState.stage != PipelineStage.COMPLETED &&
        uiState.stage != PipelineStage.ERROR

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Atmospheric Studio Hero Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.dp, StudioBorder, RoundedCornerShape(22.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_studio_hero_1797207698034),
                    contentDescription = "Studio d'édition audio VoxLivre",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    ObsidianBg.copy(alpha = 0.28f),
                                    ObsidianBg.copy(alpha = 0.88f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPillBadge(
                            text = "Illimité • 0 Quota",
                            icon = Icons.Filled.AllInclusive,
                            containerColor = PureEmeraldContainer,
                            contentColor = PureEmerald
                        )
                        StatusPillBadge(
                            text = "Sans effets • Voix Pures",
                            icon = Icons.Filled.VolumeOff,
                            containerColor = BurnishedGoldDark,
                            contentColor = BurnishedGold
                        )
                    }

                    Column {
                        Text(
                            text = "Studio .AAC vers Livre Audio .MP3",
                            style = MaterialTheme.typography.headlineMedium,
                            color = WarmIvory
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Préserve vos voix dynamiques Femme & Homme, supprime le bruit ambiant sans effets artificiels et génère des liens de téléchargement externe.",
                            style = MaterialTheme.typography.bodySmall,
                            color = WarmIvory.copy(alpha = 0.85f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 2. Source AAC Import Card
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioSurface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioBorder, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AudioFile,
                            contentDescription = null,
                            tint = BurnishedGold
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "1. Source Audio (.aac / .m4a / .wav)",
                                style = MaterialTheme.typography.titleMedium,
                                color = WarmIvory
                            )
                            Text(
                                text = "Aucune limite de durée, de taille ou de conversions",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlate
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                documentPicker.launch(arrayOf("audio/*", "application/octet-stream"))
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BurnishedGold,
                                contentColor = ObsidianBg
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_aac_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Importer .aac")
                        }

                        OutlinedButton(
                            onClick = onGenerateDemoAac,
                            enabled = !uiState.isGeneratingSample && !isProcessing,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("generate_demo_aac_button")
                        ) {
                            if (uiState.isGeneratingSample) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Démo .aac", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    // Selected File Inspector
                    uiState.selectedSource?.let { src ->
                        Surface(
                            color = StudioSurfaceVariant,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = src.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = WarmIvory,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${src.codecLabel} • ${formatDurationMs(src.durationMs)} • ${src.sampleRateHz} Hz • ${formatFileSize(src.fileSizeBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PureEmerald
                                    )
                                }
                                OutlinedButton(
                                    onClick = onPreviewSource,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("preview_source_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Écouter")
                                }
                            }
                        }
                    }
                }
            }

            // 3. Mastering & Pure Voice Settings Card
            AnimatedVisibility(visible = uiState.selectedSource != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioSurface),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, StudioBorder, RoundedCornerShape(20.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = null,
                                tint = BurnishedGold
                            )
                            Text(
                                text = "2. Mastering Livre Audio (Femme & Homme)",
                                style = MaterialTheme.typography.titleMedium,
                                color = WarmIvory
                            )
                        }

                        // Locked Zero-SFX guarantee banner
                        Surface(
                            color = PureEmeraldContainer.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = PureEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Mode Pur activé : mêmes voix dynamiques Femme & Homme conservées, zéro musique, zéro effet, zéro bruitage.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PureEmerald
                                )
                            }
                        }

                        OutlinedTextField(
                            value = uiState.config.title,
                            onValueChange = onTitleChange,
                            label = { Text("Titre du livre audio (Tag ID3)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("audiobook_title_input")
                        )

                        OutlinedTextField(
                            value = uiState.config.author,
                            onValueChange = onAuthorChange,
                            label = { Text("Narrateurs / Auteur") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("audiobook_author_input")
                        )

                        // Noise Suppression Selector
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Suppression des bruits de fond",
                                style = MaterialTheme.typography.labelLarge,
                                color = WarmIvory
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NoiseSuppressionLevel.entries.forEach { level ->
                                    val selected = uiState.config.noiseSuppression == level
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onNoiseLevelChange(level) },
                                        label = { Text(level.labelFr) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = BurnishedGoldDark,
                                            selectedLabelColor = BurnishedGold
                                        )
                                    )
                                }
                            }
                            Text(
                                text = uiState.config.noiseSuppression.descriptionFr,
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlate
                            )
                        }

                        // Voice Dynamics Mode
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Dynamique vocale Femme & Homme",
                                style = MaterialTheme.typography.labelLarge,
                                color = WarmIvory
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DynamicExpressionMode.entries.forEach { mode ->
                                    val selected = uiState.config.expressionMode == mode
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onExpressionModeChange(mode) },
                                        label = { Text(mode.labelFr) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = FemaleRoseContainer,
                                            selectedLabelColor = FemaleRose
                                        )
                                    )
                                }
                            }
                        }

                        // MP3 Bitrate
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Qualité d'encodage .mp3",
                                style = MaterialTheme.typography.labelLarge,
                                color = WarmIvory
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Mp3BitrateOption.entries.forEach { opt ->
                                    val selected = uiState.config.bitrate == opt
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onBitrateChange(opt) },
                                        label = { Text("${opt.kbps} kbps") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaleCyanContainer,
                                            selectedLabelColor = MaleCyan
                                        )
                                    )
                                }
                            }
                        }

                        // Auto Chaptering Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Chapitrage automatique",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = WarmIvory
                                )
                                Text(
                                    text = "Détecte les pauses narratives et sépare les chapitres",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlate
                                )
                            }
                            Switch(
                                checked = uiState.config.autoChaptering,
                                onCheckedChange = onAutoChapterToggle
                            )
                        }

                        // Convert Button
                        Button(
                            onClick = onConvertClick,
                            enabled = !isProcessing,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BurnishedGold,
                                contentColor = ObsidianBg
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("convert_aac_to_mp3_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isProcessing) "Conversion en cours..." else "Générer le livre audio (.mp3)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        // Pipeline Progress
                        if (isProcessing || uiState.stage == PipelineStage.COMPLETED) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = uiState.stage.labelFr,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (uiState.stage == PipelineStage.COMPLETED) PureEmerald else BurnishedGold
                                    )
                                    Text(
                                        text = "${(uiState.progress * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = WarmIvory
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { uiState.progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    color = if (uiState.stage == PipelineStage.COMPLETED) PureEmerald else BurnishedGold,
                                    trackColor = StudioSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Error Feedback
            uiState.errorMessage?.let { err ->
                Surface(
                    color = ErrorCoralContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        color = ErrorCoral,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            // 4. Generated Audiobook Result Card
            uiState.lastGeneratedBook?.let { book ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioSurface),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, PureEmerald.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = PureEmerald
                            )
                            Text(
                                text = "Livre Audio .MP3 Généré",
                                style = MaterialTheme.typography.titleMedium,
                                color = PureEmerald
                            )
                        }

                        Text(
                            text = book.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = WarmIvory
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatusPillBadge(
                                text = "Femme : ${book.femaleTurnCount} tours",
                                icon = Icons.Filled.RecordVoiceOver,
                                containerColor = FemaleRoseContainer,
                                contentColor = FemaleRose
                            )
                            StatusPillBadge(
                                text = "Homme : ${book.maleTurnCount} tours",
                                icon = Icons.Filled.RecordVoiceOver,
                                containerColor = MaleCyanContainer,
                                contentColor = MaleCyan
                            )
                            StatusPillBadge(
                                text = "${book.bitrateKbps} kbps • ${formatFileSize(book.fileSizeBytes)}",
                                icon = Icons.Filled.AudioFile,
                                containerColor = StudioSurfaceVariant,
                                contentColor = WarmIvory
                            )
                        }

                        val isThisPlaying = playback.activeBookId == book.id
                        val playFrac = if (isThisPlaying && playback.durationMs > 0) {
                            playback.positionMs.toFloat() / playback.durationMs.toFloat()
                        } else 0f

                        DualVoiceWaveform(
                            peaks = book.waveformPeaks,
                            segments = book.voiceSegments,
                            durationMs = book.durationMs,
                            progressFraction = playFrac
                        )

                        Button(
                            onClick = { onPlayBook(book) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StudioSurfaceVariant,
                                contentColor = WarmIvory
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("play_generated_book")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = BurnishedGold
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Écouter le livre audio (${formatDurationMs(book.durationMs)})")
                        }

                        ExternalDownloadLinksBox(
                            item = book,
                            localHttpUrl = getExternalUrl(book, false),
                            lanHttpUrl = getExternalUrl(book, true),
                            onCopyUrl = { url ->
                                copyTextToClipboard(context, "Lien MP3 VoxLivre", url)
                                onShowMessage("Lien externe copié : $url")
                            },
                            onOpenInBrowser = { url ->
                                if (!openExternalUrlInBrowser(context, url)) {
                                    onShowMessage("Lien prêt : $url")
                                }
                            },
                            onExportDownloads = { onExportDownloads(book) },
                            onShareMp3 = {
                                val uri = getShareUri(book)
                                if (uri != null) {
                                    shareMp3File(context, uri, book.title)
                                }
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(72.dp))
        }
    }
}
