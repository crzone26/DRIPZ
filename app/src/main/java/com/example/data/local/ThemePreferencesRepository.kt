package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.DEFAULT_SYNC_SERVER_HOST
import com.example.data.model.EqualizerConfig
import com.example.data.model.EqualizerPreset
import com.example.data.model.ThemeConfig
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.DarkPalettePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.themeDataStore by preferencesDataStore(name = "dripz_theme_prefs")

class ThemePreferencesRepository(private val context: Context) {

    val themeConfigFlow: Flow<ThemeConfig> = context.themeDataStore.data.map { prefs ->
        val preset = EqualizerPreset.fromRaw(prefs[KEY_EQ_PRESET])
        val parsedBands = prefs[KEY_EQ_BANDS]
            ?.split(',')
            ?.mapNotNull { it.toIntOrNull() }
            ?.takeIf { it.size == 5 }
            ?: preset.defaultBandsMb

        val activeServer = prefs[KEY_SYNC_SERVER_HOST]
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_SYNC_SERVER_HOST

        val serverList = prefs[KEY_CONFIGURED_SERVERS]
            ?.split('|')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.distinct()
            ?.let { list ->
                if (DEFAULT_SYNC_SERVER_HOST in list) list else listOf(DEFAULT_SYNC_SERVER_HOST) + list
            }
            ?: listOf(DEFAULT_SYNC_SERVER_HOST)

        ThemeConfig(
            palette = DarkPalettePreset.fromName(prefs[KEY_PALETTE]),
            accent = AccentPreset.fromName(prefs[KEY_ACCENT]),
            showWaveform = prefs[KEY_SHOW_WAVEFORM] ?: true,
            compactMode = prefs[KEY_COMPACT_MODE] ?: false,
            keepVaultUnlockedOnDevice = prefs[KEY_KEEP_UNLOCKED] ?: true,
            offlineOnlyMode = prefs[KEY_OFFLINE_ONLY] ?: false,
            allowWifi = prefs[KEY_ALLOW_WIFI] ?: true,
            allowMobileData = prefs[KEY_ALLOW_MOBILE_DATA] ?: true,
            syncServerHost = activeServer,
            syncServerEnabled = prefs[KEY_SYNC_SERVER_ENABLED] ?: true,
            configuredServers = serverList,
            equalizer = EqualizerConfig(
                enabled = prefs[KEY_EQ_ENABLED] ?: true,
                preset = preset,
                bandLevelsMb = parsedBands,
                bassBoostStrength = prefs[KEY_BASS_BOOST] ?: 350,
                spatialStrength = prefs[KEY_SPATIAL_STRENGTH] ?: 750,
                loudnessGainMb = prefs[KEY_LOUDNESS_GAIN] ?: 150,
                antiDistortionLimiter = prefs[KEY_EQ_ANTI_DISTORTION] ?: true
            ),
            mechanicAutoCheckEnabled = prefs[KEY_MECHANIC_AUTO_CHECK] ?: true
        )
    }

    val isGuestModeFlow: Flow<Boolean> = context.themeDataStore.data.map { prefs ->
        prefs[KEY_GUEST_MODE] ?: false
    }

    suspend fun setGuestMode(enabled: Boolean) {
        context.themeDataStore.edit { it[KEY_GUEST_MODE] = enabled }
    }

    suspend fun setPalette(palette: DarkPalettePreset) {
        context.themeDataStore.edit { it[KEY_PALETTE] = palette.name }
    }

    suspend fun setAccent(accent: AccentPreset) {
        context.themeDataStore.edit { it[KEY_ACCENT] = accent.name }
    }

    suspend fun setShowWaveform(enabled: Boolean) {
        context.themeDataStore.edit { it[KEY_SHOW_WAVEFORM] = enabled }
    }

    suspend fun setCompactMode(enabled: Boolean) {
        context.themeDataStore.edit { it[KEY_COMPACT_MODE] = enabled }
    }

    suspend fun setKeepVaultUnlocked(enabled: Boolean) {
        context.themeDataStore.edit { it[KEY_KEEP_UNLOCKED] = enabled }
    }

    suspend fun setOfflineOnlyMode(enabled: Boolean) {
        context.themeDataStore.edit { it[KEY_OFFLINE_ONLY] = enabled }
    }

    suspend fun setAllowWifi(enabled: Boolean) {
        context.themeDataStore.edit { it[KEY_ALLOW_WIFI] = enabled }
    }

    suspend fun setAllowMobileData(enabled: Boolean) {
        context.themeDataStore.edit { it[KEY_ALLOW_MOBILE_DATA] = enabled }
    }

