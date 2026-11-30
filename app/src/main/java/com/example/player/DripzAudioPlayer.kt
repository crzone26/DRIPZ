package com.example.player

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat as PlatformAudioFormat
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioManager
import android.media.MediaCodecList
import android.media.Spatializer
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import com.example.data.model.AudioFormat
import com.example.data.model.DecryptedPlaylist
import com.example.data.model.DecryptedTrack
import com.example.data.model.EqualizerConfig
import com.example.data.model.UrbanGenre
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream

data class SpatialDeviceCapabilities(
    val ec3DecoderSupported: Boolean = false,
    val atmosJocSupported: Boolean = false,
    val hardwareSpatializerAvailable: Boolean = false,
    val hardwareSpatializerEnabled: Boolean = false,
    val canSpatializeEc3: Boolean = false,
    val outputSupportsEc3Direct: Boolean = false
) {
    val isDolbyAtmosDeviceCompatible: Boolean
        get() = ec3DecoderSupported || atmosJocSupported || canSpatializeEc3 || hardwareSpatializerEnabled
}

data class PlayerUiState(
    val currentTrack: DecryptedTrack? = null,
    val activePlaylistName: String? = null,
    val queue: List<DecryptedTrack> = emptyList(),
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val repeatOne: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val dolbyAtmosEnabled: Boolean = true,
    val hardwareSpatializerActive: Boolean = false,
    val spatialCapabilities: SpatialDeviceCapabilities = SpatialDeviceCapabilities(),
    val activeAudioMimeType: String? = null,
    val activeChannelCount: Int = 2,
    val isPlayingSpatialStream: Boolean = false,
    val equalizerConfig: EqualizerConfig = EqualizerConfig(),
    val mediaVolumeFraction: Float = 0.7f,
    val errorMessage: String? = null
)

