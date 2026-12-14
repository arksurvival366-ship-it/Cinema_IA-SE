package com.example.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.PlaybackUiState
import com.example.model.AudiobookItem
import com.example.model.VoiceGender
import com.example.network.DownloadServerStatus
import com.example.ui.components.DualVoiceWaveform
import com.example.ui.components.ExternalDownloadLinksBox
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.copyTextToClipboard
import com.example.ui.components.formatDurationMs
import com.example.ui.components.formatFileSize
import com.example.ui.components.openExternalUrlInBrowser
import com.example.ui.components.shareMp3File
import com.example.ui.theme.BurnishedGold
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

@Composable
fun LibraryScreen(
    books: List<AudiobookItem>,
    serverStatus: DownloadServerStatus,
    playback: PlaybackUiState,
    onTogglePlay: (AudiobookItem) -> Unit,
    onSeekBookTo: (AudiobookItem, Long) -> Unit,
    onDeleteBook: (String) -> Unit,
    getExternalUrl: (AudiobookItem, Boolean) -> String,
    getCatalogUrl: (Boolean) -> String,
    getShareUri: (AudiobookItem) -> Uri?,
    onExportDownloads: (AudiobookItem) -> Unit,
    onNavigateToStudio: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 92.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Live External Download HTTP Server Card
            item {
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudDone,
                                contentDescription = null,
                                tint = if (serverStatus.isRunning) PureEmerald else MutedSlate
                            )
                            Text(
                                text = "Serveur de Téléchargement Externe",
                                style = MaterialTheme.typography.titleMedium,
                                color = WarmIvory
                            )
                        }

                        Text(
                            text = if (serverStatus.isRunning) {
                                "Actif sur le port ${serverStatus.port} • Téléchargez vos MP3 depuis n'importe quel navigateur ou ordinateur sur le même Wi-Fi, sans quota ni limite."
                            } else {
                                "Démarrage du serveur de téléchargement local..."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlate
                        )

                        if (serverStatus.isRunning) {
                            val localCatalog = getCatalogUrl(false)
                            val lanCatalog = getCatalogUrl(true)
                            Surface(
                                color = StudioSurfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Catalogue Web : $lanCatalog",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaleCyan,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Appareil : $localCatalog",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = BurnishedGold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = {
                                        copyTextToClipboard(context, "Catalogue VoxLivre", lanCatalog)
                                        onShowMessage("Lien catalogue copié : $lanCatalog")
                                    }) {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = "Copier l'URL du catalogue",
                                            tint = WarmIvory
                                        )
                                    }
                                    IconButton(onClick = {
                                        if (!openExternalUrlInBrowser(context, localCatalog)) {
                                            onShowMessage("Ouvrez $localCatalog dans votre navigateur")
                                        }
                                    }) {
                                        Icon(
                                            imageVector = Icons.Filled.OpenInBrowser,
                                            contentDescription = "Ouvrir la page de téléchargement",
                                            tint = BurnishedGold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (books.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = StudioSurface),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, StudioBorder, RoundedCornerShape(22.dp))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_audiobook_cover_1797207700639),
                                contentDescription = "Illustration bibliothèque vide",
                                modifier = Modifier
                                    .size(110.dp)
                                    .clip(RoundedCornerShape(22.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Text(
                                text = "Aucun livre audio .mp3 pour l'instant",
                                style = MaterialTheme.typography.titleMedium,
                                color = WarmIvory
                            )
                            Text(
                                text = "Importez un fichier .aac dans le Studio ou créez un dialogue Femme & Homme pour obtenir votre premier livre audio MP3 avec lien de téléchargement externe.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlate
                            )
                            Button(
                                onClick = onNavigateToStudio,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BurnishedGold,
                                    contentColor = ObsidianBg
                                )
                            ) {
                                Icon(Icons.Filled.LibraryMusic, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Aller au Studio .AAC")
                            }
                        }
                    }
                }
            } else {
                items(books, key = { it.id }) { book ->
                    AudiobookLibraryCard(
                        book = book,
                        playback = playback,
                        onTogglePlay = { onTogglePlay(book) },
                        onSeekTo = { ms -> onSeekBookTo(book, ms) },
                        onDelete = { onDeleteBook(book.id) },
                        localUrl = getExternalUrl(book, false),
                        lanUrl = getExternalUrl(book, true),
                        onCopyUrl = { url ->
                            copyTextToClipboard(context, "Lien MP3", url)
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
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AudiobookLibraryCard(
    book: AudiobookItem,
    playback: PlaybackUiState,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onDelete: () -> Unit,
    localUrl: String,
    lanUrl: String,
    onCopyUrl: (String) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onExportDownloads: () -> Unit,
    onShareMp3: () -> Unit
) {
    var expandedChapters by remember { mutableStateOf(false) }
    val isActive = playback.activeBookId == book.id
    val isPlaying = isActive && playback.isPlaying
    val progressFrac = if (isActive && book.durationMs > 0L) {
        (playback.positionMs.toFloat() / book.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Card(
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isActive) 1.5.dp else 1.dp,
                color = if (isActive) BurnishedGold else StudioBorder,
                shape = RoundedCornerShape(20.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_audiobook_cover_1797207700639),
                    contentDescription = "Couverture de ${book.title}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = WarmIvory,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${book.author} • Source : ${book.sourceFileName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${formatDurationMs(book.durationMs)} • ${book.bitrateKbps} kbps MP3 • ${formatFileSize(book.fileSizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = BurnishedGold
                    )
                }

                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(BurnishedGold)
                        .testTag("library_play_${book.id}")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Écouter",
                        tint = ObsidianBg
                    )
                }

                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Supprimer ce livre audio",
                        tint = MutedSlate
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPillBadge(
                    text = "Femme (${book.femaleTurnCount})",
                    icon = Icons.Filled.RecordVoiceOver,
                    containerColor = FemaleRoseContainer,
                    contentColor = FemaleRose
                )
                StatusPillBadge(
                    text = "Homme (${book.maleTurnCount})",
                    icon = Icons.Filled.RecordVoiceOver,
                    containerColor = MaleCyanContainer,
                    contentColor = MaleCyan
                )
                if (book.zeroEffectsVerified) {
                    StatusPillBadge(
                        text = "Sans effets / Sans bruits",
                        icon = Icons.Filled.VolumeOff,
                        containerColor = PureEmeraldContainer,
                        contentColor = PureEmerald
                    )
                }
                StatusPillBadge(
                    text = "Illimité",
                    icon = Icons.Filled.AllInclusive,
                    containerColor = StudioSurfaceVariant,
                    contentColor = WarmIvory
                )
            }

            DualVoiceWaveform(
                peaks = book.waveformPeaks,
                segments = book.voiceSegments,
                durationMs = book.durationMs,
                progressFraction = progressFrac,
                onSeekFraction = { frac ->
                    if (!isActive) {
                        onTogglePlay()
                    }
                    onSeekTo((frac * book.durationMs).toLong())
                }
            )

            // Chapters Accordion
            if (book.chapters.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { expandedChapters = !expandedChapters }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bookmark,
                            contentDescription = null,
                            tint = BurnishedGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${book.chapters.size} chapitre(s) détecté(s)",
                            style = MaterialTheme.typography.labelLarge,
                            color = WarmIvory
                        )
                    }
                    Icon(
                        imageVector = if (expandedChapters) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = MutedSlate
                    )
                }

                AnimatedVisibility(visible = expandedChapters) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        book.chapters.forEach { chapter ->
                            val chColor = when (chapter.dominantGender) {
                                VoiceGender.FEMALE -> FemaleRose
                                VoiceGender.MALE -> MaleCyan
                                VoiceGender.NARRATOR -> BurnishedGold
                            }
                            Surface(
                                color = StudioSurfaceVariant,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (!isActive) onTogglePlay()
                                        onSeekTo(chapter.startMs)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${chapter.title} • ${chapter.dominantGender.labelFr}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = chColor
                                    )
                                    Text(
                                        text = formatDurationMs(chapter.startMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MutedSlate
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ExternalDownloadLinksBox(
                item = book,
                localHttpUrl = localUrl,
                lanHttpUrl = lanUrl,
                onCopyUrl = onCopyUrl,
                onOpenInBrowser = onOpenInBrowser,
                onExportDownloads = onExportDownloads,
                onShareMp3 = onShareMp3
            )
        }
    }
}
