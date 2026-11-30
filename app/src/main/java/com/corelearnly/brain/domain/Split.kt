package com.corelearnly.brain.domain

/**
 * How a dump becomes captures. Brain makes one item per capture, so the user
 * chooses: the text as it is, or one capture per line. Splits only on line
 * breaks the user typed, dropping list markers; it never interprets the text.
 */
object Split {
    private val MARKER = Regex("^\\s*(?:[-*•·]|\\d+[.)])\\s+")

    fun lines(text: String): List<String> =
        text.split(Regex("\\r?\\n")).map { it.replace(MARKER, "").trim() }.filter { it.isNotEmpty() }

    fun canSplit(text: String): Boolean = lines(text).size > 1
}

const val MAX_CAPTURE_CHARS = 20_000
const val MAX_COMMENT_CHARS = 2_000
