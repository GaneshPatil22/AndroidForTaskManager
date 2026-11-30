package com.corelearnly.brain.feature.ideas

import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.api.models.ItemStatus
import com.corelearnly.brain.api.models.ItemType
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import kotlin.math.roundToInt

/** The website's IdeasPage: a filter of /v1/items, nothing ranked. */
object IdeaLogic {
    /** Open ideas, newest first (the server's oldest-first order, reversed). */
    fun ideas(items: List<Item>): List<Item> =
        items.filter { it.status == ItemStatus.open && it.type.`value` == ItemType.idea }.asReversed()

    /** How long ago it was captured, in the user's zone. */
    fun age(createdAt: String, today: DayKey, tz: String): String {
        val at = Days.parseInstant(createdAt) ?: return ""
        val n = Days.between(Days.dayKey(at, tz), today)
        return when {
            n <= 0 -> "today"
            n == 1 -> "yesterday"
            n < 14 -> "$n days ago"
            n < 60 -> "${(n / 7.0).roundToInt()} weeks ago"
            else -> "${(n / 30.0).roundToInt()} months ago"
        }
    }
}
