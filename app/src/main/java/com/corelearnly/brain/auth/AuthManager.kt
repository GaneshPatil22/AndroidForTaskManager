package com.corelearnly.brain.auth

import android.content.Intent
import com.corelearnly.brain.core.TokenSource
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.ExternalAuthAction
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.handleDeeplinks
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.OTP
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.createSupabaseClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Who is signed in, through Supabase: Google in a Custom Tab, or an email
 * magic link. Both come back to `com.corelearnly.brain://auth-callback`
 * (DECISIONS 2026-11-30). The session is stored on the device and refreshed
 * by supabase-kt; the Brain server verifies the token itself.
 */
class AuthManager(url: String, key: String, private val scope: CoroutineScope) : TokenSource {
    sealed interface State {
        data object Loading : State
        data object SignedOut : State
        data class SignedIn(val email: String?) : State
    }

    val configured = url.isNotBlank() && key.isNotBlank()

    private val supabase: SupabaseClient? = if (!configured) null else createSupabaseClient(url, key) {
        install(Auth) {
            scheme = SCHEME
            host = HOST
            flowType = FlowType.PKCE
            defaultExternalAuthAction = ExternalAuthAction.CustomTabs()
        }
    }

    val state: StateFlow<State> = (supabase?.auth?.sessionStatus?.map { s ->
        when (s) {
            is SessionStatus.Authenticated -> State.SignedIn(s.session.user?.email)
            is SessionStatus.NotAuthenticated -> State.SignedOut
            is SessionStatus.Initializing -> State.Loading
            // A refresh that failed on the network is not a sign-out (503 rule).
            is SessionStatus.RefreshFailure -> State.SignedIn(supabase.auth.currentUserOrNull()?.email)
        }
    } ?: kotlinx.coroutines.flow.flowOf(State.SignedOut))
        .stateIn(scope, SharingStarted.Eagerly, if (configured) State.Loading else State.SignedOut)

    suspend fun signInWithGoogle() {
        supabase!!.auth.signInWith(Google, redirectUrl = REDIRECT)
    }

    suspend fun sendMagicLink(email: String) {
        supabase!!.auth.signInWith(OTP, redirectUrl = REDIRECT) { this.email = email }
    }

    suspend fun signOut() {
        runCatching { supabase?.auth?.signOut() }
        runCatching { supabase?.auth?.clearSession() }
    }

    /** The browser came back with a code: finish signing in. */
    fun handle(intent: Intent) {
        supabase?.handleDeeplinks(intent)
    }

    override suspend fun token(): String? = supabase?.auth?.currentAccessTokenOrNull()

    override suspend fun refresh(): String? {
        val sb = supabase ?: return null
        sb.auth.refreshCurrentSession()
        return sb.auth.currentAccessTokenOrNull()
    }

    override fun unauthorized() {
        scope.launch { signOut() }
    }

    companion object {
        const val SCHEME = "com.corelearnly.brain"
        const val HOST = "auth-callback"
        const val REDIRECT = "$SCHEME://$HOST"
    }
}
