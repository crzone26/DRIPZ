package com.example.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DecryptedPlaylist
import com.example.data.model.DecryptedTrack
import com.example.player.PlayerUiState
import com.example.ui.UiState
import com.example.ui.theme.LocalDripzTokens

@Composable
fun PlayerAndPlaylistSheetContent(
    playerState: PlayerUiState,
    tracksState: UiState<List<DecryptedTrack>>,
    playlistsState: UiState<List<DecryptedPlaylist>>,
    showWaveform: Boolean,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleDolbyAtmos: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleFavorite: (DecryptedTrack) -> Unit,
    onEditTagsAndCover: (DecryptedTrack) -> Unit,
    onExportTrack: (DecryptedTrack) -> Unit,
    onEditTrackLyrics: (DecryptedTrack) -> Unit,
    onPlayTrack: (DecryptedTrack, List<DecryptedTrack>) -> Unit,
    onPlayPlaylist: (DecryptedPlaylist) -> Unit,
    onCreatePlaylist: (String, List<String>, Boolean) -> Unit,
    onAddTrackToPlaylist: (DecryptedPlaylist, String) -> Unit,
    onRemoveTrackFromPlaylist: (DecryptedPlaylist, String) -> Unit,
    onTogglePlaylistDolbyAtmos: (DecryptedPlaylist) -> Unit,
    onDeletePlaylist: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var editingPlaylistForTracks by remember { mutableStateOf<DecryptedPlaylist?>(null) }

    val allTracks = (tracksState as? UiState.Success)?.data ?: emptyList()
    val playlists = (playlistsState as? UiState.Success)?.data ?: emptyList()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
    ) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Reproductor") },
                icon = { Icon(Icons.Rounded.SurroundSound, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("sheet_tab_player")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Playlists (${playlists.size})") },
                icon = { Icon(Icons.Rounded.QueueMusic, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("sheet_tab_playlists")
            )
        }

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                val forward = targetState > initialState
                (slideInHorizontally(
                    animationSpec = tween(240, easing = FastOutSlowInEasing),
                    initialOffsetX = { if (forward) (it * 0.14f).toInt() else -(it * 0.14f).toInt() }
                ) + fadeIn(tween(210, easing = FastOutSlowInEasing))) togetherWith
                    (slideOutHorizontally(
                        animationSpec = tween(210, easing = FastOutSlowInEasing),
                        targetOffsetX = { if (forward) -(it * 0.10f).toInt() else (it * 0.10f).toInt() }
                    ) + fadeOut(tween(170, easing = FastOutSlowInEasing)))
            },
            label = "player_sheet_tab_transition"
        ) { tab ->
            if (tab == 0) {
                Player3DTab(
                    playerState = playerState,
                    allTracks = allTracks,
                    showWaveform = showWaveform,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeekTo = onSeekTo,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onToggleShuffle = onToggleShuffle,
                    onToggleRepeat = onToggleRepeat,
                    onToggleDolbyAtmos = onToggleDolbyAtmos,
                    onVolumeChange = onVolumeChange,
                    onToggleFavorite = onToggleFavorite,
                    onEditTagsAndCover = onEditTagsAndCover,
                    onExportTrack = onExportTrack,
                    onEditTrackLyrics = onEditTrackLyrics,
                    onPlayLibrary = {
                        if (allTracks.isNotEmpty()) {
                            onPlayTrack(allTracks.first(), allTracks)
                        }
                    },
                    onOpenPlaylistsTab = { selectedTab = 1 }
                )
            } else {
                PlaylistLibraryTab(
                    playlists = playlists,
                    allTracks = allTracks,
                    onPlayPlaylist = onPlayPlaylist,
                    onPlaySingleTrack = { track, queue -> onPlayTrack(track, queue) },
                    onCreateNewClick = { showCreatePlaylistDialog = true },
                    onManageTracksClick = { editingPlaylistForTracks = it },
                    onRemoveTrack = onRemoveTrackFromPlaylist,
                    onTogglePlaylistAtmos = onTogglePlaylistDolbyAtmos,
                    onDeletePlaylist = onDeletePlaylist
                )
            }
        }
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            allTracks = allTracks,
            onDismiss = { showCreatePlaylistDialog = false },
            onConfirm = { name, ids, atmos ->
                onCreatePlaylist(name, ids, atmos)
                showCreatePlaylistDialog = false
            }
        )
    }

    editingPlaylistForTracks?.let { playlist ->
        val freshPlaylist = playlists.firstOrNull { it.id == playlist.id } ?: playlist
        PlaylistTrackPickerDialog(
            playlist = freshPlaylist,
            allTracks = allTracks,
            onAddTrack = { trackId -> onAddTrackToPlaylist(freshPlaylist, trackId) },
            onRemoveTrack = { trackId -> onRemoveTrackFromPlaylist(freshPlaylist, trackId) },
            onDismiss = { editingPlaylistForTracks = null }
        )
    }
}

