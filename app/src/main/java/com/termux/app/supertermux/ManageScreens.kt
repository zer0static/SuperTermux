package com.termux.app.supertermux

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.termux.app.TermuxActivity
import kotlin.math.roundToInt

private val SNIPPET_GROUPS = listOf("AOSP build", "Git", "GitHub CLI", "Navigate", "Custom")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnippetsScreen() {
    var group by remember { mutableStateOf(SNIPPET_GROUPS[0]) }
    var text by remember { mutableStateOf("") }
    val grouped = AppState.snippets.groupBy { it.group }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Snippets") },
                subtitle = { Text("Also available inside the Terminal") },
                navigationIcon = {
                    IconButton(onClick = { AppState.screen = AppState.snippetsReturn }) {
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
                .padding(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("New command") },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SNIPPET_GROUPS.forEach { g ->
                    FilterChip(
                        selected = g == group,
                        onClick = { group = g },
                        label = { Text(g) },
                    )
                }
            }
            Button(
                onClick = {
                    val t = text.trim()
                    if (t.isNotEmpty()) {
                        AppState.addSnippet(group, t)
                        text = ""
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Add snippet")
            }

            for ((g, items) in grouped) {
                Spacer(Modifier.height(6.dp))
                Text(
                    g,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                items.forEach { s ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MonoText(
                                text = s.text,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                fontSize = 14,
                            )
                            Spacer(Modifier.width(8.dp))
                            IconButton(onClick = { AppState.copyToClipboard(s.text) }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy snippet")
                            }
                            IconButton(onClick = { AppState.deleteSnippet(s) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Delete snippet")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val prefs = AppState.progressPrefs
    var name by remember { mutableStateOf(AppState.userName) }
    val fontSp = AppState.fontSp

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Settings") },
                subtitle = { Text("Make it yours") },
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
                .padding(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionCard {
                SectionTitle("Profile")
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Your name") },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { AppState.saveUserName(name) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Save name")
                }
            }

            SectionCard {
                SectionTitle("Build progress style")
                Spacer(Modifier.height(12.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (prefs.style.isRing) {
                            Box(
                                modifier = Modifier.size(104.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                BuildProgressView(
                                    progress = 0.82f,
                                    prefs = prefs,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Text(
                                    "82%",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        } else {
                            BuildProgressView(
                                progress = 0.82f,
                                prefs = prefs,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(28.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ProgressStyle.entries.forEach { st ->
                        FilterChip(
                            selected = prefs.style == st,
                            onClick = { AppState.updatePrefs(prefs.copy(style = st)) },
                            label = { Text(st.label) },
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    "Thickness",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(4, 6, 8, 10).forEach { t ->
                        FilterChip(
                            selected = prefs.thicknessDp == t,
                            onClick = { AppState.updatePrefs(prefs.copy(thicknessDp = t)) },
                            label = { Text("$t dp") },
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Moving wave", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (prefs.animateWave) "Wave animates while building" else "Wave stays still",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = prefs.animateWave,
                        onCheckedChange = { AppState.updatePrefs(prefs.copy(animateWave = it)) },
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    "Accent color",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AppState.accentChoices.forEach { c ->
                        val sel = c == prefs.color
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable { AppState.updatePrefs(prefs.copy(color = c)) }
                                .background(c)
                                .border(
                                    3.dp,
                                    if (sel) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    CircleShape,
                                ),
                        )
                    }
                }
            }

            SectionCard {
                SectionTitle("Terminal")
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Font size", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "${fontSp.roundToInt()} sp",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = fontSp,
                    onValueChange = { AppState.updateFontSp(it) },
                    valueRange = 8f..28f,
                    steps = 19,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Phone storage: open the Terminal and run  setup-storage . Your commands live in the Snippets panel of the Terminal.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        AppState.snippetsReturn = Screen.Settings
                        AppState.screen = Screen.Snippets
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Manage snippets")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { AppState.screen = Screen.Keys },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Trusted host keys")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        context.startActivity(Intent(context, TermuxActivity::class.java))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Open classic Termux terminal")
                }
            }
        }
    }
}
