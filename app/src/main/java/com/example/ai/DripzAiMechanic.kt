package com.example.ai

import android.util.Log
import com.example.data.local.NetworkTransport
import com.example.data.model.CLOUD_STORAGE_QUOTA_BYTES
import com.example.data.model.DecryptedTrack
import com.example.data.model.EqualizerConfig
import com.example.data.model.ServerCheckStatus
import com.example.data.model.ServerHealthResult
import com.example.data.model.ThemeConfig
import com.example.player.PlayerUiState
import com.example.ui.transfers.UploadQueueState
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

enum class MechanicHealthLevel(val label: String) {
    OPTIMAL("Óptimo 100%"),
    ATTENTION("Requiere ajuste"),
    CRITICAL("Alerta / Error")
}

enum class MechanicRepairAction(val buttonLabel: String) {
    FIX_EQ_CLEAN_BASS("Aplicar EQ bajos limpios"),
    ENABLE_ANTI_DISTORTION("Activar protección anti-distorsión"),
    RETRY_FAILED_UPLOADS("Reintentar subidas fallidas"),
    CLEAR_PLAYER_ERROR("Limpiar error y caché de audio"),
    CLEAR_PLAYBACK_CACHE("Liberar caché temporal"),
    TEST_SYNC_SERVER("Reconectar servidor"),
    DISABLE_OFFLINE_BLOCK("Reactivar nube en línea"),
    DELETE_BROKEN_ZERO_CHUNK_TRACKS("Eliminar pistas dañadas (0 fragmentos)")
}

data class MechanicFinding(
    val id: String,
    val title: String,
    val detail: String,
    val level: MechanicHealthLevel,
    val repairAction: MechanicRepairAction? = null
)

data class MechanicHealthReport(
    val scannedAtMs: Long = System.currentTimeMillis(),
    val nextScanAtMs: Long = System.currentTimeMillis() + FIVE_MINUTES_MS,
    val level: MechanicHealthLevel = MechanicHealthLevel.OPTIMAL,
    val scorePercent: Int = 100,
    val findings: List<MechanicFinding> = emptyList(),
    val telemetrySummary: String = ""
) {
    companion object {
        const val FIVE_MINUTES_MS: Long = 5L * 60L * 1000L
    }
}

data class AiEqSuggestion(
    val bandLevelsMb: List<Int>,
    val bassBoostStrength: Int,
    val spatialStrength: Int,
    val loudnessGainMb: Int,
    val antiDistortionLimiter: Boolean,
    val presetLabel: String,
    val bassExplanation: String
)

data class AiMechanicDiagnosticResult(
    val diagnosisSummary: String,
    val warningsAndPrevention: List<String>,
    val recommendedSteps: List<String>,
    val repairActions: List<MechanicRepairAction>,
    val eqSuggestion: AiEqSuggestion?
)

data class MechanicChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val eqSuggestion: AiEqSuggestion? = null,
    val repairActions: List<MechanicRepairAction> = emptyList(),
    val isError: Boolean = false
)

sealed interface MechanicAiState {
    data object Idle : MechanicAiState
    data object Analyzing : MechanicAiState
    data class Streaming(val partialText: String) : MechanicAiState
    data class Error(val message: String) : MechanicAiState
}

data class AppTelemetrySnapshot(
    val isCloudBacked: Boolean,
    val isGuestSession: Boolean,
    val networkTransport: NetworkTransport,
    val themeConfig: ThemeConfig,
    val playerState: PlayerUiState,
    val uploadQueueState: UploadQueueState,
    val totalTracks: Int,
    val brokenZeroChunkTracksCount: Int,
    val cloudBytesUsed: Long,
    val offlineBytesUsed: Long,
    val playbackCacheBytes: Long,
    val serverHealth: ServerHealthResult
)

object DripzTelemetryInspector {

