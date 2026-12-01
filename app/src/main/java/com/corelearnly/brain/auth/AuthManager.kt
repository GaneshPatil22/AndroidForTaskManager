package com.corelearnly.brain.auth

import android.content.Intent
import com.corelearnly.brain.core.Refresh
import com.corelearnly.brain.core.TokenSource
import io.github.jan.supabase.auth.exception.AuthRestException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

    /** Waits for the saved session to load first, so a cold start never sends a request without one. */
    override suspend fun token(): String? {
        val sb = supabase ?: return null
        runCatching { sb.auth.awaitInitialization() }
        return sb.auth.currentAccessTokenOrNull()
    }

    private val refreshing = Mutex()

    /**
     * One refresh at a time. Supabase rotates refresh tokens, so two refreshes
     * racing would spend the same one twice and end the session. A request
     * whose token was already replaced just retries with the new one.
     */
    override suspend fun refresh(failed: String): Refresh = refreshing.withLock {
        val sb = supabase ?: return Refresh.Gone
        runCatching { sb.auth.awaitInitialization() }
        sb.auth.currentAccessTokenOrNull()?.let { if (it != failed) return Refresh.Fresh(it) }
        if (sb.auth.currentSessionOrNull() == null) return Refresh.Gone
        try {
            sb.auth.refreshCurrentSession()
            sb.auth.currentAccessTokenOrNull()?.let { Refresh.Fresh(it) } ?: Refresh.Unavailable
        } catch (e: AuthRestException) {
            // Supabase refused the refresh token: the session really is over.
            Refresh.Gone
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Refresh.Unavailable
        }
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
