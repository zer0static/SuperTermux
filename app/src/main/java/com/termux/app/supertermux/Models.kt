package com.termux.app.supertermux

import androidx.compose.ui.graphics.Color

enum class HostKind { Server, Embedded }

enum class AuthType { Password, Key }

data class Host(
    val id: String,
    val name: String,
    val user: String,
    val address: String,
    val port: Int = 22,
    val kind: HostKind = HostKind.Server,
    val authType: AuthType = AuthType.Password,
    /** Encrypted password or private key text (see SecretBox). */
    val secretEnc: String = "",
    /** Encrypted key passphrase, optional. */
    val passphraseEnc: String = "",
)

data class HostStatus(
    val checking: Boolean = false,
    val online: Boolean = false,
    val latencyMs: Int? = null,
)

data class Snippet(val id: String, val group: String, val text: String)

data class BuildJob(
    val command: String,
    val hostName: String,
    val percent: Int,
    val done: Int,
    val total: Int,
    val startedAt: Long,
)

enum class ProgressStyle(val label: String, val isRing: Boolean) {
    Bar("Straight", false),
    WavyBar("Wavy bar", false),
    Ring("Circle", true),
    WavyRing("Wavy circle", true),
}

data class ProgressPrefs(
    val style: ProgressStyle = ProgressStyle.WavyRing,
    val thicknessDp: Int = 6,
    val animateWave: Boolean = true,
    val color: Color = Color(0xFFBFE6F5),
)

enum class Screen { Home, Shell, Keys, Snippets, AddHost, Settings }

enum class SessionState { Connecting, Connected, Closed }
