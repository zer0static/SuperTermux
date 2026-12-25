package com.termux.app.supertermux

import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.NonNull
import androidx.annotation.Nullable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.app.TermuxService
import com.termux.shared.termux.shell.command.runner.terminal.TermuxSession
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.common.SecurityUtils
import net.schmizz.sshj.connection.channel.direct.Session
import net.schmizz.sshj.transport.verification.HostKeyVerifier
import net.schmizz.sshj.userauth.UserAuthException
import net.schmizz.sshj.userauth.method.AuthKeyboardInteractive
import net.schmizz.sshj.userauth.method.AuthPassword
import net.schmizz.sshj.userauth.method.PasswordResponseProvider
import net.schmizz.sshj.userauth.password.PasswordFinder
import net.schmizz.sshj.userauth.password.PasswordUtils
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.security.PublicKey
import java.security.Security
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue

/** Trust on first use: the first fingerprint seen for a host is saved, later ones must match. */
interface KnownHosts {
    fun get(id: String): String?
    fun put(id: String, fingerprint: String)
}

data class SshTarget(val user: String, val address: String, val port: Int)

fun parseSshCommand(line: String): SshTarget? {
    val args = line.trim().split(Regex("\\s+"))
    if (args.isEmpty() || args[0] != "ssh") return null
    var port = 22
    var user = ""
    var target: String? = null
    var i = 1
    while (i < args.size) {
        val a = args[i]
        when {
            a == "-p" && i + 1 < args.size -> {
                port = args[i + 1].toIntOrNull() ?: 22
                i++
            }
            a.startsWith("-p") && a.length > 2 -> port = a.substring(2).toIntOrNull() ?: 22
            a == "-l" && i + 1 < args.size -> {
                user = args[i + 1]
                i++
            }
            a == "-i" || a == "-o" || a == "-F" || a == "-J" -> i++
            a.startsWith("-") -> Unit
            target == null -> target = a
        }
        i++
    }
    var host = target ?: return null
    if (host.contains("@")) {
        user = host.substringBefore("@")
        host = host.substringAfter("@")
    }
    if (host.isBlank()) return null
    return SshTarget(user, host, port)
}

/**
 * A single terminal tab. Either a real Termux PTY session or an SSH session rendered by the
 * Termux terminal emulator.
 */
