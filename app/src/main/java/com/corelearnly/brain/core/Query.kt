package com.corelearnly.brain.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** What a screen sees of one server read. `data` survives errors and refetches. */
data class QueryState<T>(
    val data: T? = null,
    val error: Throwable? = null,
    val loading: Boolean = false,
    val updatedAt: Long = 0,
) {
    val isInitialLoading get() = data == null && loading
}

/**
 * The last successful responses, kept on the device so the app opens offline
 * with what it had (BRIEF §4.13). Not a sync database: just a copy.
 */
class DiskCache(private val dir: File) {
    init { dir.mkdirs() }
    private fun file(key: String) = File(dir, key.replace(Regex("[^A-Za-z0-9_.-]"), "_") + ".json")
    fun <T> read(key: String, s: KSerializer<T>): T? =
        runCatching { BrainJson.decodeFromString(s, file(key).readText()) }.getOrNull()
    fun <T> write(key: String, s: KSerializer<T>, value: T) {
        runCatching {
            val f = file(key)
            val tmp = File(f.path + ".tmp")
            tmp.writeText(BrainJson.encodeToString(s, value))
            tmp.renameTo(f)
        }
    }
    fun clear() { dir.listFiles()?.forEach { it.delete() } }
}

/**
 * One server read with its state. Like the website's react-query: fetched
 * when first observed or when stale, refetched when invalidated while on
 * screen, retried with backoff when the failure is retryable.
 */
class Query<T> internal constructor(
    val key: String,
    private val scope: CoroutineScope,
    private val staleMs: Long,
    private val disk: DiskCache?,
    private val serializer: KSerializer<T>?,
    private val fetcher: suspend () -> T,
) {
    private val _state = MutableStateFlow(QueryState<T>())
    val state: StateFlow<QueryState<T>> = _state.asStateFlow()
    private var job: Job? = null
    private var again = false
    @Volatile private var stale = true

    init {
        if (disk != null && serializer != null) {
            disk.read(key, serializer)?.let { _state.value = QueryState(data = it, updatedAt = 0) }
        }
    }

    val observed: Boolean get() = _state.subscriptionCount.value > 0

    /** Fetch if nothing fresh is held. Called when a screen starts observing. */
    fun ensureFresh() {
        val s = _state.value
        if (stale || s.data == null || System.currentTimeMillis() - s.updatedAt > staleMs) refetch()
    }

    fun refetch(): Job {
        synchronized(this) {
            job?.let { if (it.isActive) { again = true; return it } }
            val j = scope.launch { run() }
            job = j
            return j
        }
    }

    /** Refetch and wait; returns the data held afterwards. */
    suspend fun await(): T? { refetch().join(); return _state.value.data }

    private suspend fun run() {
        _state.update { it.copy(loading = true) }
        var attempt = 0
        while (true) {
            try {
                val v = withContext(Dispatchers.IO) { fetcher() }
                stale = false
                _state.value = QueryState(data = v, updatedAt = System.currentTimeMillis())
                if (disk != null && serializer != null) withContext(Dispatchers.IO) { disk.write(key, serializer, v) }
                break
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val retry = e is ApiError && e.retryable && attempt < 3
                if (!retry) {
                    _state.update { it.copy(error = e, loading = false) }
                    break
                }
                delay(minOf(30_000L, 500L shl attempt))
                attempt++
            }
        }
        val rerun = synchronized(this) { val a = again; again = false; a }
        if (rerun) { stale = true; run() }
    }

    fun invalidate() {
        stale = true
        if (observed) refetch()
    }

    /** Optimistic change; put back by calling again with the old value. */
    fun setData(transform: (T?) -> T?) {
        _state.update { it.copy(data = transform(it.data)) }
    }

    fun reset() {
        job?.cancel()
        stale = true
        _state.value = QueryState()
    }
}

/** All the reads, keyed `name` or `name:arg:arg`. Invalidation is by name. */
class QueryClient(private val scope: CoroutineScope, private val disk: DiskCache) {
    private val queries = ConcurrentHashMap<String, Query<*>>()

    @Suppress("UNCHECKED_CAST")
    fun <T> get(
        key: String,
        serializer: KSerializer<T>? = null,
        persist: Boolean = false,
        staleMs: Long = 15_000,
        fetch: suspend () -> T,
    ): Query<T> = queries.getOrPut(key) {
        Query(key, scope, staleMs, if (persist) disk else null, serializer, fetch)
    } as Query<T>

    @Suppress("UNCHECKED_CAST")
    fun <T> peek(key: String): Query<T>? = queries[key] as Query<T>?

    fun invalidate(vararg names: String) {
        for ((k, q) in queries) if (names.any { n -> k == n || k.startsWith("$n:") }) q.invalidate()
    }

    /** Back in the foreground: refresh what is on screen. */
    fun refreshObserved() { for (q in queries.values) if (q.observed) q.invalidate() }

    /** Signed out: forget everything, on the device too. */
    fun clear() {
        for (q in queries.values) q.reset()
        queries.clear()
        disk.clear()
    }
}

/** Observe a query from Compose; fetches when first shown or stale. */
@Composable
fun <T> Query<T>.collect(): QueryState<T> {
    LaunchedEffect(this) { ensureFresh() }
    val s by state.collectAsStateWithLifecycle()
    return s
}
