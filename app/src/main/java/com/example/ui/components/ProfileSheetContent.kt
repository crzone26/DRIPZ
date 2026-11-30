package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CLOUD_STORAGE_QUOTA_BYTES
import com.example.ui.theme.DripzSuccess
import com.example.ui.theme.LocalDripzTokens

@Composable
fun ProfileSheetContent(
    userDisplayName: String,
    username: String,
    recoveryEmail: String,
    userEmail: String,
    isGuestSession: Boolean,
    activeServerHost: String,
    tracksCount: Int,
    foldersCount: Int,
    playlistsCount: Int,
    cloudBytesUsed: Long,
    offlineBytesUsed: Long,
    onUpdateAccountInfo: (displayName: String, username: String, recoveryEmail: String) -> Unit,
    onOpenDevices: () -> Unit,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val tokens = LocalDripzTokens.current
    val effectiveHandle = username.ifBlank { userDisplayName.lowercase().filterNot { it.isWhitespace() } }
    val initial = (username.ifBlank { userDisplayName }).trim().firstOrNull()?.uppercaseChar()?.toString() ?: "D"
    val quotaFraction = (cloudBytesUsed.toFloat() / CLOUD_STORAGE_QUOTA_BYTES.toFloat()).coerceIn(0f, 1f)
    var showEditAccountDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Profile Header Card
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(primary.copy(alpha = 0.16f))
                    .border(2.dp, primary, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (initial.isNotBlank()) {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = primary
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "@$effectiveHandle",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isGuestSession) "$userDisplayName · Sesión Invitado" else "$userDisplayName · $userEmail",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (recoveryEmail.isNotBlank() && !isGuestSession) {
                    Text(
                        text = "Contacto: $recoveryEmail",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Rap · Hip-Hop · Drill · R&B · Trap",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = { showEditAccountDialog = true },
                modifier = Modifier.testTag("profile_edit_account_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Editar perfil y usuario",
                    tint = primary
                )
            }
        }

        // Library Stats Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ProfileStatTile(label = "Pistas", value = tracksCount.toString(), modifier = Modifier.weight(1f))
            ProfileStatTile(label = "Carpetas", value = foldersCount.toString(), modifier = Modifier.weight(1f))
            ProfileStatTile(label = "Playlists", value = playlistsCount.toString(), modifier = Modifier.weight(1f))
        }

        // Storage Card (Cloud 50 GB vs Guest Local)
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = tokens.surfaceElevated,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isGuestSession) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Modo Invitado (Solo este dispositivo)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Espacio usado localmente: ${formatBytes(offlineBytesUsed)}. Los archivos subidos como invitado se borrarán automáticamente si desinstalas DRIPZ. Inicia sesión con Google para activar los 50 GB en la nube.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Nube DRIPZ Gratis (50 GB)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${formatBytes(cloudBytesUsed)} / 50 GB",
                            style = MaterialTheme.typography.labelMedium,
                            color = primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { quotaFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Text(
                        text = "Descargado offline en tu móvil: ${formatBytes(offlineBytesUsed)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = DripzSuccess, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Tu música vive en la nube sin llenar el móvil y no se borra al desinstalar DRIPZ.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Dns, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Servidor: $activeServerHost",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Quick Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!isGuestSession) {
                OutlinedButton(
                    onClick = onOpenDevices,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("profile_devices_button"),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Icon(Icons.Rounded.Devices, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Equipos")
                }
            }
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .weight(1f)
                    .testTag("profile_settings_button"),
                shape = RoundedCornerShape(6.dp)
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Ajustes")
            }
        }

        if (isGuestSession) {
            Button(
                onClick = onSignOut,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_sign_out_button"),
                shape = RoundedCornerShape(6.dp)
            ) {
                Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text("Iniciar sesión con Google (50 GB Nube)")
            }
        } else {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_sign_out_button"),
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text("Cerrar sesión de Google")
            }
        }

        Spacer(Modifier.height(6.dp))
    }

    if (showEditAccountDialog) {
        var newDisplay by remember(userDisplayName) { mutableStateOf(userDisplayName) }
        var newUser by remember(username) { mutableStateOf(username) }
        var newEmail by remember(recoveryEmail, userEmail) {
            mutableStateOf(recoveryEmail.ifBlank { if (userEmail.contains('@')) userEmail else "" })
        }
        AlertDialog(
            onDismissRequest = { showEditAccountDialog = false },
            shape = RoundedCornerShape(8.dp),
            title = { Text("Editar perfil DRIPZ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = newDisplay,
                        onValueChange = { newDisplay = it.take(40) },
                        label = { Text("Nombre de perfil") },
                        leadingIcon = { Icon(Icons.Rounded.Badge, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_profile_display_input")
                    )
                    OutlinedTextField(
                        value = newUser,
                        onValueChange = { newUser = it.filterNot { ch -> ch.isWhitespace() }.take(30) },
                        label = { Text("Usuario (sin espacios)") },
                        leadingIcon = { Icon(Icons.Rounded.AlternateEmail, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_profile_username_input")
                    )
                    if (!isGuestSession) {
                        OutlinedTextField(
                            value = newEmail,
                            onValueChange = { newEmail = it.trim() },
                            label = { Text("Correo de contacto (opcional)") },
                            leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_profile_email_input")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateAccountInfo(newDisplay, newUser, newEmail)
                        showEditAccountDialog = false
                    },
                    enabled = newUser.isNotBlank() && (newEmail.isBlank() || newEmail.contains('@')),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.testTag("confirm_edit_profile_button")
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditAccountDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun ProfileStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
