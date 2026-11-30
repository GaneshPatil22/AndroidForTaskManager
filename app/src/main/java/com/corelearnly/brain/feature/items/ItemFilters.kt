package com.corelearnly.brain.feature.items

import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.api.models.ItemStatus
import com.corelearnly.brain.api.models.ItemType

/**
 * All items' filters, the website's ItemsPage word for word: one status at a
 * time (open by default), an optional type (Notes is a shortcut for the note
 * type), and a case-insensitive title search. Newest first is the server's
 * capture order reversed; nothing is ranked or re-sorted beyond that.
 */
data class ItemFilter(
    val status: ItemStatus = ItemStatus.open,
    val type: ItemType? = null,
    val query: String = "",
)

object ItemFilters {
    val STATUSES = listOf(ItemStatus.open, ItemStatus.done, ItemStatus.dropped)

    fun statusLabel(s: ItemStatus) = s.value.replaceFirstChar { it.uppercase() }

    fun apply(items: List<Item>, f: ItemFilter): List<Item> = items.asReversed().filter { i ->
        i.status == f.status &&
            (f.type == null || i.type.`value` == f.type) &&
            (f.query.isEmpty() || i.title.lowercase().contains(f.query.lowercase()))
    }

    fun count(items: List<Item>, s: ItemStatus): Int = items.count { it.status == s }

    /** The Notes button toggles between the note type and all types. */
    fun toggleNotes(f: ItemFilter): ItemFilter = f.copy(type = if (f.type == ItemType.note) null else ItemType.note)
}
