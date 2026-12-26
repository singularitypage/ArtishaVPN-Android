package com.artisha.vpn

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artisha.vpn.core.AppRepository
import com.artisha.vpn.core.ConnectionPhase
import com.artisha.vpn.core.DirectPing
import com.artisha.vpn.core.Telemetry
import com.artisha.vpn.core.VpnController
import com.artisha.vpn.core.VpnRuntime
import com.artisha.vpn.ui.ArtishaRoot
import com.artisha.vpn.ui.theme.Artisha
import com.artisha.vpn.ui.theme.ArtishaTheme
import com.artisha.vpn.updates.AppUpdater
import com.artisha.vpn.vpn.WifiAutoConnectJobService

class MainActivity : ComponentActivity() {
    private var unlocked by mutableStateOf(false)
    private var unlockPromptInFlight = false
    private var lockedInBackground = false
    private val unlockLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        unlockPromptInFlight = false
        if (result.resultCode == Activity.RESULT_OK) {
            unlocked = true
            lockedInBackground = false
        } else {
            finishAndRemoveTask()
        }
    }

    private val tileConsentLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            VpnController.connect(this)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = AppRepository.get(this)
        val settings = repository.currentState().settings
        WifiAutoConnectJobService.sync(this, settings.autoConnectOnWifi)
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (settings.appLock && keyguard != null && keyguard.isDeviceSecure) requestUnlock() else unlocked = true
        setContent {
            if (unlocked) ArtishaRoot(repository) else LockedScreen()
        }
        handleIntent(intent)
    }

    private fun requestUnlock() {
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard == null || !keyguard.isDeviceSecure) {
            unlocked = true
            lockedInBackground = false
            return
        }
        val prompt = keyguard.createConfirmDeviceCredentialIntent(
            "Artisha Connect",
            "Подтвердите личность, чтобы открыть приложение",
        )
        if (prompt == null) {
            unlocked = true
            lockedInBackground = false
            return
        }
        unlockPromptInFlight = true
        unlockLauncher.launch(prompt)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            ACTION_TILE_CONNECT -> {
                intent.action = null
                val consent = VpnService.prepare(this)
                if (consent != null) tileConsentLauncher.launch(consent) else VpnController.connect(this)
            }
            ACTION_WIDGET_TOGGLE -> {
                intent.action = null
                val phase = VpnRuntime.current().phase
                if (phase == ConnectionPhase.CONNECTED || phase == ConnectionPhase.CONNECTING || phase == ConnectionPhase.DISCONNECTING) {
                    VpnController.disconnect(this)
                } else {
                    val consent = VpnService.prepare(this)
                    if (consent != null) tileConsentLauncher.launch(consent) else VpnController.connect(this)
                }
            }
            ACTION_SHORTCUT_CONNECT -> {
                intent.action = null
                val consent = VpnService.prepare(this)
                if (consent != null) tileConsentLauncher.launch(consent) else VpnController.connect(this)
            }
            ACTION_SHORTCUT_DISCONNECT -> {
                intent.action = null
                VpnController.disconnect(this)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Telemetry.requestHeartbeat(this)
        // If the user has just granted "install unknown apps", continue opening the installer.
        AppUpdater.get(this).onHostResumed(this)
        // Refresh the server list immediately after returning to the UI (background polling is paused).
        if (VpnRuntime.current().phase == ConnectionPhase.CONNECTED) {
            VpnController.pingNow(this, userInitiated = false)
        } else {
            DirectPing.kick(this)
        }
    }

    override fun onStart() {
        super.onStart()
        if (lockedInBackground && !unlockPromptInFlight) requestUnlock()
        VpnRuntime.setUiVisible(true)
        DirectPing.onUiStarted(this)
    }

    override fun onStop() {
        if (unlocked && !unlockPromptInFlight && !isChangingConfigurations && AppRepository.get(this).currentState().settings.appLock) {
            lockedInBackground = true
            unlocked = false
        }
        DirectPing.onUiStopped()
        VpnRuntime.setUiVisible(false)
        super.onStop()
    }

    companion object {
        const val ACTION_TILE_CONNECT = "com.artisha.vpn.action.TILE_CONNECT"
        const val ACTION_WIDGET_TOGGLE = "com.artisha.vpn.action.WIDGET_TOGGLE"
        const val ACTION_SHORTCUT_CONNECT = "com.artisha.vpn.action.SHORTCUT_CONNECT"
        const val ACTION_SHORTCUT_DISCONNECT = "com.artisha.vpn.action.SHORTCUT_DISCONNECT"
    }
}

@androidx.compose.runtime.Composable
private fun LockedScreen() {
    ArtishaTheme {
        val colors = Artisha.colors
        Box(
            Modifier.fillMaxSize().background(colors.background).padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Artisha Connect", style = Artisha.type.headline, color = colors.textPrimary)
                Spacer(Modifier.height(14.dp))
                Text("Приложение заблокировано", style = Artisha.type.cardTitle, color = colors.textSecondary)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Подтвердите личность с помощью PIN, графического ключа или биометрии.",
                    style = Artisha.type.bodySmall.copy(fontSize = 13.sp),
                    color = colors.textTertiary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
