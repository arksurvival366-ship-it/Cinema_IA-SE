package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AudiobookItem
import com.example.model.DialogueLine
import com.example.model.Mp3BitrateOption
import com.example.model.VoiceGender
import com.example.ui.VoicesStudioUiState
import com.example.ui.components.ExternalDownloadLinksBox
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.copyTextToClipboard
import com.example.ui.components.formatDurationMs
import com.example.ui.components.openExternalUrlInBrowser
import com.example.ui.components.shareMp3File
import com.example.ui.theme.BurnishedGold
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
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoicesScreen(
    uiState: VoicesStudioUiState,
    onTitleChange: (String) -> Unit,
    onAuthorChange: (String) -> Unit,
    onBitrateChange: (Mp3BitrateOption) -> Unit,
    onUpdateLine: (String, String?, VoiceGender?, Float?) -> Unit,
    onAddLine: (VoiceGender) -> Unit,
    onRemoveLine: (String) -> Unit,
    onImportBulkText: (String) -> Unit,
    onPreviewLine: (DialogueLine) -> Unit,
    onSynthesizeClick: () -> Unit,
    onPlayBook: (AudiobookItem) -> Unit,
    getExternalUrl: (AudiobookItem, Boolean) -> String,
    getShareUri: (AudiobookItem) -> Uri?,
    onExportDownloads: (AudiobookItem) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showBulkDialog by remember { mutableStateOf(false) }
    var bulkInput by remember { mutableStateOf("") }

    if (showBulkDialog) {
        AlertDialog(
            onDismissRequest = { showBulkDialog = false },
            title = { Text("Importer un script Femme / Homme") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Collez votre texte ligne par ligne. Utilisez [Femme] ou [Homme] en début de ligne (sinon les voix alternent automatiquement).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate
                    )
                    OutlinedTextField(
                        value = bulkInput,
                        onValueChange = { bulkInput = it },
                        minLines = 6,
                        maxLines = 10,
                        placeholder = {
                            Text("[Femme] Bonjour !\n[Homme] Le livre audio commence.")
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportBulkText(bulkInput)
                        showBulkDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BurnishedGold,
                        contentColor = ObsidianBg
                    )
                ) {
                    Text("Appliquer")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDialog = false }) {
                    Text("Annuler")
                }
            }
        )
    }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header Card
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioSurface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioBorder, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPillBadge(
                            text = "Synthèse Hors-Ligne Illimitée",
                            icon = Icons.Filled.AllInclusive,
                            containerColor = PureEmeraldContainer,
                            contentColor = PureEmerald
                        )
                        StatusPillBadge(
                            text = uiState.voiceAssignment.femaleVoiceName,
                            icon = Icons.Filled.RecordVoiceOver,
                            containerColor = FemaleRoseContainer,
                            contentColor = FemaleRose
                        )
                        StatusPillBadge(
                            text = uiState.voiceAssignment.maleVoiceName,
                            icon = Icons.Filled.RecordVoiceOver,
                            containerColor = MaleCyanContainer,
                            contentColor = MaleCyan
                        )
                    }

                    Text(
                        text = "Studio Narration Duo Femme & Homme",
                        style = MaterialTheme.typography.headlineSmall,
                        color = WarmIvory
                    )
                    Text(
                        text = "Composez ou collez un récit complet sans limite de longueur. Chaque réplique est générée en voix pure sans bruitage ni musique, puis encodée en MP3.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = uiState.bookTitle,
                            onValueChange = onTitleChange,
                            label = { Text("Titre") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = uiState.author,
                            onValueChange = onAuthorChange,
                            label = { Text("Auteur") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Mp3BitrateOption.entries.forEach { opt ->
                                FilterChip(
                                    selected = uiState.bitrate == opt,
                                    onClick = { onBitrateChange(opt) },
                                    label = { Text("${opt.kbps}k") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = StudioSurfaceVariant,
                                        selectedLabelColor = BurnishedGold
                                    )
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { showBulkDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("import_bulk_script_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EditNote,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Coller script")
                        }
                    }
                }
            }

            // Dialogue Lines List
            uiState.lines.forEachIndexed { index, line ->
                val isFemale = line.gender == VoiceGender.FEMALE
                val accentColor = if (isFemale) FemaleRose else MaleCyan
                val containerColor = if (isFemale) FemaleRoseContainer else MaleCyanContainer

                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioSurface),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = containerColor,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "#${index + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = accentColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                FilterChip(
                                    selected = isFemale,
                                    onClick = {
                                        onUpdateLine(line.id, null, VoiceGender.FEMALE, null)
                                    },
                                    label = { Text("Femme") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = FemaleRoseContainer,
                                        selectedLabelColor = FemaleRose
                                    )
                                )
                                FilterChip(
                                    selected = !isFemale,
                                    onClick = {
                                        onUpdateLine(line.id, null, VoiceGender.MALE, null)
                                    },
                                    label = { Text("Homme") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaleCyanContainer,
                                        selectedLabelColor = MaleCyan
                                    )
                                )
                            }

                            Row {
                                IconButton(
                                    onClick = { onPreviewLine(line) },
                                    modifier = Modifier.testTag("preview_line_${line.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.VolumeUp,
                                        contentDescription = "Écouter cette réplique",
                                        tint = accentColor
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveLine(line.id) },
                                    enabled = uiState.lines.size > 1
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Supprimer cette réplique",
                                        tint = MutedSlate
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = line.text,
                            onValueChange = { onUpdateLine(line.id, it, null, null) },
                            placeholder = { Text("Texte à lire avec voix dynamique...") },
                            minLines = 2,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Vitesse ${String.format(Locale.US, "%.2fx", line.speechRate)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedSlate
                            )
                            Slider(
                                value = line.speechRate,
                                onValueChange = { onUpdateLine(line.id, null, null, it) },
                                valueRange = 0.75f..1.25f,
                                colors = SliderDefaults.colors(
                                    thumbColor = accentColor,
                                    activeTrackColor = accentColor
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Add Female / Male Line Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onAddLine(VoiceGender.FEMALE) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("add_female_line_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = FemaleRose,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Réplique Femme", color = FemaleRose)
                }

                OutlinedButton(
                    onClick = { onAddLine(VoiceGender.MALE) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("add_male_line_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = MaleCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Réplique Homme", color = MaleCyan)
                }
            }

            // Synthesize CTA
            Button(
                onClick = onSynthesizeClick,
                enabled = !uiState.isSynthesizing,
                colors = ButtonDefaults.buttonColors(
                    containerColor = BurnishedGold,
                    contentColor = ObsidianBg
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("synthesize_multi_voice_button")
            ) {
                Icon(imageVector = Icons.Filled.GraphicEq, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (uiState.isSynthesizing) "Génération en cours..." else "Générer le livre audio Duo (.mp3)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }

            if (uiState.isSynthesizing) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = uiState.synthesisProgressText,
                        style = MaterialTheme.typography.labelMedium,
                        color = BurnishedGold
                    )
                    LinearProgressIndicator(
                        progress = { uiState.synthesisProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = BurnishedGold,
                        trackColor = StudioSurfaceVariant
                    )
                }
            }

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
                                text = "Livre Audio Duo prêt (${formatDurationMs(book.durationMs)})",
                                style = MaterialTheme.typography.titleMedium,
                                color = PureEmerald
                            )
                        }

                        Button(
                            onClick = { onPlayBook(book) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StudioSurfaceVariant,
                                contentColor = WarmIvory
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = BurnishedGold)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Écouter le livre audio")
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
                                getShareUri(book)?.let { shareMp3File(context, it, book.title) }
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(72.dp))
        }
    }
}
