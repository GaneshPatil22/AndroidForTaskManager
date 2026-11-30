package com.corelearnly.brain.domain

/**
 * Tidies what speech-to-text heard, before the user reviews it. Rules only
 * clean the form of the words: filler dropped, spacing and capitals fixed,
 * and a spoken list split where the speaker said so. They never interpret
 * the text: no types, sizes or dates (BRIEF §2.2). Brain reads the rest.
 */
object VoiceTidy {
    private val FILLER = Regex("\\b(?:u+m+|u+h+|e+r+m*|h+m+|a+h+)\\b[,.]?\\s*", RegexOption.IGNORE_CASE)
    /** Said aloud to start a new item. Kept narrow: "next week" must stay a date. */
    private val SPLIT = Regex("\\s*[,.]?\\s*\\b(?:next task|new task|next item|new item|new line|next line|another task)\\b[,.:]?\\s*", RegexOption.IGNORE_CASE)
    private val STUTTER = Regex("\\b(\\w+)(\\s+\\1\\b)+", RegexOption.IGNORE_CASE)

    fun rules(heard: String): String = heard
        .replace(SPLIT, "\n")
        .lines()
        .map { line ->
            line.replace(FILLER, "")
                .replace(STUTTER, "$1")
                .replace(Regex("\\s+"), " ")
                .trim()
                .trim(',', ';')
                .replaceFirstChar { it.uppercase() }
        }
        .filter { it.isNotEmpty() }
        .joinToString("\n")

    private fun words(s: String) = Regex("[\\p{L}\\p{N}]+").findAll(s.lowercase()).map { it.value }.toList()

    /**
     * Whether a model's tidy-up kept the speaker's words: nearly every word it
     * wrote must have been said, and it must not have dropped much. Otherwise
     * the rules' version is used. This is what stops a model translating
     * "kal" or inventing a deadline.
     */
    fun keepsWords(heard: String, tidied: String): Boolean {
        val said = words(heard)
        val out = words(tidied)
        if (out.isEmpty() || said.isEmpty()) return false
        val saidSet = said.toSet()
        val novel = out.count { it !in saidSet }
        val outSet = out.toSet()
        val dropped = said.filterNot { it in outSet || FILLER.matches(it) || it in setOf("next", "new", "task", "item", "line", "another") }.size
        return novel <= maxOf(1, out.size / 12) && dropped <= maxOf(2, said.size / 5)
    }
}
