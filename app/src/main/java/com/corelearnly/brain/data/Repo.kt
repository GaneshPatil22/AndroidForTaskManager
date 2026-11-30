package com.corelearnly.brain.data

import com.corelearnly.brain.api.models.Answer
import com.corelearnly.brain.api.models.Archive
import com.corelearnly.brain.api.models.Capture
import com.corelearnly.brain.api.models.CaptureStatus
import com.corelearnly.brain.api.models.ClassifiedCategory
import com.corelearnly.brain.api.models.ClassifiedDate
import com.corelearnly.brain.api.models.ClassifiedEffort
import com.corelearnly.brain.api.models.ClassifiedGoal
import com.corelearnly.brain.api.models.ClassifiedItemType
import com.corelearnly.brain.api.models.Comment
import com.corelearnly.brain.api.models.CommentUpdate
import com.corelearnly.brain.api.models.Commitment
import com.corelearnly.brain.api.models.CommitmentUpdate
import com.corelearnly.brain.api.models.DailyPlan
import com.corelearnly.brain.api.models.DailyPlanConfirm
import com.corelearnly.brain.api.models.DecidedBy
import com.corelearnly.brain.api.models.Edge
import com.corelearnly.brain.api.models.EdgeKind
import com.corelearnly.brain.api.models.Goal
import com.corelearnly.brain.api.models.GoalMark
import com.corelearnly.brain.api.models.GoalMarkUpdate
import com.corelearnly.brain.api.models.GoalUpdate
import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.api.models.ItemUpdate
import com.corelearnly.brain.api.models.JournalEntry
import com.corelearnly.brain.api.models.JournalWrite
import com.corelearnly.brain.api.models.Me
import com.corelearnly.brain.api.models.MeUpdate
import com.corelearnly.brain.api.models.NewCommitment
import com.corelearnly.brain.api.models.NewEdge
import com.corelearnly.brain.api.models.NewGoal
import com.corelearnly.brain.api.models.NewGoalMark
import com.corelearnly.brain.api.models.Occurrence
import com.corelearnly.brain.api.models.OccurrenceState
import com.corelearnly.brain.api.models.OccurrenceUpdate
import com.corelearnly.brain.api.models.Plan
import com.corelearnly.brain.api.models.Question
import com.corelearnly.brain.api.models.Review
import com.corelearnly.brain.core.Brain
import com.corelearnly.brain.core.QueryClient
import com.corelearnly.brain.core.Ulid
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.outbox.CommentTarget
import com.corelearnly.brain.outbox.PlanOutbox
import com.corelearnly.brain.outbox.Planning
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import java.time.Instant
import java.time.ZoneId

/** "Now" in the user's zone. `today` rolls over at their midnight. */
data class Clock(val today: DayKey, val now: Instant, val tz: String)

/**
 * Every read and write the screens use: the website's api/queries.ts.
 * Nothing here ranks, scores or classifies; that is always the server's.
 * Writes invalidate what they change, like react-query keys.
 */