    fun calculateLowEndLoadMb(eq: EqualizerConfig): Int {
        val b60 = eq.bandLevelsMb.getOrElse(0) { 0 }
        val b230 = eq.bandLevelsMb.getOrElse(1) { 0 }
        val boostEst = (eq.bassBoostStrength * 0.65f).toInt()
        return maxOf(b60, b230) + boostEst + eq.loudnessGainMb
    }

    fun inspect(snapshot: AppTelemetrySnapshot): MechanicHealthReport {
        val findings = mutableListOf<MechanicFinding>()
        val eq = snapshot.themeConfig.equalizer
        val lowLoadMb = calculateLowEndLoadMb(eq)

        // 1. Check playback error
        val playerErr = snapshot.playerState.errorMessage
        if (!playerErr.isNullOrBlank()) {
            findings.add(
                MechanicFinding(
                    id = "player_err",
                    title = "Error activo en el reproductor",
                    detail = playerErr,
                    level = MechanicHealthLevel.CRITICAL,
                    repairAction = MechanicRepairAction.CLEAR_PLAYER_ERROR
                )
            )
        }

        // 2. Check bass clipping / distortion risk
        if (!eq.antiDistortionLimiter && lowLoadMb > 650) {
            findings.add(
                MechanicFinding(
                    id = "eq_clipping_critical",
                    title = "Riesgo alto de distorsión en bajos",
                    detail = "Tienes +${lowLoadMb / 100.0} dB acumulados entre 60Hz/230Hz, BassBoost y Loudness sin limitador de headroom.",
                    level = MechanicHealthLevel.CRITICAL,
                    repairAction = MechanicRepairAction.FIX_EQ_CLEAN_BASS
                )
            )
        } else if (!eq.antiDistortionLimiter) {
            findings.add(
                MechanicFinding(
                    id = "eq_limiter_off",
                    title = "Protección anti-distorsión desactivada",
                    detail = "Conviene mantener activo el limitador de headroom para evitar saturación en bajos 808 y subgraves.",
                    level = MechanicHealthLevel.ATTENTION,
                    repairAction = MechanicRepairAction.ENABLE_ANTI_DISTORTION
                )
            )
        } else if (lowLoadMb > 1050) {
            findings.add(
                MechanicFinding(
                    id = "eq_bass_heavy",
                    title = "Exceso de ganancia en subgraves",
                    detail = "La suma de 60Hz (${eq.bandLevelsMb.getOrElse(0) { 0 } / 100} dB), BassBoost (${eq.bassBoostStrength / 10}%) y Loudness (+${eq.loudnessGainMb / 100} dB) puede ahogar voces.",
                    level = MechanicHealthLevel.ATTENTION,
                    repairAction = MechanicRepairAction.FIX_EQ_CLEAN_BASS
                )
            )
        }

        // 3. Broken tracks uploaded before atomic chunk fix
        if (snapshot.isCloudBacked && snapshot.brokenZeroChunkTracksCount > 0) {
            findings.add(
                MechanicFinding(
                    id = "broken_chunks",
                    title = "${snapshot.brokenZeroChunkTracksCount} pistas incompletas en nube",
                    detail = "Fueron registradas antes de la mejora de fragmentos y no tienen audio completo en la nube.",
                    level = MechanicHealthLevel.CRITICAL,
                    repairAction = MechanicRepairAction.DELETE_BROKEN_ZERO_CHUNK_TRACKS
                )
            )
        }

        // 4. Failed upload items
        if (snapshot.uploadQueueState.failedCount > 0) {
            findings.add(
                MechanicFinding(
                    id = "upload_failed",
                    title = "${snapshot.uploadQueueState.failedCount} transferencias con error",
                    detail = "Hay archivos detenidos en la cola de subida que pueden reintentarse.",
                    level = MechanicHealthLevel.CRITICAL,
                    repairAction = MechanicRepairAction.RETRY_FAILED_UPLOADS
                )
            )
        }

        // 5. Network & offline checks
        if (snapshot.isCloudBacked && snapshot.themeConfig.offlineOnlyMode) {
            findings.add(
                MechanicFinding(
                    id = "offline_mode_blocking",
                    title = "Modo sin conexión bloqueando la nube",
                    detail = "Las subidas y streaming desde tu bóveda de 50 GB están bloqueadas mientras esté activo.",
                    level = MechanicHealthLevel.ATTENTION,
                    repairAction = MechanicRepairAction.DISABLE_OFFLINE_BLOCK
                )
            )
        } else if (snapshot.isCloudBacked && snapshot.networkTransport == NetworkTransport.NONE) {
            findings.add(
                MechanicFinding(
                    id = "no_internet",
                    title = "Sin conexión a internet",
                    detail = "Solo podrás reproducir pistas descargadas offline hasta recuperar señal.",
                    level = MechanicHealthLevel.ATTENTION
                )
            )
        } else if (snapshot.isCloudBacked &&
            snapshot.themeConfig.syncServerEnabled &&
            snapshot.serverHealth.status == ServerCheckStatus.UNREACHABLE
        ) {
            findings.add(
                MechanicFinding(
                    id = "server_unreachable",
                    title = "Servidor de sincronización sin respuesta",
                    detail = snapshot.serverHealth.message,
                    level = MechanicHealthLevel.ATTENTION,
                    repairAction = MechanicRepairAction.TEST_SYNC_SERVER
                )
            )
        }

        // 6. Playback cache size > 250 MB
        if (snapshot.playbackCacheBytes > 250L * 1024L * 1024L) {
            findings.add(
                MechanicFinding(
                    id = "cache_large",
                    title = "Caché temporal elevada",
                    detail = "La caché de streaming ocupa más de 250 MB y se puede limpiar sin perder tus canciones.",
                    level = MechanicHealthLevel.ATTENTION,
                    repairAction = MechanicRepairAction.CLEAR_PLAYBACK_CACHE
                )
            )
        }

        // 7. Quota > 90%
        if (snapshot.isCloudBacked && snapshot.cloudBytesUsed > (CLOUD_STORAGE_QUOTA_BYTES * 9) / 10) {
            findings.add(
                MechanicFinding(
                    id = "quota_high",
                    title = "Espacio en nube casi lleno",
                    detail = "Has usado más del 90% de tus 50 GB.",
                    level = MechanicHealthLevel.ATTENTION
                )
            )
        }

        val overall = when {
            findings.any { it.level == MechanicHealthLevel.CRITICAL } -> MechanicHealthLevel.CRITICAL
            findings.any { it.level == MechanicHealthLevel.ATTENTION } -> MechanicHealthLevel.ATTENTION
            else -> MechanicHealthLevel.OPTIMAL
        }

        val penalty = findings.sumOf {
            when (it.level) {
                MechanicHealthLevel.CRITICAL -> 25
                MechanicHealthLevel.ATTENTION -> 10
                MechanicHealthLevel.OPTIMAL -> 0
            }
        }
        val score = (100 - penalty).coerceIn(15, 100)

        val now = System.currentTimeMillis()
        return MechanicHealthReport(
            scannedAtMs = now,
            nextScanAtMs = now + MechanicHealthReport.FIVE_MINUTES_MS,
            level = overall,
            scorePercent = score,
            findings = findings,
            telemetrySummary = buildTelemetryPromptBlock(snapshot, lowLoadMb, score)
        )
    }

