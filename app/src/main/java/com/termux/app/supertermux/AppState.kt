package com.termux.app.supertermux

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.termux.app.TermuxService
import com.termux.view.TerminalView
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

/** App wide state. Lives as long as the process, so terminal tabs survive screen changes. */
object AppState {
    private var appCtx: Context? = null
    private var store: HostStore? = null
    private val main = Handler(Looper.getMainLooper())

    val hosts = mutableStateListOf<Host>()
    val snippets = mutableStateListOf<Snippet>()
    val known = mutableStateMapOf<String, String>()
    val statuses = mutableStateMapOf<String, HostStatus>()
    val sessions = mutableStateListOf<TerminalTab>()

    var active by mutableStateOf<TerminalTab?>(null)
    var screen by mutableStateOf(Screen.Home)
    var snippetsReturn by mutableStateOf(Screen.Home)
    var hostMenu by mutableStateOf<Host?>(null)
    var editingHost by mutableStateOf<Host?>(null)
    var fontSp by mutableFloatStateOf(DEFAULT_FONT_SP)

    var userName by mutableStateOf("")
    var profileOpen by mutableStateOf(false)
    private var profileSkipped = false
    var progressPrefs by mutableStateOf(ProgressPrefs())

    var service: TermuxService? = null
    var bootstrapReady = false
    private var pendingLocalOpen = false
    private val pendingLocalCallbacks = mutableListOf<() -> Unit>()

    var activeTerminalView: TerminalView? = null
    var storageRequestHandler: (() -> Unit)? = null

    const val DEFAULT_FONT_SP = 13f

    val accentChoices = listOf(Color(0xFFBFE6F5), Color(0xFFC9C6FF), Color(0xFFA6F0C6), Color(0xFFFFC9A8))

    val context: Context
        get() = appCtx ?: throw IllegalStateException("AppState.init was not called")

    fun init(ctx: Context) {
        if (appCtx != null) return
        appCtx = ctx.applicationContext
        val s = HostStore(ctx.applicationContext)
        store = s
        hosts.addAll(s.loadHosts())
        snippets.addAll(s.loadSnippets())
        known.putAll(s.loadKnown())

        val o = s.loadSettings()
        userName = o.optString("name", "")
        profileSkipped = o.optBoolean("skipped", false)
        val style = try {
            ProgressStyle.valueOf(o.optString("style", "WavyRing"))
        } catch (e: Exception) {
            ProgressStyle.WavyRing
        }
        progressPrefs = ProgressPrefs(
            style = style,
            thicknessDp = o.optInt("thickness", 6),
            animateWave = o.optBoolean("animate", true),
            color = accentChoices[o.optInt("color", 0).coerceIn(0, accentChoices.size - 1)],
        )
        fontSp = o.optDouble("fontSp", DEFAULT_FONT_SP.toDouble()).toFloat().coerceIn(8f, 28f)
        profileOpen = userName.isBlank() && !profileSkipped
    }

    // ---------------------------------------------------------------- profile and settings

    fun initials(): String {
        val parts = userName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return "ST"
        return parts.take(2).joinToString("") { it.substring(0, 1).uppercase() }
    }

    fun saveUserName(name: String) {
        userName = name.trim()
        profileOpen = false
        persistSettings()
    }

    fun skipProfile() {
        profileSkipped = true
        profileOpen = false
        persistSettings()
    }

    fun updatePrefs(p: ProgressPrefs) {
        progressPrefs = p
        persistSettings()
    }

    fun updateFontSp(value: Float) {
        fontSp = value.coerceIn(8f, 28f)
        persistSettings()
    }

    private fun persistSettings() {
        val o = JSONObject()
        o.put("name", userName)
        o.put("skipped", profileSkipped)
        o.put("style", progressPrefs.style.name)
        o.put("thickness", progressPrefs.thicknessDp)
        o.put("animate", progressPrefs.animateWave)
        o.put("color", accentChoices.indexOf(progressPrefs.color).coerceAtLeast(0))
        o.put("fontSp", fontSp.toDouble())
        store?.saveSettings(o)
    }

    // ---------------------------------------------------------------- hosts

    private val knownHosts = object : KnownHosts {
        override fun get(id: String): String? = known[id]
        override fun put(id: String, fingerprint: String) {
            main.post {
                known[id] = fingerprint
                store?.saveKnown(HashMap(known))
            }
        }
    }

    fun saveHost(host: Host, editingId: String? = null) {
        val idx = if (editingId != null) hosts.indexOfFirst { it.id == editingId } else -1
        if (idx >= 0) {
            hosts[idx] = host.copy(id = editingId!!)
        } else {
            hosts.add(host)
        }
        editingHost = null
        store?.saveHosts(hosts.toList())
        screen = Screen.Home
        probe(hosts.firstOrNull { it.id == (editingId ?: host.id) } ?: host)
    }

    fun deleteHost(host: Host) {
        sessions.filter { it.host?.id == host.id }.forEach { closeSession(it) }
        hosts.removeAll { it.id == host.id }
        statuses.remove(host.id)
        if (editingHost?.id == host.id) editingHost = null
        store?.saveHosts(hosts.toList())
    }

