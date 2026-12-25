package com.termux.app.supertermux

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SuperTermuxApp() {
    val screen = AppState.screen
    val showBottom = screen != Screen.Shell && screen != Screen.AddHost
    var fabExpanded by remember { mutableStateOf(false) }

    BackHandler(enabled = screen != Screen.Home) {
        fabExpanded = false
        AppState.screen = Screen.Home
    }
    BackHandler(enabled = AppState.profileOpen) {
        if (AppState.userName.isBlank()) AppState.skipProfile() else AppState.profileOpen = false
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        when (screen) {
            Screen.Home -> HomeScreen()
            Screen.Shell -> ShellScreen()
            Screen.Keys -> KeysScreen()
            Screen.Snippets -> SnippetsScreen()
            Screen.AddHost -> AddHostScreen()
            Screen.Settings -> SettingsScreen()
        }

        if (screen == Screen.Home) {
            FloatingActionButtonMenu(
                expanded = fabExpanded,
                button = {
                    ToggleFloatingActionButton(
                        checked = fabExpanded,
                        onCheckedChange = { fabExpanded = it },
                    ) {
                        Icon(
                            if (fabExpanded) Icons.Rounded.Close else Icons.Rounded.Add,
                            contentDescription = if (fabExpanded) "Close menu" else "Open menu",
                        )
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 104.dp),
            ) {
                FloatingActionButtonMenuItem(
                    onClick = {
                        fabExpanded = false
                        AppState.newLocal()
                    },
                    icon = { Icon(Icons.Rounded.Terminal, null) },
                    text = { Text("New terminal") },
                )
                FloatingActionButtonMenuItem(
                    onClick = {
                        fabExpanded = false
                        AppState.editingHost = null
                        AppState.screen = Screen.AddHost
                    },
                    icon = { Icon(Icons.Rounded.Dns, null) },
                    text = { Text("Add host") },
                )
                FloatingActionButtonMenuItem(
                    onClick = {
                        fabExpanded = false
                        AppState.snippetsReturn = Screen.Home
                        AppState.screen = Screen.Snippets
                    },
                    icon = { Icon(Icons.Rounded.Code, null) },
                    text = { Text("Snippets") },
                )
            }
        }

        if (showBottom) {
            ShortNavigationBar(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            ) {
                ShortNavigationBarItem(
                    selected = screen == Screen.Home,
                    onClick = {
                        fabExpanded = false
                        AppState.screen = Screen.Home
                    },
                    icon = { Icon(Icons.Rounded.Home, contentDescription = "Home") },
                    label = { Text("Home") },
                )
                ShortNavigationBarItem(
                    selected = false,
                    onClick = { AppState.openTerminal() },
                    icon = { Icon(Icons.Rounded.Terminal, contentDescription = "Terminal") },
                    label = { Text("Terminal") },
                )
                ShortNavigationBarItem(
                    selected = screen == Screen.Keys,
                    onClick = { AppState.screen = Screen.Keys },
                    icon = { Icon(Icons.Rounded.VpnKey, contentDescription = "Keys") },
                    label = { Text("Keys") },
                )
                ShortNavigationBarItem(
                    selected = screen == Screen.Settings || screen == Screen.Snippets,
                    onClick = { AppState.screen = Screen.Settings },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = "Settings") },
                    label = { Text("Settings") },
                )
            }
        }

        if (AppState.profileOpen) {
            ProfileDialog()
        }
    }
}

@Composable
private fun ProfileDialog() {
    var name by remember { mutableStateOf(AppState.userName) }
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val initials = if (parts.isEmpty()) "ST" else parts.take(2).joinToString("") { it.substring(0, 1).uppercase() }
    val first = AppState.userName.isBlank()

    Dialog(
        onDismissRequest = {
            if (first) AppState.skipProfile() else AppState.profileOpen = false
        },
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        initials,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Text(
                    if (first) "Welcome to SuperTermux" else "Your profile",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    "What should we call you? This stays on your phone. There is no account or sign in.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Your name") },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { AppState.saveUserName(name) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (first) "Continue" else "Save")
                }
                OutlinedButton(
                    onClick = {
                        if (first) AppState.skipProfile() else AppState.profileOpen = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (first) "Skip" else "Close")
                }
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}
