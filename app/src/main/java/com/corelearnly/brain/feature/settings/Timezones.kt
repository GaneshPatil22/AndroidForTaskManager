package com.corelearnly.brain.feature.settings

import java.time.ZoneId

/**
 * The timezone list for Settings (website features/settings/timezones.ts).
 * The user's own zone is always an option, even when this phone's list
 * lacks it, so the picker never shows someone else's zone as theirs.
 */
object Timezones {
    /** Region zones people pick (Asia/Kolkata), not Etc/GMT+5 or SystemV leftovers. */
    fun supported(all: Collection<String> = ZoneId.getAvailableZoneIds()): List<String> =
        all.filter { z ->
            z == "UTC" || ('/' in z && PREFIXES.any { z.startsWith("$it/") })
        }.sorted()

    fun options(current: String?, supported: List<String>): List<String> =
        if (current != null && current !in supported) (supported + current).sorted() else supported

    /** Case-insensitive; spaces match underscores, words in any order. */
    fun search(zones: List<String>, query: String): List<String> {
        val words = query.trim().lowercase().replace('_', ' ').split(Regex("""[\s/]+""")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return zones
        return zones.filter { z -> val n = display(z).lowercase(); words.all { it in n } }
    }

    fun display(zone: String): String = zone.replace('_', ' ')

    private val PREFIXES = listOf("Africa", "America", "Antarctica", "Arctic", "Asia", "Atlantic", "Australia", "Europe", "Indian", "Pacific")
}