    fun buildTelemetryPromptBlock(
        s: AppTelemetrySnapshot,
        lowLoadMb: Int = calculateLowEndLoadMb(s.themeConfig.equalizer),
        score: Int? = null
    ): String {
        val eq = s.themeConfig.equalizer
        val track = s.playerState.currentTrack
        val bands = eq.bandLevelsMb
        return buildString {
            appendLine("=== TELEMETRÍA EN VIVO DE DRIPZ ===")
            score?.let { appendLine("Salud general: $it%") }
            appendLine("Modo cuenta: ${if (s.isCloudBacked) "Nube 50GB" else "Invitado local"}")
            appendLine("Red actual: ${s.networkTransport.name} | Solo offline: ${s.themeConfig.offlineOnlyMode} | WiFi: ${s.themeConfig.allowWifi} | Datos móviles: ${s.themeConfig.allowMobileData}")
            appendLine("Servidor sync: ${s.themeConfig.syncServerHost} (${s.serverHealth.status.label})")
            appendLine("Pistas en biblioteca: ${s.totalTracks} | Pistas dañadas (0 fragmentos): ${s.brokenZeroChunkTracksCount}")
            appendLine("Cola de subida: activas=${s.uploadQueueState.activeCount}, en_cola=${s.uploadQueueState.queuedCount}, pausadas=${s.uploadQueueState.pausedCount}, fallidas=${s.uploadQueueState.failedCount}, listas=${s.uploadQueueState.completedCount}")
            appendLine("Almacenamiento: nube=${s.cloudBytesUsed / (1024 * 1024)} MB, offline=${s.offlineBytesUsed / (1024 * 1024)} MB, cache_temporal=${s.playbackCacheBytes / (1024 * 1024)} MB")
            appendLine("Reproductor: reproduciendo=${s.playerState.isPlaying}, DolbyAtmos3D=${s.playerState.dolbyAtmosEnabled}, codecEC3=${s.playerState.spatialCapabilities.ec3DecoderSupported}, spatializerHW=${s.playerState.hardwareSpatializerActive}, errorActivo=${s.playerState.errorMessage ?: "Ninguno"}")
            if (track != null) {
                appendLine("Pista actual: \"${track.title}\" - ${track.artist} | Formato=${track.audioFormat.label} | ${track.sampleRateHz}Hz | Género=${track.urbanGenre.label}")
            } else {
                appendLine("Pista actual: Ninguna cargada")
            }
            appendLine("Ecualizador: encendido=${eq.enabled}, preset=${eq.preset.label}, bandas_mB=[60Hz:${bands.getOrElse(0) { 0 }}, 230Hz:${bands.getOrElse(1) { 0 }}, 910Hz:${bands.getOrElse(2) { 0 }}, 3.6kHz:${bands.getOrElse(3) { 0 }}, 14kHz:${bands.getOrElse(4) { 0 }}]")
            appendLine("DSP: BassBoost=${eq.bassBoostStrength}/1000, Spatial=${eq.spatialStrength}/1000, Loudness=${eq.loudnessGainMb}/1000 mB, AntiDistorsionHeadroom=${eq.antiDistortionLimiter}, CargaBajosEstimada=${lowLoadMb} mB (techo limpio <= 650 mB)")
        }
    }
}

