package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.NetworkTransport
import com.example.data.model.CLOUD_STORAGE_QUOTA_BYTES
import com.example.data.model.DEFAULT_SYNC_SERVER_HOST
import com.example.data.model.ServerCheckStatus
import com.example.data.model.ServerHealthResult
import com.example.data.model.ThemeConfig
import com.example.ui.components.DripzStaggeredEntrance
import com.example.ui.components.formatBytes
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.DarkPalettePreset
import com.example.ui.theme.LocalDripzTokens

@Composable
fun SettingsScreen(
    themeConfig: ThemeConfig,
    isCloudBacked: Boolean,
    userEmail: String,
    keyFingerprint: String,
    cloudBytesUsed: Long,
    offlineBytesUsed: Long,
    networkTransport: NetworkTransport,
    serverHealth: ServerHealthResult,
    onSelectPalette: (DarkPalettePreset) -> Unit,
    onSelectAccent: (AccentPreset) -> Unit,
    onToggleWaveform: (Boolean) -> Unit,
    onToggleCompactMode: (Boolean) -> Unit,
    onToggleOfflineOnly: (Boolean) -> Unit,
    onToggleAllowWifi: (Boolean) -> Unit,
    onToggleAllowMobileData: (Boolean) -> Unit,
    onToggleSyncServer: (Boolean) -> Unit,
    onSelectOrAddServer: (String) -> Unit,
    onRemoveServer: (String) -> Unit,
    onTestServer: () -> Unit,
    onClearPlaybackCache: () -> Unit,
    onOpenDevices: () -> Unit,
    onSignOut: () -> Unit
) {
    var showPaletteDialog by remember { mutableStateOf(false) }
    var showAccentDialog by remember { mutableStateOf(false) }
    var showServerDialog by remember { mutableStateOf(false) }
    val primary = MaterialTheme.colorScheme.primary
    val quotaFraction = (cloudBytesUsed.toFloat() / CLOUD_STORAGE_QUOTA_BYTES.toFloat()).coerceIn(0f, 1f)
    val remainingBytes = (CLOUD_STORAGE_QUOTA_BYTES - cloudBytesUsed).coerceAtLeast(0L)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 900.dp)
            .padding(horizontal = 10.dp)
    ) {
        LazyColumn(
            contentPadding = PaddingValues(top = 10.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                DripzStaggeredEntrance(index = 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Configuraciones",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Almacenamiento de 50 GB, red, reproducción offline y apariencia neón.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Section 1: 50 GB Cloud Storage
            item {
                DripzStaggeredEntrance(index = 1) {
                    Column {
                        SettingsSectionHeader("Almacenamiento DRIPZ (50 GB)")
                        SettingsListCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SettingsIconBadge(icon = Icons.Rounded.CloudQueue, tint = primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isCloudBacked) "Nube DRIPZ gratis · 50 GB" else "Almacenamiento local (Invitado)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isCloudBacked) {
                                        "${formatBytes(cloudBytesUsed)} usados en la nube · ${formatBytes(remainingBytes)} disponibles · Streaming directo sin llenar tu móvil"
                                    } else {
                                        "${formatBytes(offlineBytesUsed)} en dispositivo · Se eliminará al desinstalar DRIPZ"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { quotaFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                    SettingsDivider()
                    SettingsActionRow(
                        icon = Icons.Rounded.OfflinePin,
                        title = "Descargas offline en este teléfono",
                        subtitle = "${formatBytes(offlineBytesUsed)} guardados localmente (solo lo que decidas descargar)",
                        trailingText = "Local",
                        onClick = null
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        icon = Icons.Rounded.CleaningServices,
                        title = "Limpiar caché temporal de streaming",
                        subtitle = "Libera caché de reproducción sin borrar tu biblioteca",
                        onClick = onClearPlaybackCache,
                        testTag = "settings_clear_cache"
                    )
                        }
                    }
                }
            }

            // Section 2: Offline Mode & Connectivity (Wi-Fi / Mobile Data)
            item {
                DripzStaggeredEntrance(index = 2) {
                    Column {
                        SettingsSectionHeader("Red y reproducción sin conexión")
                        SettingsListCard {
                    SettingsSwitchRow(
                        icon = Icons.Rounded.OfflinePin,
                        title = "Reproducir música sin conexión",
                        subtitle = "Solo reproduce pistas descargadas localmente y bloquea transferencias en la nube",
                        checked = themeConfig.offlineOnlyMode,
                        onCheckedChange = onToggleOfflineOnly,
                        testTag = "settings_offline_switch"
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Wifi,
                        title = "Conexión por Wi-Fi",
                        subtitle = "Permite subir y sincronizar archivos Hi-Fi mediante Wi-Fi",
                        checked = themeConfig.allowWifi,
                        onCheckedChange = onToggleAllowWifi,
                        testTag = "settings_wifi_switch"
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        icon = Icons.Rounded.CellTower,
                        title = "Conexión a datos móviles",
                        subtitle = "Permite usar red celular para streaming y descargas E2EE",
                        checked = themeConfig.allowMobileData,
                        onCheckedChange = onToggleAllowMobileData,
                        testTag = "settings_mobile_data_switch"
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        icon = Icons.Rounded.CloudQueue,
                        title = "Red detectada ahora",
                        subtitle = networkTransport.label,
                        trailingText = if (themeConfig.offlineOnlyMode) "Offline" else "Activa",
                        onClick = null
                    )
                        }
                    }
                }
            }

            // Section 2.5: Remote Server (dda.omnidevicelab.google)
            item {
                DripzStaggeredEntrance(index = 3) {
                    Column {
                        SettingsSectionHeader("Servidor remoto DRIPZ")
                        SettingsListCard {
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Dns,
                        title = "Servidor de sincronización",
                        subtitle = if (themeConfig.syncServerEnabled) {
                            "Enlace HTTPS activo con ${themeConfig.syncServerHost}"
                        } else {
                            "Servidor remoto pausado"
                        },
                        checked = themeConfig.syncServerEnabled,
                        onCheckedChange = onToggleSyncServer,
                        testTag = "settings_sync_server_switch"
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        icon = Icons.Rounded.Dns,
                        title = "Servidor configurado",
                        subtitle = "${themeConfig.syncServerHost} · ${if (serverHealth.host == themeConfig.syncServerHost) serverHealth.message else "Listo"}",
                        trailingText = if (serverHealth.host == themeConfig.syncServerHost) serverHealth.status.label else ServerCheckStatus.IDLE.label,
                        onClick = { showServerDialog = true },
                        showChevron = true,
                        testTag = "settings_server_host_row"
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        icon = Icons.Rounded.Sync,
                        title = "Probar conexión con servidor",
                        subtitle = "Verifica enlace TLS hacia ${themeConfig.syncServerHost}",
                        onClick = onTestServer,
                        showChevron = true,
                        testTag = "settings_test_server_row"
                    )
                        }
                    }
                }
            }

            // Section 3: Personalization (Dark Mode + Neon Accent + UI toggles)
            item {
                DripzStaggeredEntrance(index = 4) {
                    Column {
                        SettingsSectionHeader("Personalización e interfaz")
                        SettingsListCard {
                    SettingsActionRow(
                        icon = Icons.Rounded.DarkMode,
                        title = "Modo oscuro y superficie",
                        subtitle = "${themeConfig.palette.displayName} · ${themeConfig.palette.subtitle}",
                        onClick = { showPaletteDialog = true },
                        showChevron = true,
                        testTag = "settings_palette_row"
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        icon = Icons.Rounded.Palette,
                        title = "Color neón de la app",
                        subtitle = themeConfig.accent.displayName,
                        leadingBadgeColor = primary,
                        onClick = { showAccentDialog = true },
                        showChevron = true,
                        testTag = "settings_accent_row"
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Visualizador de onda en vivo",
                        subtitle = "Muestra espectro animado en el reproductor",
                        checked = themeConfig.showWaveform,
                        onCheckedChange = onToggleWaveform,
                        testTag = "settings_waveform_switch"
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        icon = Icons.Rounded.ViewAgenda,
                        title = "Lista compacta",
                        subtitle = "Muestra más canciones por pantalla",
                        checked = themeConfig.compactMode,
                        onCheckedChange = onToggleCompactMode,
                        testTag = "settings_compact_switch"
                    )
                        }
                    }
                }
            }

            // Section 4: Devices & Account
            item {
                DripzStaggeredEntrance(index = 5) {
                    Column {
                        SettingsSectionHeader("Cuenta y dispositivos")
                        SettingsListCard {
                    if (isCloudBacked) {
                        SettingsActionRow(
                            icon = Icons.Rounded.Devices,
                            title = "Dispositivos sincronizados",
                            subtitle = "Administra Android, iOS y Escritorio vinculados",
                            onClick = onOpenDevices,
                            showChevron = true,
                            testTag = "settings_devices_row"
                        )
                        SettingsDivider()
                    }
                    SettingsActionRow(
                        icon = Icons.Rounded.Security,
                        title = if (isCloudBacked) "Cuenta Google vinculada" else "Modo Invitado Local",
                        subtitle = if (isCloudBacked) "$userEmail · $keyFingerprint" else "Archivos locales temporales (se borran al desinstalar)",
                        onClick = null
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        icon = Icons.AutoMirrored.Rounded.Logout,
                        title = if (isCloudBacked) "Cerrar sesión de Google" else "Salir de Invitado / Entrar con Google",
                        subtitle = if (isCloudBacked) "Desconecta tu cuenta de este dispositivo" else "Inicia sesión con Google para usar los 50 GB en la nube",
                        tint = if (isCloudBacked) MaterialTheme.colorScheme.error else primary,
                        onClick = onSignOut,
                        testTag = "settings_sign_out_button"
                    )
                        }
                    }
                }
            }
        }
    }

    if (showPaletteDialog) {
        AlertDialog(
            onDismissRequest = { showPaletteDialog = false },
            title = { Text("Modo oscuro y superficie") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DarkPalettePreset.entries.forEach { preset ->
                        val selected = themeConfig.palette == preset
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    onSelectPalette(preset)
                                    showPaletteDialog = false
                                }
                                .testTag("palette_${preset.name}"),
                            shape = RoundedCornerShape(6.dp),
                            color = if (selected) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(
                                1.dp,
                                if (selected) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(preset.background)
                                        .border(1.5.dp, preset.onBackground.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(preset.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text(preset.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (selected) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Seleccionado", tint = primary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPaletteDialog = false }) {
                    Text("Cerrar")
                }
            }
        )
    }

    if (showAccentDialog) {
        AlertDialog(
            onDismissRequest = { showAccentDialog = false },
            title = { Text("Color neón de la app") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccentPreset.entries.forEach { accent ->
                        val selected = themeConfig.accent == accent
                        val swatchColor = if (themeConfig.palette.isDark) accent.primaryDark else accent.primaryLight
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    onSelectAccent(accent)
                                    showAccentDialog = false
                                }
                                .testTag("accent_${accent.name}"),
                            shape = RoundedCornerShape(6.dp),
                            color = if (selected) swatchColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(
                                1.dp,
                                if (selected) swatchColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(swatchColor)
                                )
                                Text(
                                    text = accent.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selected) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Seleccionado", tint = swatchColor)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAccentDialog = false }) {
                    Text("Cerrar")
                }
            }
        )
    }

    if (showServerDialog) {
        var customHostInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showServerDialog = false },
            title = { Text("Servidores DRIPZ (HTTPS)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Selecciona el servidor activo o agrega un dominio HTTPS personalizado.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    themeConfig.configuredServers.forEach { host ->
                        val selected = themeConfig.syncServerHost == host
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    onSelectOrAddServer(host)
                                    showServerDialog = false
                                }
                                .testTag("server_option_$host"),
                            shape = RoundedCornerShape(6.dp),
                            color = if (selected) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(
                                1.dp,
                                if (selected) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Dns,
                                    contentDescription = null,
                                    tint = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = host,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (host == DEFAULT_SYNC_SERVER_HOST) {
                                        Text(
                                            text = "Servidor principal predeterminado",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = primary
                                        )
                                    }
                                }
                                if (host != DEFAULT_SYNC_SERVER_HOST) {
                                    IconButton(
                                        onClick = { onRemoveServer(host) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Eliminar servidor",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else if (selected) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Activo", tint = primary)
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = customHostInput,
                        onValueChange = { customHostInput = it },
                        label = { Text("Agregar dominio (ej. dda.omnidevicelab.google)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_server_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSelectOrAddServer(customHostInput)
                        showServerDialog = false
                    },
                    enabled = customHostInput.trim().isNotEmpty(),
                    modifier = Modifier.testTag("confirm_add_server_button")
                ) {
                    Text("Agregar y usar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showServerDialog = false }) {
                    Text("Cerrar")
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
    )
}

@Composable
private fun SettingsListCard(content: @Composable ColumnScope.() -> Unit) {
    val tokens = LocalDripzTokens.current
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = tokens.surfaceElevated,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(content = content)
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 62.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    )
}

@Composable
private fun SettingsIconBadge(
    icon: ImageVector,
    tint: Color
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsIconBadge(icon = icon, tint = primary)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.size(4.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color = MaterialTheme.colorScheme.primary,
    trailingText: String? = null,
    showChevron: Boolean = false,
    leadingBadgeColor: Color? = null,
    testTag: String? = null,
    onClick: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (leadingBadgeColor != null) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(leadingBadgeColor.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(leadingBadgeColor)
                )
            }
        } else {
            SettingsIconBadge(icon = icon, tint = tint)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (tint == MaterialTheme.colorScheme.error) tint else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailingText != null) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
