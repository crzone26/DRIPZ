package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DecryptedTrack
import com.example.data.model.VaultProfile
import com.example.player.PlayerUiState
import com.example.ui.TrackFilter
import com.example.ui.TransferStatus
import com.example.ui.UiState
import com.example.ui.components.DripzStaggeredEntrance
import com.example.ui.components.InteractiveUploadProgressBanner
import com.example.ui.components.TrackRowItem
import com.example.ui.components.formatBytes
import com.example.ui.theme.DripzSuccess
import com.example.ui.theme.LocalDripzTokens
import com.example.ui.transfers.UploadQueueState

@Composable
fun VaultScreen(
    profile: VaultProfile,
    keyFingerprint: String,
    isCloudBacked: Boolean,
    tracksState: UiState<List<DecryptedTrack>>,
    playerState: PlayerUiState,
    searchQuery: String,
    activeFilter: TrackFilter,
    transferStatus: TransferStatus?,
    uploadQueueState: UploadQueueState,
    compactMode: Boolean,
    offlineBytes: Long,
    onOpenTransferManager: () -> Unit,
    onPauseAllUploads: () -> Unit,
    onResumeAllUploads: () -> Unit,
    onDeleteAllOrClearUploads: () -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterChange: (TrackFilter) -> Unit,
    onUploadClick: () -> Unit,
    onGenerateSampleWavClick: () -> Unit,
    onPlayTrack: (DecryptedTrack, List<DecryptedTrack>) -> Unit,
    onDownloadOffline: (DecryptedTrack) -> Unit,
    onTrackMenuClick: (DecryptedTrack) -> Unit
) {
    val tokens = LocalDripzTokens.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 900.dp)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 10.dp,
                end = 10.dp,
                top = 10.dp,
                bottom = 110.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // DRIPZ Upload & Hi-Fi Vault Header Card
            item {
                DripzStaggeredEntrance(index = 0) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = tokens.surfaceElevated,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
                    ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = androidx.compose.ui.graphics.Color.Black,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_dripz_icon_urban),
                                        contentDescription = "Logo DRIPZ",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Subir Audio Hi-Fi y 3D",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Todos los géneros · Hi-Fi · ${keyFingerprint.take(11)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = DripzSuccess.copy(alpha = 0.14f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = DripzSuccess,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = if (isCloudBacked) "NUBE 50GB" else "INVITADO",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DripzSuccess
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SurroundSound,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Dolby Atmos 3D",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            listOf("MP3", "MP4", "EC3", "FLAC", "WAV", "ALAC", "AIFF", "OPUS", "AAC", "OGG", "M4A").forEach { codec ->
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                                ) {
                                    Text(
                                        text = codec,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VaultStatPill(
                                label = if (isCloudBacked) "Nube DRIPZ (50 GB)" else "Invitado (Solo local)",
                                value = formatBytes(profile.totalBytesUsed),
                                modifier = Modifier.weight(1f)
                            )
                            VaultStatPill(
                                label = if (isCloudBacked) "Offline en teléfono" else "Espacio en teléfono",
                                value = formatBytes(offlineBytes),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Button(
                            onClick = onUploadClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("vault_upload_button"),
                            shape = RoundedCornerShape(6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = "Subir canciones (múltiples)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        }
                    }
                }
            }

            // Interactive Multi-Track Upload Queue Banner
            item {
                InteractiveUploadProgressBanner(
                    queueState = uploadQueueState,
                    onOpenManager = onOpenTransferManager,
                    onPauseAll = onPauseAllUploads,
                    onResumeAll = onResumeAllUploads,
                    onDeleteAllOrClear = onDeleteAllOrClearUploads
                )
            }

            // Active Upload/Download Progress Banner
            item {
                AnimatedVisibility(
                    visible = transferStatus != null,
                    enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)) + fadeIn(tween(200)),
                    exit = shrinkVertically(tween(200)) + fadeOut(tween(160))
                ) {
                    transferStatus?.let { status ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = status.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                LinearProgressIndicator(
                                    progress = { status.progress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // Search & Filter Bar
            item {
                DripzStaggeredEntrance(index = 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text("Buscar por título, artista o formato (EC3, FLAC, WAV...)") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = "Buscar")
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_search_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TrackFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = activeFilter == filter,
                                onClick = { onFilterChange(filter) },
                                label = { Text(filter.label) },
                                leadingIcon = if (filter == TrackFilter.OFFLINE) {
                                    {
                                        Icon(
                                            Icons.Rounded.OfflinePin,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }
                }
            }
            }

            when (tracksState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = tracksState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    val q = searchQuery.trim().lowercase()
                    val filtered = tracksState.data.filter { track ->
                        val matchesQuery = q.isEmpty() ||
                            track.title.lowercase().contains(q) ||
                            track.artist.lowercase().contains(q) ||
                            track.audioFormat.label.lowercase().contains(q)
                        val matchesFilter = when (activeFilter) {
                            TrackFilter.ALL -> true
                            TrackFilter.OFFLINE -> track.cachedOffline
                            TrackFilter.LOSSLESS -> track.audioFormat.isLossless
                            TrackFilter.FAVORITES -> track.favorite
                        }
                        matchesQuery && matchesFilter
                    }

                    if (filtered.isEmpty()) {
                        item {
                            DripzStaggeredEntrance(index = 2) {
                                EmptyVaultCard(
                                    isEmptyLibrary = tracksState.data.isEmpty(),
                                    isCloudBacked = isCloudBacked,
                                    onUploadClick = onUploadClick,
                                    onGenerateSampleWavClick = onGenerateSampleWavClick
                                )
                            }
                        }
                    } else {
                        itemsIndexed(filtered, key = { _, track -> track.id }) { idx, track ->
                            val isCurrent = playerState.currentTrack?.id == track.id
                            DripzStaggeredEntrance(
                                index = idx + 2,
                                modifier = Modifier.animateItem()
                            ) {
                                TrackRowItem(
                                    track = track,
                                    isPlayingNow = isCurrent && playerState.isPlaying,
                                    isCurrentlyLoaded = isCurrent,
                                    compactMode = compactMode,
                                    onPlayClick = {
                                        if (isCurrent) {
                                            onPlayTrack(track, filtered)
                                        } else {
                                            onPlayTrack(track, filtered)
                                        }
                                    },
                                    onMoreClick = { onTrackMenuClick(track) },
                                    onDownloadOfflineClick = { onDownloadOffline(track) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun EmptyVaultCard(
    isEmptyLibrary: Boolean,
    isCloudBacked: Boolean,
    onUploadClick: () -> Unit,
    onGenerateSampleWavClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_vault),
                contentDescription = "Biblioteca vacía",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(144.dp)
                    .clip(RoundedCornerShape(6.dp))
            )
            Text(
                text = when {
                    !isEmptyLibrary -> "Sin resultados con ese filtro"
                    isCloudBacked -> "Tu Nube DRIPZ está lista"
                    else -> "Modo Invitado DRIPZ listo"
                },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = when {
                    !isEmptyLibrary -> "Prueba cambiando la búsqueda o selecciona otra categoría."
                    isCloudBacked -> "Selecciona una o varias canciones MP3, MP4, EC3 (Dolby Atmos 3D), FLAC o WAV para subirlas a tu nube de 50 GB sin llenar tu teléfono."
                    else -> "Selecciona una o varias canciones locales. Recuerda: en modo invitado se eliminarán si desinstalas DRIPZ."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (isEmptyLibrary) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onUploadClick,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Subir archivo")
                    }
                    OutlinedButton(
                        onClick = onGenerateSampleWavClick,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("create_sample_wav_button"),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text("Probar WAV 48kHz")
                    }
                }
            }
        }
    }
}
