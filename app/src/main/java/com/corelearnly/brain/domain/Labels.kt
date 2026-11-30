package com.corelearnly.brain.domain

import com.corelearnly.brain.api.models.Category
import com.corelearnly.brain.api.models.CommitmentKind
import com.corelearnly.brain.api.models.DecidedBy
import com.corelearnly.brain.api.models.EdgeKind
import com.corelearnly.brain.api.models.Effort
import com.corelearnly.brain.api.models.ItemType
import com.corelearnly.brain.api.models.Rule
import com.corelearnly.brain.api.models.Weekday

/** The website's domain/labels.ts: the same words on every client. */
object Labels {
    val EFFORT_MINUTES = mapOf(
        Effort.tiny to 5, Effort.small to 20, Effort.medium to 60,
        Effort.large to 240, Effort.xlarge to 960, Effort.unknown to 60,
    )
    val EFFORT_SHORT = mapOf(
        Effort.tiny to "Tiny · 5 min", Effort.small to "Small · 20 min", Effort.medium to "Medium · 1 h",
        Effort.large to "Large · half day", Effort.xlarge to "X-large · days", Effort.unknown to "Unknown",
    )
    /** A size short enough for a chip on a row. */
    val SIZE_CHIP = mapOf(
        Effort.tiny to "5 min", Effort.small to "20 min", Effort.medium to "1 h",
        Effort.large to "half day", Effort.xlarge to "days", Effort.unknown to "unknown",
    )
    /** The sizes a person can pick. `unknown` is Brain's, never a choice. */
    val SIZES = listOf(Effort.tiny, Effort.small, Effort.medium, Effort.large, Effort.xlarge)

    val TYPE = mapOf(
        ItemType.task to "Task", ItemType.idea to "Idea", ItemType.note to "Note",
        ItemType.reminder to "Reminder", ItemType.link to "Link",
    )
    val CATEGORY = mapOf(
        Category.paperwork to "Paperwork", Category.errands to "Errands", Category.communication to "Calls & messages",
        Category.planning to "Planning", Category.deepWork to "Deep work", Category.chores to "Chores",
        Category.money to "Money", Category.learning to "Learning", Category.health to "Health",
    )
    val EDGE_PHRASE = mapOf(
        EdgeKind.blocks to "blocks", EdgeKind.relates to "relates to",
        EdgeKind.duplicate to "is a duplicate of", EdgeKind.serves to "serves",
    )
    val KIND = mapOf(
        CommitmentKind.habit to "Habit", CommitmentKind.ritual to "Ritual",
        CommitmentKind.payment to "Payment", CommitmentKind.block to "Time block",
    )
    val KIND_PLURAL = mapOf(
        CommitmentKind.habit to "Habits", CommitmentKind.ritual to "Rituals",
        CommitmentKind.payment to "Payments", CommitmentKind.block to "Time blocks",
    )
    val KIND_HINT = mapOf(
        CommitmentKind.habit to "Something you do, with a streak. Read 10 pages, move body.",
        CommitmentKind.ritual to "A review or routine that produces something. Sunday review.",
        CommitmentKind.payment to "A dated reminder. Put any amount in the note; it is never added up.",
        CommitmentKind.block to "Time set aside, not a task. Friday 3-hour office block.",
    )
    /** Monday first, as the week is drawn. */
    val WEEKDAYS_MON_FIRST = listOf(
        Weekday.monday, Weekday.tuesday, Weekday.wednesday, Weekday.thursday,
        Weekday.friday, Weekday.saturday, Weekday.sunday,
    )
    /** Sunday first: the order the server returns `weekdays` in. */
    val WEEKDAYS_SUN_FIRST = listOf(Weekday.sunday) + WEEKDAYS_MON_FIRST.dropLast(1)
    val WEEKDAY = mapOf(
        Weekday.sunday to "Sunday", Weekday.monday to "Monday", Weekday.tuesday to "Tuesday",
        Weekday.wednesday to "Wednesday", Weekday.thursday to "Thursday", Weekday.friday to "Friday",
        Weekday.saturday to "Saturday",
    )
    val RULE = mapOf(
        Rule.Kind.daily to "Every day", Rule.Kind.weeklyOn to "Every week on…",
        Rule.Kind.weeklyOnDays to "Days of the week…", Rule.Kind.monthlyOnDay to "Every month on day…",
        Rule.Kind.monthlyOnNthWeekday to "Every month on the nth…",
        Rule.Kind.quarterlyOnNthWeekday to "Every quarter on the nth…",
    )

    data class Decided(val text: String, val long: String, val suggested: Boolean)

    /** Who decided a value: Brain's guess vs "you said". */
    fun decidedBy(d: DecidedBy): Decided = when (d) {
        DecidedBy.user -> Decided("You set", "You set this.", false)
        DecidedBy.t3 -> Decided("You answered", "You answered Brain’s question.", false)
        DecidedBy.t0 -> Decided("Brain’s guess", "Read from your words by rules. A guess until you change it.", true)
        DecidedBy.t1 -> Decided("Brain’s guess", "Brain’s own model guessed this.", true)
        DecidedBy.t2 -> Decided("AI guess", "A general AI model guessed this.", true)
    }

    fun isGuess(d: DecidedBy): Boolean = decidedBy(d).suggested
    /** A model's size guess says "guess" in words (BRIEF §2.3). */
    fun isModelGuess(d: DecidedBy): Boolean = d == DecidedBy.t1 || d == DecidedBy.t2

    fun confidenceWord(c: Double): String = when {
        c >= 0.8 -> "Likely"
        c >= 0.5 -> "Maybe"
        else -> "Unsure"
    }

    fun plural(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"
}