@Composable
private fun Player3DTab(
    playerState: PlayerUiState,
    allTracks: List<DecryptedTrack>,
    showWaveform: Boolean,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleDolbyAtmos: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleFavorite: (DecryptedTrack) -> Unit,
    onEditTagsAndCover: (DecryptedTrack) -> Unit,
    onExportTrack: (DecryptedTrack) -> Unit,
    onEditTrackLyrics: (DecryptedTrack) -> Unit,
    onPlayLibrary: () -> Unit,
    onOpenPlaylistsTab: () -> Unit
) {
    val track = playerState.currentTrack
    val tokens = LocalDripzTokens.current
    val primary = MaterialTheme.colorScheme.primary
    var showLyrics by remember(track?.id) {
        mutableStateOf(false)
    }

    if (track == null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = tokens.surfaceElevated,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black,
                        border = BorderStroke(1.5.dp, primary.copy(alpha = 0.5f)),
                        modifier = Modifier.size(156.dp)
                    ) {
                        TrackCoverArt(
                            coverBytes = null,
                            contentDescription = "Logo DRIPZ",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Text(
                        text = "Consola Hi-Fi & Dolby Atmos 3D",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Codecs activos: MP3 · MP4 · EC3 · FLAC · WAV con carátulas, etiquetas y letras sincronizadas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onPlayLibrary,
                            enabled = allTracks.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Reproducir todo")
                        }
                        OutlinedButton(
                            onClick = onOpenPlaylistsTab,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Icon(Icons.Rounded.QueueMusic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Playlists")
                        }
                    }
                }
            }
        }
        return
    }

    val duration = playerState.durationMs.coerceAtLeast(1L)
    val telemetryLine = buildString {
        val bits = track.bitDepth.takeIf { it > 0L } ?: if (track.audioFormat.isLossless) 24L else 16L
        val khz = if (track.sampleRateHz > 0L) (track.sampleRateHz / 1000L) else 48L
        val kbps = track.bitrateKbps.takeIf { it > 0L } ?: 320L
        append("$bits bit  $khz khz  $kbps kbps  ${track.audioFormat.label.lowercase()}")
        if (playerState.dolbyAtmosEnabled) append(" · 3D")
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        // Blurred full-bleed album artwork backdrop matching Poweramp aesthetic
        TrackCoverArt(
            coverBytes = track.coverBytes,
            contentDescription = "",
            modifier = Modifier
                .matchParentSize()
                .alpha(0.55f)
                .then(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.blur(34.dp)
                    } else {
                        Modifier
                    }
                )
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.42f),
                            Color.Black.copy(alpha = 0.72f),
                            Color.Black.copy(alpha = 0.90f),
                            Color.Black.copy(alpha = 0.96f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Centered Large Crisp Cover Art
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.Black,
                shadowElevation = 12.dp,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 312.dp)
                    .aspectRatio(1f)
            ) {
                TrackCoverArt(
                    coverBytes = track.coverBytes,
                    contentDescription = "Carátula de ${track.title}",
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(Modifier.height(4.dp))

            // Left-aligned Bold Track Title + Urban Genre Badge + Artist Subtitle
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = Color.White.copy(alpha = 0.9f)
                    ) {
                        Text(
                            text = track.urbanGenre.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.Black,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }

                Text(
                    text = buildString {
                        append(track.artist)
                        playerState.activePlaylistName?.let { append(" · $it") }
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (showWaveform) {
                AnimatedWaveformBars(
                    isPlaying = playerState.isPlaying,
                    accentColor = primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                )
            }

            // Seekbar + Elapsed / Telemetry Pill / Total Time
            Column(modifier = Modifier.fillMaxWidth()) {
                Slider(
                    value = (playerState.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f),
                    onValueChange = { frac -> onSeekTo((frac * duration).toLong()) },
                    colors = SliderDefaults.colors(
                        thumbColor = primary,
                        activeTrackColor = primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatDuration(playerState.positionMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.80f)
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.48f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                    ) {
                        Text(
                            text = telemetryLine,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp
                            ),
                            color = Color.White.copy(alpha = 0.84f),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = formatDuration(duration),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.80f)
                    )
                }
            }

            // 5-Icon Minimalist Action Bar (Favorite · Edit Cover/Tags · Lyrics · Dolby 3D · Export)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onToggleFavorite(track) },
                    modifier = Modifier.testTag("player_favorite_button")
                ) {
                    Icon(
                        imageVector = if (track.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorita",
                        tint = if (track.favorite) Color(0xFFFF4070) else Color.White.copy(alpha = 0.82f),
                        modifier = Modifier.size(23.dp)
                    )
                }

                IconButton(
                    onClick = { onEditTagsAndCover(track) },
                    modifier = Modifier.testTag("player_edit_tags_cover_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Editar carátula y etiquetas",
                        tint = Color.White.copy(alpha = 0.86f),
                        modifier = Modifier.size(23.dp)
                    )
                }

                IconButton(
                    onClick = { showLyrics = !showLyrics },
                    modifier = Modifier.testTag("toggle_synced_lyrics_chip")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = "Letras sincronizadas",
                        tint = if (showLyrics || track.hasSyncedLyrics) primary else Color.White.copy(alpha = 0.82f),
                        modifier = Modifier.size(23.dp)
                    )
                }

                IconButton(
                    onClick = onToggleDolbyAtmos,
                    modifier = Modifier.testTag("dolby_atmos_switch")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SurroundSound,
                        contentDescription = if (playerState.dolbyAtmosEnabled) "Dolby Atmos 3D activo" else "Activar Dolby Atmos 3D",
                        tint = if (playerState.dolbyAtmosEnabled) primary else Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(23.dp)
                    )
                }

                IconButton(
                    onClick = { onExportTrack(track) },
                    modifier = Modifier.testTag("player_export_track_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDownload,
                        contentDescription = "Guardar copia en almacenamiento del dispositivo",
                        tint = Color.White.copy(alpha = 0.82f),
                        modifier = Modifier.size(23.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = showLyrics,
                enter = expandVertically(tween(240, easing = FastOutSlowInEasing)) + fadeIn(tween(220)),
                exit = shrinkVertically(tween(200, easing = FastOutSlowInEasing)) + fadeOut(tween(160))
            ) {
                SyncedLyricsPanel(
                    track = track,
                    positionMs = playerState.positionMs,
                    onSeekTo = onSeekTo,
                    onEditLyrics = { onEditTrackLyrics(track) }
                )
            }

            // Bold Centered Transport Controls (Shuffle · Previous · Play/Pause · Next · Repeat)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleShuffle) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Aleatorio",
                        tint = if (playerState.shuffleEnabled) primary else Color.White.copy(alpha = 0.68f),
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(onClick = onPrevious, modifier = Modifier.size(54.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Anterior",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onTogglePlayPause)
                        .testTag("full_player_play_pause"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playerState.isPlaying) "Pausar" else "Reproducir",
                        tint = Color.White,
                        modifier = Modifier.size(48.dp)
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(54.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Siguiente",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }
                IconButton(onClick = onToggleRepeat) {
                    Icon(
                        imageVector = Icons.Rounded.RepeatOne,
                        contentDescription = "Repetir",
                        tint = if (playerState.repeatOne) primary else Color.White.copy(alpha = 0.68f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Real Hardware Media Volume Slider (AudioManager.STREAM_MUSIC)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeDown,
                    contentDescription = "Menos volumen",
                    tint = Color.White.copy(alpha = 0.68f),
                    modifier = Modifier.size(20.dp)
                )
                Slider(
                    value = playerState.mediaVolumeFraction,
                    onValueChange = onVolumeChange,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("player_volume_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = primary,
                        activeTrackColor = primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                    )
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = "Más volumen",
                    tint = Color.White.copy(alpha = 0.68f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun PlaylistLibraryTab(
    playlists: List<DecryptedPlaylist>,
    allTracks: List<DecryptedTrack>,
    onPlayPlaylist: (DecryptedPlaylist) -> Unit,
    onPlaySingleTrack: (DecryptedTrack, List<DecryptedTrack>) -> Unit,
    onCreateNewClick: () -> Unit,
    onManageTracksClick: (DecryptedPlaylist) -> Unit,
    onRemoveTrack: (DecryptedPlaylist, String) -> Unit,
    onTogglePlaylistAtmos: (DecryptedPlaylist) -> Unit,
    onDeletePlaylist: (String) -> Unit
) {
    val tracksById = remember(allTracks) { allTracks.associateBy { it.id } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 300.dp, max = 540.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Playlists Personalizadas DRIPZ",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Crea mezclas de Rap, Drill, Trap y R&B con audio 3D.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onCreateNewClick,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.testTag("new_playlist_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(4.dp))
                Text("Crear")
            }
        }

        if (playlists.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QueueMusic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "Sin playlists todavía",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Presiona \"Crear\" para armar tu primera playlist personalizada con tus pistas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(playlists, key = { it.id }) { playlist ->
                    val resolvedTracks = playlist.trackIds.mapNotNull { tracksById[it] }
                    val coverTrack = resolvedTracks.firstOrNull { it.coverBytes != null }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = Color.Black,
                                    modifier = Modifier.size(52.dp)
                                ) {
                                    TrackCoverArt(
                                        coverBytes = coverTrack?.coverBytes,
                                        contentDescription = playlist.name,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${resolvedTracks.size} pistas · ${if (playlist.dolbyAtmosEnabled) "Dolby Atmos 3D" else "Estéreo Hi-Fi"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { onPlayPlaylist(playlist) },
                                    enabled = resolvedTracks.isNotEmpty()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Reproducir playlist",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(onClick = { onManageTracksClick(playlist) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlaylistAdd,
                                        contentDescription = "Agregar pistas"
                                    )
                                }
                                IconButton(onClick = { onDeletePlaylist(playlist.id) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Eliminar playlist",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Modo Dolby Atmos 3D en esta playlist",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Switch(
                                    checked = playlist.dolbyAtmosEnabled,
                                    onCheckedChange = { onTogglePlaylistAtmos(playlist) }
                                )
                            }

                            if (resolvedTracks.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    resolvedTracks.forEach { track ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(4.dp))
                                                .clickable { onPlaySingleTrack(track, resolvedTracks) }
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            TrackCoverArt(
                                                coverBytes = track.coverBytes,
                                                contentDescription = track.title,
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = track.title,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${track.artist} · ${track.audioFormat.label}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                            }
                                            IconButton(
                                                onClick = { onRemoveTrack(playlist, track.id) },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Quitar de playlist",
                                                    modifier = Modifier.size(16.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreatePlaylistDialog(
    allTracks: List<DecryptedTrack>,
    onDismiss: () -> Unit,
    onConfirm: (String, List<String>, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var dolbyAtmos by remember { mutableStateOf(true) }
    val selectedIds = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(8.dp),
        title = { Text("Nueva Playlist DRIPZ") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre (ej. Trap Nocturno 3D)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playlist_name_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Activar Dolby Atmos 3D", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = dolbyAtmos, onCheckedChange = { dolbyAtmos = it })
                }
                if (allTracks.isNotEmpty()) {
                    Text("Selecciona canciones (${selectedIds.size})", style = MaterialTheme.typography.labelLarge)
                    LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
                        items(allTracks, key = { it.id }) { track ->
                            val checked = track.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable {
                                        if (checked) selectedIds.remove(track.id) else selectedIds.add(track.id)
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        if (it) selectedIds.add(track.id) else selectedIds.remove(track.id)
                                    }
                                )
                                TrackCoverArt(
                                    coverBytes = track.coverBytes,
                                    contentDescription = track.title,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(track.title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.audioFormat.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, selectedIds.toList(), dolbyAtmos) },
                enabled = name.trim().isNotEmpty(),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.testTag("create_playlist_confirm_button")
            ) {
                Text("Crear playlist")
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
private fun PlaylistTrackPickerDialog(
    playlist: DecryptedPlaylist,
    allTracks: List<DecryptedTrack>,
    onAddTrack: (String) -> Unit,
    onRemoveTrack: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(8.dp),
        title = { Text("Pistas en \"${playlist.name}\"") },
        text = {
            if (allTracks.isEmpty()) {
                Text("Sube canciones a tu biblioteca primero para agregarlas a esta playlist.")
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(allTracks, key = { it.id }) { track ->
                        val inPlaylist = track.id in playlist.trackIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .clickable {
                                    if (inPlaylist) onRemoveTrack(track.id) else onAddTrack(track.id)
                                }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TrackCoverArt(
                                coverBytes = track.coverBytes,
                                contentDescription = track.title,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${track.artist} · ${track.audioFormat.label}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (inPlaylist) {
                                Icon(Icons.Rounded.Check, contentDescription = "En playlist", tint = MaterialTheme.colorScheme.primary)
                            } else {
                                Icon(Icons.Rounded.Add, contentDescription = "Agregar", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text("Listo")
            }
        }
    )
}