@OptIn(UnstableApi::class)
class DripzAudioPlayer(
    context: Context,
    private val onNeedPrepareTrack: suspend (DecryptedTrack) -> File?
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var progressJob: Job? = null
    private var virtualizer: Virtualizer? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val trackSelector = DefaultTrackSelector(appContext)

    private val extractorsFactory = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)

    private val mediaSourceFactory = DefaultMediaSourceFactory(appContext, extractorsFactory)

    private val renderersFactory = DefaultRenderersFactory(appContext).apply {
        setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
        setEnableDecoderFallback(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            forceEnableMediaCodecAsynchronousQueueing()
        }
    }

    private val exoPlayer: ExoPlayer = ExoPlayer.Builder(appContext, renderersFactory)
        .setMediaSourceFactory(mediaSourceFactory)
        .setTrackSelector(trackSelector)
        .setAudioAttributes(buildAudioAttributes(dolbyAtmos = true), true)
        .setHandleAudioBecomingNoisy(true)
        .build()

    private var spatializerStateListener: Any? = null

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshSpatialCapabilities()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshSpatialCapabilities()
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            attachAudioEffects(audioSessionId)
        }

        override fun onTracksChanged(tracks: Tracks) {
            inspectSelectedAudioTrack(tracks)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) startProgressPolling() else stopProgressPolling()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            val dur = exoPlayer.duration.takeIf { it > 0L } ?: _state.value.currentTrack?.durationMs ?: 0L
            _state.update { it.copy(isBuffering = buffering, durationMs = dur) }
            if (playbackState == Player.STATE_ENDED) {
                if (_state.value.repeatOne) {
                    exoPlayer.seekTo(0L)
                    exoPlayer.play()
                } else {
                    playNext()
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val currentFormat = _state.value.currentTrack?.audioFormat
            val isDecoderErr = error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED

            val message = if (isDecoderErr && currentFormat == AudioFormat.EC3) {
                "Este dispositivo no cuenta con decodificador EC3 / Dolby Atmos nativo para esta pista."
            } else {
                "Error de reproducción (${error.errorCodeName})"
            }
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = message
                )
            }
        }
    }

    init {
        exoPlayer.addListener(playerListener)
        applyTrackSelectionForAtmos(enabled = true)
        refreshSpatialCapabilities()
        registerPlatformAudioListeners()
        attachAudioEffects(exoPlayer.audioSessionId)
        refreshMediaVolume()
    }

    private fun registerPlatformAudioListeners() {
        try {
            audioManager?.registerAudioDeviceCallback(audioDeviceCallback, null)
        } catch (_: Exception) {
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                val spatializer = audioManager?.spatializer
                if (spatializer != null) {
                    val listener = object : Spatializer.OnSpatializerStateChangedListener {
                        override fun onSpatializerEnabledChanged(spat: Spatializer, enabled: Boolean) {
                            refreshSpatialCapabilities()
                        }

                        override fun onSpatializerAvailableChanged(spat: Spatializer, available: Boolean) {
                            refreshSpatialCapabilities()
                        }
                    }
                    spatializer.addOnSpatializerStateChangedListener(appContext.mainExecutor, listener)
                    spatializerStateListener = listener
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun buildAudioAttributes(dolbyAtmos: Boolean): AudioAttributes {
        val spatialBehavior = if (dolbyAtmos) {
            C.SPATIALIZATION_BEHAVIOR_AUTO
        } else {
            C.SPATIALIZATION_BEHAVIOR_NEVER
        }
        return AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setSpatializationBehavior(spatialBehavior)
            .build()
    }

    private fun applyTrackSelectionForAtmos(enabled: Boolean) {
        val builder = trackSelector.buildUponParameters()
        if (enabled) {
            builder
                .setPreferredAudioMimeTypes(
                    MimeTypes.AUDIO_E_AC3_JOC,
                    MimeTypes.AUDIO_E_AC3,
                    MimeTypes.AUDIO_AC3,
                    MimeTypes.AUDIO_FLAC,
                    MimeTypes.AUDIO_ALAC
                )
                .setMaxAudioChannelCount(Int.MAX_VALUE)
                .setConstrainAudioChannelCountToDeviceCapabilities(false)
        } else {
            builder
                .setPreferredAudioMimeTypes()
                .setMaxAudioChannelCount(2)
                .setConstrainAudioChannelCountToDeviceCapabilities(true)
        }
        trackSelector.setParameters(builder)
    }

    private fun refreshSpatialCapabilities() {
        val (hasEc3Codec, hasEc3JocCodec) = detectEc3Decoders()
        val outputEc3 = detectOutputSupportsEc3()

        var spatAvailable = false
        var spatEnabled = false
        var canSpatializeEc3 = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                val spatializer = audioManager?.spatializer
                if (spatializer != null &&
                    spatializer.immersiveAudioLevel != Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_NONE
                ) {
                    spatAvailable = spatializer.isAvailable
                    spatEnabled = spatializer.isEnabled

                    val platformAttrs = PlatformAudioAttributes.Builder()
                        .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
                        .setContentType(PlatformAudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()

                    val jocFormat = PlatformAudioFormat.Builder()
                        .setEncoding(PlatformAudioFormat.ENCODING_E_AC3_JOC)
                        .setChannelMask(PlatformAudioFormat.CHANNEL_OUT_5POINT1)
                        .build()

                    val pcm51Format = PlatformAudioFormat.Builder()
                        .setEncoding(PlatformAudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(PlatformAudioFormat.CHANNEL_OUT_5POINT1)
                        .build()

                    canSpatializeEc3 = try {
                        spatializer.canBeSpatialized(platformAttrs, jocFormat)
                    } catch (_: Exception) {
                        false
                    } || try {
                        spatializer.canBeSpatialized(platformAttrs, pcm51Format)
                    } catch (_: Exception) {
                        false
                    }
                }
            } catch (_: Exception) {
            }
        }

        val caps = SpatialDeviceCapabilities(
            ec3DecoderSupported = hasEc3Codec,
            atmosJocSupported = hasEc3JocCodec || canSpatializeEc3,
            hardwareSpatializerAvailable = spatAvailable,
            hardwareSpatializerEnabled = spatEnabled,
            canSpatializeEc3 = canSpatializeEc3,
            outputSupportsEc3Direct = outputEc3
        )

        _state.update {
            it.copy(
                hardwareSpatializerActive = spatAvailable && spatEnabled,
                spatialCapabilities = caps
            )
        }
    }

    private fun detectEc3Decoders(): Pair<Boolean, Boolean> {
        var hasEc3 = false
        var hasEc3Joc = false
        try {
            val codecInfos = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos
            for (info in codecInfos) {
                if (info.isEncoder) continue
                for (type in info.supportedTypes) {
                    when {
                        type.equals(MimeTypes.AUDIO_E_AC3_JOC, ignoreCase = true) -> {
                            hasEc3Joc = true
                            hasEc3 = true
                        }
                        type.equals(MimeTypes.AUDIO_E_AC3, ignoreCase = true) -> {
                            hasEc3 = true
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
        return hasEc3 to hasEc3Joc
    }

    private fun detectOutputSupportsEc3(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return try {
            val outputs = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
            outputs.any { device ->
                val encodings = device.encodings
                encodings.any { enc ->
                    enc == PlatformAudioFormat.ENCODING_E_AC3 ||
                        enc == PlatformAudioFormat.ENCODING_E_AC3_JOC
                }
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun inspectSelectedAudioTrack(tracks: Tracks) {
        var selectedMime: String? = null
        var selectedChannels = 2
        for (group in tracks.groups) {
            if (group.type == C.TRACK_TYPE_AUDIO && group.isSelected) {
                for (i in 0 until group.length) {
                    if (group.isTrackSelected(i)) {
                        val fmt = group.getTrackFormat(i)
                        selectedMime = fmt.sampleMimeType ?: fmt.containerMimeType
                        if (fmt.channelCount > 0) {
                            selectedChannels = fmt.channelCount
                        }
                        break
                    }
                }
            }
        }
        val currentTrack = _state.value.currentTrack
        val isSpatial = selectedMime.equals(MimeTypes.AUDIO_E_AC3_JOC, ignoreCase = true) ||
            selectedMime.equals(MimeTypes.AUDIO_E_AC3, ignoreCase = true) ||
            selectedMime.equals(MimeTypes.AUDIO_AC3, ignoreCase = true) ||
            selectedChannels > 2 ||
            currentTrack?.audioFormat == AudioFormat.EC3 ||
            currentTrack?.spatialAudio == true

        _state.update {
            it.copy(
                activeAudioMimeType = selectedMime,
                activeChannelCount = selectedChannels,
                isPlayingSpatialStream = isSpatial
            )
        }
    }

    private fun attachAudioEffects(audioSessionId: Int) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId == 0) return
        releaseAudioEffects()

        try {
            virtualizer = Virtualizer(0, audioSessionId)
        } catch (_: Exception) {
            virtualizer = null
        }

        try {
            equalizer = Equalizer(0, audioSessionId)
        } catch (_: Exception) {
            equalizer = null
        }

        try {
            bassBoost = BassBoost(0, audioSessionId)
        } catch (_: Exception) {
            bassBoost = null
        }

        try {
            loudnessEnhancer = LoudnessEnhancer(audioSessionId)
        } catch (_: Exception) {
            loudnessEnhancer = null
        }

        applyAudioEffectsParams()
    }

    private fun applyAudioEffectsParams() {
        val st = _state.value
        val eqConfig = st.equalizerConfig

        try {
            virtualizer?.let { v ->
                // Avoid double-virtualizing if platform Spatializer is actively spatializing hardware stream
                val useVirtualizer = if (st.hardwareSpatializerActive && st.isPlayingSpatialStream) {
                    false
                } else {
                    st.dolbyAtmosEnabled || (eqConfig.enabled && eqConfig.spatialStrength > 0)
                }
                if (v.strengthSupported) {
                    val strength = if (st.dolbyAtmosEnabled) {
                        eqConfig.spatialStrength.coerceIn(300, 1000)
                    } else if (eqConfig.enabled) {
                        eqConfig.spatialStrength.coerceIn(0, 1000)
                    } else 0
                    v.setStrength(strength.toShort())
                }
                v.enabled = useVirtualizer
            }
        } catch (_: Exception) {
        }

        val low60Mb = eqConfig.bandLevelsMb.getOrElse(0) { 0 }
        val low230Mb = eqConfig.bandLevelsMb.getOrElse(1) { 0 }
        val peakLowMb = maxOf(low60Mb, low230Mb)
        val estimatedBassBoostMb = (eqConfig.bassBoostStrength * 0.65f).toInt()
        val combinedLowLoadMb = peakLowMb + estimatedBassBoostMb + eqConfig.loudnessGainMb
        val safeHeadroomCeilingMb = 650

        val headroomTrimMb = if (eqConfig.antiDistortionLimiter && combinedLowLoadMb > safeHeadroomCeilingMb) {
            ((combinedLowLoadMb - safeHeadroomCeilingMb) * 0.72f).toInt().coerceIn(0, 900)
        } else {
            0
        }
        val effectiveBassBoost = if (eqConfig.antiDistortionLimiter) {
            eqConfig.bassBoostStrength.coerceIn(0, 620)
        } else {
            eqConfig.bassBoostStrength.coerceIn(0, 1000)
        }
        val effectiveLoudnessMb = if (eqConfig.antiDistortionLimiter) {
            val bassPenalty = (combinedLowLoadMb - safeHeadroomCeilingMb).coerceAtLeast(0)
            (eqConfig.loudnessGainMb - bassPenalty).coerceIn(0, 350)
        } else {
            eqConfig.loudnessGainMb.coerceIn(0, 1000)
        }

        try {
            equalizer?.let { eq ->
                eq.enabled = eqConfig.enabled
                val bandCount = eq.numberOfBands.toInt().coerceAtMost(5)
                val range = eq.bandLevelRange
                val minLevel = range[0].toInt()
                val maxLevel = range[1].toInt()
                for (band in 0 until bandCount) {
                    val requested = eqConfig.bandLevelsMb.getOrElse(band) { 0 } - headroomTrimMb
                    eq.setBandLevel(band.toShort(), requested.coerceIn(minLevel, maxLevel).toShort())
                }
            }
        } catch (_: Exception) {
        }

        try {
            bassBoost?.let { bb ->
                bb.enabled = eqConfig.enabled && effectiveBassBoost > 0
                if (bb.strengthSupported) {
                    bb.setStrength(effectiveBassBoost.toShort())
                }
            }
        } catch (_: Exception) {
        }

        try {
            loudnessEnhancer?.let { le ->
                le.enabled = eqConfig.enabled && effectiveLoudnessMb > 0
                le.setTargetGain(effectiveLoudnessMb)
            }
        } catch (_: Exception) {
        }
    }

    fun applyEqualizerConfig(config: EqualizerConfig) {
        _state.update { it.copy(equalizerConfig = config) }
        applyAudioEffectsParams()
    }

    fun setDolbyAtmosEnabled(enabled: Boolean) {
        _state.update { it.copy(dolbyAtmosEnabled = enabled) }
        exoPlayer.setAudioAttributes(buildAudioAttributes(enabled), true)
        applyTrackSelectionForAtmos(enabled)
        refreshSpatialCapabilities()
        applyAudioEffectsParams()
    }

    fun toggleDolbyAtmos() {
        setDolbyAtmosEnabled(!_state.value.dolbyAtmosEnabled)
    }

    private fun resolveContainerAwareMimeType(file: File, track: DecryptedTrack): String {
        val header = ByteArray(12)
        val readCount = try {
            FileInputStream(file).use { it.read(header) }
        } catch (_: Exception) {
            0
        }
        if (readCount >= 8) {
            val isMp4Box = header[4] == 'f'.code.toByte() &&
                header[5] == 't'.code.toByte() &&
                header[6] == 'y'.code.toByte() &&
                header[7] == 'p'.code.toByte()
            if (isMp4Box) {
                return MimeTypes.AUDIO_MP4
            }
            val isRawAc3OrEc3 = header[0] == 0x0B.toByte() && header[1] == 0x77.toByte()
            if (isRawAc3OrEc3) {
                return MimeTypes.AUDIO_E_AC3
            }
        }
        return track.mimeType.ifBlank { track.audioFormat.defaultMimeType }
    }

    fun playTrack(
        track: DecryptedTrack,
        queue: List<DecryptedTrack>,
        playlistName: String? = null
    ) {
        scope.launch {
            _state.update {
                it.copy(
                    currentTrack = track,
                    activePlaylistName = playlistName,
                    queue = queue.ifEmpty { listOf(track) },
                    isBuffering = true,
                    errorMessage = null,
                    positionMs = 0L,
                    durationMs = track.durationMs,
                    activeAudioMimeType = null,
                    activeChannelCount = 2,
                    isPlayingSpatialStream = track.audioFormat == AudioFormat.EC3 || track.spatialAudio
                )
            }
            val file = try {
                onNeedPrepareTrack(track)
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isBuffering = false,
                        errorMessage = e.localizedMessage ?: "No se pudo descifrar el audio"
                    )
                }
                return@launch
            }

            if (file == null || !file.exists()) {
                _state.update {
                    it.copy(
                        isBuffering = false,
                        errorMessage = "Descarga la pista para reproducirla sin conexión"
                    )
                }
                return@launch
            }

            val resolvedMime = resolveContainerAwareMimeType(file, track)
            val mediaItem = MediaItem.Builder()
                .setUri(Uri.fromFile(file))
                .setMimeType(resolvedMime)
                .build()
            exoPlayer.setMediaItem(mediaItem)
            exoPlayer.prepare()
            exoPlayer.play()
        }
    }

    fun playPlaylist(playlist: DecryptedPlaylist, allTracks: List<DecryptedTrack>) {
        val byId = allTracks.associateBy { it.id }
        val resolvedQueue = playlist.trackIds.mapNotNull { byId[it] }
        if (resolvedQueue.isEmpty()) {
            _state.update {
                it.copy(errorMessage = "Esta playlist aún no tiene pistas disponibles")
            }
            return
        }
        setDolbyAtmosEnabled(playlist.dolbyAtmosEnabled)
        playTrack(
            track = resolvedQueue.first(),
            queue = resolvedQueue,
            playlistName = playlist.name
        )
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            if (exoPlayer.playbackState == Player.STATE_IDLE && _state.value.currentTrack != null) {
                _state.value.currentTrack?.let {
                    playTrack(it, _state.value.queue, _state.value.activePlaylistName)
                }
            } else {
                exoPlayer.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        exoPlayer.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun playNext() {
        val current = _state.value.currentTrack ?: return
        val queue = _state.value.queue
        if (queue.isEmpty()) return
        val nextTrack = if (_state.value.shuffleEnabled && queue.size > 1) {
            queue.filter { it.id != current.id }.randomOrNull() ?: current
        } else {
            val idx = queue.indexOfFirst { it.id == current.id }
            val nextIdx = if (idx < 0 || idx + 1 >= queue.size) 0 else idx + 1
            queue[nextIdx]
        }
        playTrack(nextTrack, queue, _state.value.activePlaylistName)
    }

    fun playPrevious() {
        if (exoPlayer.currentPosition > 3500L) {
            seekTo(0L)
            return
        }
        val current = _state.value.currentTrack ?: return
        val queue = _state.value.queue
        if (queue.isEmpty()) return
        val idx = queue.indexOfFirst { it.id == current.id }
        val prevIdx = if (idx <= 0) queue.lastIndex else idx - 1
        playTrack(queue[prevIdx], queue, _state.value.activePlaylistName)
    }

    fun toggleRepeatOne() {
        _state.update { it.copy(repeatOne = !it.repeatOne) }
    }

    fun toggleShuffle() {
        _state.update { it.copy(shuffleEnabled = !it.shuffleEnabled) }
    }

    fun stopAndClear() {
        stopProgressPolling()
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        _state.value = PlayerUiState(
            dolbyAtmosEnabled = _state.value.dolbyAtmosEnabled,
            hardwareSpatializerActive = _state.value.hardwareSpatializerActive,
            spatialCapabilities = _state.value.spatialCapabilities,
            equalizerConfig = _state.value.equalizerConfig,
            mediaVolumeFraction = readHardwareVolumeFraction()
        )
    }

    private fun readHardwareVolumeFraction(): Float {
        val am = audioManager ?: return 0.7f
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, maxVol)
        return curVol.toFloat() / maxVol.toFloat()
    }

    fun refreshMediaVolume() {
        _state.update { it.copy(mediaVolumeFraction = readHardwareVolumeFraction()) }
    }

    fun setMediaVolumeFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val am = audioManager
        if (am != null) {
            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val targetVol = kotlin.math.round(clamped * maxVol).toInt().coerceIn(0, maxVol)
            try {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
            } catch (_: SecurityException) {
            }
        }
        _state.update { it.copy(mediaVolumeFraction = clamped) }
    }

    fun refreshTrackMetadata(trackId: String, newTitle: String, newArtist: String) {
        _state.update { st ->
            val updatedCurrent = st.currentTrack?.let { cur ->
                if (cur.id == trackId) cur.copy(title = newTitle, artist = newArtist) else cur
            }
            val updatedQueue = st.queue.map { queued ->
                if (queued.id == trackId) queued.copy(title = newTitle, artist = newArtist) else queued
            }
            st.copy(currentTrack = updatedCurrent, queue = updatedQueue)
        }
    }

    fun refreshTrackArtworkAndTags(
        trackId: String,
        newTitle: String,
        newArtist: String,
        newGenre: UrbanGenre,
        newCoverBytes: ByteArray?,
        clearCover: Boolean
    ) {
        _state.update { st ->
            fun applyUpdate(item: DecryptedTrack): DecryptedTrack {
                val updatedCover = when {
                    clearCover -> null
                    newCoverBytes != null -> newCoverBytes
                    else -> item.coverBytes
                }
                return item.copy(
                    title = newTitle,
                    artist = newArtist,
                    urbanGenre = newGenre,
                    coverBytes = updatedCover
                )
            }
            val updatedCurrent = st.currentTrack?.let { cur ->
                if (cur.id == trackId) applyUpdate(cur) else cur
            }
            val updatedQueue = st.queue.map { queued ->
                if (queued.id == trackId) applyUpdate(queued) else queued
            }
            st.copy(currentTrack = updatedCurrent, queue = updatedQueue)
        }
    }

    fun refreshTrackLyrics(trackId: String, lyricsText: String, hasSyncedLyrics: Boolean) {
        _state.update { st ->
            val updatedCurrent = st.currentTrack?.let { cur ->
                if (cur.id == trackId) cur.copy(lyricsText = lyricsText, hasSyncedLyrics = hasSyncedLyrics) else cur
            }
            val updatedQueue = st.queue.map { queued ->
                if (queued.id == trackId) queued.copy(lyricsText = lyricsText, hasSyncedLyrics = hasSyncedLyrics) else queued
            }
            st.copy(currentTrack = updatedCurrent, queue = updatedQueue)
        }
    }

    fun dismissError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private fun startProgressPolling() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.takeIf { it > 0L }
                    ?: _state.value.currentTrack?.durationMs ?: 0L
                _state.update { it.copy(positionMs = pos, durationMs = dur) }
                delay(250L)
            }
        }
    }

    private fun stopProgressPolling() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun releaseAudioEffects() {
        try { virtualizer?.release() } catch (_: Exception) {}
        try { equalizer?.release() } catch (_: Exception) {}
        try { bassBoost?.release() } catch (_: Exception) {}
        try { loudnessEnhancer?.release() } catch (_: Exception) {}
        virtualizer = null
        equalizer = null
        bassBoost = null
        loudnessEnhancer = null
    }

    fun release() {
        stopProgressPolling()
        releaseAudioEffects()
        try {
            audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback)
        } catch (_: Exception) {
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                val listener = spatializerStateListener as? Spatializer.OnSpatializerStateChangedListener
                if (listener != null) {
                    audioManager?.spatializer?.removeOnSpatializerStateChangedListener(listener)
                }
            } catch (_: Exception) {
            }
        }
        exoPlayer.removeListener(playerListener)
        exoPlayer.release()
    }
}
