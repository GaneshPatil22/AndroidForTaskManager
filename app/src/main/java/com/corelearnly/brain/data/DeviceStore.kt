package com.corelearnly.brain.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.corelearnly.brain.core.BrainJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer

private val Context.deviceStore by preferencesDataStore("brain-device")

@Serializable
data class ReminderPrefs(
    val enabled: Boolean = false,
    /** "HH:MM" in the user's timezone. */
    val morningAt: String = "08:00",
    /** A note the evening before each payment. */
    val paymentEve: Boolean = true,
    val eveningAt: String = "20:00",
)

/**
 * Display choices kept on this device. None changes what Brain computes
 * (website app/prefs.ts, theme.ts, reminders.ts).
 */
@Serializable
data class Prefs(
    /** system · light · dark */
    val theme: String = "system",
    /** Show today's ranked list as the 1-3-5 board. A view only. */
    val board: Boolean = false,
    /** The focus/quick timer on Today. */
    val timer: Boolean = true,
    /** Brain's question on Today, hidden on this device. */
    val questionsHidden: Boolean = false,
    val reminders: ReminderPrefs = ReminderPrefs(),
)

/** The 1-3-5 board's manual arrangement, today only. Never reaches Brain. */
@Serializable
data class BoardArrangement(
    val day: String = "",
    val order: List<String> = emptyList(),
    val moved: Map<String, String> = emptyMap(),
)

/** Device-only state, each value one JSON blob in DataStore. */
class DeviceStore(private val context: Context, private val scope: CoroutineScope) {
    private inner class Slot<T>(name: String, private val s: KSerializer<T>, private val initial: T) {
        private val key = stringPreferencesKey(name)
        val flow: StateFlow<T> = context.deviceStore.data
            .map { p -> p[key]?.let { runCatching { BrainJson.decodeFromString(s, it) }.getOrNull() } ?: initial }
            .stateIn(scope, SharingStarted.Eagerly, initial)

        fun update(f: (T) -> T) {
            scope.launch {
                context.deviceStore.edit { p ->
                    val cur = p[key]?.let { runCatching { BrainJson.decodeFromString(s, it) }.getOrNull() } ?: initial
                    p[key] = BrainJson.encodeToString(s, f(cur))
                }
            }
        }
    }

    private val prefsSlot = Slot("prefs", Prefs.serializer(), Prefs())
    val prefs: StateFlow<Prefs> = prefsSlot.flow
    fun updatePrefs(f: (Prefs) -> Prefs) = prefsSlot.update(f)

    private val boardSlot = Slot("board", BoardArrangement.serializer(), BoardArrangement())
    val board: StateFlow<BoardArrangement> = boardSlot.flow
    fun updateBoard(f: (BoardArrangement) -> BoardArrangement) = boardSlot.update(f)

    private val timerSlot = Slot("timers", TimerState.serializer(), TimerState())
    val timers: StateFlow<TimerState> = timerSlot.flow
    fun updateTimers(f: (TimerState) -> TimerState) = timerSlot.update(f)

    private val shownSlot = Slot("reminders-shown", kotlinx.serialization.builtins.ListSerializer(String.serializer()), emptyList())
    val remindersShown: StateFlow<List<String>> = shownSlot.flow
    fun markShown(ids: List<String>) = shownSlot.update { (it + ids).takeLast(200) }
}
