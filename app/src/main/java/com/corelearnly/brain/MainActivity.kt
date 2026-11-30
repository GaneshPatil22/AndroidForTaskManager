package com.corelearnly.brain

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.corelearnly.brain.ui.theme.BrainColors
import com.corelearnly.brain.ui.theme.BrainTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val config = AppConfig.fromBuild()
        setContent {
            BrainTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
                    SkeletonScreen(config, Modifier.padding(padding))
                }
            }
        }
    }
}

/** Placeholder until sign-in lands (A3). Shows which server the build talks to. */
@Composable
private fun SkeletonScreen(config: AppConfig, modifier: Modifier = Modifier) {
    Column(modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Brain", style = MaterialTheme.typography.headlineMedium, color = BrainColors.Ranked)
        Text("Android skeleton · ${BuildConfig.VERSION_NAME}")
        Text("Server: ${config.apiBaseUrl}", style = MaterialTheme.typography.bodySmall)
        val missing = config.missing()
        Text(
            if (missing.isEmpty()) "Settings: all set" else "Missing in secrets.properties: ${missing.joinToString()}",
            color = if (missing.isEmpty()) BrainColors.Committed else MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
