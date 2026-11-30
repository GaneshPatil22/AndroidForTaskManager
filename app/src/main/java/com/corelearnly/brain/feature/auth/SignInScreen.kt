package com.corelearnly.brain.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.corelearnly.brain.auth.AuthManager
import com.corelearnly.brain.ui.components.Banner
import com.corelearnly.brain.ui.components.BannerTone
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.theme.Brain
import kotlinx.coroutines.launch

/**
 * Google in a Custom Tab, or an email magic link. Both return to the app at
 * com.corelearnly.brain://auth-callback. Anonymous sign-in is refused by the
 * server, so it isn't offered.
 */
@Composable
fun SignInScreen(auth: AuthManager) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val c = Brain.c
    Box(Modifier.fillMaxSize().background(c.bg).systemBarsPadding().imePadding(), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().padding(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // The website's mark: two linked rings on ink.
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(androidx.compose.ui.graphics.Color(0xFF1C1B22)), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(com.corelearnly.brain.R.drawable.ic_launcher_foreground), null,
                    Modifier.size(88.dp),
                )
            }
            Text("Brain", style = MaterialTheme.typography.headlineMedium)
            Sub("Dump anything. It organises it, finds what depends on what, and tells you the one thing to do next.")
            if (!auth.configured) {
                Banner("This build has no Supabase settings. Fill in secrets.properties and rebuild.", BannerTone.Danger)
                return@Column
            }
            Spacer(Modifier.padding(4.dp))
            Button(enabled = !busy, onClick = {
                error = null
                scope.launch {
                    busy = true
                    runCatching { auth.signInWithGoogle() }.onFailure { error = it.message ?: "Couldn’t start Google sign-in." }
                    busy = false
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Continue with Google") }
            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = c.line)
            OutlinedTextField(
                email, { email = it.trim() }, label = { Text("Email") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(enabled = !busy && email.contains('@'), onClick = {
                error = null
                scope.launch {
                    busy = true
                    runCatching { auth.sendMagicLink(email) }
                        .onSuccess { sent = email }
                        .onFailure { error = it.message ?: "Couldn’t send the link." }
                    busy = false
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Email me a sign-in link") }
            if (sent != null) Banner("Check $sent. Open the link on this phone to sign in.", BannerTone.Info)
            if (error != null) Banner(error!!, BannerTone.Danger)
        }
    }
}
