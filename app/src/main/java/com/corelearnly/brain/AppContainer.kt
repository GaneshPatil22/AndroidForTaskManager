package com.corelearnly.brain

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network as AndroidNetwork
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.corelearnly.brain.auth.AuthManager
import com.corelearnly.brain.core.Brain
import com.corelearnly.brain.core.DiskCache
import com.corelearnly.brain.core.Network
import com.corelearnly.brain.core.QueryClient
import com.corelearnly.brain.data.DeviceStore
import com.corelearnly.brain.data.PlannedStore
import com.corelearnly.brain.data.Repo
import com.corelearnly.brain.outbox.BrainDb
import com.corelearnly.brain.outbox.CaptureOutbox
import com.corelearnly.brain.outbox.CapturePayload
import com.corelearnly.brain.outbox.CommentOutbox
import com.corelearnly.brain.outbox.CommentPayload
import com.corelearnly.brain.outbox.OutboxWorker
import com.corelearnly.brain.outbox.PlanOutbox
import com.corelearnly.brain.outbox.PlanPayload
import com.corelearnly.brain.outbox.RoomStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

/** Everything the app holds, wired once per process. No DI framework. */
class AppContainer(val context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val config = AppConfig.fromBuild()

    val auth = AuthManager(config.supabaseUrl, config.supabasePublishableKey, scope)
    private val http = Network.client(auth, BuildConfig.DEBUG)
    val brain = Brain(Network.api(config.apiBaseUrl, http))

    val db = BrainDb.open(context)
    private val dao = db.dao()
    val captureOutbox = CaptureOutbox(RoomStore(dao, "capture", CapturePayload.serializer()), brain, scope)
    val commentOutbox = CommentOutbox(RoomStore(dao, "comment", CommentPayload.serializer()), brain, scope)
    val planOutbox = PlanOutbox(RoomStore(dao, "planning", PlanPayload.serializer()), brain, scope)
    val outboxes get() = listOf(captureOutbox, commentOutbox, planOutbox)

    val queries = QueryClient(scope, DiskCache(File(context.filesDir, "cache")))
    val repo = Repo(brain, queries, scope, planOutbox)
    val planned = PlannedStore(dao, scope)
    val device = DeviceStore(context, scope)
    val timers = com.corelearnly.brain.data.TimerController(device) { repo.clock.value.today }.apply {
        // A running timer lives in an ongoing notification, with an alarm at its end.
        onChange = { com.corelearnly.brain.notify.TimerNotifier.sync(context, it) }
    }

    private val _foreground = MutableStateFlow(false)
    val foreground: StateFlow<Boolean> = _foreground

    init {
        repo.startClock()
        repo.startEnrichmentWatcher { _foreground.value && auth.state.value is AuthManager.State.SignedIn }
        planned.startRunner(repo)

        // Timers and reminders on the device (notify/): re-arm on start, follow changes.
        scope.launch { device.timers.collect { com.corelearnly.brain.notify.TimerNotifier.sync(context, it) } }
        com.corelearnly.brain.notify.ReminderSync.start(this)
        com.corelearnly.brain.notify.ReminderWorker.schedule(context)

        // Home-screen widgets (widget/): while any is placed, redraw them when the plan, items,
        // commitments or this month's occurrences change; also every 30 min and at midnight.
        com.corelearnly.brain.widget.WidgetSync.start(this)

        // What each outbox's success changes on screen.
        scope.launch { captureOutbox.stored.collect { queries.invalidate("captures") } }
        scope.launch { commentOutbox.stored.collect { queries.invalidate("comments") } }
        scope.launch { planOutbox.stored.collect { queries.invalidate("plan", "items", "archive") } }

        // Signed in: send. Signed out: pause and forget the cached data.
        scope.launch {
            var wasIn = false
            auth.state.collect { s ->
                when (s) {
                    is AuthManager.State.SignedIn -> {
                        outboxes.forEach { it.resume() }
                        if (!wasIn) queries.refreshObserved()
                        wasIn = true
                    }
                    AuthManager.State.SignedOut -> {
                        outboxes.forEach { it.pause() }
                        if (wasIn) queries.clear()
                        wasIn = false
                    }
                    AuthManager.State.Loading -> Unit
                }
            }
        }

        // The network came back: try everything now.
        runCatching {
            context.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: AndroidNetwork) { outboxes.forEach { it.retryNow() } }
            })
        }

        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                _foreground.value = true
                queries.refreshObserved()
                // A 401 paused the outboxes; signed in again (or still), carry on.
                if (auth.state.value is AuthManager.State.SignedIn) outboxes.forEach { if (it.paused) it.resume() }
            }
            override fun onStop(owner: LifecycleOwner) {
                _foreground.value = false
                // Anything still unsent goes on with the app closed.
                if (outboxes.any { it.pendingCount > 0 }) OutboxWorker.schedule(context)
            }
        })
    }

    /** Called after anything is queued, so it is sent even if the app is closed now. */
    fun queued() = OutboxWorker.schedule(context)
}
