package com.example.data.model

import androidx.annotation.Keep
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.DarkPalettePreset
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AudioFormat(
    val label: String,
    val isLossless: Boolean,
    val defaultMimeType: String,
    val fileExtension: String,
    val isSpatial: Boolean = false
) {
    EC3("EC3", true, "audio/eac3", "ec3", isSpatial = true),
    FLAC("FLAC", true, "audio/flac", "flac"),
    WAV("WAV", true, "audio/wav", "wav"),
    MP4("MP4", false, "audio/mp4", "mp4"),
    MP3("MP3", false, "audio/mpeg", "mp3"),
    ALAC("ALAC", true, "audio/mp4", "m4a"),
    AIFF("AIFF", true, "audio/aiff", "aiff"),
    OPUS("OPUS", false, "audio/opus", "opus"),
    AAC("AAC", false, "audio/aac", "aac"),
    OGG("OGG", false, "audio/ogg", "ogg"),
    M4A("M4A", false, "audio/mp4", "m4a");

    companion object {
        fun fromRaw(raw: String?): AudioFormat =
            entries.firstOrNull { it.name == raw?.uppercase() } ?: MP3

        fun detect(fileName: String?, mimeType: String?): AudioFormat {
            val ext = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
            val mime = mimeType?.lowercase().orEmpty()
            return when {
                ext == "ec3" || ext == "eac3" || mime.contains("eac3") || mime.contains("ec-3") || mime.contains("ec3") -> EC3
                ext == "flac" || mime.contains("flac") -> FLAC
                ext == "wav" || ext == "wave" || mime.contains("wav") -> WAV
                ext == "mp4" || mime == "audio/mp4" || mime == "video/mp4" -> MP4
                ext == "alac" || mime.contains("alac") -> ALAC
                ext == "aiff" || ext == "aif" || mime.contains("aiff") -> AIFF
                ext == "opus" || mime.contains("opus") -> OPUS
                ext == "aac" || mime.contains("aac") -> AAC
                ext == "ogg" || ext == "oga" || mime.contains("ogg") -> OGG
                ext == "m4a" || mime.contains("m4a") -> M4A
                else -> MP3
            }
        }
    }
}

enum class FolderColorToken(val label: String) {
    CYAN("Cian"),
    LIME("Lima"),
    AMBER("Ámbar"),
    CRIMSON("Carmesí"),
    VIOLET("Violeta"),
    SLATE("Pizarra");

    companion object {
        fun fromRaw(raw: String?): FolderColorToken =
            entries.firstOrNull { it.name == raw } ?: CYAN
    }
}

enum class FolderIconKey(val label: String) {
    FOLDER("Carpeta"),
    VINYL("Vinilo"),
    STUDIO("Estudio"),
    FLAC("Hi-Fi"),
    FAVORITE("Favoritos"),
    LIVE("En vivo");

    companion object {
        fun fromRaw(raw: String?): FolderIconKey =
            entries.firstOrNull { it.name == raw } ?: FOLDER
    }
}

enum class DevicePlatform(val label: String) {
    ANDROID("Android"),
    IOS("iOS"),
    DESKTOP("Escritorio");

    companion object {
        fun fromRaw(raw: String?): DevicePlatform =
            entries.firstOrNull { it.name == raw } ?: ANDROID
    }
}

enum class SyncStatus(val label: String) {
    SYNCED("Sincronizado"),
    SYNCING("Sincronizando"),
    OFFLINE("Sin conexión");

    companion object {
        fun fromRaw(raw: String?): SyncStatus =
            entries.firstOrNull { it.name == raw } ?: SYNCED
    }
}

data class UrbanGenre(val label: String) {
    val name: String get() = label

    companion object {
        val DEFAULT = UrbanGenre("General")

        val PRESETS: List<UrbanGenre> = listOf(
            UrbanGenre("Trap"),
            UrbanGenre("Rap"),
            UrbanGenre("Hip-Hop"),
            UrbanGenre("Drill"),
            UrbanGenre("R&B"),
            UrbanGenre("Reggaetón"),
            UrbanGenre("Corridos"),
            UrbanGenre("Phonk"),
            UrbanGenre("Afrobeat"),
            UrbanGenre("Pop"),
            UrbanGenre("Rock"),
            UrbanGenre("Electrónica"),
            UrbanGenre("Lo-Fi"),
            UrbanGenre("Jazz"),
            UrbanGenre("Regional"),
            UrbanGenre("General")
        )

        fun fromRaw(raw: String?): UrbanGenre {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return DEFAULT
            return when (trimmed.uppercase()) {
                "RAP" -> UrbanGenre("Rap")
                "HIP_HOP", "HIP-HOP", "HIP HOP" -> UrbanGenre("Hip-Hop")
                "DRILL" -> UrbanGenre("Drill")
                "RNB", "R&B" -> UrbanGenre("R&B")
                "TRAP" -> UrbanGenre("Trap")
                else -> UrbanGenre(trimmed.take(48))
            }
        }
    }
}

