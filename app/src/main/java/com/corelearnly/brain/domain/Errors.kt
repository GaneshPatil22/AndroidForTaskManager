package com.corelearnly.brain.domain

import com.corelearnly.brain.core.ApiError

/**
 * What each server error code means, in words a person can act on. The
 * website's src/domain/errors.ts, word for word. A code not listed falls
 * back to the server's own message.
 */
object Errors {
    val TEXT = mapOf(
        "not_scheduled" to "That commitment doesn’t fall on that day.",
        "in_future" to "That day hasn’t come yet.",
        "invalid_move" to "Pick a different day to move it to.",
        "invalid_window" to "The end date can’t be before the start date.",
        "invalid_rule" to "That repeat pattern isn’t complete. Check the days you picked.",
        "invalid_range" to "That range is too long. Brain looks at up to 92 days at a time.",
        "day_out_of_range" to "The big task can only be set for yesterday, today or tomorrow.",
        "item_not_open" to "That item is already finished, so it can’t be the big task.",
        "item_not_actionable" to "Ideas and notes aren’t planned. Make it a task first.",
        "invalid_rollup" to "A month goal can only roll up into a goal for the quarter that contains that month.",
        "conflicting_clear" to "A field was both changed and cleared. Try again.",
        "week_in_past" to "That week has already ended. Plan it for this week or a later one.",
        "day_in_past" to "That day has already passed. Pick today or a later day.",
        "day_outside_week" to "That day isn’t in the week you picked.",
        "invalid_week" to "That isn’t a real week.",
        "planned_for_another_day" to "This is planned for another day. Move its day to today to make it the big task.",
        "not_an_option" to "Pick one of the answers offered.",
        "already_answered" to "You already answered this one. To change it, edit the item.",
        "one_target" to "A comment belongs to exactly one item, goal or commitment.",
        "empty_body" to "Write something first.",
        "body_too_long" to "That’s over 2,000 characters. Split it into two comments.",
        "empty_note" to "Write a note, or leave it out.",
        "note_too_long" to "A circle’s note can be at most 500 characters.",
        "invalid_target" to "A count is a whole number from 1 to 1,000.",
        "not_a_count_goal" to "This goal isn’t counted. Turn on “Count it” to give it circles.",
        "target_reached" to "Every circle is filled. Raise the target to add more.",
        "target_below_done" to "More circles are filled than that. Empty some first.",
        "duplicate_edge" to "These two are already linked that way.",
        "cycle" to "That would make a loop: each would wait on the other.",
        "self_link" to "An item can’t be linked to itself.",
        "invalid_period" to "A period is a month (2026-11) or a quarter (2026-Q4).",
        "invalid_timezone" to "That timezone isn’t one Brain knows.",
    )

    fun forCode(code: String): String? = TEXT[code]

    /** `target_reached` when the count is known. */
    fun targetReached(n: Int) = "All $n done. Raise the target to add more."

    /** A sentence for any failure: the code's text, else the server's message, else a plain fallback. */
    fun message(e: Throwable?, fallback: String = "Something went wrong. Try again."): String = when (e) {
        null -> fallback
        is ApiError -> when {
            e.kind == ApiError.Kind.Unavailable && e.status == 0 -> "Can’t reach Brain. Check your connection and try again."
            e.kind == ApiError.Kind.Unavailable -> "Brain is busy for a moment. Try again shortly."
            e.kind == ApiError.Kind.Unauthorized -> "You’re signed out. Sign in again."
            else -> forCode(e.code) ?: e.message?.takeIf { it.isNotBlank() } ?: fallback
        }
        else -> e.message?.takeIf { it.isNotBlank() } ?: fallback
    }
}