class TerminalTab private constructor(
    val isLocal: Boolean,
    val host: Host?,
    localTermuxSession: TermuxSession?,
    initialSecret: String?,
    private val passphrase: String,
    private val known: KnownHosts?,
    private val onSavePassword: ((Host, String) -> Unit)?,
) : BuildSession {

    private val main = Handler(Looper.getMainLooper())
    val termuxSession: TermuxSession? = localTermuxSession
    private val service: TermuxService? = AppState.service

    var liveTitle by mutableStateOf(host?.name?.ifBlank { host.address } ?: "Local")
    var state by mutableStateOf(if (isLocal) SessionState.Connected else SessionState.Connecting)
    var shellPid: Int = -1
        private set

    override val sessionTitle: String
        get() = liveTitle

    @Volatile
    override var lastCommand: String = ""

    private val sessionClient = TabSessionClient()

    val terminalSession: TerminalSession

    // ---- SSH state ----
    private enum class InMode { None, Shell, Password, Line, Key }

    @Volatile
    private var mode = InMode.None
    @Volatile
    private var closedByUser = false
    @Volatile
    private var client: SSHClient? = null
    @Volatile
    private var shell: Session.Shell? = null
    @Volatile
    private var cols = 80
    @Volatile
    private var rows = 24
    @Volatile
    private var loginUser: String = host?.user ?: ""
    private var savedSecret: String? = initialSecret

    private val writer = Executors.newSingleThreadExecutor()
    private val inputQueue = LinkedBlockingQueue<String>()
    private val inBuf = StringBuilder()
    private val lineBuf = StringBuilder()

    // ---- Local input interception state ----
    private val localLine = StringBuilder()
    private val localCmdLine = StringBuilder()
    private var localEsc = 0

    init {
        if (isLocal) {
            val ts = localTermuxSession!!.getTerminalSession()
            terminalSession = ts
            ts.updateTerminalSessionClient(sessionClient)
            ts.setInputInterceptor(TerminalSession.InputInterceptor { data, offset, count ->
                filterLocalInput(data, offset, count)
            })
            ts.setOutputListener(TerminalSession.OutputListener { data, offset, count ->
                BuildTracker.onText(this, String(data, offset, count, Charsets.UTF_8))
            })
        } else {
            val ext = object : TerminalSession.ExternalSessionClient {
                override fun onWrite(data: ByteArray, offset: Int, count: Int) {
                    send(String(data, offset, count, Charsets.UTF_8))
                }

                override fun onResize(columns: Int, rows: Int, cellWidthPixels: Int, cellHeightPixels: Int) {
                    externalResize(columns, rows)
                }

                override fun onClose() {
                    close()
                }
            }
            terminalSession = TerminalSession(liveTitle, 2000, sessionClient, ext)
            terminalSession.setOutputListener(TerminalSession.OutputListener { data, offset, count ->
                BuildTracker.onText(this, String(data, offset, count, Charsets.UTF_8))
            })
        }
    }

    val subtitle: String
        get() {
            if (isLocal) return "Termux local shell"
            val h = host ?: return ""
            val userPart = if (loginUser.isBlank()) "" else "$loginUser@"
            return userPart + h.address + if (h.port != 22) ":${h.port}" else ""
        }

    val canReconnect: Boolean
        get() = !isLocal

    fun connect() {
        if (isLocal) return
        closedByUser = false
        mode = InMode.None
        main.post { state = SessionState.Connecting }
        writeText("\u001B[2mConnecting to ${host?.address}:${host?.port} ...\u001B[0m\r\n")
        Thread({ doConnect() }, "ssh-${host?.address}").start()
    }

    fun reconnect() {
        if (!isLocal) connect()
    }

    private fun doConnect() {
        val h = host ?: return
        try {
            installBouncyCastle()

            var user = loginUser
            if (user.isBlank()) {
                user = (ask("login as: ", InMode.Line) ?: return abort()).trim()
                if (user.isEmpty()) return abort()
                loginUser = user
            }

            val c = SSHClient()
            c.addHostKeyVerifier(
                Tofu("${h.address}:${h.port}", known) { fp ->
                    writeText("\u001B[2mNew host key trusted: $fp\u001B[0m\r\n")
                },
            )
            c.connectTimeout = 10000
            c.connect(h.address, h.port)
            try {
                c.connection.keepAlive.keepAliveInterval = 15
            } catch (e: Throwable) {
            }
            client = c

            if (!authenticate(c, h, user)) return abort()

            val s = c.startSession()
            s.allocatePTY("xterm-256color", cols, rows, 0, 0, emptyMap())
            val sh = s.startShell()
            shell = sh
            mode = InMode.Shell
            main.post { state = SessionState.Connected }
            readLoop(sh)
        } catch (t: Throwable) {
            fail(t)
        }
    }

    /** Returns true when logged in. Asks for the password in the terminal, up to 3 tries. */
    private fun authenticate(c: SSHClient, h: Host, user: String): Boolean {
        if (h.authType == AuthType.Key) {
            val finder: PasswordFinder? =
                if (passphrase.isEmpty()) null else PasswordUtils.createOneOff(passphrase.toCharArray())
            val keys = c.loadKeys((savedSecret ?: "").trim() + "\n", null, finder)
            c.authPublickey(user, keys)
            return true
        }

        var pw = savedSecret
        var typed = false
        var attempts = 0
        while (attempts < 3) {
            if (pw == null) {
                pw = ask("$user@${h.address}'s password: ", InMode.Password) ?: return false
                typed = true
            }
            try {
                c.auth(
                    user,
                    AuthPassword(PasswordUtils.createOneOff(pw.toCharArray())),
                    AuthKeyboardInteractive(PasswordResponseProvider(PasswordUtils.createOneOff(pw.toCharArray()))),
                )
                savedSecret = pw
                if (typed) offerSave(h, user, pw)
                return true
            } catch (e: UserAuthException) {
                attempts++
                if (attempts < 3) {
                    writeText("Permission denied, please try again.\r\n")
                } else {
                    writeText("\u001B[31mPermission denied (password).\u001B[0m\r\n")
                }
                pw = null
                savedSecret = null
            }
        }
        return false
    }

    private fun offerSave(h: Host, user: String, pw: String) {
        val a = ask("Save this password for next time? (y/n) ", InMode.Key)
        if (a != null && a.equals("y", ignoreCase = true)) {
            val updated = h.copy(user = user)
            main.post { onSavePassword?.invoke(updated, pw) }
            writeText("\u001B[2mSaved. Tap the host on Home to connect without typing.\u001B[0m\r\n")
        }
    }

    private fun abort() {
        writeText("\r\n\u001B[2m[cancelled]\u001B[0m\r\n")
        cleanup()
        main.post { state = SessionState.Closed }
    }

    private fun readLoop(sh: Session.Shell) {
        val reader = InputStreamReader(sh.inputStream, Charsets.UTF_8)
        val buf = CharArray(4096)
        try {
            while (true) {
                val n = reader.read(buf)
                if (n < 0) break
                writeText(String(buf, 0, n))
            }
            if (!closedByUser) writeText("\r\n\u001B[2m[connection closed]\u001B[0m\r\n")
        } catch (t: Throwable) {
            if (!closedByUser) writeText("\r\n\u001B[31m[connection lost: ${t.message}]\u001B[0m\r\n")
        } finally {
            cleanup()
            main.post { state = SessionState.Closed }
        }
    }

    private fun fail(t: Throwable) {
        if (closedByUser) return
        var msg = t.message ?: t.javaClass.simpleName
        if (msg.contains("verify", ignoreCase = true) || msg.contains("host key", ignoreCase = true)) {
            msg = "Host key does not match the saved fingerprint. If the server was reinstalled, remove it in Keys. ($msg)"
        } else if (msg.contains("Auth fail", ignoreCase = true) ||
            msg.contains("Exhausted available authentication", ignoreCase = true)
        ) {
            msg = "Authentication failed. ($msg)"
        }
        writeText("\r\n\u001B[31m$msg\u001B[0m\r\n")
        cleanup()
        main.post { state = SessionState.Closed }
    }

    private fun cleanup() {
        mode = InMode.None
        try {
            shell?.close()
        } catch (e: Throwable) {
        }
        try {
            client?.disconnect()
        } catch (e: Throwable) {
        }
        shell = null
        client = null
    }

    // ---------------------------------------------------------------- prompts in the terminal

    private fun ask(prompt: String, m: InMode): String? {
        inBuf.setLength(0)
        inputQueue.clear()
        writeText(prompt)
        mode = m
        val v = try {
            inputQueue.take()
        } catch (e: InterruptedException) {
            CANCEL
        }
        mode = InMode.None
        return if (v == CANCEL) null else v
    }

    private fun promptInput(text: String) {
        for (ch in text) {
            when {
                mode == InMode.Key && ch >= ' ' -> {
                    writeText("$ch\r\n")
                    inputQueue.offer(ch.toString())
                    return
                }
                ch == '\r' || ch == '\n' -> {
                    val value = inBuf.toString()
                    inBuf.setLength(0)
                    writeText("\r\n")
                    inputQueue.offer(value)
                    return
                }
                ch == '\u0003' -> {
                    inBuf.setLength(0)
                    writeText("^C\r\n")
                    inputQueue.offer(CANCEL)
                    return
                }
                ch == '\u007f' || ch == '\b' -> {
                    if (inBuf.isNotEmpty()) {
                        inBuf.setLength(inBuf.length - 1)
                        if (mode == InMode.Line) writeText("\b \b")
                    }
                }
                ch < ' ' -> Unit
                else -> {
                    inBuf.append(ch)
                    if (mode == InMode.Line) writeText(ch.toString())
                }
            }
        }
    }

    // ---------------------------------------------------------------- input / size

    fun send(text: String) {
        if (text.isEmpty()) return
        if (isLocal) {
            val bytes = text.toByteArray(Charsets.UTF_8)
            terminalSession.write(bytes, 0, bytes.size)
            return
        }
        when (mode) {
            InMode.Shell -> sendToShell(text)
            InMode.None -> if (text.contains('\u0003')) close()
            else -> promptInput(text)
        }
    }

    override fun sendRaw(text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        terminalSession.write(bytes, 0, bytes.size)
    }

    private fun sendToShell(text: String) {
        trackCommand(text)
        val bytes = text.toByteArray(Charsets.UTF_8)
        writer.execute {
            try {
                val out = shell?.outputStream
                if (out != null) {
                    out.write(bytes)
                    out.flush()
                }
            } catch (e: Throwable) {
            }
        }
    }

    private fun trackCommand(text: String) {
        for (ch in text) {
            when {
                ch == '\r' -> {
                    val line = lineBuf.toString().trim()
                    if (line.isNotEmpty()) lastCommand = line
                    lineBuf.setLength(0)
                }
                ch == '\u007f' -> if (lineBuf.isNotEmpty()) lineBuf.setLength(lineBuf.length - 1)
                ch >= ' ' -> lineBuf.append(ch)
            }
        }
    }

    private fun externalResize(columns: Int, rs: Int) {
        if (columns == this.cols && rs == this.rows) return
        this.cols = columns
        this.rows = rs
        val sh = shell
        if (sh != null) {
            writer.execute {
                try {
                    sh.changeWindowDimensions(columns, rs, 0, 0)
                } catch (e: Throwable) {
                }
            }
        }
    }

    // ---------------------------------------------------------------- local input interception

    private fun filterLocalInput(data: ByteArray, offset: Int, count: Int): ByteArray? {
        var changed = false
        val out = ByteArrayOutputStream()
        for (i in 0 until count) {
            val b = data[offset + i]
            val ch = b.toInt().toChar()
            if (localEsc != 0) {
                if (localEsc == 1) {
                    localEsc = if (ch == '[' || ch == 'O') 2 else 0
                } else if (ch in '@'..'~') {
                    localEsc = 0
                }
                out.write(b.toInt())
                continue
            }
            if (ch == '\u001b') {
                localEsc = 1
                out.write(b.toInt())
                continue
            }
            if (ch == '\r' || ch == '\n') {
                val line = localLine.toString()
                localLine.setLength(0)
                val cmd = localCmdLine.toString().trim()
                localCmdLine.setLength(0)
                if (cmd.isNotEmpty()) lastCommand = cmd
                if (handleLocalLine(line)) {
                    changed = true
                    out.write(3) // clear the shell line with Ctrl+C
                } else {
                    out.write(b.toInt())
                }
            } else {
                if (ch == '\u007f' || ch == '\b') {
                    if (localLine.isNotEmpty()) localLine.setLength(localLine.length - 1)
                    if (localCmdLine.isNotEmpty()) localCmdLine.setLength(localCmdLine.length - 1)
                } else if (ch >= ' ') {
                    localLine.append(ch)
                    localCmdLine.append(ch)
                }
                out.write(b.toInt())
            }
        }
        return if (changed) out.toByteArray() else null
    }

    private fun handleLocalLine(line: String): Boolean {
        val t = line.trim()
        if (t == "ssh" || t.startsWith("ssh ")) {
            val target = parseSshCommand(t)
            if (target == null) {
                appendLocalText("usage: ssh [-p port] [user@]host\r\n")
            } else {
                appendLocalText("\u001B[2mOpening SSH to ${target.address} ...\u001B[0m\r\n")
                main.post { AppState.openSsh(target.user, target.address, target.port) }
            }
            return true
        }
        if (t == "setup-storage") {
            appendLocalText("\u001B[2mRequesting storage access ...\u001B[0m\r\n")
            AppState.storageRequestHandler?.invoke()
            return true
        }
        if (t == "help") {
            appendLocalText(
                "SuperTermux local terminal (real Termux shell)\r\n" +
                    "  ssh [-p port] [user@]host   open a native SSH tab\r\n" +
                    "  setup-storage               give the terminal access to phone storage\r\n" +
                    "  termux-setup-storage        Termux storage setup command\r\n" +
                    "  clear / exit                clear the screen / close the shell\r\n",
            )
            return true
        }
        return false
    }

    private fun appendLocalText(text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        terminalSession.appendOutput(bytes, 0, bytes.size)
    }

    private fun writeText(text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        terminalSession.appendOutput(bytes, 0, bytes.size)
    }

    // ---------------------------------------------------------------- close

    fun close() {
        if (isLocal) {
            terminalSession.finishIfRunning()
        } else {
            closedByUser = true
            BuildTracker.forget(this)
            inputQueue.offer(CANCEL)
            Thread { cleanup() }.start()
            main.post { state = SessionState.Closed }
        }
    }

    /** Called by AppState when the tab is removed from the session list. */
    fun dispose() {
        close()
        if (isLocal) {
            val ts = terminalSession
            val svc = service ?: AppState.service
            try {
                svc?.removeTermuxSession(ts)
            } catch (e: Exception) {
            }
        }
    }

    // ---------------------------------------------------------------- session client

    private inner class TabSessionClient : TerminalSessionClient {
        override fun onTextChanged(changedSession: TerminalSession) {
            AppState.onTerminalText(this@TerminalTab)
        }

        override fun onTitleChanged(updatedSession: TerminalSession) {
            val newTitle = updatedSession.title
            if (!newTitle.isNullOrBlank()) liveTitle = newTitle
        }

        override fun onSessionFinished(finishedSession: TerminalSession) {
            state = SessionState.Closed
            if (isLocal) {
                try {
                    termuxSession?.finish()
                } catch (e: Exception) {
                }
            }
        }

        override fun onCopyTextToClipboard(session: TerminalSession, text: String) {
            AppState.copyToClipboard(text)
        }

        override fun onPasteTextFromClipboard(session: TerminalSession?) {
            val text = AppState.clipboardText()
            if (!text.isNullOrEmpty()) {
                AppState.activeTerminalView?.mEmulator?.paste(text)
                    ?: send(text)
            }
        }

        override fun onBell(session: TerminalSession) {}

        override fun onColorsChanged(session: TerminalSession) {
            main.post { AppState.activeTerminalView?.invalidate() }
        }

        override fun onTerminalCursorStateChange(state: Boolean) {
            main.post {
                try {
                    AppState.activeTerminalView?.setTerminalCursorBlinkerState(state, false)
                } catch (e: Exception) {
                }
            }
        }

        override fun setTerminalShellPid(session: TerminalSession, pid: Int) {
            shellPid = pid
            if (isLocal) {
                try {
                    termuxSession?.getExecutionCommand()?.mPid = pid
                } catch (e: Exception) {
                }
            }
        }

        override fun getTerminalCursorStyle(): Integer? = null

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

        override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {
            Log.e(tag, message, e)
        }

        override fun logStackTrace(tag: String, e: Exception) {
            Log.e(tag, "stack trace", e)
        }

        override fun hasLogLevelDebug(): Boolean = false

        override fun hasLogLevelVerbose(): Boolean = false
    }

    // ---------------------------------------------------------------- helpers

    private class Tofu(
        private val id: String,
        private val known: KnownHosts?,
        private val onNew: (String) -> Unit,
    ) : HostKeyVerifier {
        override fun verify(hostname: String?, port: Int, key: PublicKey?): Boolean {
            if (key == null) return false
            val fp = SecurityUtils.getFingerprint(key)
            val saved = known?.get(id)
            return if (saved == null) {
                known?.put(id, fp)
                onNew(fp)
                true
            } else {
                saved == fp
            }
        }

        override fun findExistingAlgorithms(hostname: String?, port: Int): MutableList<String> = mutableListOf()
    }

    companion object {
        private const val CANCEL = "\u0000cancel"

        @Volatile
        private var bcInstalled = false

        private fun installBouncyCastle() {
            if (bcInstalled) return
            try {
                Security.removeProvider("BC")
                Security.insertProviderAt(BouncyCastleProvider(), 1)
            } catch (e: Throwable) {
            }
            bcInstalled = true
        }

        fun local(termuxSession: TermuxSession): TerminalTab =
            TerminalTab(isLocal = true, host = null, localTermuxSession = termuxSession, initialSecret = null, passphrase = "", known = null, onSavePassword = null)

        fun ssh(
            host: Host,
            secret: String?,
            passphrase: String,
            known: KnownHosts,
            onSavePassword: (Host, String) -> Unit,
        ): TerminalTab =
            TerminalTab(
                isLocal = false,
                host = host,
                localTermuxSession = null,
                initialSecret = secret,
                passphrase = passphrase,
                known = known,
                onSavePassword = onSavePassword,
            )
    }
}