class Repo(
    private val brain: Brain,
    val qc: QueryClient,
    private val scope: CoroutineScope,
    private val planning: PlanOutbox,
) {
    // ---------- reads ----------
    val me = qc.get("me", Me.serializer(), persist = true, staleMs = 5 * 60_000) { brain.call { getMe() } }
    val plan = qc.get("plan", Plan.serializer(), persist = true) { brain.call { getPlan() } }
    val archive = qc.get("archive", Archive.serializer(), persist = true) { brain.call { getArchive() } }
    val items = qc.get("items", ListSerializer(Item.serializer()), persist = true) {
        listAll { after -> brain.call { listItems(after = after, limit = 500) }.let { it.items to it.nextCursor } }
    }
    val captures = qc.get("captures", ListSerializer(Capture.serializer()), persist = true) {
        listAll { after -> brain.call { listCaptures(after = after, limit = 500) }.let { it.captures to it.nextCursor } }
    }
    val goals = qc.get("goals", ListSerializer(Goal.serializer()), persist = true) { brain.call { listGoals() }.goals }
    val edges = qc.get("edges", ListSerializer(Edge.serializer()), persist = true) { brain.call { listEdges() }.edges }
    val questions = qc.get("questions", ListSerializer(Question.serializer()), persist = true) { brain.call { listQuestions() }.questions }
    val commitments = qc.get("commitments", ListSerializer(Commitment.serializer()), persist = true) {
        brain.call { listCommitments() }.commitments
    }

    fun occurrences(from: DayKey, through: DayKey) = qc.get("occurrences:$from:$through", ListSerializer(Occurrence.serializer())) {
        brain.call { listOccurrences(from, through) }.occurrences
    }
    fun journal(from: DayKey, through: DayKey) = qc.get("journal:$from:$through", ListSerializer(JournalEntry.serializer())) {
        brain.call { listJournal(from, through) }.propertyEntries
    }
    fun dailyPlans(from: DayKey, through: DayKey) = qc.get("dailyPlans:$from:$through", ListSerializer(DailyPlan.serializer())) {
        brain.call { listDailyPlans(from, through) }.plans
    }
    fun review(from: DayKey, through: DayKey) = qc.get("review:$from:$through", Review.serializer()) {
        brain.call { getReview(from, through) }
    }
    fun comments(target: CommentTarget) = qc.get("comments:${target.key}", ListSerializer(Comment.serializer())) {
        brain.call { listComments(itemId = target.itemId, goalId = target.goalId, commitmentId = target.commitmentId) }.comments
    }
    fun goalMarks(goalId: String) = qc.get("goalMarks:$goalId", ListSerializer(GoalMark.serializer())) {
        brain.call { listGoalMarks(goalId) }.marks
    }

    private suspend fun <T> listAll(page: suspend (String?) -> Pair<List<T>, String?>): List<T> {
        val out = mutableListOf<T>()
        var after: String? = null
        repeat(50) {
            val (rows, next) = page(after)
            out += rows
            if (next == null) return out
            after = next
        }
        return out
    }

    // ---------- the user's clock ----------
    private val _clock = MutableStateFlow(clockNow())
    val clock: StateFlow<Clock> = _clock.asStateFlow()

    fun timezone(): String = me.state.value.data?.timezone ?: ZoneId.systemDefault().id
    private fun clockNow(): Clock = timezone().let { Clock(Days.today(it), Instant.now(), it) }

    /** Ticks every 30 s; a new day refetches the plan. */
    fun startClock() {
        scope.launch {
            while (true) {
                tick()
                delay(30_000)
            }
        }
        scope.launch { me.state.collect { tick() } }
    }

    private fun tick() {
        val before = _clock.value.today
        _clock.value = clockNow()
        if (_clock.value.today != before) qc.invalidate("plan", "archive")
    }

    // ---------- writes ----------
    private fun graph() = qc.invalidate("plan", "items", "edges", "questions", "archive")
    private fun schedule() = qc.invalidate("plan", "commitments", "occurrences", "review", "archive")

    /** Done, skipped or moved, or null to undo. Optimistic on today's plan. */
    suspend fun setOccurrence(id: String, day: DayKey, state: OccurrenceState?, movedTo: DayKey? = null) {
        val before = plan.state.value.data
        if (before != null && before.day == day) {
            plan.setData { p ->
                p?.copy(commitments = p.commitments.map { s ->
                    if (s.commitment.id != id || s.movedFrom != null || s.originalDay != null) s
                    else s.copy(state = state, movedTo = if (state == OccurrenceState.moved) movedTo else null)
                })
            }
        }
        try {
            if (state == null) brain.call { clearOccurrence(id, day) }
            else brain.call { setOccurrence(id, day, OccurrenceUpdate(state = state, movedTo = movedTo)) }
        } catch (e: Throwable) {
            if (before != null) plan.setData { before }
            throw e
        } finally {
            schedule()
        }
    }

    suspend fun createCommitment(c: NewCommitment): Commitment =
        brain.call { createCommitment(c.copy(id = Ulid.next())) }.also { schedule() }

    suspend fun updateCommitment(id: String, u: CommitmentUpdate): Commitment =
        brain.call { updateCommitment(id, u) }.also { schedule() }

    suspend fun deleteCommitment(id: String) {
        brain.call { deleteCommitment(id) }
        schedule()
    }

    /** null deletes the day's entry. */
    suspend fun writeJournal(day: DayKey, body: String?) {
        if (body == null) brain.call { deleteJournal(day) } else brain.call { writeJournal(day, JournalWrite(body)) }
        qc.invalidate("journal", "review")
    }

    /** `proposedItemId` is what Brain showed; picking another is a swap Brain learns from. */
    suspend fun confirmBigTask(day: DayKey, itemId: String, proposedItemId: String?): DailyPlan =
        brain.call { confirmDailyPlan(day, DailyPlanConfirm(itemId = itemId, proposedItemId = proposedItemId)) }
            .also { qc.invalidate("plan", "dailyPlans", "review") }

    /** Sends only what changed. Optimistic: shows at once, put back if refused. */
    suspend fun updateItem(id: String, u: ItemUpdate): Item {
        val beforeItems = items.state.value.data
        val beforePlan = plan.state.value.data
        val beforeQs = questions.state.value.data
        items.setData { l -> l?.map { if (it.id == id) optimistic(it, u) else it } }
        if (beforePlan != null && (u.effort != null || u.type != null || u.category != null || u.title != null)) {
            fun fix(i: Item) = if (i.id == id) optimistic(i, u) else i
            plan.setData { p ->
                p?.copy(
                    next = p.next?.let { it.copy(item = fix(it.item)) },
                    ranked = p.ranked.map { it.copy(item = fix(it.item)) },
                    quickWins = p.quickWins.map { it.copy(item = fix(it.item)) },
                    blocked = p.blocked.map { it.copy(item = fix(it.item)) },
                    plannedToday = p.plannedToday.map(::fix),
                    week = p.week.copy(tasks = p.week.tasks.map { it.copy(item = fix(it.item)) }),
                )
            }
        }
        // Setting the type answers Brain's open question about it.
        if (u.type != null) questions.setData { l -> l?.filterNot { it.itemId == id && it.field == "type" && u.type!!.value in it.options } }
        try {
            return brain.call { updateItem(id, u) }
        } catch (e: Throwable) {
            items.setData { beforeItems }
            plan.setData { beforePlan }
            questions.setData { beforeQs }
            throw e
        } finally {
            graph()
        }
    }

    private fun optimistic(i: Item, u: ItemUpdate): Item {
        var x = i
        u.status?.let { x = x.copy(status = it) }
        u.title?.let { x = x.copy(title = it) }
        u.type?.let { x = x.copy(type = ClassifiedItemType(confidence = 1.0, decidedBy = DecidedBy.user, `value` = it)) }
        u.effort?.let { x = x.copy(effort = ClassifiedEffort(confidence = 1.0, decidedBy = DecidedBy.user, `value` = it)) }
        u.category?.let { x = x.copy(category = ClassifiedCategory(confidence = 1.0, decidedBy = DecidedBy.user, `value` = it)) }
        u.dueAt?.let { x = x.copy(dueAt = ClassifiedDate(confidence = 1.0, decidedBy = DecidedBy.user, `value` = it)) }
        u.goalId?.let { x = x.copy(goal = ClassifiedGoal(confidence = 1.0, decidedBy = DecidedBy.user, `value` = it)) }
        return x
    }

    /** Plans a task through the planning outbox: on the device first, then one PATCH. */
    suspend fun planItem(itemId: String, title: String, p: Planning) {
        planning.enqueue(itemId, title, p)
    }

    suspend fun createGoal(g: NewGoal): Goal = brain.call { createGoal(g.copy(id = Ulid.next())) }.also { qc.invalidate("goals", "review", "plan") }

    suspend fun updateGoal(id: String, u: GoalUpdate): Goal = brain.call { updateGoal(id, u) }.also {
        qc.invalidate("goals", "review")
        graph()
    }

    suspend fun createEdge(from: String, to: String, kind: EdgeKind): Edge =
        brain.call { createEdge(NewEdge(id = Ulid.next(), from = from, to = to, kind = kind)) }.also { graph() }

    suspend fun confirmEdge(id: String): Edge = try { brain.call { confirmEdge(id) } } finally { graph() }

    suspend fun rejectEdge(id: String) {
        val before = edges.state.value.data
        edges.setData { l -> l?.filterNot { it.id == id } }
        try {
            brain.call { rejectEdge(id) }
        } catch (e: Throwable) {
            edges.setData { before }
            throw e
        } finally {
            graph()
        }
    }

    /** The question leaves the list at once; put back if the server refuses (not for 404/409). */
    suspend fun answerQuestion(q: Question, option: String) {
        val beforeQs = questions.state.value.data
        questions.setData { l -> l?.filterNot { it.id == q.id } }
        try {
            brain.call { answerQuestion(q.id, Answer(option)) }
        } catch (e: Throwable) {
            val gone = e is com.corelearnly.brain.core.ApiError && (e.status == 404 || e.status == 409)
            if (!gone) questions.setData { beforeQs }
            throw e
        } finally {
            graph()
        }
    }

    suspend fun updateTimezone(tz: String): Me = brain.call { updateMe(MeUpdate(tz)) }.also {
        me.setData { _ -> it }
        tick()
        graph()
    }

    suspend fun updateComment(target: CommentTarget, id: String, body: String): Comment =
        brain.call { updateComment(id, CommentUpdate(body)) }.also { qc.invalidate("comments:${target.key}") }

    suspend fun deleteComment(target: CommentTarget, id: String) {
        val q = comments(target)
        val before = q.state.value.data
        q.setData { l -> l?.filterNot { it.id == id } }
        try {
            brain.call { deleteComment(id) }
        } catch (e: Throwable) {
            q.setData { before }
            throw e
        } finally {
            qc.invalidate("comments:${target.key}")
        }
    }

    private fun marksChanged(goalId: String) = qc.invalidate("goalMarks:$goalId", "goals", "review")

    suspend fun addGoalMark(goalId: String, day: DayKey?, note: String?): GoalMark = try {
        brain.call { addGoalMark(goalId, NewGoalMark(id = Ulid.next(), day = day, note = note?.ifBlank { null })) }
    } finally { marksChanged(goalId) }

    suspend fun updateGoalMark(goalId: String, markId: String, note: String): GoalMark = try {
        brain.call {
            updateGoalMark(goalId, markId, if (note.isNotBlank()) GoalMarkUpdate(note = note) else GoalMarkUpdate(clear = listOf(GoalMarkUpdate.Clear.note)))
        }
    } finally { marksChanged(goalId) }

    suspend fun deleteGoalMark(goalId: String, markId: String) = try {
        brain.call { deleteGoalMark(goalId, markId) }
    } finally { marksChanged(goalId) }

    // ---------- enrichment ----------
    /** Captures still being organised by Brain: poll while any are. */
    fun enriching(): Boolean = captures.state.value.data?.any { it.status == CaptureStatus.raw || it.status == CaptureStatus.enriching } == true

    /**
     * While a capture is raw or enriching, poll every 1.5 s; when one
     * finishes, the graph changed: refetch it (website useEnrichmentWatcher).
     */
    fun startEnrichmentWatcher(active: () -> Boolean) {
        scope.launch {
            var prev = emptyMap<String, CaptureStatus>()
            captures.state.collect { s ->
                val data = s.data ?: return@collect
                val changed = data.any { c ->
                    val b = prev[c.id]
                    b != null && b != c.status && (c.status == CaptureStatus.enriched || c.status == CaptureStatus.failed)
                }
                prev = data.associate { it.id to it.status }
                if (changed) {
                    graph()
                    // Items are needed off-screen too, by the planned runner.
                    items.refetch()
                }
            }
        }
        scope.launch {
            while (true) {
                delay(1500)
                if (active() && enriching()) captures.await()
            }
        }
    }
}
