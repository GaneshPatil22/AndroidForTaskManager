package com.corelearnly.brain.data

/**
 * The only way screens change timers. Each change is saved on the device;
 * `onChange` lets the Android side (ongoing notification, alarm at the end)
 * follow along with the app closed.
 */
class TimerController(private val store: DeviceStore, private val today: () -> String) {
    var onChange: (TimerState) -> Unit = {}

    /** Kept here too, so quick successive changes never read a stale disk value. */
    @Volatile private var cur: TimerState? = null
    fun current(): TimerState = cur ?: store.timers.value

    @Synchronized
    private fun update(f: (TimerState) -> TimerState): TimerState {
        val next = f(current())
        cur = next
        store.updateTimers { next }
        onChange(next)
        return next
    }

    fun view(m: TimerMode) = update { it.copy(view = m.name) }
    fun start(m: TimerMode) = update { TimerLogic.start(it, m, System.currentTimeMillis()) }
    fun pause(m: TimerMode) = update { TimerLogic.pause(it, m, System.currentTimeMillis()) }
    fun reset(m: TimerMode) = update { TimerLogic.reset(it, m) }
    fun setQuick(label: String, minutes: Int) = update { TimerLogic.setQuick(it, label, minutes) }

    /** "Focus" from a ranked row or the big task. */
    fun focusOn(itemId: String, title: String, minutes: Int) =
        update { TimerLogic.forItem(it, itemId, title, minutes, System.currentTimeMillis()) }

    /** Finish whatever is due; returns what finished. */
    @Synchronized
    fun completeDue(): List<TimerLogic.Finished> {
        val (next, done) = TimerLogic.completeDue(current(), today(), System.currentTimeMillis())
        if (done.isNotEmpty()) update { next }
        return done
    }
}
