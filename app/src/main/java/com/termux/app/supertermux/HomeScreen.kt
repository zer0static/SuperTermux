package com.termux.app.supertermux

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen() {
    val hosts = AppState.hosts
    val build = BuildTracker.current
    val prefs = AppState.progressPrefs
    val connected = AppState.sessions.count { it.host != null && it.state == SessionState.Connected }
    val online = hosts.count { AppState.statuses[it.id]?.online == true }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }
    LaunchedEffect(hosts.size) { AppState.probeAll() }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("SuperTermux") },
                subtitle = {
                    if (AppState.userName.isNotBlank()) Text("Hi, ${AppState.userName}") else Text("Terminal workspace")
                },
                actions = {
                    FilledTonalIconButton(
                        onClick = { AppState.profileOpen = true },
                        modifier = Modifier.padding(end = 4.dp),
                    ) {
                        Text(
                            AppState.initials(),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    IconButton(onClick = { AppState.screen = Screen.Settings }) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .padding(top = 4.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { AppState.probeAll() }
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            if (connected > 0) Color(0xFF2E9E63) else MaterialTheme.colorScheme.outline,
                        ),
                )
                Spacer(Modifier.width(7.dp))
                val line = if (hosts.isEmpty()) {
                    "No saved hosts yet · tap to refresh"
                } else {
                    "$connected connected · $online of ${hosts.size} online · tap to refresh"
                }
                Text(
                    line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (build != null) {
                BuildCard(build, prefs, now)
            }

            if (hosts.isEmpty()) {
                EmptyCard()
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        "Saved hosts",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "${hosts.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                hosts.forEach { h ->
                    val hasSession = AppState.sessions.any {
                        it.host?.id == h.id && it.state == SessionState.Connected
                    }
                    HostRow(h, AppState.statuses[h.id], hasSession)
                }
            }

            OutlinedButton(
                onClick = {
                    AppState.editingHost = null
                    AppState.screen = Screen.AddHost
                },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                contentPadding = PaddingValues(vertical = 16.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Add host with a form")
            }
        }
    }

    AppState.hostMenu?.let { host -> HostMenuDialog(host) }
}

private fun formatElapsed(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%dh %02dm".format(s / 3600, (s % 3600) / 60) else "%dm %02ds".format(s / 60, s % 60)
}

@Composable
private fun EmptyCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Connect like in Termux",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                "Open the terminal and type  ssh user@host . The password is asked right there, and you can save it for next time.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = { AppState.openTerminal() },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Open terminal")
            }
            OutlinedButton(
                onClick = {
                    AppState.editingHost = null
                    AppState.screen = Screen.AddHost
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Add host with a form")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BuildCard(job: BuildJob, prefs: ProgressPrefs, now: Long) {
    val progress = job.percent / 100f
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (prefs.style.isRing) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(104.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BuildProgressView(
                            progress = progress,
                            prefs = prefs,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Text(
                            "${job.percent}%",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Running now",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                        )
                        Text(
                            job.command,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                        )
                        Text(
                            job.hostName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            maxLines = 1,
                        )
                        Text(
                            "${job.done} / ${job.total} · ${formatElapsed(now - job.startedAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Running now",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                        )
                        Text(
                            job.command,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                        )
                    }
                    Text(
                        "${job.percent}%",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Text(
                    "${job.hostName} · ${job.done} / ${job.total} · ${formatElapsed(now - job.startedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
                BuildProgressView(
                    progress = progress,
                    prefs = prefs,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp),
                )
            }

            SplitButtonLayout(
                modifier = Modifier.fillMaxWidth(),
                leadingButton = {
                    Button(
                        onClick = { AppState.openTerminal() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Open terminal")
                    }
                },
                trailingButton = {
                    FilledTonalButton(onClick = { BuildTracker.interrupt() }) {
                        Text("Stop")
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HostRow(host: Host, status: HostStatus?, connected: Boolean) {
    val isEmbedded = host.kind == HostKind.Embedded
    val container = if (isEmbedded) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer
    val onContainer = if (isEmbedded) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { AppState.connect(host) },
                onLongClick = { AppState.hostMenu = host },
            ),
        shape = MaterialTheme.shapes.large,
        color = container,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(onContainer.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (isEmbedded) Icons.Rounded.Memory else Icons.Rounded.Dns,
                    contentDescription = null,
                    tint = onContainer,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    host.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = onContainer,
                    maxLines = 1,
                )
                MonoText(
                    text = "${host.user}@${host.address}",
                    modifier = Modifier,
                    maxLines = 1,
                    fontSize = 12,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                val st = status
                if (connected) {
                    Text(
                        "Connected",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF2E9E63),
                    )
                } else if (st == null || st.checking) {
                    Text(
                        "Checking",
                        style = MaterialTheme.typography.labelMedium,
                        color = onContainer.copy(alpha = 0.7f),
                    )
                } else if (st.online) {
                    Text(
                        st.latencyMs?.let { "$it ms" } ?: "Online",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF2E9E63),
                    )
                } else {
                    Text(
                        "Offline",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            IconButton(onClick = { AppState.hostMenu = host }) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = "Host actions",
                    tint = onContainer,
                )
            }
        }
    }
}

@Composable
private fun HostMenuDialog(host: Host) {
    Dialog(onDismissRequest = { AppState.hostMenu = null }) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    host.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                MonoText(
                    text = "${host.user}@${host.address}:${host.port}",
                    modifier = Modifier,
                    maxLines = 1,
                    fontSize = 13,
                )
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = {
                        AppState.hostMenu = null
                        AppState.connect(host)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Connect")
                }
                OutlinedButton(
                    onClick = {
                        AppState.hostMenu = null
                        AppState.editingHost = host
                        AppState.screen = Screen.AddHost
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Edit host")
                }
                OutlinedButton(
                    onClick = {
                        AppState.hostMenu = null
                        AppState.deleteHost(host)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Delete host", color = MaterialTheme.colorScheme.error)
                }
                OutlinedButton(
                    onClick = { AppState.hostMenu = null },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}
