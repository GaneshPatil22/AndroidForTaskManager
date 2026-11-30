package com.corelearnly.brain.outbox

import com.corelearnly.brain.api.models.Capture
import com.corelearnly.brain.api.models.CaptureSource
import com.corelearnly.brain.api.models.Comment
import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.api.models.ItemUpdate
import com.corelearnly.brain.api.models.NewCapture
import com.corelearnly.brain.api.models.NewComment
import com.corelearnly.brain.core.ApiError
import com.corelearnly.brain.core.Brain
import com.corelearnly.brain.core.Ulid
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
data class CapturePayload(val text: String, val source: String = "text", val capturedAt: String)

/** Captures. A capture is never lost, and that starts here, before the server has seen it. */
class CaptureOutbox(
    store: EntryStore<CapturePayload>,
    private val brain: Brain,
    scope: CoroutineScope,
    now: () -> Long = System::currentTimeMillis,
    random: () -> Double = Math::random,
) : Outbox<CapturePayload, Capture>(store, scope, now, random) {
    suspend fun enqueue(text: String, source: CaptureSource = CaptureSource.text): Entry<CapturePayload> {
        val t = now()
        return add(Entry(Ulid.next(t), CapturePayload(text, source.value, Instant.ofEpochMilli(t).toString()), nextAttemptAt = t))
    }

    override suspend fun send(e: Entry<CapturePayload>): Capture = brain.call {
        createCapture(
            NewCapture(
                id = e.id,
                text = e.payload.text,
                source = CaptureSource.entries.firstOrNull { it.value == e.payload.source } ?: CaptureSource.text,
                capturedAt = e.payload.capturedAt,
            ),
        )
    }
}

/** What a comment is written against: exactly one of the three. */
@Serializable
data class CommentTarget(val itemId: String? = null, val goalId: String? = null, val commitmentId: String? = null) {
    val key: String get() = itemId?.let { "item:$it" } ?: goalId?.let { "goal:$it" } ?: "commitment:$commitmentId"
}

@Serializable
data class CommentPayload(val target: CommentTarget, val body: String, val createdAt: String)

/** New comments go through an outbox like captures; edits and deletes are plain requests. */
class CommentOutbox(
    store: EntryStore<CommentPayload>,
    private val brain: Brain,
    scope: CoroutineScope,
    now: () -> Long = System::currentTimeMillis,
) : Outbox<CommentPayload, Comment>(store, scope, now) {
    suspend fun enqueue(target: CommentTarget, body: String): Entry<CommentPayload> {
        val t = now()
        return add(Entry(Ulid.next(t), CommentPayload(target, body, Instant.ofEpochMilli(t).toString()), nextAttemptAt = t))
    }

    override suspend fun send(e: Entry<CommentPayload>): Comment = brain.call {
        val t = e.payload.target
        createComment(NewComment(id = e.id, body = e.payload.body, itemId = t.itemId, goalId = t.goalId, commitmentId = t.commitmentId))
    }

    /** The thing it was on is gone (404): no retry brings it back. */
    override fun refused(err: Throwable) = super.refused(err) || (err is ApiError && err.kind == ApiError.Kind.NotFound)
}

/** Only the planning half of an item edit. Never `dueAt`: a plan is an intention, not a deadline. */
@Serializable
data class Planning(val plannedWeek: String? = null, val plannedDay: String? = null, val clear: List<String>? = null) {
    fun toUpdate() = ItemUpdate(
        plannedWeek = plannedWeek,
        plannedDay = plannedDay,
        clear = clear?.map { c -> ItemUpdate.Clear.entries.first { it.value == c } },
    )
}

@Serializable
data class PlanPayload(val itemId: String, val title: String, val planning: Planning)

/**
 * Planning is one PATCH per item (no batch endpoint). Each sets absolute
 * values, so sending twice changes nothing: safe to queue offline. A refusal
 * (`week_in_past` after waiting) is kept as rejected, never clamped here.
 */
class PlanOutbox(
    store: EntryStore<PlanPayload>,
    private val brain: Brain,
    scope: CoroutineScope,
    now: () -> Long = System::currentTimeMillis,
) : Outbox<PlanPayload, Item>(store, scope, now) {
    suspend fun enqueue(itemId: String, title: String, planning: Planning): Entry<PlanPayload> {
        val t = now()
        return add(Entry(Ulid.next(t), PlanPayload(itemId, title, planning), nextAttemptAt = t))
    }

    override suspend fun send(e: Entry<PlanPayload>): Item = brain.call { updateItem(e.payload.itemId, e.payload.planning.toUpdate()) }

    override fun refused(err: Throwable) = super.refused(err) || (err is ApiError && err.kind == ApiError.Kind.NotFound)
}