class DripzAiMechanic {

    private val diagnosticSchema = Schema.obj(
        properties = mapOf(
            "diagnosisSummary" to Schema.string(description = "Resumen claro del diagnóstico del estado de DRIPZ como si fuera un auto."),
            "warningsAndPrevention" to Schema.array(
                items = Schema.string(),
                description = "Lista corta de errores detectados o advertencias preventivas."
            ),
            "recommendedSteps" to Schema.array(
                items = Schema.string(),
                description = "Ajustes recomendados claros en español."
            ),
            "repairActions" to Schema.array(
                items = Schema.enumeration(MechanicRepairAction.entries.map { it.name }),
                description = "Acciones automáticas ejecutables en la app."
            ),
            "eqSuggestion" to Schema.obj(
                properties = mapOf(
                    "band60HzMb" to Schema.integer(description = "Ganancia 60Hz en millibels (-1200 a 1200). Para bajos profundos sin distorsión usar 350 a 550."),
                    "band230HzMb" to Schema.integer(description = "Ganancia 230Hz en millibels (-1200 a 1200). Para cuerpo limpio sin retumbo usar 100 a 300."),
                    "band910HzMb" to Schema.integer(description = "Ganancia 910Hz en millibels (-1200 a 1200). Recortar -150 a -250 limpia el lodo."),
                    "band3600HzMb" to Schema.integer(description = "Ganancia 3.6kHz en millibels (-1200 a 1200)."),
                    "band14kHzMb" to Schema.integer(description = "Ganancia 14kHz en millibels (-1200 a 1200)."),
                    "bassBoostStrength" to Schema.integer(description = "Refuerzo BassBoost de 0 a 1000 (recomendado <= 450 para evitar saturación)."),
                    "spatialStrength" to Schema.integer(description = "Amplitud 3D de 0 a 1000."),
                    "loudnessGainMb" to Schema.integer(description = "Loudness en millibels 0 a 1000 (recomendado <= 200 con bajos altos)."),
                    "antiDistortionLimiter" to Schema.boolean(description = "Siempre true para proteger bajos contra clipping."),
                    "presetLabel" to Schema.string(description = "Nombre corto del perfil de ecualizador sugerido."),
                    "bassExplanation" to Schema.string(description = "Explicación breve de por qué este ajuste da bajos potentes sin distorsión.")
                )
            )
        ),
        optionalProperties = listOf("eqSuggestion")
    )