object GenreMetadataParser {
    private val ID3_GENRES = mapOf(
        0 to "Blues",
        1 to "Classic Rock",
        2 to "Country",
        3 to "Dance",
        4 to "Disco",
        5 to "Funk",
        6 to "Grunge",
        7 to "Hip-Hop",
        8 to "Jazz",
        9 to "Metal",
        10 to "New Age",
        11 to "Oldies",
        12 to "Otro",
        13 to "Pop",
        14 to "R&B",
        15 to "Rap",
        16 to "Reggae",
        17 to "Rock",
        18 to "Techno",
        19 to "Industrial",
        20 to "Alternativo",
        21 to "Ska",
        22 to "Death Metal",
        24 to "Soundtrack",
        26 to "Ambient",
        27 to "Trip-Hop",
        31 to "Trance",
        32 to "Clásica",
        33 to "Instrumental",
        35 to "House",
        40 to "Alternativo",
        42 to "Soul",
        43 to "Punk",
        46 to "Gospel",
        52 to "Electrónica",
        62 to "Pop/Funk",
        80 to "Folk",
        86 to "Latino",
        126 to "Synthpop",
        127 to "Dubstep",
        131 to "Indie",
        141 to "Trap"
    )

    fun resolve(rawGenre: String?, fallback: UrbanGenre): UrbanGenre {
        val cleaned = rawGenre?.trim().orEmpty()
        if (cleaned.isEmpty() ||
            cleaned.equals("unknown", ignoreCase = true) ||
            cleaned.equals("other", ignoreCase = true) ||
            cleaned.equals("genre", ignoreCase = true)
        ) {
            return fallback
        }
        val id3Code = Regex("""^\(?(\d+)\)?$""").matchEntire(cleaned)?.groupValues?.get(1)?.toIntOrNull()
        if (id3Code != null) {
            return ID3_GENRES[id3Code]?.let { UrbanGenre(it) } ?: fallback
        }
        val stripped = cleaned.replace(Regex("""^\(\d+\)\s*"""), "").trim()
        return if (stripped.isNotEmpty()) UrbanGenre.fromRaw(stripped) else fallback
    }
}

data class LyricLine(
    val timeMs: Long?,
    val text: String
)

object LrcParser {
    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun hasSyncedTimestamps(rawLyrics: String?): Boolean {
        if (rawLyrics.isNullOrBlank()) return false
        return TIMESTAMP_REGEX.containsMatchIn(rawLyrics)
    }

    fun parse(rawLyrics: String?): List<LyricLine> {
        if (rawLyrics.isNullOrBlank()) return emptyList()
        val timedLines = mutableListOf<LyricLine>()
        val untimedLines = mutableListOf<LyricLine>()

        rawLyrics.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@forEach
            val matches = TIMESTAMP_REGEX.findAll(trimmed).toList()
            if (matches.isNotEmpty()) {
                val lyricBody = trimmed.replace(TIMESTAMP_REGEX, "").trim()
                if (lyricBody.isNotEmpty()) {
                    matches.forEach { m ->
                        val mins = m.groupValues[1].toLongOrNull() ?: 0L
                        val secs = m.groupValues[2].toLongOrNull() ?: 0L
                        val fracRaw = m.groupValues[3]
                        val millis = when (fracRaw.length) {
                            0 -> 0L
                            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                            else -> (fracRaw.take(3).toLongOrNull() ?: 0L)
                        }
                        val totalMs = (mins * 60_000L) + (secs * 1000L) + millis
                        timedLines.add(LyricLine(timeMs = totalMs, text = lyricBody))
                    }
                }
            } else {
                // Skip LRC metadata tags like [ar:...], [ti:...], [al:...], [by:...]
                if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) {
                    untimedLines.add(LyricLine(timeMs = null, text = trimmed))
                }
            }
        }

        return if (timedLines.isNotEmpty()) {
            timedLines.sortedBy { it.timeMs ?: 0L }
        } else {
            untimedLines
        }
    }
}

