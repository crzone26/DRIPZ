package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DecryptedFolder
import com.example.data.model.DecryptedPlaylist
import com.example.data.model.DecryptedTrack
import com.example.data.model.LrcParser
import com.example.data.model.UrbanGenre

@Composable
fun TrackActionsSheetContent(
    track: DecryptedTrack,
    onPlayNow: () -> Unit,
    onRenameTrack: () -> Unit,
    onEditTagsAndCover: () -> Unit,
    onEditLyrics: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onRemoveOffline: () -> Unit,
    onDownloadOffline: () -> Unit,
    onExportDecrypted: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMoveToFolder: () -> Unit,
    onDeleteTrack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TrackCoverArt(
                coverBytes = track.coverBytes,
                contentDescription = track.title,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "${track.artist} · ${track.urbanGenre.label} · ${track.qualityBadge}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        TrackActionItem(
            icon = Icons.Rounded.PlayArrow,
            label = "Reproducir ahora",
            onClick = onPlayNow
        )
        TrackActionItem(
            icon = Icons.Rounded.Edit,
            label = "Editar carátula y etiquetas",
            onClick = onEditTagsAndCover
        )
        TrackActionItem(
            icon = Icons.Rounded.DriveFileRenameOutline,
            label = "Renombrar archivo",
            onClick = onRenameTrack
        )
        TrackActionItem(
            icon = Icons.Rounded.Lyrics,
            label = if (track.hasSyncedLyrics || track.lyricsText.isNotBlank()) {
                "Editar letra sincronizada (.lrc)"
            } else {
                "Agregar letra sincronizada (.lrc)"
            },
            onClick = onEditLyrics
        )
        TrackActionItem(
            icon = Icons.Rounded.PlaylistAdd,
            label = "Agregar a playlist personalizada...",
            onClick = onAddToPlaylist
        )
        if (track.cachedOffline) {
            TrackActionItem(
                icon = Icons.Rounded.OfflinePin,
                label = "Quitar copia sin conexión (mantener en nube)",
                onClick = onRemoveOffline
            )
        } else if (track.cloudSynced) {
            TrackActionItem(
                icon = Icons.Rounded.CloudDownload,
                label = "Descargar para reproducir sin conexión",
                onClick = onDownloadOffline
            )
        }
        TrackActionItem(
            icon = Icons.Rounded.AudioFile,
            label = "Guardar copia de audio en el dispositivo",
            onClick = onExportDecrypted
        )
        TrackActionItem(
            icon = if (track.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            label = if (track.favorite) "Quitar de favoritas" else "Marcar como favorita",
            onClick = onToggleFavorite
        )
        TrackActionItem(
            icon = Icons.AutoMirrored.Rounded.DriveFileMove,
            label = "Mover a carpeta...",
            onClick = onMoveToFolder
        )
        TrackActionItem(
            icon = Icons.Rounded.DeleteOutline,
            label = "Eliminar de la biblioteca",
            tint = MaterialTheme.colorScheme.error,
            onClick = onDeleteTrack
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun TrackActionItem(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint)
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

@Composable
fun MoveTrackDialog(
    title: String,
    folders: List<DecryptedFolder>,
    onMoveTo: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(8.dp),
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { onMoveTo("") }
                ) {
                    Text(
                        text = "Raíz de biblioteca (Sin carpeta)",
                        modifier = Modifier.padding(14.dp)
                    )
                }
                folders.forEach { folder ->
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { onMoveTo(folder.id) }
                    ) {
                        Text(
                            text = folder.name,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun MoveTrackDialog(
    track: DecryptedTrack,
    folders: List<DecryptedFolder>,
    onMoveTo: (String) -> Unit,
    onDismiss: () -> Unit
) {
    MoveTrackDialog(
        title = "Mover \"${track.title}\"",
        folders = folders,
        onMoveTo = onMoveTo,
        onDismiss = onDismiss
    )
}

@Composable
fun RenameTrackDialog(
    track: DecryptedTrack,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(8.dp),
        title = { Text("Renombrar archivo de audio") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "${track.urbanGenre.label} · .${track.audioFormat.fileExtension} · ${formatBytes(track.originalSizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Nombre del archivo") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_track_title_input")
                )
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text("Artista / Beatmaker") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_track_artist_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, artist) },
                enabled = title.trim().isNotEmpty(),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.testTag("rename_track_confirm_button")
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditTrackTagsAndCoverDialog(
    track: DecryptedTrack,
    pickedCoverUri: Uri?,
    clearCoverRequested: Boolean,
    onPickCoverClick: () -> Unit,
    onClearCoverClick: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (title: String, artist: String, genre: UrbanGenre, coverUri: Uri?, clearCover: Boolean) -> Unit
) {
    val context = LocalContext.current
    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist) }
    var genreInput by remember(track.id) { mutableStateOf(track.urbanGenre.label) }

    val pickedPreviewBitmap = remember(pickedCoverUri) {
        pickedCoverUri?.let { uri ->
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = 2
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    BitmapFactory.decodeStream(input, null, opts)?.asImageBitmap()
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(8.dp),
        title = { Text("Editar carátula y etiquetas") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        modifier = Modifier.size(84.dp)
                    ) {
                        when {
                            clearCoverRequested -> {
                                TrackCoverArt(
                                    coverBytes = null,
                                    contentDescription = "Sin carátula",
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            pickedPreviewBitmap != null -> {
                                Image(
                                    bitmap = pickedPreviewBitmap,
                                    contentDescription = "Nueva carátula",
                                    contentScale = ContentScale.Crop,
                                    filterQuality = FilterQuality.High,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            else -> {
                                TrackCoverArt(
                                    coverBytes = track.coverBytes,
                                    contentDescription = "Carátula actual de ${track.title}",
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPickCoverClick,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pick_track_cover_button")
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = if (pickedCoverUri != null) "Cambiar imagen" else "Elegir carátula",
                                maxLines = 1
                            )
                        }
                        if ((track.coverBytes != null || pickedCoverUri != null) && !clearCoverRequested) {
                            TextButton(
                                onClick = onClearCoverClick,
                                modifier = Modifier.testTag("clear_track_cover_button")
                            ) {
                                Text("Quitar carátula", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Título de la canción") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_tags_title_input")
                )

                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text("Artista / Productor") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_tags_artist_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = genreInput,
                        onValueChange = { genreInput = it.take(48) },
                        label = { Text("Género o subgénero") },
                        placeholder = { Text("Ej. Trap, Rock, Reggaetón, Phonk, Jazz...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_tags_genre_input")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        UrbanGenre.PRESETS.forEach { genre ->
                            val isSelected = genreInput.trim().equals(genre.label, ignoreCase = true)
                            FilterChip(
                                selected = isSelected,
                                onClick = { genreInput = genre.label },
                                shape = RoundedCornerShape(4.dp),
                                label = { Text(genre.label) },
                                modifier = Modifier.testTag("edit_genre_${genre.label}")
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val resolvedGenre = UrbanGenre.fromRaw(genreInput.ifBlank { track.urbanGenre.label })
                    onConfirm(
                        title,
                        artist,
                        resolvedGenre,
                        if (clearCoverRequested) null else pickedCoverUri,
                        clearCoverRequested
                    )
                },
                enabled = title.trim().isNotEmpty(),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.testTag("save_tags_cover_button")
            ) {
                Text("Guardar cambios")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun LyricsEditorDialog(
    track: DecryptedTrack,
    importedLyricsText: String?,
    onConsumeImportedLyrics: () -> Unit,
    onPickLrcFile: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var lyricsInput by remember(track.id) { mutableStateOf(track.lyricsText) }

    LaunchedEffect(importedLyricsText) {
        if (!importedLyricsText.isNullOrBlank()) {
            lyricsInput = importedLyricsText
            onConsumeImportedLyrics()
        }
    }

    val isSynced = LrcParser.hasSyncedTimestamps(lyricsInput)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(8.dp),
        title = { Text("Letra sincronizada · ${track.title}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isSynced) {
                        "Formato LRC detectado ✓ Las líneas se resaltarán automáticamente al reproducir."
                    } else {
                        "Usa marcas [mm:ss.xx] para sincronizar la letra o importa un archivo .lrc."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isSynced) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onPickLrcFile,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_lrc_editor_button")
                    ) {
                        Icon(Icons.Rounded.Lyrics, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Importar .lrc")
                    }
                    if (lyricsInput.isBlank()) {
                        TextButton(
                            onClick = {
                                lyricsInput = "[00:02.00]Intro · ${track.title}\n[00:08.50]Verso principal...\n[00:16.00]Coro..."
                            }
                        ) {
                            Text("Plantilla")
                        }
                    }
                }

                OutlinedTextField(
                    value = lyricsInput,
                    onValueChange = { lyricsInput = it },
                    label = { Text("Letra (.lrc o texto)") },
                    placeholder = { Text("[00:04.20]Primera barra...\n[00:09.10]Segunda barra...") },
                    minLines = 5,
                    maxLines = 9,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lyrics_editor_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(lyricsInput) },
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.testTag("save_lyrics_button")
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun DeleteTrackConfirmDialog(
    tracksToDelete: List<DecryptedTrack>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    if (tracksToDelete.isEmpty()) return
    val isSingle = tracksToDelete.size == 1
    val totalBytes = tracksToDelete.sumOf { it.originalSizeBytes }
    val titleText = if (isSingle) "Eliminar archivo de audio" else "Eliminar ${tracksToDelete.size} archivos"
    val bodyText = if (isSingle) {
        val target = tracksToDelete.first()
        "¿Seguro que deseas eliminar \"${target.title}.${target.audioFormat.fileExtension}\" (${formatBytes(target.originalSizeBytes)})? Se borrará permanentemente de tu biblioteca y del dispositivo."
    } else {
        "¿Seguro que deseas eliminar los ${tracksToDelete.size} archivos seleccionados (${formatBytes(totalBytes)})? Se borrarán permanentemente de tu biblioteca y del dispositivo."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(8.dp),
        title = { Text(titleText) },
        text = { Text(bodyText) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("confirm_delete_track_button")
            ) {
                Text("Eliminar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun AddTrackToPlaylistDialog(
    track: DecryptedTrack,
    playlists: List<DecryptedPlaylist>,
    onSelectPlaylist: (DecryptedPlaylist) -> Unit,
    onQuickCreatePlaylist: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var quickName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(8.dp),
        title = { Text("Agregar \"${track.title}\" a playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (playlists.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 200.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(playlists, key = { it.id }) { pl ->
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { onSelectPlaylist(pl) }
                            ) {
                                Text(
                                    text = "${pl.name} (${pl.trackIds.size} pistas)",
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = quickName,
                    onValueChange = { quickName = it },
                    label = { Text("O crear nueva playlist") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            if (quickName.trim().isNotEmpty()) {
                Button(
                    onClick = { onQuickCreatePlaylist(quickName) },
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text("Crear y agregar")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UploadAudioDialog(
    folders: List<DecryptedFolder>,
    initialFolderId: String,
    selectedUris: List<Uri>,
    selectedFileNames: List<String>,
    pickedSourceFolderName: String?,
    isScanningFolder: Boolean,
    selectedLyricsText: String,
    onPickAudioClick: () -> Unit,
    onPickFolderClick: () -> Unit,
    onRemoveUriAt: (Int) -> Unit,
    onClearSelectionClick: () -> Unit,
    onPickLyricsClick: () -> Unit,
    onClearLyricsClick: () -> Unit,
    onDismiss: () -> Unit,
    onUploadUris: (
        uris: List<Uri>,
        folderId: String,
        customTitle: String?,
        customArtist: String?,
        genre: UrbanGenre,
        lyrics: String?,
        autoCreateFolderName: String?
    ) -> Unit,
    onGenerateSampleWav: (String, String, UrbanGenre) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var genreInput by remember { mutableStateOf(UrbanGenre.DEFAULT.label) }
    val resolvedGenre = UrbanGenre.fromRaw(genreInput.ifBlank { UrbanGenre.DEFAULT.label })
    var folderId by remember(initialFolderId) { mutableStateOf(initialFolderId) }
    var folderDropdownExpanded by remember { mutableStateOf(false) }
    var createMatchingFolder by remember(pickedSourceFolderName) {
        mutableStateOf(!pickedSourceFolderName.isNullOrBlank())
    }

    val selectedFolderName = folders.firstOrNull { it.id == folderId }?.name ?: "Raíz de biblioteca"

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(8.dp),
        title = { Text("Subir música a DRIPZ") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Selecciona varias canciones o una carpeta completa del teléfono. Admite cualquier género o subgénero y se sube directo a la nube.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Género o subgénero (por defecto si el archivo no trae etiqueta)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedTextField(
                            value = genreInput,
                            onValueChange = { genreInput = it.take(48) },
                            label = { Text("Escribe cualquier género o subgénero") },
                            placeholder = { Text("Ej. Reggaetón, Rock, Corridos, Techno, Trap...") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("upload_genre_input")
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            UrbanGenre.PRESETS.forEach { genre ->
                                val isSelected = genreInput.trim().equals(genre.label, ignoreCase = true)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { genreInput = genre.label },
                                    shape = RoundedCornerShape(4.dp),
                                    label = { Text(genre.label) },
                                    modifier = Modifier.testTag("upload_genre_${genre.label}")
                                )
                            }
                        }
                    }
                }

                // Multi-file & Full-Folder Pickers
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onPickAudioClick,
                        enabled = !isScanningFolder,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_audio_file_button"),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Canciones", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onPickFolderClick,
                        enabled = !isScanningFolder,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_audio_folder_button"),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Carpeta", maxLines = 1)
                    }
                }

                if (isScanningFolder) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = "Escaneando canciones dentro de la carpeta...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (selectedUris.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val summaryText = buildString {
                                    append("${selectedUris.size} ")
                                    append(if (selectedUris.size == 1) "canción lista" else "canciones listas")
                                    if (!pickedSourceFolderName.isNullOrBlank()) {
                                        append(" · $pickedSourceFolderName")
                                    }
                                }
                                Text(
                                    text = summaryText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onClearSelectionClick) {
                                    Text("Limpiar")
                                }
                            }

                            LazyColumn(
                                modifier = Modifier.heightIn(max = 132.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                itemsIndexed(selectedFileNames) { idx, name ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MusicNote,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = name,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { onRemoveUriAt(idx) },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Quitar $name",
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (!pickedSourceFolderName.isNullOrBlank() && folderId.isBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { createMatchingFolder = !createMatchingFolder }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Checkbox(
                            checked = createMatchingFolder,
                            onCheckedChange = { createMatchingFolder = it }
                        )
                        Icon(
                            imageVector = Icons.Rounded.CreateNewFolder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Crear carpeta \"$pickedSourceFolderName\" en DRIPZ",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (selectedUris.size <= 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPickLyricsClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_upload_lrc_button"),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Icon(Icons.Rounded.Lyrics, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = if (selectedLyricsText.isNotBlank()) {
                                    if (LrcParser.hasSyncedTimestamps(selectedLyricsText)) "Letra .lrc adjunta ✓" else "Letra adjunta ✓"
                                } else {
                                    "Adjuntar .lrc (opcional)"
                                }
                            )
                        }
                        if (selectedLyricsText.isNotBlank()) {
                            IconButton(onClick = onClearLyricsClick) {
                                Icon(Icons.Rounded.Close, contentDescription = "Quitar letra")
                            }
                        }
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Título (opcional, usa metadato)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = artist,
                        onValueChange = { artist = it },
                        label = { Text("Artista / Beatmaker (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        text = "Las carátulas, títulos, artistas y letras incrustadas de cada canción se detectarán automáticamente.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                ExposedDropdownMenuBox(
                    expanded = folderDropdownExpanded,
                    onExpandedChange = { folderDropdownExpanded = !folderDropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = if (!pickedSourceFolderName.isNullOrBlank() && folderId.isBlank() && createMatchingFolder) {
                            "Nueva carpeta: $pickedSourceFolderName"
                        } else {
                            selectedFolderName
                        },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Carpeta destino en DRIPZ") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = folderDropdownExpanded)
                        },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = folderDropdownExpanded,
                        onDismissRequest = { folderDropdownExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Raíz de biblioteca") },
                            onClick = {
                                folderId = ""
                                folderDropdownExpanded = false
                            }
                        )
                        folders.forEach { folder ->
                            DropdownMenuItem(
                                text = { Text(folder.name) },
                                onClick = {
                                    folderId = folder.id
                                    folderDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                if (selectedUris.isEmpty()) {
                    TextButton(
                        onClick = {
                            onGenerateSampleWav(
                                folderId,
                                title.ifBlank { "DRIPZ ${resolvedGenre.label} Master 48kHz" },
                                resolvedGenre
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("O generar WAV 48kHz (${resolvedGenre.label}) con letra LRC")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val autoFolder = if (folderId.isBlank() && createMatchingFolder) {
                        pickedSourceFolderName
                    } else null
                    onUploadUris(
                        selectedUris,
                        folderId,
                        title,
                        artist,
                        resolvedGenre,
                        selectedLyricsText.takeIf { txt -> txt.isNotBlank() },
                        autoFolder
                    )
                },
                enabled = selectedUris.isNotEmpty() && !isScanningFolder,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.testTag("confirm_upload_button")
            ) {
                Text(
                    if (selectedUris.size > 1) "Subir (${selectedUris.size})" else "Subir audio"
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
