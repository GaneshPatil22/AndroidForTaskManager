package com.corelearnly.brain.outbox

import com.corelearnly.brain.core.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToLong

/** `Rejected`: the server refused it as invalid. Kept until the user decides. */
enum class EntryState { Pending, Rejected }

/** One thing waiting to be sent. Its ULID is the idempotency key. */
data class Entry<P>(
    val id: String,
    val payload: P,
    val attempts: Int = 0,
    val nextAttemptAt: Long,
    val state: EntryState = EntryState.Pending,
    val lastError: String? = null,
    /** The server's error code for `lastError`, when it gave one. */
    val lastCode: String? = null,
)

interface EntryStore<P> {
    suspend fun all(): List<Entry<P>>
    suspend fun put(e: Entry<P>)
    suspend fun delete(id: String)
}

class MemoryStore<P> : EntryStore<P> {
    private val rows = linkedMapOf<String, Entry<P>>()
    override suspend fun all() = rows.values.sortedBy { it.id }
    override suspend fun put(e: Entry<P>) { rows[e.id] = e }
    override suspend fun delete(id: String) { rows.remove(id) }
}

/**
 * What the user wrote is written to the device first, then sent (BRIEF
 * §2.5). An entry leaves the store only when the server answers 200/201, or
 * when the user discards one the server refused. A port of the website's
 * outbox/outbox.ts: in order; backoff 500 ms doubling, ±25% jitter, 30 s
 * cap; 400 kept as rejected; 401 pauses until sign-in.
 */
abstract class Outbox<P, R>(
    private val store: EntryStore<P>,
    protected val scope: CoroutineScope,
    protected val now: () -> Long = System::currentTimeMillis,
    private val random: () -> Double = Math::random,
) {
    private val _entries = MutableStateFlow<List<Entry<P>>>(emptyList())
    val entries: StateFlow<List<Entry<P>>> = _entries.asStateFlow()
    private val _stored = MutableSharedFlow<R>(extraBufferCapacity = 64)
    /** What the server returned, once it holds an entry. */
    val stored: SharedFlow<R> = _stored
    private val mutex = Mutex()
    private val ready = CompletableDeferred<Unit>()
    private var timer: Job? = null
    @Volatile var paused = false
        private set

    init {
        scope.launch {
            _entries.value = store.all()
            ready.complete(Unit)
        }
    }

    /** Sends one entry. Must be idempotent on the entry's id. */
    protected abstract suspend fun send(e: Entry<P>): R

    /** A refusal no retry can fix: kept as rejected for the user to see. */
    protected open fun refused(err: Throwable): Boolean = err is ApiError && err.kind == ApiError.Kind.Invalid

    /** Stores an entry and starts sending it. Returns once it is safe on this device. */
    protected suspend fun add(entry: Entry<P>): Entry<P> {
        ready.await()
        store.put(entry)
        _entries.update { it + entry }
        scope.launch { flush() }
        return entry
    }

    /** Stop sending, e.g. while signed out. Nothing is dropped. */
    fun pause() { paused = true; timer?.cancel() }
    fun resume() { paused = false; scope.launch { flush(force = true) } }

    /** Try everything now, ignoring backoff (e.g. the network came back). */
    fun retryNow() { scope.launch { flush(force = true) } }

    /** The user chose to throw away an entry the server refused. */
    suspend fun discard(id: String) {
        ready.await()
        store.delete(id)
        _entries.update { l -> l.filterNot { it.id == id } }
    }

    val pendingCount: Int get() = _entries.value.count { it.state == EntryState.Pending }

    suspend fun flush(force: Boolean = false) {
        ready.await()
        mutex.withLock { run(force) }
    }

    private suspend fun run(force: Boolean) {
        if (paused) return
        timer?.cancel()
        for (e in _entries.value.toList()) {
            if (paused) return
            if (_entries.value.none { it.id == e.id }) continue
            if (e.state != EntryState.Pending || (!force && e.nextAttemptAt > now())) continue
            try {
                val result = send(e)
                store.delete(e.id)
                _entries.update { l -> l.filterNot { it.id == e.id } }
                _stored.tryEmit(result)
            } catch (err: Throwable) {
                if (err is CancellationException) throw err
                var u = e.copy(attempts = e.attempts + 1, lastCode = (err as? ApiError)?.code)
                when {
                    refused(err) -> u = u.copy(state = EntryState.Rejected, lastError = err.message)
                    err is ApiError && err.kind == ApiError.Kind.Unauthorized -> {
                        u = u.copy(lastError = "Signed out. Sending resumes after you sign in.")
                        paused = true
                    }
                    else -> u = u.copy(lastError = err.message, nextAttemptAt = now() + backoff(u.attempts))
                }
                store.put(u)
                _entries.update { l -> l.map { if (it.id == e.id) u else it } }
                if (paused) return
            }
        }
        scheduleNext()
    }

    fun backoff(attempt: Int): Long {
        val base = minOf(30_000L, 500L shl maxOf(0, attempt - 1).coerceAtMost(16))
        val jitter = 1 + (random() * 0.5 - 0.25)
        return minOf(30_000L, (base * jitter).roundToLong())
    }

    private fun scheduleNext() {
        val pending = _entries.value.filter { it.state == EntryState.Pending }
        if (pending.isEmpty() || paused) return
        val at = pending.minOf { it.nextAttemptAt }
        timer = scope.launch {
            delay(maxOf(0L, at - now()))
            flush()
        }
    }
}
