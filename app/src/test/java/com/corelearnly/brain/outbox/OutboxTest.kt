package com.corelearnly.brain.outbox

import com.corelearnly.brain.core.ApiError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OutboxTest {
    /** A test outbox whose send is scripted per call. */
    private class TestBox(scope: TestScope, val script: MutableList<(String) -> String>, random: () -> Double = { 0.5 }) :
        Outbox<String, String>(MemoryStore(), scope.backgroundScope, { scope.testScheduler.currentTime }, random) {
        val sent = mutableListOf<String>()
        suspend fun put(text: String, id: String) = add(Entry(id, text, nextAttemptAt = now()))
        override suspend fun send(e: Entry<String>): String {
            sent += e.payload
            val step = if (script.isEmpty()) { s: String -> s } else script.removeAt(0)
            return step(e.payload)
        }
    }

    @Test fun sendsInOrderAndLeavesOnSuccess() = runTest {
        val box = TestBox(this, mutableListOf())
        box.pause()
        box.put("a", "01")
        box.put("b", "02")
        box.resume()
        runCurrent()
        assertEquals(listOf("a", "b"), box.sent)
        assertEquals(0, box.entries.value.size)
    }

    @Test fun a400IsKeptAsRejected() = runTest {
        val box = TestBox(this, mutableListOf({ _ -> throw ApiError(400, "bad", "nope") }))
        box.put("a", "01")
        runCurrent()
        val e = box.entries.value.single()
        assertEquals(EntryState.Rejected, e.state)
        assertEquals("bad", e.lastCode)
        // Rejected entries are never retried.
        advanceTimeBy(60_000); runCurrent()
        assertEquals(1, box.sent.size)
    }

    @Test fun a401PausesTheQueueAndKeepsEverything() = runTest {
        val box = TestBox(this, mutableListOf({ _ -> throw ApiError(401, "unauthorized", "x") }))
        box.pause()
        box.put("a", "01")
        box.put("b", "02")
        box.resume()
        runCurrent()
        assertTrue(box.paused)
        assertEquals(listOf("a"), box.sent)
        assertEquals(2, box.entries.value.size)
        assertEquals(EntryState.Pending, box.entries.value[0].state)
    }

    @Test fun networkFailureRetriesWithBackoff() = runTest {
        val box = TestBox(this, mutableListOf({ _ -> throw ApiError(0, "network", "offline") }))
        box.put("a", "01")
        runCurrent()
        assertEquals(1, box.entries.value.single().attempts)
        advanceTimeBy(499); runCurrent()
        assertEquals(1, box.sent.size)
        advanceTimeBy(2); runCurrent()
        assertEquals(2, box.sent.size)
        assertEquals(0, box.entries.value.size)
    }

    @Test fun backoffDoublesWithJitterAndCaps() = runTest {
        val low = TestBox(this, mutableListOf(), random = { 0.0 })
        val high = TestBox(this, mutableListOf(), random = { 0.999999 })
        assertEquals(375, low.backoff(1))          // 500 × 0.75
        assertEquals(625, high.backoff(1))         // 500 × 1.25
        assertEquals(1500, low.backoff(3))         // 2000 × 0.75
        assertEquals(30_000, high.backoff(10))     // capped
        assertEquals(30_000, high.backoff(60))     // no overflow
    }

    @Test fun discardRemovesARejectedEntry() = runTest {
        val box = TestBox(this, mutableListOf({ _ -> throw ApiError(400, "bad", "nope") }))
        box.put("a", "01")
        runCurrent()
        box.discard("01")
        assertEquals(0, box.entries.value.size)
    }
}
