package com.corelearnly.brain.domain

import com.corelearnly.brain.api.models.Effort
import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.api.models.RankedItem

/**
 * The optional 1-3-5 board (website domain/board.ts): one big thing, three
 * medium, five quick wins. A projection over the server's ranked list — a
 * filter, a bucket and a cap. It never computes a score. Moving an item is
 * a view choice kept on the device; it never changes the item's effort.
 */
object Board {
    enum class Bucket(val n: Int, val title: String, val hint: String, val efforts: Set<Effort>) {
        Big(1, "One big thing", "Half a day or more", setOf(Effort.large, Effort.xlarge)),
        Medium(3, "Three medium tasks", "About an hour each", setOf(Effort.medium, Effort.unknown)),
        Quick(5, "Five quick wins", "20 minutes or less", setOf(Effort.tiny, Effort.small)),
    }

    fun bucketOf(e: Effort?): Bucket = Bucket.entries.first { (e ?: Effort.unknown) in it.efforts }

    data class Row(val item: Item, val ranked: RankedItem? = null, val done: Boolean)
    data class Group(val bucket: Bucket, val slots: List<Row>, val overflow: List<Row>)

    fun build(ranked: List<RankedItem>, blocked: Set<String>, doneToday: List<Item>, order: List<String>, moved: Map<String, String>): List<Group> {
        val pos = order.withIndex().associate { it.value to it.index }
        fun bucket(i: Item) = moved[i.id]?.let { m -> Bucket.entries.firstOrNull { it.name == m } } ?: bucketOf(i.effort.`value`)
        return Bucket.entries.map { b ->
            val done = doneToday.filter { bucket(it) == b }.map { Row(it, done = true) }
            val open = ranked.filter { it.item.id !in blocked && bucket(it.item) == b }.map { Row(it.item, it, false) }
            // Stable sort: the server's order survives wherever the user expressed none.
            val rows = (done + open).sortedBy { pos[it.item.id] ?: Int.MAX_VALUE }
            Group(b, rows.take(b.n), rows.drop(b.n))
        }
    }

    data class Move(val order: List<String>, val to: Bucket? = null)

    /** One step up or down; across bucket edges it changes bucket. Null at the board's ends. */
    fun step(groups: List<Group>, id: String, dir: Int): Move? {
        val lists = groups.map { g -> (g.slots + g.overflow).map { it.item.id }.toMutableList() }
        val gi = lists.indexOfFirst { id in it }
        if (gi < 0) return null
        val l = lists[gi]
        val i = l.indexOf(id)
        val j = i + dir
        if (j in l.indices) {
            l[i] = l[j].also { l[j] = l[i] }
            return Move(lists.flatten())
        }
        val gj = gi + dir
        if (gj !in lists.indices) return null
        l.removeAt(i)
        if (dir < 0) lists[gj].add(id) else lists[gj].add(0, id)
        return Move(lists.flatten(), groups[gj].bucket)
    }
}
