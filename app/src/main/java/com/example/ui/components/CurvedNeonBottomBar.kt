package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.player.PlayerUiState
import com.example.ui.theme.LocalDripzTokens

/**
 * Custom icon: "un vaso derritiéndose" (melting urban cup with drips) for Carpetas.
 */
@Composable
fun MeltingCupIcon(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeWidth = w * 0.09f

        // Cup tapered body + melting bottom drips
        val cupPath = Path().apply {
            moveTo(w * 0.22f, h * 0.24f)
            lineTo(w * 0.78f, h * 0.24f)
            lineTo(w * 0.70f, h * 0.66f)
            // Drip 3 (right)
            cubicTo(w * 0.74f, h * 0.78f, w * 0.76f, h * 0.88f, w * 0.69f, h * 0.88f)
            cubicTo(w * 0.63f, h * 0.88f, w * 0.63f, h * 0.75f, w * 0.60f, h * 0.72f)
            // Drip 2 (center deep drip)
            cubicTo(w * 0.56f, h * 0.72f, w * 0.56f, h * 0.94f, w * 0.49f, h * 0.94f)
            cubicTo(w * 0.42f, h * 0.94f, w * 0.43f, h * 0.72f, w * 0.39f, h * 0.72f)
            // Drip 1 (left)
            cubicTo(w * 0.35f, h * 0.72f, w * 0.35f, h * 0.84f, w * 0.29f, h * 0.84f)
            cubicTo(w * 0.23f, h * 0.84f, w * 0.26f, h * 0.70f, w * 0.30f, h * 0.66f)
            close()
        }
        drawPath(
            path = cupPath,
            color = color.copy(alpha = 0.22f)
        )
        drawPath(
            path = cupPath,
            color = color,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Top oval rim + melting rim overhang
        drawLine(
            color = color,
            start = Offset(w * 0.16f, h * 0.22f),
            end = Offset(w * 0.84f, h * 0.22f),
            strokeWidth = strokeWidth * 1.1f,
            cap = StrokeCap.Round
        )

        // Side melt droplet on outer left rim
        val sideDrop = Path().apply {
            moveTo(w * 0.22f, h * 0.24f)
            cubicTo(w * 0.17f, h * 0.36f, w * 0.17f, h * 0.46f, w * 0.21f, h * 0.46f)
            cubicTo(w * 0.24f, h * 0.46f, w * 0.24f, h * 0.36f, w * 0.24f, h * 0.28f)
        }
        drawPath(
            path = sideDrop,
            color = color,
            style = Stroke(width = strokeWidth * 0.85f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * Custom icon: sharp dripping graffiti star from the bottom of the 'I' in the DRIPZ logo.
 */
@Composable
fun DripzStarIcon(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.50f
        val cy = h * 0.43f

        // Sharp 4-point graffiti star with aggressive tilted needles like the DRIPZ logo mark
        val starPath = Path().apply {
            moveTo(cx, h * 0.06f) // Top spike
            lineTo(cx + w * 0.11f, cy - h * 0.09f)
            lineTo(w * 0.90f, cy - h * 0.02f) // Right spike
            lineTo(cx + w * 0.12f, cy + h * 0.10f)
            lineTo(cx + w * 0.22f, h * 0.72f) // Lower-right slash
            lineTo(cx, cy + h * 0.14f)
            lineTo(cx - w * 0.24f, h * 0.70f) // Lower-left slash
            lineTo(cx - w * 0.12f, cy + h * 0.09f)
            lineTo(w * 0.10f, cy - h * 0.02f) // Left spike
            lineTo(cx - w * 0.11f, cy - h * 0.09f)
            close()
        }
        drawPath(path = starPath, color = color)

        // Vertical graffiti paint drips underneath the star
        val dripStroke = w * 0.075f
        drawLine(
            color = color,
            start = Offset(cx, cy + h * 0.12f),
            end = Offset(cx, h * 0.93f),
            strokeWidth = dripStroke,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = color,
            radius = dripStroke * 0.75f,
            center = Offset(cx, h * 0.92f)
        )
        drawLine(
            color = color,
            start = Offset(cx - w * 0.18f, h * 0.64f),
            end = Offset(cx - w * 0.18f, h * 0.83f),
            strokeWidth = dripStroke * 0.75f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun CurvedNeonBottomBar(
    selectedIndex: Int,
    playerState: PlayerUiState,
    onSelectFolders: () -> Unit,
    onSelectEqualizer: () -> Unit,
    onOpenPlayerHub: () -> Unit,
    onSelectUpload: () -> Unit,
    onSelectSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val elevatedColor = LocalDripzTokens.current.surfaceElevated
    val buttonShape = androidx.compose.foundation.shape.RoundedCornerShape(6.dp)

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = surfaceColor,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(elevatedColor, surfaceColor)
                    )
                )
        ) {
            // Edge-to-edge crisp industrial neon top rail
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                primary.copy(alpha = 0.25f),
                                primary.copy(alpha = 0.9f),
                                primary.copy(alpha = 0.25f)
                            )
                        )
                    )
            )

            // 5 Industrial Sharp-Corner Neon Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                // 1. Carpetas (Melting Cup Icon)
                NeonRoundNavButton(
                    label = "Carpetas",
                    selected = selectedIndex == 0,
                    onClick = onSelectFolders,
                    testTag = "nav_folders",
                    shape = buttonShape,
                    modifier = Modifier.weight(1f)
                ) { tint ->
                    MeltingCupIcon(color = tint, modifier = Modifier.size(22.dp))
                }

                // 2. Ecualizador (DRIPZ Logo Star Icon)
                NeonRoundNavButton(
                    label = "Ecualizador",
                    selected = selectedIndex == 1,
                    onClick = onSelectEqualizer,
                    testTag = "nav_equalizer",
                    shape = buttonShape,
                    modifier = Modifier.weight(1f)
                ) { tint ->
                    DripzStarIcon(color = tint, modifier = Modifier.size(23.dp))
                }

                // 3. Center Reproductor + Playlists (Cover Art or DRIPZ Logo)
                CenterNeonPlayerButton(
                    playerState = playerState,
                    onClick = onOpenPlayerHub,
                    modifier = Modifier.weight(1.1f)
                )

                // 4. Subir Audio (Arrow Upward Icon)
                NeonRoundNavButton(
                    label = "Subir",
                    selected = selectedIndex == 3,
                    onClick = onSelectUpload,
                    testTag = "nav_upload",
                    shape = buttonShape,
                    modifier = Modifier.weight(1f)
                ) { tint ->
                    Icon(
                        imageVector = Icons.Rounded.ArrowUpward,
                        contentDescription = "Subir audio",
                        tint = tint,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // 5. Configuraciones (Gear Icon)
                NeonRoundNavButton(
                    label = "Ajustes",
                    selected = selectedIndex == 4,
                    onClick = onSelectSettings,
                    testTag = "nav_settings",
                    shape = buttonShape,
                    modifier = Modifier.weight(1f)
                ) { tint ->
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Configuraciones",
                        tint = tint,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun NeonRoundNavButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier = Modifier,
    iconContent: @Composable (Color) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val containerColor by animateColorAsState(
        targetValue = if (selected) primary else MaterialTheme.colorScheme.surfaceVariant,
        label = "neon_btn_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else primary,
        label = "neon_btn_tint"
    )
    val borderColor = if (selected) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
    val buttonScale by animateFloatAsState(
        targetValue = if (selected) 1.05f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "neon_btn_scale"
    )
    val buttonElevation by animateDpAsState(
        targetValue = if (selected) 10.dp else 0.dp,
        animationSpec = tween(durationMillis = 220),
        label = "neon_btn_elevation"
    )

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .graphicsLayer {
                    scaleX = buttonScale
                    scaleY = buttonScale
                }
                .shadow(
                    elevation = buttonElevation,
                    shape = shape,
                    ambientColor = primary,
                    spotColor = primary
                )
                .clip(shape)
                .background(containerColor)
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = borderColor,
                    shape = shape
                ),
            contentAlignment = Alignment.Center
        ) {
            iconContent(iconTint)
        }

        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun CenterNeonPlayerButton(
    playerState: PlayerUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = playerState.currentTrack
    val primary = MaterialTheme.colorScheme.primary
    val progress = if (playerState.durationMs > 0L) {
        (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val pulseTransition = rememberInfiniteTransition(label = "center_neon_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "center_pulse_alpha"
    )
    val frameShape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
    val borderColor = if (playerState.isPlaying) primary.copy(alpha = pulseAlpha) else primary.copy(alpha = 0.8f)

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag("center_mini_player_button"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .shadow(
                    elevation = 10.dp,
                    shape = frameShape,
                    ambientColor = primary,
                    spotColor = primary
                )
                .clip(frameShape)
                .background(Color.Black)
                .border(1.5.dp, borderColor, frameShape),
            contentAlignment = Alignment.Center
        ) {
            TrackCoverArt(
                coverBytes = track?.coverBytes,
                contentDescription = if (track != null) {
                    "Reproductor: ${track.title}"
                } else {
                    "Abrir reproductor DRIPZ y playlists"
                },
                modifier = Modifier.fillMaxSize()
            )
            // Industrial bottom progress bar inside player frame
            if (track != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.Black.copy(alpha = 0.65f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(3.dp)
                            .background(primary)
                    )
                }
            }
            if (playerState.dolbyAtmosEnabled) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .size(15.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(3.dp))
                        .background(Color.Black.copy(alpha = 0.88f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SurroundSound,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
        }

        Text(
            text = track?.title ?: "DRIPZ",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
