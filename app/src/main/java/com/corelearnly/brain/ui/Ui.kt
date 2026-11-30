package com.corelearnly.brain.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.corelearnly.brain.AppContainer
import com.corelearnly.brain.data.Clock
import com.corelearnly.brain.data.Prefs
import com.corelearnly.brain.data.Repo
import com.corelearnly.brain.domain.Errors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Routes. `week` takes an offset in weeks from this one. */
object Routes {
    const val TODAY = "today"
    const val WEEK = "week?offset={offset}"
    fun week(offset: Int = 0) = "week?offset=$offset"
    const val MONTH = "month"
    const val REVIEW = "review"
    const val JOURNAL = "journal"
    const val ARCHIVE = "archive"
    const val GOALS = "goals"
    const val COMMITMENTS = "commitments"
    const val INBOX = "inbox"
    const val IDEAS = "ideas"
    const val ITEMS = "items"
    const val SETTINGS = "settings"
}

/** What any screen can do: the website's toast, item sheet and capture dialog. */
class Ui(
    val app: AppContainer,
    val scope: CoroutineScope,
    val toast: (message: String, actionLabel: String?, action: (() -> Unit)?) -> Unit,
    val openItem: (id: String) -> Unit,
    val openCapture: () -> Unit,
    val openTimers: () -> Unit,
    val navigate: (route: String) -> Unit,
) {
    val repo: Repo get() = app.repo

    fun say(message: String) = toast(message, null, null)
    fun say(message: String, label: String, action: () -> Unit) = toast(message, label, action)

    /**
     * Runs a write. On success says `ok` (if given); on failure says the
     * server code's sentence (BRIEF §7), falling back to `fallback`.
     */
    fun act(fallback: String = "Couldn’t save that.", ok: String? = null, onError: ((Throwable) -> Unit)? = null, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
                if (ok != null) say(ok)
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (onError != null) onError(e) else say(Errors.message(e, fallback))
            }
        }
    }
}

val LocalUi = staticCompositionLocalOf<Ui> { error("No Ui") }

@Composable
fun clock(): Clock {
    val c by LocalUi.current.repo.clock.collectAsStateWithLifecycle()
    return c
}

@Composable
fun prefs(): Prefs {
    val p by LocalUi.current.app.device.prefs.collectAsStateWithLifecycle()
    return p
}
