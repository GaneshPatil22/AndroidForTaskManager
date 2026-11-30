package com.corelearnly.brain

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.corelearnly.brain.api.models.CaptureSource
import com.corelearnly.brain.auth.AuthManager
import com.corelearnly.brain.feature.auth.SignInScreen
import com.corelearnly.brain.ui.Incoming
import com.corelearnly.brain.ui.Shell
import com.corelearnly.brain.ui.theme.Brain
import com.corelearnly.brain.ui.theme.BrainTheme

class MainActivity : ComponentActivity() {
    private var incoming by mutableStateOf<Incoming?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = (application as BrainApp).container
        handle(intent, app)
        setContent {
            val prefs by app.device.prefs.collectAsStateWithLifecycle()
            val auth by app.auth.state.collectAsStateWithLifecycle()
            BrainTheme(prefs.theme) {
                when (auth) {
                    AuthManager.State.Loading -> Box(Modifier.fillMaxSize().background(Brain.c.bg), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    AuthManager.State.SignedOut -> SignInScreen(app.auth)
                    is AuthManager.State.SignedIn -> Shell(app, incoming) { incoming = null }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent, (application as BrainApp).container)
    }

    private fun handle(intent: Intent?, app: AppContainer) {
        intent ?: return
        when {
            // Back from Google or a magic link: finish signing in.
            intent.data?.scheme == AuthManager.SCHEME -> app.auth.handle(intent)
            // Shared from another app: always one capture (BRIEF §4.2).
            intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true -> {
                val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                val body = listOfNotNull(subject?.takeIf { it.isNotBlank() && text?.contains(it) != true }, text).joinToString("\n")
                if (body.isNotBlank()) incoming = Incoming(body, CaptureSource.share)
            }
            intent.action == ACTION_CAPTURE -> incoming = Incoming(null, CaptureSource.text)
        }
    }

    companion object {
        const val ACTION_CAPTURE = "com.corelearnly.brain.CAPTURE"
    }
}
