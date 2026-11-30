package com.example.ui.vault

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.VaultProfile
import com.example.ui.VaultLockState

@Composable
fun VaultLockScreen(
    lockState: VaultLockState,
    defaultDisplayName: String,
    defaultRecoveryEmail: String,
    isBusy: Boolean,
    errorMessage: String?,
    profileErrorMessage: String?,
    onCreateProfile: (displayName: String, username: String, recoveryEmail: String) -> Unit,
    onUnlockLegacyProfile: (passphrase: String, profile: VaultProfile) -> Unit,
    onSignOut: () -> Unit
) {
    var displayName by remember(defaultDisplayName) { mutableStateOf(defaultDisplayName) }
    var username by remember(defaultRecoveryEmail) {
        val suggested = defaultRecoveryEmail.substringBefore('@')
            .filter { it.isLetterOrDigit() || it == '_' || it == '.' || it == '-' }
            .take(24)
        mutableStateOf(suggested)
    }
    var recoveryEmail by remember(defaultRecoveryEmail) {
        mutableStateOf(
            if (defaultRecoveryEmail.contains('@')) defaultRecoveryEmail else ""
        )
    }
    var legacyPassphrase by remember { mutableStateOf("") }
    var showLegacyPassphrase by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp)
    ) {
        if (lockState is VaultLockState.Checking) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Text(
                    text = profileErrorMessage ?: "Cargando tu perfil y nube DRIPZ...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (profileErrorMessage != null) {
                    TextButton(onClick = onSignOut) {
                        Text("Cerrar sesión")
                    }
                }
            }
            return@Box
        }

        val isSetup = lockState is VaultLockState.NeedsSetup
        val lockedProfile = (lockState as? VaultLockState.Locked)?.profile

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSetup) Icons.Rounded.Person else Icons.Rounded.Key,
                        contentDescription = "Perfil DRIPZ",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                TextButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("vault_lock_sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = "Cerrar sesión",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(6.dp))
                    Text("Cambiar cuenta")
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (isSetup) {
                        stringResource(R.string.vault_setup_title)
                    } else {
                        stringResource(R.string.vault_unlock_title)
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (!isSetup && lockedProfile != null && lockedProfile.username.isNotBlank()) {
                    Text(
                        text = "@${lockedProfile.username} · ${lockedProfile.displayName}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = if (isSetup) {
                        "Personaliza tu perfil en DRIPZ y activa tus 50 GB gratuitos en la nube para escuchar sin llenar el almacenamiento de tu móvil."
                    } else {
                        "Esta cuenta heredada tiene una contraseña de acceso previa. Ingrésala una vez para activar el acceso directo."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isSetup) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it.take(40) },
                    label = { Text("Nombre de perfil / Artista") },
                    placeholder = { Text("ej. Kiro 808") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Badge, contentDescription = null)
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_display_name_input"),
                    shape = RoundedCornerShape(6.dp)
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = { input ->
                        username = input.filterNot { it.isWhitespace() }.take(30)
                    },
                    label = { Text("Nombre de usuario (sin espacios)") },
                    placeholder = { Text("ej. kiro_trap808") },
                    supportingText = {
                        Text("Solo letras, números, punto (.), guion (-) o guion bajo (_). Sin espacios.")
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.AlternateEmail, contentDescription = null)
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_username_input"),
                    shape = RoundedCornerShape(6.dp)
                )

                OutlinedTextField(
                    value = recoveryEmail,
                    onValueChange = { recoveryEmail = it.trim() },
                    label = { Text("Correo electrónico de contacto (opcional)") },
                    placeholder = { Text("tu@correo.com") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Email, contentDescription = null)
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_recovery_email_input"),
                    shape = RoundedCornerShape(6.dp)
                )

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                ) {
                    Text(
                        text = "50 GB gratis en la nube: tu música se reproduce vía streaming bajo demanda sin llenar el espacio del teléfono.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                OutlinedTextField(
                    value = legacyPassphrase,
                    onValueChange = { legacyPassphrase = it },
                    label = { Text(stringResource(R.string.vault_passphrase_label)) },
                    singleLine = true,
                    visualTransformation = if (showLegacyPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showLegacyPassphrase = !showLegacyPassphrase }) {
                            Icon(
                                imageVector = if (showLegacyPassphrase) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Mostrar u ocultar contraseña"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_passphrase_input"),
                    shape = RoundedCornerShape(6.dp)
                )
            }

            errorMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            Button(
                onClick = {
                    when (lockState) {
                        is VaultLockState.NeedsSetup -> onCreateProfile(displayName, username, recoveryEmail)
                        is VaultLockState.Locked -> onUnlockLegacyProfile(legacyPassphrase, lockState.profile)
                        else -> Unit
                    }
                },
                enabled = !isBusy && if (isSetup) username.isNotBlank() else legacyPassphrase.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("vault_unlock_submit_button"),
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.5.dp
                    )
                } else {
                    Text(
                        text = if (isSetup) {
                            stringResource(R.string.vault_create_action)
                        } else {
                            stringResource(R.string.vault_unlock_action)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
