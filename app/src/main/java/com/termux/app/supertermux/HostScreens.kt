package com.termux.app.supertermux

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddHostScreen() {
    val editing = AppState.editingHost
    var name by remember(editing?.id) { mutableStateOf(editing?.name ?: "") }
    var address by remember(editing?.id) { mutableStateOf(editing?.address ?: "") }
    var port by remember(editing?.id) { mutableStateOf((editing?.port ?: 22).toString()) }
    var user by remember(editing?.id) { mutableStateOf(editing?.user ?: "") }
    var kind by remember(editing?.id) { mutableStateOf(editing?.kind ?: HostKind.Server) }
    var auth by remember(editing?.id) { mutableStateOf(editing?.authType ?: AuthType.Password) }
    var secret by remember(editing?.id) {
        mutableStateOf(editing?.let { SecretBox.decrypt(it.secretEnc) } ?: "")
    }
    var passphrase by remember(editing?.id) {
        mutableStateOf(editing?.let { SecretBox.decrypt(it.passphraseEnc) } ?: "")
    }
    var error by remember { mutableStateOf<String?>(null) }

    fun close() {
        AppState.editingHost = null
        AppState.screen = Screen.Home
    }

    fun save() {
        val addr = address.trim()
        val usr = user.trim()
        val p = port.trim().toIntOrNull()
        when {
            addr.isEmpty() -> error = "Enter the host address."
            usr.isEmpty() -> error = "Enter the user name."
            p == null || p !in 1..65535 -> error = "Port must be between 1 and 65535."
            secret.isEmpty() && editing == null ->
                error = if (auth == AuthType.Password) "Enter the password." else "Paste the private key."
            else -> {
                val secretEnc = when {
                    secret.isNotEmpty() -> SecretBox.encrypt(secret)
                    editing != null -> editing.secretEnc
                    else -> ""
                }
                val passEnc = when {
                    passphrase.isNotEmpty() -> SecretBox.encrypt(passphrase)
                    editing != null -> editing.passphraseEnc
                    else -> ""
                }
                AppState.saveHost(
                    Host(
                        id = editing?.id ?: UUID.randomUUID().toString(),
                        name = name.trim().ifEmpty { addr },
                        user = usr,
                        address = addr,
                        port = p!!,
                        kind = kind,
                        authType = auth,
                        secretEnc = secretEnc,
                        passphraseEnc = passEnc,
                    ),
                    editing?.id,
                )
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(if (editing == null) "Add host" else "Edit host") },
                subtitle = { Text("New connection") },
                navigationIcon = {
                    IconButton(onClick = { close() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HostField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name (optional)") },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            HostField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Address") },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HostField(
                    value = user,
                    onValueChange = { user = it },
                    label = { Text("User") },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.weight(1f),
                )
                HostField(
                    value = port,
                    onValueChange = { port = it },
                    label = { Text("Port") },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.5f),
                )
            }

            Text(
                "Type",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = kind == HostKind.Server,
                    onClick = { kind = HostKind.Server },
                    label = { Text("Server") },
                )
                FilterChip(
                    selected = kind == HostKind.Embedded,
                    onClick = { kind = HostKind.Embedded },
                    label = { Text("Device") },
                )
            }

            Text(
                "Sign in with",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = auth == AuthType.Password,
                    onClick = { auth = AuthType.Password },
                    label = { Text("Password") },
                )
                FilterChip(
                    selected = auth == AuthType.Key,
                    onClick = { auth = AuthType.Key },
                    label = { Text("Private key") },
                )
            }

            if (auth == AuthType.Password) {
                HostField(
                    value = secret,
                    onValueChange = { secret = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                HostField(
                    value = secret,
                    onValueChange = { secret = it },
                    label = { Text("Private key (paste the full text)") },
                    minLines = 5,
                    monoText = true,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                HostField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("Key passphrase (optional)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            val err = error
            if (err != null) {
                Text(
                    err,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = { save() },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Save host")
            }
            OutlinedButton(
                onClick = { close() },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Cancel")
            }
        }
    }
}

@Composable
private fun HostField(
    value: String,
    onValueChange: (String) -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    minLines: Int = 1,
    monoText: Boolean = false,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation =
        androidx.compose.ui.text.input.VisualTransformation.None,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(20.dp),
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    androidx.compose.material3.OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        modifier = modifier,
        singleLine = singleLine,
        minLines = minLines,
        visualTransformation = visualTransformation,
        shape = shape,
        keyboardOptions = keyboardOptions,
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            fontFamily = if (monoText) androidx.compose.ui.text.font.FontFamily.Monospace
            else androidx.compose.ui.text.font.FontFamily.Default,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeysScreen() {
    val entries = AppState.known.entries.sortedBy { it.key }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Keys") },
                subtitle = { Text("Trusted hosts") },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .padding(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "The first time you connect, SuperTermux saves the server's fingerprint. If it ever changes, the connection is blocked. Remove an entry here if you reinstalled the server.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            if (entries.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Text(
                        "No trusted hosts yet. Connect to a host first.",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            }
            entries.forEach { e ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                e.key,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                            MonoText(
                                text = e.value,
                                modifier = Modifier,
                                maxLines = 2,
                                fontSize = 11,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        IconButton(onClick = { AppState.forgetKnown(e.key) }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Forget host key")
                        }
                    }
                }
            }
        }
    }
}