@Keep
@IgnoreExtraProperties
data class VaultProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String = "",
    val recoveryEmail: String = "",
    val vaultSaltB64: String = "",
    val vaultVerifierB64: String = "",
    val kdfIterations: Long = 120_000L,
    val encryptionAlgo: String = "AES-256-GCM",
    val totalBytesUsed: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VaultFolder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val cipherNameB64: String = "",
    val colorToken: String = FolderColorToken.CYAN.name,
    val iconKey: String = FolderIconKey.FOLDER.name,
    val parentFolderId: String = "",
    val trackCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AudioTrack(
    @DocumentId val id: String = "",
    val userId: String = "",
    val folderId: String = "",
    val cipherTitleB64: String = "",
    val cipherArtistB64: String = "",
    val cipherCoverB64: String = "",
    val cipherLyricsB64: String = "",
    val hasSyncedLyrics: Boolean = false,
    val urbanGenre: String = UrbanGenre.DEFAULT.label,
    val wrappedDekB64: String = "",
    val audioFormat: String = AudioFormat.MP3.name,
    val mimeType: String = "audio/mpeg",
    val sampleRateHz: Long = 44100L,
    val bitDepth: Long = 16L,
    val bitrateKbps: Long = 320L,
    val durationMs: Long = 0L,
    val originalSizeBytes: Long = 0L,
    val chunkCount: Long = 0L,
    val sha256Hex: String = "",
    val favorite: Boolean = false,
    val cloudSynced: Boolean = false,
    val spatialAudio: Boolean = false,
    val uploadedFromDeviceId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EncryptedChunk(
    @DocumentId val id: String = "",
    val userId: String = "",
    val chunkIndex: Long = 0L,
    val cipherB64: String = "",
    val ivB64: String = "",
    val plainByteLength: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EncryptedPlaylist(
    @DocumentId val id: String = "",
    val userId: String = "",
    val cipherNameB64: String = "",
    val trackIds: List<String> = emptyList(),
    val dolbyAtmosEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SyncedDevice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val platform: String = DevicePlatform.ANDROID.name,
    val appVersion: String = "1.0.0",
    val keyFingerprint: String = "",
    val offlineTracksCount: Long = 0L,
    val syncStatus: String = SyncStatus.SYNCED.name,
    @ServerTimestamp val lastSyncAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class DecryptedFolder(
    val id: String,
    val name: String,
    val colorToken: FolderColorToken,
    val iconKey: FolderIconKey,
    val parentFolderId: String,
    val trackCount: Long,
    val createdAt: Timestamp?
)

data class DecryptedTrack(
    val id: String,
    val folderId: String,
    val title: String,
    val artist: String,
    val coverBytes: ByteArray?,
    val lyricsText: String = "",
    val hasSyncedLyrics: Boolean = false,
    val urbanGenre: UrbanGenre = UrbanGenre.DEFAULT,
    val wrappedDekB64: String,
    val audioFormat: AudioFormat,
    val mimeType: String,
    val sampleRateHz: Long,
    val bitDepth: Long,
    val bitrateKbps: Long,
    val durationMs: Long,
    val originalSizeBytes: Long,
    val chunkCount: Long,
    val sha256Hex: String,
    val favorite: Boolean,
    val cloudSynced: Boolean,
    val cachedOffline: Boolean,
    val spatialAudio: Boolean,
    val uploadedFromDeviceId: String,
    val createdAt: Timestamp?
) {
    val qualityBadge: String
        get() = when {
            audioFormat == AudioFormat.EC3 || spatialAudio -> {
                val khz = if (sampleRateHz > 0) "${sampleRateHz / 1000.0}kHz".replace(".0", "") else "48kHz"
                "${audioFormat.label} · Atmos 3D · $khz"
            }
            audioFormat.isLossless -> {
                val khz = if (sampleRateHz > 0) "${sampleRateHz / 1000.0}kHz".replace(".0", "") else "Hi-Fi"
                val bits = if (bitDepth > 0) "${bitDepth}bit" else "Lossless"
                "${audioFormat.label} · $bits/$khz"
            }
            else -> {
                val kbps = if (bitrateKbps > 0) "${bitrateKbps}kbps" else "HQ"
                "${audioFormat.label} · $kbps"
            }
        }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DecryptedTrack) return false
        return id == other.id &&
            folderId == other.folderId &&
            title == other.title &&
            artist == other.artist &&
            coverBytes.contentEquals(other.coverBytes) &&
            lyricsText == other.lyricsText &&
            hasSyncedLyrics == other.hasSyncedLyrics &&
            urbanGenre == other.urbanGenre &&
            wrappedDekB64 == other.wrappedDekB64 &&
            audioFormat == other.audioFormat &&
            favorite == other.favorite &&
            cloudSynced == other.cloudSynced &&
            cachedOffline == other.cachedOffline &&
            spatialAudio == other.spatialAudio
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + folderId.hashCode()
        result = 31 * result + title.hashCode()
        result = 31 * result + artist.hashCode()
        result = 31 * result + (coverBytes?.contentHashCode() ?: 0)
        result = 31 * result + lyricsText.hashCode()
        result = 31 * result + hasSyncedLyrics.hashCode()
        result = 31 * result + urbanGenre.hashCode()
        result = 31 * result + favorite.hashCode()
        result = 31 * result + cachedOffline.hashCode()
        result = 31 * result + spatialAudio.hashCode()
        return result
    }
}

data class DecryptedPlaylist(
    val id: String,
    val name: String,
    val trackIds: List<String>,
    val dolbyAtmosEnabled: Boolean,
    val createdAt: Timestamp?
)

const val CLOUD_STORAGE_QUOTA_BYTES: Long = 50L * 1024L * 1024L * 1024L // 50 GB
const val DEFAULT_SYNC_SERVER_HOST: String = "dda.omnidevicelab.google"

enum class ServerCheckStatus(val label: String) {
    IDLE("Listo"),
    CHECKING("Verificando..."),
    ONLINE("En línea"),
    UNREACHABLE("Sin respuesta"),
    OFFLINE_BLOCKED("Bloqueado por modo offline")
}

data class ServerHealthResult(
    val host: String,
    val status: ServerCheckStatus,
    val latencyMs: Long? = null,
    val httpCode: Int? = null,
    val message: String = ""
)

enum class EqualizerPreset(
    val label: String,
    val defaultBandsMb: List<Int>
) {
    CLEAN_DEEP_BASS("Bajos Limpios Pro", listOf(450, 220, -180, 180, 320)),
    TRAP_808("Trap 808", listOf(750, 450, -150, 300, 500)),
    DRILL_UK("Drill", listOf(850, 500, 100, 450, 350)),
    HIP_HOP("Hip-Hop Boom Bap", listOf(600, 350, 50, 200, 400)),
    RNB_VELVET("R&B Nocturno", listOf(400, 250, 300, 150, 350)),
    RAP_VOCAL("Rap Vocal", listOf(-100, 200, 550, 600, 250)),
    BASS_EXTREME("Sub-Bass 808", listOf(1000, 650, -200, 100, 200)),
    STUDIO_FLAT("Plano / Studio", listOf(0, 0, 0, 0, 0)),
    CUSTOM("Personalizado", listOf(0, 0, 0, 0, 0));

    companion object {
        fun fromRaw(raw: String?): EqualizerPreset =
            entries.firstOrNull { it.name == raw } ?: CLEAN_DEEP_BASS
    }
}

data class EqualizerConfig(
    val enabled: Boolean = true,
    val preset: EqualizerPreset = EqualizerPreset.CLEAN_DEEP_BASS,
    val bandLevelsMb: List<Int> = EqualizerPreset.CLEAN_DEEP_BASS.defaultBandsMb,
    val bassBoostStrength: Int = 350,
    val spatialStrength: Int = 750,
    val loudnessGainMb: Int = 150,
    val antiDistortionLimiter: Boolean = true
)

data class ThemeConfig(
    val palette: DarkPalettePreset = DarkPalettePreset.OBSIDIAN_OLED,
    val accent: AccentPreset = AccentPreset.ELECTRIC_CYAN,
    val showWaveform: Boolean = true,
    val compactMode: Boolean = false,
    val keepVaultUnlockedOnDevice: Boolean = true,
    val offlineOnlyMode: Boolean = false,
    val allowWifi: Boolean = true,
    val allowMobileData: Boolean = true,
    val syncServerHost: String = DEFAULT_SYNC_SERVER_HOST,
    val syncServerEnabled: Boolean = true,
    val configuredServers: List<String> = listOf(DEFAULT_SYNC_SERVER_HOST),
    val equalizer: EqualizerConfig = EqualizerConfig(),
    val mechanicAutoCheckEnabled: Boolean = true
)