    suspend fun setSyncServerEnabled(enabled: Boolean) {
        context.themeDataStore.edit { it[KEY_SYNC_SERVER_ENABLED] = enabled }
    }

    suspend fun selectOrAddServer(host: String) {
        context.themeDataStore.edit { prefs ->
            val current = prefs[KEY_CONFIGURED_SERVERS]
                ?.split('|')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toMutableList()
                ?: mutableListOf(DEFAULT_SYNC_SERVER_HOST)
            if (DEFAULT_SYNC_SERVER_HOST !in current) {
                current.add(0, DEFAULT_SYNC_SERVER_HOST)
            }
            if (host !in current) {
                current.add(host)
            }
            prefs[KEY_CONFIGURED_SERVERS] = current.distinct().take(10).joinToString("|")
            prefs[KEY_SYNC_SERVER_HOST] = host
            prefs[KEY_SYNC_SERVER_ENABLED] = true
        }
    }

    suspend fun removeServer(host: String) {
        if (host == DEFAULT_SYNC_SERVER_HOST) return
        context.themeDataStore.edit { prefs ->
            val current = prefs[KEY_CONFIGURED_SERVERS]
                ?.split('|')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() && it != host }
                ?.toMutableList()
                ?: mutableListOf(DEFAULT_SYNC_SERVER_HOST)
            if (DEFAULT_SYNC_SERVER_HOST !in current) {
                current.add(0, DEFAULT_SYNC_SERVER_HOST)
            }
            prefs[KEY_CONFIGURED_SERVERS] = current.distinct().joinToString("|")
            if (prefs[KEY_SYNC_SERVER_HOST] == host) {
                prefs[KEY_SYNC_SERVER_HOST] = DEFAULT_SYNC_SERVER_HOST
            }
        }
    }

    suspend fun setEqualizerConfig(config: EqualizerConfig) {
        context.themeDataStore.edit { prefs ->
            prefs[KEY_EQ_ENABLED] = config.enabled
            prefs[KEY_EQ_PRESET] = config.preset.name
            prefs[KEY_EQ_BANDS] = config.bandLevelsMb.joinToString(",")
            prefs[KEY_BASS_BOOST] = config.bassBoostStrength
            prefs[KEY_SPATIAL_STRENGTH] = config.spatialStrength
            prefs[KEY_LOUDNESS_GAIN] = config.loudnessGainMb
            prefs[KEY_EQ_ANTI_DISTORTION] = config.antiDistortionLimiter
        }
    }

    suspend fun setMechanicAutoCheckEnabled(enabled: Boolean) {
        context.themeDataStore.edit { it[KEY_MECHANIC_AUTO_CHECK] = enabled }
    }

    private companion object {
        val KEY_PALETTE = stringPreferencesKey("dark_palette")
        val KEY_ACCENT = stringPreferencesKey("accent_preset")
        val KEY_SHOW_WAVEFORM = booleanPreferencesKey("show_waveform")
        val KEY_COMPACT_MODE = booleanPreferencesKey("compact_mode")
        val KEY_KEEP_UNLOCKED = booleanPreferencesKey("keep_vault_unlocked")
        val KEY_OFFLINE_ONLY = booleanPreferencesKey("offline_only_mode")
        val KEY_ALLOW_WIFI = booleanPreferencesKey("allow_wifi")
        val KEY_ALLOW_MOBILE_DATA = booleanPreferencesKey("allow_mobile_data")
        val KEY_SYNC_SERVER_HOST = stringPreferencesKey("sync_server_host")
        val KEY_SYNC_SERVER_ENABLED = booleanPreferencesKey("sync_server_enabled")
        val KEY_CONFIGURED_SERVERS = stringPreferencesKey("configured_servers")
        val KEY_EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val KEY_EQ_PRESET = stringPreferencesKey("eq_preset")
        val KEY_EQ_BANDS = stringPreferencesKey("eq_bands")
        val KEY_BASS_BOOST = intPreferencesKey("eq_bass_boost")
        val KEY_SPATIAL_STRENGTH = intPreferencesKey("eq_spatial_strength")
        val KEY_LOUDNESS_GAIN = intPreferencesKey("eq_loudness_gain")
        val KEY_EQ_ANTI_DISTORTION = booleanPreferencesKey("eq_anti_distortion_limiter")
        val KEY_MECHANIC_AUTO_CHECK = booleanPreferencesKey("mechanic_auto_check_5min")
        val KEY_GUEST_MODE = booleanPreferencesKey("guest_mode_active")
    }
}
