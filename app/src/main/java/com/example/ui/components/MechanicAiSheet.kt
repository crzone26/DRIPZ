package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AiEqSuggestion
import com.example.ai.MechanicAiState
import com.example.ai.MechanicChatMessage
import com.example.ai.MechanicHealthLevel
import com.example.ai.MechanicHealthReport
import com.example.ai.MechanicRepairAction
import com.example.ui.theme.DripzSuccess
import com.example.ui.theme.LocalDripzTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val EQ_BAND_NAMES = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MechanicAiSheet(
    report: MechanicHealthReport,
    aiState: MechanicAiState,
    messages: List<MechanicChatMessage>,
    autoCheckEvery5Min: Boolean,
    onDismiss: () -> Unit,
    onToggleAutoCheck5Min: (Boolean) -> Unit,
    onScanNow: () -> Unit,
    onAutoRepairAll: () -> Unit,
    onExecuteRepair: (MechanicRepairAction) -> Unit,
    onApplyEqSuggestion: (AiEqSuggestion) -> Unit,
    onRunAiDiagnosis: (String) -> Unit,
    onAskQuestion: (String) -> Unit,
    onClearChat: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tokens = LocalDripzTokens.current
    val primary = MaterialTheme.colorScheme.primary
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    val isBusy = aiState is MechanicAiState.Analyzing || aiState is MechanicAiState.Streaming

    LaunchedEffect(messages.size, aiState) {
        if (messages.isNotEmpty() || aiState is MechanicAiState.Streaming) {
            listState.animateScrollToItem((messages.size).coerceAtLeast(0))
        }
    }

    val statusColor = when (report.level) {
        MechanicHealthLevel.OPTIMAL -> DripzSuccess
        MechanicHealthLevel.ATTENTION -> MaterialTheme.colorScheme.tertiary
        MechanicHealthLevel.CRITICAL -> MaterialTheme.colorScheme.error
    }

    val formattedTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(report.scannedAtMs))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Sheet Title Bar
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
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = primary.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, primary.copy(alpha = 0.45f)),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Mecánico IA",
                                tint = primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Mecánico Jefe IA",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Estado: ${report.scorePercent}% · ${report.level.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor
                        )
                    }
                }

                if (messages.isNotEmpty()) {
                    IconButton(
                        onClick = onClearChat,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("mechanic_clear_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Limpiar conversación",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("mechanic_close_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cerrar Mecánico IA")
                }
            }

            // Scrollable Health Telemetry + Findings + AI Messages
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                // Car-Mechanic 5-Minute Scanner Card
                item(key = "telemetry_card") {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = tokens.surfaceElevated,
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Escáner Mecánico (cada 5 min)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Último chequeo: $formattedTime · ${if (autoCheckEvery5Min) "Vigilancia activa" else "Pausado"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = autoCheckEvery5Min,
                                    onCheckedChange = onToggleAutoCheck5Min,
                                    modifier = Modifier.testTag("mechanic_auto_check_switch")
                                )
                            }

                            LinearProgressIndicator(
                                progress = { report.scorePercent / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = statusColor
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onScanNow,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("mechanic_scan_now_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Chequear ahora", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }

                                if (report.findings.any { it.repairAction != null && it.repairAction != MechanicRepairAction.DELETE_BROKEN_ZERO_CHUNK_TRACKS }) {
                                    Button(
                                        onClick = onAutoRepairAll,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("mechanic_auto_repair_all_button")
                                    ) {
                                        Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Auto-Reparar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }

                // Active Telemetry Findings
                if (report.findings.isEmpty()) {
                    item(key = "no_findings") {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = DripzSuccess.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, DripzSuccess.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = DripzSuccess)
                                Text(
                                    text = "Motor al 100%: sin errores activos ni riesgo de distorsión en bajos.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                } else {
                    items(report.findings, key = { it.id }) { finding ->
                        val fColor = when (finding.level) {
                            MechanicHealthLevel.CRITICAL -> MaterialTheme.colorScheme.error
                            MechanicHealthLevel.ATTENTION -> MaterialTheme.colorScheme.tertiary
                            MechanicHealthLevel.OPTIMAL -> DripzSuccess
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, fColor.copy(alpha = 0.55f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (finding.level == MechanicHealthLevel.CRITICAL) {
                                            Icons.Rounded.ErrorOutline
                                        } else {
                                            Icons.Rounded.WarningAmber
                                        },
                                        contentDescription = null,
                                        tint = fColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = finding.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = fColor,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Text(
                                    text = finding.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                finding.repairAction?.let { action ->
                                    OutlinedButton(
                                        onClick = { onExecuteRepair(action) },
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(action.buttonLabel)
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick Mechanic AI Actions
                item(key = "quick_prompts") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "ASISTENCIA RÁPIDA GEMINI IA",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = primary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AssistChip(
                                onClick = {
                                    onRunAiDiagnosis("Ajusta mi ecualizador para bajos profundos y limpios sin nada de distorsión en 60Hz y 230Hz.")
                                },
                                enabled = !isBusy,
                                label = { Text("Bajos sin distorsión") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.testTag("ai_quick_clean_bass")
                            )
                            AssistChip(
                                onClick = {
                                    onRunAiDiagnosis("Revisa toda mi app DRIPZ al 100%, detecta errores y dime qué ajustes hacer para que funcione perfecto.")
                                },
                                enabled = !isBusy,
                                label = { Text("Diagnóstico completo") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.testTag("ai_quick_full_check")
                            )
                            AssistChip(
                                onClick = {
                                    onRunAiDiagnosis("Optimiza Dolby Atmos 3D, Spatializer y nitidez vocal según mi hardware y canción actual.")
                                },
                                enabled = !isBusy,
                                label = { Text("Afinar Atmos 3D") },
                                modifier = Modifier.testTag("ai_quick_atmos")
                            )
                            AssistChip(
                                onClick = {
                                    onAskQuestion("¿Qué ajustes me recomiendas para que mis subidas en la nube y reproducción nunca fallen ni tengan lag?")
                                },
                                enabled = !isBusy,
                                label = { Text("Evitar errores de nube") },
                                modifier = Modifier.testTag("ai_quick_cloud")
                            )
                        }
                    }
                }

                // Empty Chat Welcome Prompt
                if (messages.isEmpty() && aiState is MechanicAiState.Idle) {
                    item(key = "welcome_hint") {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "Soy tu Mecánico Jefe en DRIPZ. Pregúntame lo que necesites o toca un acceso rápido arriba para calibrar bajos limpios, revisar errores o afinar toda la app.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                // Chat History + EQ Patch Cards
                items(messages, key = { it.id }) { msg ->
                    MechanicMessageBubble(
                        message = msg,
                        onApplyEqSuggestion = onApplyEqSuggestion,
                        onExecuteRepair = onExecuteRepair
                    )
                }

                // Streaming / Loading Indicator
                when (aiState) {
                    is MechanicAiState.Analyzing -> {
                        item(key = "ai_analyzing") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text(
                                    text = "El Mecánico IA está revisando telemetría y audio...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = primary
                                )
                            }
                        }
                    }
                    is MechanicAiState.Streaming -> {
                        item(key = "ai_streaming") {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = tokens.surfaceElevated,
                                border = BorderStroke(1.dp, primary.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = aiState.partialText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                    else -> Unit
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            // Input Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Pregunta al mecánico IA sobre DRIPZ...") },
                    singleLine = true,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(8.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            val q = inputText.trim()
                            if (q.isNotEmpty() && !isBusy) {
                                inputText = ""
                                onAskQuestion(q)
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mechanic_chat_input")
                )

                FilledIconButton(
                    onClick = {
                        val q = inputText.trim()
                        if (q.isNotEmpty() && !isBusy) {
                            inputText = ""
                            onAskQuestion(q)
                        }
                    },
                    enabled = inputText.isNotBlank() && !isBusy,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("mechanic_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Enviar consulta al Mecánico IA"
                    )
                }
            }
        }
    }
}

@Composable
private fun MechanicMessageBubble(
    message: MechanicChatMessage,
    onApplyEqSuggestion: (AiEqSuggestion) -> Unit,
    onExecuteRepair: (MechanicRepairAction) -> Unit
) {
    val tokens = LocalDripzTokens.current
    val primary = MaterialTheme.colorScheme.primary
    val containerColor = when {
        message.isError -> MaterialTheme.colorScheme.errorContainer
        message.isUser -> primary.copy(alpha = 0.16f)
        else -> tokens.surfaceElevated
    }
    val borderColor = when {
        message.isError -> MaterialTheme.colorScheme.error
        message.isUser -> primary.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (message.isUser) "TÚ" else "MECÁNICO IA",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = if (message.isError) MaterialTheme.colorScheme.onErrorContainer else primary
            )
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (message.isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
            )

            message.eqSuggestion?.let { eq ->
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, primary.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = DripzSuccess, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Calibración sugerida: ${eq.presetLabel}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        val bandsSummary = eq.bandLevelsMb.mapIndexed { idx, mb ->
                            val label = EQ_BAND_NAMES.getOrElse(idx) { "B$idx" }
                            val db = String.format(Locale.getDefault(), "%+.1f", mb / 100.0)
                            "$label $db"
                        }.joinToString(" · ")
                        Text(
                            text = bandsSummary,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = primary
                        )
                        Text(
                            text = "BassBoost: ${eq.bassBoostStrength / 10}% · 3D: ${eq.spatialStrength / 10}% · Loudness: +${eq.loudnessGainMb / 100}dB · Anti-Distorsión: ${if (eq.antiDistortionLimiter) "ON" else "OFF"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { onApplyEqSuggestion(eq) },
                            shape = RoundedCornerShape(6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("apply_ai_eq_button")
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Aplicar ajuste IA al Ecualizador")
                        }
                    }
                }
            }

            if (message.repairActions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    message.repairActions.forEach { action ->
                        OutlinedButton(
                            onClick = { onExecuteRepair(action) },
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(action.buttonLabel)
                        }
                    }
                }
            }
        }
    }
}
