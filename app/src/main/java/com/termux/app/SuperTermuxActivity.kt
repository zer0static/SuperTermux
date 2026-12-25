package com.termux.app

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.termux.app.supertermux.AppState
import com.termux.app.supertermux.BuildNotifier
import com.termux.app.supertermux.SuperTermuxApp
import com.termux.app.supertermux.SuperTermuxTheme
import com.termux.shared.android.PermissionUtils
import com.termux.shared.view.KeyboardUtils

/**
 * Primary SuperTermux launcher activity. Hosts the Material 3 Expressive Compose UI and
 * connects it to the real [TermuxService] backend for local PTY sessions.
 */
class SuperTermuxActivity : ComponentActivity(), ServiceConnection {

    private var mBound = false

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        AppState.init(this)
        BuildNotifier.ensureChannels(this)
        AppState.storageRequestHandler = { requestStoragePermission(false) }

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        handleIntent(intent)

        try {
            val serviceIntent = Intent(this, TermuxService::class.java)
            startService(serviceIntent)
            mBound = bindService(serviceIntent, this, 0)
        } catch (e: Exception) {
            Toast.makeText(this, "Unable to start the terminal service", Toast.LENGTH_LONG).show()
        }

        setContent {
            SuperTermuxTheme {
                SuperTermuxApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_TERMINAL, false) == true) {
            intent.removeExtra(EXTRA_OPEN_TERMINAL)
            AppState.openTerminal()
        }
    }

    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
        val service = (binder as? TermuxService.LocalBinder)?.service ?: return
        AppState.onServiceReady(service)

        if (!service.termuxSessions.isEmpty()) {
            AppState.adoptExistingSessions(service)
            AppState.onBootstrapReady()
        } else {
            TermuxInstaller.setupBootstrapIfNeeded(this) {
                AppState.onBootstrapReady()
            }
        }
    }

    override fun onServiceDisconnected(name: ComponentName?) {
        AppState.onServiceDisconnected()
    }

    override fun onResume() {
        super.onResume()
        val view = AppState.activeTerminalView
        if (view != null && view.mEmulator != null) {
            view.setTerminalCursorBlinkerRate(600)
            view.setTerminalCursorBlinkerState(true, true)
        }
    }

    override fun onStop() {
        super.onStop()
        try {
            AppState.activeTerminalView?.setTerminalCursorBlinkerState(false, true)
        } catch (e: Exception) {
            // View may already be detached.
        }
    }

    override fun onDestroy() {
        AppState.activeTerminalView = null
        AppState.storageRequestHandler = null
        if (mBound) {
            try {
                unbindService(this)
            } catch (e: Exception) {
                // ignore
            }
            mBound = false
        }
        super.onDestroy()
    }

    private fun requestStoragePermission(isPermissionCallback: Boolean) {
        Thread {
            // Do not request the permission again when this is just the result callback.
            val requestCode = if (isPermissionCallback) -1 else PermissionUtils.REQUEST_GRANT_STORAGE_PERMISSION
            val granted = PermissionUtils.checkAndRequestLegacyOrManageExternalStoragePermission(
                this, requestCode, !isPermissionCallback,
            )
            if (granted) {
                if (isPermissionCallback) {
                    runOnUiThread {
                        Toast.makeText(this, "Storage access granted", Toast.LENGTH_SHORT).show()
                    }
                }
                TermuxInstaller.setupStorageSymlinks(this)
            } else if (!isPermissionCallback) {
                runOnUiThread {
                    Toast.makeText(this, "Storage access is needed to share files with Termux", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PermissionUtils.REQUEST_GRANT_STORAGE_PERMISSION) {
            requestStoragePermission(true)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PermissionUtils.REQUEST_GRANT_STORAGE_PERMISSION) {
            requestStoragePermission(true)
        }
    }

    /**
     * Send a simple command to the active terminal, if one is connected. Used by the
     * notification and external intents.
     */
    fun sendToActiveSession(text: String) {
        val tab = AppState.active ?: return
        tab.send(text)
    }

    companion object {
        const val EXTRA_OPEN_TERMINAL = "com.termux.supertermux.extra.OPEN_TERMINAL"

        fun newInstance(context: Context): Intent {
            return Intent(context, SuperTermuxActivity::class.java)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_OPEN_TERMINAL, true)
        }

        fun toggleSoftKeyboard(activity: SuperTermuxActivity) {
            if (AppState.activeTerminalView == null) return
            KeyboardUtils.toggleSoftKeyboard(activity)
        }
    }
}
