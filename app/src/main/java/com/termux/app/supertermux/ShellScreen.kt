package com.termux.app.supertermux

import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.termux.shared.view.KeyboardUtils
import com.termux.terminal.TerminalSession
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val CTRL_KEYS = listOf(
    "^C" to "\u0003",
    "^D" to "\u0004",
    "^Z" to "\u001A",
    "^R" to "\u0012",
    "^L" to "\u000C",
    "^A" to "\u0001",
    "^E" to "\u0005",
    "^W" to "\u0017",
    "^_" to "\u001F",
)

@Composable
fun ShellScreen() {
    val session = AppState.active
    if (session == null) {
        LaunchedEffect(Unit) { AppState.openTerminal() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        )
        return
    }

    val context = LocalContext.current
    val handle = session.terminalSession.mHandle
    var ctrl by remember(handle) { mutableStateOf(false) }
    var alt by remember(handle) { mutableStateOf(false) }
    var shift by remember(handle) { mutableStateOf(false) }
    var fn by remember(handle) { mutableStateOf(false) }
    var showSnippets by remember(handle) { mutableStateOf(false) }
    var lastFont by remember(handle) { mutableFloatStateOf(0f) }
    val fontSp = AppState.fontSp

    val viewClient = remember(handle) {
        object : TerminalViewClient {
            override fun onScale(scale: Float): Float {
                if (scale < 0.9f || scale > 1.1f) {
                    AppState.updateFontSp(AppState.fontSp + if (scale > 1f) 1f else -1f)
                    return 1f
                }
                return scale
            }

            override fun onSingleTapUp(e: MotionEvent?) {
                AppState.activeTerminalView?.let { view ->
                    view.requestFocus()
                    KeyboardUtils.showSoftKeyboard(context, view)
                }
            }

            override fun shouldBackButtonBeMappedToEscape(): Boolean = false
            override fun shouldEnforceCharBasedInput(): Boolean = false
            override fun shouldUseCtrlSpaceWorkaround(): Boolean = false
            override fun isTerminalViewSelected(): Boolean = true
            override fun copyModeChanged(copyMode: Boolean) {}

            override fun onKeyDown(keyCode: Int, e: KeyEvent?, session: TerminalSession?): Boolean = false
            override fun onKeyUp(keyCode: Int, e: KeyEvent?): Boolean = false
            override fun onLongPress(event: MotionEvent?): Boolean = false

            override fun readControlKey(): Boolean = ctrl
            override fun readAltKey(): Boolean = alt
            override fun readShiftKey(): Boolean = shift
            override fun readFnKey(): Boolean = fn

            override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession?): Boolean = false

            override fun onEmulatorSet() {
                AppState.activeTerminalView?.let { view ->
                    view.setTerminalCursorBlinkerRate(600)
                    view.setTerminalCursorBlinkerState(true, true)
                }
            }

            override fun logError(tag: String, message: String) {
                Log.e(tag, message)
            }

            override fun logWarn(tag: String, message: String) {
                Log.w(tag, message)
            }

            override fun logInfo(tag: String, message: String) {
                Log.i(tag, message)
            }

            override fun logDebug(tag: String, message: String) {
                Log.d(tag, message)
            }

            override fun logVerbose(tag: String, message: String) {
                Log.v(tag, message)
            }

            override fun logStackTraceWithMessage(tag: String, message: String, e: Exception?) {
                Log.e(tag, message, e)
            }

            override fun logStackTrace(tag: String, e: Exception?) {
                Log.e(tag, "stack trace", e)
            }
        }
    }

    fun send(text: String) {
        if (text.isNotEmpty()) session.send(text)
    }

    fun arrow(c: Char) {
        val emulator = session.terminalSession.getEmulator() ?: AppState.activeTerminalView?.mEmulator
        val appMode = emulator != null && emulator.isCursorKeysApplicationMode()
        send(if (appMode) "\u001BO$c" else "\u001B[$c")
    }

    fun typed(text: String) {
        var t = text
        if (ctrl) {
            ctrl = false
            if (t.length == 1) {
                val lc = t[0].lowercaseChar()
                if (lc in 'a'..'z') t = (lc.code and 0x1f).toChar().toString()
            }
        }
        send(t)
    }

    fun focusKeyboard() {
        val view = AppState.activeTerminalView ?: return
        view.requestFocus()
        KeyboardUtils.showSoftKeyboard(context, view)
    }

    fun copyTranscript() {
        val em = AppState.activeTerminalView?.mEmulator ?: session.terminalSession.getEmulator()
        val text = em?.getScreen()?.getTranscriptText().orEmpty()
        if (text.isNotEmpty()) {
            AppState.copyToClipboard(text.takeLast(20000))
        }
    }

    LaunchedEffect(handle) {
        delay(220)
        AppState.activeTerminalView?.requestFocus()
    }

    DisposableEffect(Unit) {
        onDispose {
            AppState.activeTerminalView = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 10.dp),
    ) {
        ShellHeader(
            session = session,
            onCopy = { copyTranscript() },
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF0B0F12)),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    TerminalView(ctx, null).apply {
                        isFocusable = true
                        isFocusableInTouchMode = true
                        setTerminalViewClient(viewClient)
                        setTextSize(AppState.fontSp.roundToInt())
                        attachSession(session.terminalSession)
                        requestFocus()
                        AppState.activeTerminalView = this
                    }
                },
                update = { view ->
                    AppState.activeTerminalView = view
                    view.setTerminalViewClient(viewClient)
                    if (lastFont != fontSp) {
                        view.setTextSize(fontSp.roundToInt())
                        lastFont = fontSp
                    }
                    view.attachSession(session.terminalSession)
                    view.onScreenUpdated()
                },
            )
        }

        Spacer(Modifier.height(8.dp))

        if (showSnippets) {
            SnippetPanel(
                onPaste = { send(it) },
                onRun = { send(it + "\r") },
                onCopy = { AppState.copyToClipboard(it) },
            )
            Spacer(Modifier.height(8.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            KeyCap("Esc", Modifier.weight(1f)) { send("\u001B") }
            KeyCap("Tab", Modifier.weight(1f)) { send("\t") }
            KeyCap("Ctrl", Modifier.weight(1f), selected = ctrl) { ctrl = !ctrl }
            KeyCap("Alt", Modifier.weight(1f), selected = alt) { alt = !alt }
            KeyCap("↑", Modifier.weight(1f)) { arrow('A') }
            KeyCap("↓", Modifier.weight(1f)) { arrow('B') }
            KeyCap("←", Modifier.weight(1f)) { arrow('D') }
            KeyCap("→", Modifier.weight(1f)) { arrow('C') }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            KeyCap("Snippets", selected = showSnippets) { showSnippets = !showSnippets }
            KeyCap("Paste") {
                val text = AppState.clipboardText()
                if (!text.isNullOrEmpty()) {
                    val em = AppState.activeTerminalView?.mEmulator
                    if (em != null) em.paste(text) else send(text)
                }
            }
            KeyCap("Keyboard") { focusKeyboard() }
            KeyCap("Shift", selected = shift) { shift = !shift }
            KeyCap("Fn", selected = fn) { fn = !fn }
            CTRL_KEYS.forEach { (label, code) -> KeyCap(label) { send(code) } }
            KeyCap("^0") { AppState.updateFontSp(AppState.DEFAULT_FONT_SP) }
            KeyCap("A−") { AppState.updateFontSp(AppState.fontSp - 1f) }
            KeyCap("A+") { AppState.updateFontSp(AppState.fontSp + 1f) }
            listOf("~", "/", "|", "-", "_", "\\", "$").forEach { sym -> KeyCap(sym) { typed(sym) } }
        }
    }
}