    private val systemInstructions = """
        Eres el "Mecánico Jefe IA" integrado dentro de la aplicación DRIPZ (reproductor Hi-Fi y bóveda musical cifrada AES-256-GCM con nube de 50 GB, subida paralela por fragmentos, Dolby Atmos EC3/FLAC/WAV/MP3 y ecualizador DSP de 5 bandas).
        Trata la app como un auto de alto rendimiento y tú eres su mecánico experto 100% disponible:
        1. Diagnostica cualquier error (reproducción, subidas, fragmentos en nube, red, caché, Dolby Atmos o ecualizador).
        2. Cuando el usuario pida bajos sin distorsión, diseña curvas limpias respetando el techo de headroom (evita sumar +8dB en 60Hz con BassBoost alto y Loudness alto; recorta ligeramente 910Hz para separar el subgrave de las voces y activa siempre antiDistortionLimiter = true).
        3. Responde siempre en español natural, directo, práctico y conciso.
    """.trimIndent()

    private val diagnosticModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = diagnosticSchema
            },
            systemInstruction = content { text(systemInstructions) }
        )
    }

    private val chatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            systemInstruction = content { text(systemInstructions) }
        )
    }

    suspend fun diagnoseAndTune(
        telemetry: AppTelemetrySnapshot,
        userGoal: String
    ): Result<AiMechanicDiagnosticResult> {
        val telemetryBlock = DripzTelemetryInspector.buildTelemetryPromptBlock(telemetry)
        val prompt = """
            $telemetryBlock
            
            Solicitud del conductor/usuario:
            "$userGoal"
            
            Analiza toda la telemetría anterior, detecta errores o riesgos (especialmente distorsión en bajos tonos, fallos de subida, caché o configuración) y entrega el diagnóstico completo + un eqSuggestion optimizado si aplica al audio o bajos.
        """.trimIndent()

        return try {
            val response = withTimeout(TIMEOUT_MS) {
                diagnosticModel.generateContent(prompt)
            }
            val rawJson = response.text?.takeIf { it.isNotBlank() }
                ?: return Result.failure(IllegalStateException("El Mecánico IA devolvió una respuesta vacía."))

            val json = JSONObject(rawJson)
            val summary = json.optString("diagnosisSummary", "Diagnóstico completado.")
            val warningsArr = json.optJSONArray("warningsAndPrevention")
            val warnings = if (warningsArr != null) {
                (0 until warningsArr.length()).mapNotNull { warningsArr.optString(it).takeIf { s -> s.isNotBlank() } }
            } else emptyList()

            val stepsArr = json.optJSONArray("recommendedSteps")
            val steps = if (stepsArr != null) {
                (0 until stepsArr.length()).mapNotNull { stepsArr.optString(it).takeIf { s -> s.isNotBlank() } }
            } else emptyList()

            val actionsArr = json.optJSONArray("repairActions")
            val actions = if (actionsArr != null) {
                (0 until actionsArr.length()).mapNotNull { idx ->
                    val raw = actionsArr.optString(idx)
                    MechanicRepairAction.entries.firstOrNull { it.name == raw }
                }.distinct()
            } else emptyList()

            val eqJson = json.optJSONObject("eqSuggestion")
            val eqSuggestion = eqJson?.let { eq ->
                AiEqSuggestion(
                    bandLevelsMb = listOf(
                        eq.optInt("band60HzMb", 450).coerceIn(-1200, 1200),
                        eq.optInt("band230HzMb", 200).coerceIn(-1200, 1200),
                        eq.optInt("band910HzMb", -180).coerceIn(-1200, 1200),
                        eq.optInt("band3600HzMb", 180).coerceIn(-1200, 1200),
                        eq.optInt("band14kHzMb", 300).coerceIn(-1200, 1200)
                    ),
                    bassBoostStrength = eq.optInt("bassBoostStrength", 350).coerceIn(0, 1000),
                    spatialStrength = eq.optInt("spatialStrength", 700).coerceIn(0, 1000),
                    loudnessGainMb = eq.optInt("loudnessGainMb", 150).coerceIn(0, 1000),
                    antiDistortionLimiter = eq.optBoolean("antiDistortionLimiter", true),
                    presetLabel = eq.optString("presetLabel", "Ajuste IA Limpio").take(36),
                    bassExplanation = eq.optString("bassExplanation", "")
                )
            }

            Result.success(
                AiMechanicDiagnosticResult(
                    diagnosisSummary = summary,
                    warningsAndPrevention = warnings,
                    recommendedSteps = steps,
                    repairActions = actions,
                    eqSuggestion = eqSuggestion
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI mechanic diagnostic timed out", e)
            Result.failure(IllegalStateException("El análisis del Mecánico IA tardó más de 60 segundos. Intenta de nuevo."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI mechanic diagnostic failed", e)
            Result.failure(IllegalStateException(e.localizedMessage ?: "No se pudo conectar con Gemini AI Logic."))
        }
    }

    fun streamQuestion(
        telemetry: AppTelemetrySnapshot,
        history: List<MechanicChatMessage>,
        question: String
    ): Flow<String> = flow {
        val telemetryBlock = DripzTelemetryInspector.buildTelemetryPromptBlock(telemetry)
        val recentHistory = history.takeLast(6).joinToString("\n") { msg ->
            val role = if (msg.isUser) "Usuario" else "Mecánico IA"
            "$role: ${msg.text}"
        }
        val prompt = buildString {
            appendLine(telemetryBlock)
            if (recentHistory.isNotBlank()) {
                appendLine("Historial reciente:")
                appendLine(recentHistory)
                appendLine()
            }
            appendLine("Consulta del usuario sobre DRIPZ: $question")
            appendLine("Responde como el Mecánico Jefe de DRIPZ con recomendaciones prácticas, pasos claros dentro de la app y consejos de prevención.")
        }

        val accumulated = StringBuilder()
        withTimeout(TIMEOUT_MS) {
            chatModel.generateContentStream(prompt).collect { chunk ->
                val part = chunk.text.orEmpty()
                if (part.isNotEmpty()) {
                    accumulated.append(part)
                    emit(accumulated.toString())
                }
            }
        }
        if (accumulated.isBlank()) {
            throw IllegalStateException("La IA no devolvió texto.")
        }
    }.catch { err ->
        if (err is CancellationException && err !is TimeoutCancellationException) {
            throw err
        }
        Log.e(TAG, "AI mechanic stream failed", err)
        val mapped = if (err is TimeoutCancellationException) {
            IllegalStateException("La consulta superó el tiempo límite de 60 segundos.")
        } else {
            err
        }
        throw mapped
    }

    private companion object {
        const val TAG = "DripzAiMechanic"
        const val MODEL_NAME = "gemini-3.8-flash"
        const val TIMEOUT_MS = 60_000L
    }
}
