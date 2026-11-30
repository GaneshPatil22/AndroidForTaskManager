package com.corelearnly.brain.data

import kotlinx.serialization.Serializable

/**
 * Timers run on this device only (website local/timer.ts): focus, break and
 * quick, independent and able to run at once. A running countdown stores
 * its end time, not a ticking number, so nothing is lost while the app sleeps.
 */
enum class TimerMode(val label: String) { Focus("Focus"), Break("Break"), Quick("Quick") }

@Serializable
data class Countdown(
    val label: String,
    val itemId: String? = null,
    val totalSec: Int,
    /** Seconds left while paused or stopped; ignored while running. */
    val leftSec: Int = totalSec,
    /** Epoch ms when it ends, while running; null otherwise. */
    val endsAt: Long? = null,
) {
    val running get() = endsAt != null
    fun secondsLeft(now: Long = System.currentTimeMillis()): Int =
        if (endsAt == null) leftSec else ((endsAt - now + 999) / 1000).toInt().coerceIn(0, totalSec)
}

const val FOCUS_SEC = 25 * 60
const val BREAK_SEC = 5 * 60
const val QUICK_SEC = 10 * 60

fun freshFocus() = Countdown("Focus", totalSec = FOCUS_SEC)
fun freshBreak() = Countdown("Break", totalSec = BREAK_SEC)
fun freshQuick() = Countdown("Quick timer", totalSec = QUICK_SEC)

@Serializable
data class TimerState(
    val view: String = "Focus",
    val focus: Countdown = freshFocus(),
    val brk: Countdown = freshBreak(),
    val quick: Countdown = freshQuick(),
    /** Focus minutes per day, for the record. */
    val focusMinutes: Map<String, Int> = emptyMap(),
) {
    operator fun get(m: TimerMode) = when (m) { TimerMode.Focus -> focus; TimerMode.Break -> brk; TimerMode.Quick -> quick }
    fun with(m: TimerMode, c: Countdown) = when (m) {
        TimerMode.Focus -> copy(focus = c)
        TimerMode.Break -> copy(brk = c)
        TimerMode.Quick -> copy(quick = c)
    }
    val viewMode get() = TimerMode.entries.firstOrNull { it.name == view } ?: TimerMode.Focus
    /** Running countdowns, soonest to end first. */
    fun running() = TimerMode.entries.filter { this[it].running }.sortedBy { this[it].endsAt }
}

object TimerLogic {
    fun start(s: TimerState, m: TimerMode, now: Long): TimerState {
        val c = s[m]
        val left = if (c.leftSec > 0) c.leftSec else c.totalSec
        return s.with(m, c.copy(leftSec = left, endsAt = now + left * 1000L))
    }

    fun pause(s: TimerState, m: TimerMode, now: Long) = s.with(m, s[m].let { it.copy(leftSec = it.secondsLeft(now), endsAt = null) })
    fun reset(s: TimerState, m: TimerMode) = s.with(m, s[m].let { it.copy(leftSec = it.totalSec, endsAt = null) })

    /** Sets up the quick timer. Ignored while it runs. */
    fun setQuick(s: TimerState, label: String, minutes: Int): TimerState {
        if (s.quick.running) return s
        val m = minutes.coerceIn(1, 240)
        return s.copy(quick = Countdown(label.trim().ifEmpty { "Quick timer" }, totalSec = m * 60))
    }

    /** Focus on an item: 25-minute focus for longer work, a quick timer otherwise. */
    fun forItem(s: TimerState, id: String, title: String, minutes: Int, now: Long): TimerState =
        if (minutes >= 25) start(s.copy(view = TimerMode.Focus.name, focus = Countdown("Focus: $title", id, FOCUS_SEC)), TimerMode.Focus, now)
        else start(s.copy(view = TimerMode.Quick.name, quick = Countdown(title, id, minutes.coerceIn(1, 240) * 60)), TimerMode.Quick, now)

    data class Finished(val mode: TimerMode, val label: String, val minutes: Int)

    /** Finishes every countdown whose time is up (focus readies a break, and so on). */
    fun completeDue(s: TimerState, today: String, now: Long): Pair<TimerState, List<Finished>> {
        val due = TimerMode.entries.filter { s[it].running && s[it].secondsLeft(now) == 0 }
        if (due.isEmpty()) return s to emptyList()
        var next = s
        val done = mutableListOf<Finished>()
        for (m in due) {
            val c = s[m]
            done += Finished(m, c.label, c.totalSec / 60)
            when (m) {
                TimerMode.Focus -> {
                    next = next.copy(focus = freshFocus())
                    if (!s.brk.running) next = next.copy(brk = freshBreak())
                    if (s.view == TimerMode.Focus.name) next = next.copy(view = TimerMode.Break.name)
                    next = next.copy(focusMinutes = next.focusMinutes + (today to (next.focusMinutes[today] ?: 0) + c.totalSec / 60))
                }
                TimerMode.Break -> {
                    next = next.copy(brk = freshBreak())
                    if (!s.focus.running) next = next.copy(focus = freshFocus())
                    if (s.view == TimerMode.Break.name) next = next.copy(view = TimerMode.Focus.name)
                }
                TimerMode.Quick -> next = next.copy(quick = c.copy(leftSec = c.totalSec, endsAt = null))
            }
        }
        return next to done
    }
}
