package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.EqualizerConfig
import com.example.data.model.EqualizerPreset
import com.example.player.PlayerUiState
import com.example.ui.components.DripzStaggeredEntrance
import com.example.ui.components.DripzStarIcon
import com.example.ui.theme.LocalDripzTokens
import java.util.Locale
import kotlin.math.roundToInt

private val BAND_LABELS = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")

@Composable
fun EqualizerScreen(
    playerState: PlayerUiState,
    equalizerConfig: EqualizerConfig,
    onToggleDolbyAtmos: () -> Unit,
    onToggleEqualizer: (Boolean) -> Unit,
    onSelectPreset: (EqualizerPreset) -> Unit,
    onBandChange: (Int, Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onSpatialStrengthChange: (Int) -> Unit,
    onLoudnessGainChange: (Int) -> Unit,
    onToggleAntiDistortion: (Boolean) -> Unit,
    onOpenAiMechanicBassTune: () -> Unit,
    onResetEqualizer: () -> Unit
) {
    val tokens = LocalDripzTokens.current
    val primary = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 900.dp)
            .padding(horizontal = 10.dp)
    ) {
        LazyColumn(
            contentPadding = PaddingValues(top = 10.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // TOP CARD: Prominent Dolby Atmos 3D ON/OFF Switch + Device Compatibility Status
            item {
                val caps = playerState.spatialCapabilities
                val statusSubtitle = when {
                    !playerState.dolbyAtmosEnabled -> "Desactivado · Reproducción estéreo directa"
                    playerState.isPlayingSpatialStream && playerState.activeChannelCount > 2 ->
                        "Activo · Transmitiendo ${playerState.activeChannelCount} canales en 3D"
                    caps.atmosJocSupported && playerState.hardwareSpatializerActive ->
                        "Compatible · Spatializer 3D + EC3-JOC activos"
                    caps.ec3DecoderSupported ->
                        "Codec EC3 detectado · Motor espacial 3D activo"
                    else ->
                        "Virtualizer 3D activo (sin decodificador EC3 nativo)"
                }
                DripzStaggeredEntrance(index = 0) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (playerState.dolbyAtmosEnabled) primary.copy(alpha = 0.16f) else tokens.surfaceElevated,
                        border = BorderStroke(
                            1.5.dp,
                            if (playerState.dolbyAtmosEnabled) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                        )
                    ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (playerState.dolbyAtmosEnabled) primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(46.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SurroundSound,
                                    contentDescription = "Dolby Atmos 3D",
                                    tint = if (playerState.dolbyAtmosEnabled) MaterialTheme.colorScheme.onPrimary else primary,
                                    modifier = Modifier.padding(11.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Dolby Atmos 3D (EC3)",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = statusSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (playerState.dolbyAtmosEnabled) primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = playerState.dolbyAtmosEnabled,
                                onCheckedChange = { onToggleDolbyAtmos() },
                                modifier = Modifier.testTag("equalizer_dolby_atmos_switch")
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SpatialBadgeChip(
                                label = if (caps.ec3DecoderSupported) "Codec EC3: Listo" else "Codec EC3: No nativo",
                                highlighted = caps.ec3DecoderSupported
                            )
                            SpatialBadgeChip(
                                label = if (caps.atmosJocSupported) "Atmos E-AC3-JOC" else "Estéreo 3D",
                                highlighted = caps.atmosJocSupported
                            )
                            SpatialBadgeChip(
                                label = if (playerState.hardwareSpatializerActive) "Spatializer HW: ON" else "Spatializer DSP",
                                highlighted = playerState.hardwareSpatializerActive
                            )
                        }
                    }
                    }
                }
            }

            // Master EQ Toggle + Presets
            item {
                DripzStaggeredEntrance(index = 1) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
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
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                DripzStarIcon(color = primary, modifier = Modifier.size(24.dp))
                                Column {
                                    Text(
                                        text = "Ecualizador DRIPZ Pro",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "Perfil: ${equalizerConfig.preset.label}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = primary
                                    )
                                }
                            }
                            Switch(
                                checked = equalizerConfig.enabled,
                                onCheckedChange = onToggleEqualizer,
                                modifier = Modifier.testTag("master_eq_switch")
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EqualizerPreset.entries.filter { it != EqualizerPreset.CUSTOM }.forEach { preset ->
                                val selected = equalizerConfig.preset == preset
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectPreset(preset) },
                                    label = { Text(preset.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = primary.copy(alpha = 0.2f),
                                        selectedLabelColor = primary
                                    )
                                )
                            }
                        }
                    }
                    }
                }
            }

            // Frequency Response Curve + 5-Band Sliders
            item {
                val animatedBandValues = (0 until 5).map { idx ->
                    val target = equalizerConfig.bandLevelsMb.getOrElse(idx) { 0 }.coerceIn(-1200, 1200).toFloat()
                    val animated by animateFloatAsState(
                        targetValue = target,
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
                        label = "eq_band_$idx"
                    )
                    animated
                }
                DripzStaggeredEntrance(index = 2) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = primary)
                                Text("Curva de Frecuencias (5 Bandas)", style = MaterialTheme.typography.titleMedium)
                            }

                            // Live neon curve preview
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(86.dp)
                            ) {
                                val w = size.width
                                val h = size.height
                                val midY = h / 2f

                                // Center 0dB reference line
                                drawLine(
                                    color = primary.copy(alpha = 0.22f),
                                    start = Offset(0f, midY),
                                    end = Offset(w, midY),
                                    strokeWidth = 1.dp.toPx()
                                )

                                val points = (0 until 5).map { idx ->
                                    val levelMb = animatedBandValues[idx]
                                    val x = w * (idx / 4f)
                                    val norm = levelMb / 1200f
                                    val y = midY - norm * (h * 0.40f)
                                    Offset(x, y)
                                }

                            val curvePath = Path().apply {
                                moveTo(points.first().x, points.first().y)
                                for (i in 0 until points.size - 1) {
                                    val p0 = points[i]
                                    val p1 = points[i + 1]
                                    val cx = (p0.x + p1.x) / 2f
                                    cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                                }
                            }

                            val fillPath = Path().apply {
                                addPath(curvePath)
                                lineTo(w, h)
                                lineTo(0f, h)
                                close()
                            }

                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(primary.copy(alpha = 0.28f), primary.copy(alpha = 0.0f))
                                )
                            )
                            drawPath(
                                path = curvePath,
                                color = if (equalizerConfig.enabled) primary else primary.copy(alpha = 0.35f),
                                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                            )
                            points.forEach { pt ->
                                drawCircle(color = primary, radius = 4.5.dp.toPx(), center = pt)
                            }
                        }

                        BAND_LABELS.forEachIndexed { index, label ->
                            val valueMb = equalizerConfig.bandLevelsMb.getOrElse(index) { 0 }
                            val dbValue = valueMb / 100.0
                            val formattedDb = String.format(Locale.getDefault(), "%+.1f dB", dbValue)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = formattedDb,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = primary
                                    )
                                }
                                Slider(
                                    value = valueMb.toFloat(),
                                    onValueChange = { onBandChange(index, it.roundToInt()) },
                                    valueRange = -1200f..1200f,
                                    enabled = equalizerConfig.enabled
                                )
                            }
                        }
                        }
                    }
                }
            }

            // Sub-Bass 808, Spatial 3D, Loudness DSP
            item {
                DripzStaggeredEntrance(index = 3) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, tint = primary)
                            Text("Efectos Urbanos & Espaciales", style = MaterialTheme.typography.titleMedium)
                        }

                        DspSliderRow(
                            title = "Refuerzo Sub-Bass 808",
                            valueText = "${(equalizerConfig.bassBoostStrength / 10)}%",
                            value = equalizerConfig.bassBoostStrength.toFloat(),
                            range = 0f..1000f,
                            enabled = equalizerConfig.enabled,
                            onChange = { onBassBoostChange(it.roundToInt()) }
                        )

                        DspSliderRow(
                            title = "Amplitud 3D Surround",
                            valueText = "${(equalizerConfig.spatialStrength / 10)}%",
                            value = equalizerConfig.spatialStrength.toFloat(),
                            range = 0f..1000f,
                            enabled = equalizerConfig.enabled || playerState.dolbyAtmosEnabled,
                            onChange = { onSpatialStrengthChange(it.roundToInt()) }
                        )

                        DspSliderRow(
                            title = "Ganancia / Loudness",
                            valueText = "+${equalizerConfig.loudnessGainMb / 100} dB",
                            value = equalizerConfig.loudnessGainMb.toFloat(),
                            range = 0f..1000f,
                            enabled = equalizerConfig.enabled,
                            onChange = { onLoudnessGainChange(it.roundToInt()) }
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "Protección Anti-Distorsión",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = "Compensa headroom para bajos limpios sin saturar",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = equalizerConfig.antiDistortionLimiter,
                                onCheckedChange = onToggleAntiDistortion,
                                modifier = Modifier.testTag("eq_anti_distortion_switch")
                            )
                        }

                        Button(
                            onClick = onOpenAiMechanicBassTune,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("eq_open_ai_tuner_button"),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Ajustar bajos sin distorsión con IA")
                        }

                        OutlinedButton(
                            onClick = onResetEqualizer,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Restablecer bajos limpios")
                        }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DspSliderRow(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            enabled = enabled
        )
    }
}

@Composable
private fun SpatialBadgeChip(
    label: String,
    highlighted: Boolean
) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = if (highlighted) primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (highlighted) primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlighted) primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