@Composable
private fun ShellHeader(session: TerminalTab, onCopy: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { AppState.screen = Screen.Home }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Spacer(Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    session.liveTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                val statusText: String
                val statusColor: Color
                when (session.state) {
                    SessionState.Connecting -> {
                        statusText = "Connecting..."
                        statusColor = MaterialTheme.colorScheme.primary
                    }
                    SessionState.Connected -> {
                        statusText = session.subtitle
                        statusColor = Color(0xFF2E9E63)
                    }
                    SessionState.Closed -> {
                        statusText = "Disconnected"
                        statusColor = MaterialTheme.colorScheme.error
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusColor),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            if (session.canReconnect && session.state == SessionState.Closed) {
                FilledTonalButton(
                    onClick = { session.reconnect() },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text("Reconnect")
                }
                Spacer(Modifier.width(4.dp))
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy transcript")
            }
            IconButton(onClick = { AppState.closeSession(session) }) {
                Icon(Icons.Rounded.Close, contentDescription = "Close session")
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AppState.sessions.toList().forEach { s ->
                FilterChip(
                    selected = s === session,
                    onClick = { AppState.active = s },
                    label = { Text(s.liveTitle, maxLines = 1) },
                )
            }
            FilterChip(
                selected = false,
                onClick = { AppState.newLocal() },
                label = { Text("+ New") },
            )
        }
    }
}

@Composable
private fun KeyCap(
    label: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                ),
            )
        }
    }
}

@Composable
private fun SnippetPanel(
    onPaste: (String) -> Unit,
    onRun: (String) -> Unit,
    onCopy: (String) -> Unit,
) {
    var edit by remember { mutableStateOf(false) }
    var newText by remember { mutableStateOf("") }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 250.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (edit) "Copy, delete or add" else "Tap to paste · hold to run",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilterChip(
                    selected = edit,
                    onClick = { edit = !edit },
                    label = { Text(if (edit) "Done" else "Edit") },
                )
            }
            val groups = AppState.snippets.groupBy { it.group }
            for ((group, items) in groups) {
                Spacer(Modifier.height(8.dp))
                Text(
                    group,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                if (!edit) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items.forEach { sn ->
                            Surface(
                                modifier = Modifier.pointerInput(sn.id) {
                                    detectTapGestures(
                                        onTap = { onPaste(sn.text) },
                                        onLongPress = { onRun(sn.text) },
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ) {
                                Text(
                                    sn.text,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items.forEach { sn ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MonoText(
                                    text = sn.text,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    fontSize = 13,
                                )
                                IconButton(onClick = { onCopy(sn.text) }) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy snippet")
                                }
                                IconButton(onClick = { AppState.deleteSnippet(sn) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Delete snippet")
                                }
                            }
                        }
                    }
                }
            }
            if (edit) {
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = newText,
                    onValueChange = { newText = it },
                    label = { Text("New command") },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        val t = newText.trim()
                        if (t.isNotEmpty()) {
                            AppState.addSnippet("Custom", t)
                            newText = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Add snippet")
                }
            }
        }
    }
}