    /** Called after the user answers "y" to "Save this password?" in the terminal. */
    fun saveTypedHost(h: Host, password: String) {
        val enc = SecretBox.encrypt(password)
        val idx = hosts.indexOfFirst {
            it.address.equals(h.address, ignoreCase = true) && it.port == h.port && it.user == h.user
        }
        if (idx >= 0) {
            hosts[idx] = hosts[idx].copy(secretEnc = enc, authType = AuthType.Password)
        } else {
            hosts.add(h.copy(secretEnc = enc, authType = AuthType.Password))
        }
        store?.saveHosts(hosts.toList())
        hosts.lastOrNull { it.address == h.address }?.let { probe(it) }
    }

    fun probeAll() {
        hosts.toList().forEach { probe(it) }
    }

    private fun probe(h: Host) {
        statuses[h.id] = HostStatus(checking = true)
        Thread {
            var res = HostStatus(online = false)
            try {
                val t0 = System.nanoTime()
                Socket().use { s -> s.connect(InetSocketAddress(h.address, h.port), 2500) }
                res = HostStatus(online = true, latencyMs = ((System.nanoTime() - t0) / 1_000_000L).toInt())
            } catch (e: Exception) {
            }
            main.post { statuses[h.id] = res }
        }.start()
    }

    // ---------------------------------------------------------------- local Termux sessions

    fun onServiceReady(svc: TermuxService) {
        service = svc
    }

    fun onServiceDisconnected() {
        service = null
        bootstrapReady = false
    }

    fun adoptExistingSessions(svc: TermuxService) {
        val existing = svc.termuxSessions
        if (existing.isEmpty()) return
        for (ts in existing.toList()) {
            val terminal = ts.getTerminalSession()
            if (sessions.any { it.terminalSession === terminal }) continue
            val tab = TerminalTab.local(ts)
            sessions.add(tab)
        }
        if (active == null) active = sessions.lastOrNull()
    }

    fun onBootstrapReady() {
        bootstrapReady = true
        val callbacks = pendingLocalCallbacks.toList()
        pendingLocalCallbacks.clear()
        callbacks.forEach { it() }
        if (pendingLocalOpen) {
            pendingLocalOpen = false
            openTerminal()
        }
    }

    fun newLocal(): TerminalTab? {
        val svc = service ?: return null
        if (!bootstrapReady) {
            pendingLocalOpen = true
            return null
        }
        val ts = svc.createTermuxSession(null, null, null, null, false, "Local") ?: return null
        val tab = TerminalTab.local(ts)
        sessions.add(tab)
        active = tab
        screen = Screen.Shell
        return tab
    }

    fun openTerminal() {
        if (active != null) {
            screen = Screen.Shell
            return
        }
        val local = sessions.firstOrNull { it.isLocal && it.state != SessionState.Closed }
        if (local != null) {
            active = local
            screen = Screen.Shell
            return
        }
        if (service == null || !bootstrapReady) {
            pendingLocalOpen = true
            return
        }
        newLocal()
    }

    /** Tap on a saved host in Home. Uses the saved password or key. */
    fun connect(h: Host) {
        val existing = sessions.firstOrNull {
            it.host?.id == h.id && it.state != SessionState.Closed
        }
        if (existing != null) {
            active = existing
            screen = Screen.Shell
            return
        }
        startSsh(h)
    }

    /** From the ssh command typed in the local terminal. */
    fun openSsh(user: String, address: String, port: Int) {
        val saved = hosts.firstOrNull {
            it.address.equals(address, ignoreCase = true) && it.port == port &&
                (user.isBlank() || it.user == user)
        }
        val host = saved ?: Host(
            id = UUID.randomUUID().toString(),
            name = address,
            user = user,
            address = address,
            port = port,
        )
        startSsh(host)
    }

    private fun startSsh(h: Host) {
        val secret = SecretBox.decrypt(h.secretEnc).ifEmpty { null }
        val pass = SecretBox.decrypt(h.passphraseEnc)
        val s = TerminalTab.ssh(h, secret, pass, knownHosts) { host, pw -> saveTypedHost(host, pw) }
        sessions.add(s)
        active = s
        screen = Screen.Shell
        s.connect()
    }

    fun closeSession(s: TerminalTab) {
        s.dispose()
        BuildTracker.forget(s)
        sessions.remove(s)
        if (active === s) active = sessions.lastOrNull()
        if (active == null && screen == Screen.Shell) screen = Screen.Home
    }

    fun onTerminalText(tab: TerminalTab) {
        if (active === tab) activeTerminalView?.onScreenUpdated()
    }

    // ---------------------------------------------------------------- clipboard

    fun copyToClipboard(text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("terminal", text))
    }

    fun clipboardText(): String? {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).coerceToText(context).toString()
    }

    // ---------------------------------------------------------------- snippets and known hosts

    fun addSnippet(group: String, text: String) {
        snippets.add(Snippet(UUID.randomUUID().toString(), group, text))
        store?.saveSnippets(snippets.toList())
    }

    fun deleteSnippet(s: Snippet) {
        snippets.removeAll { it.id == s.id }
        store?.saveSnippets(snippets.toList())
    }

    fun forgetKnown(id: String) {
        known.remove(id)
        store?.saveKnown(HashMap(known))
    }
}
