package com.corelearnly.brain.core

import com.corelearnly.brain.api.models.ItemUpdate
import com.corelearnly.brain.api.models.Effort
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class NetworkTest {
    private lateinit var server: MockWebServer
    private var token: String? = "old"
    private var refreshes = 0
    private var signedOut = false
    private var refreshResult: Refresh = Refresh.Fresh("new")
    private val tokens = object : TokenSource {
        override suspend fun token() = token
        override suspend fun refresh(failed: String): Refresh { refreshes++; (refreshResult as? Refresh.Fresh)?.let { token = it.token }; return refreshResult }
        override fun unauthorized() { signedOut = true }
    }

    @Before fun up() { server = MockWebServer(); server.start() }
    @After fun down() { server.close() }

    private fun brain() = Brain(Network.api(server.url("/").toString(), Network.client(tokens, false)))

    @Test fun a401RefreshesOnceThenRetries() = runTest {
        server.enqueue(MockResponse.Builder().code(401).body("""{"code":"unauthorized","message":"x"}""").build())
        server.enqueue(MockResponse.Builder().code(200).body("""{"userId":"6f1c3c8e-0000-4000-8000-000000000000","timezone":"Asia/Kolkata"}""").build())
        val me = brain().call { getMe() }
        assertEquals("Asia/Kolkata", me.timezone)
        assertEquals(1, refreshes)
        assertEquals("Bearer old", server.takeRequest().headers["Authorization"])
        assertEquals("Bearer new", server.takeRequest().headers["Authorization"])
        assertEquals(false, signedOut)
    }

    @Test fun aDeadRefreshTokenSignsOut() = runTest {
        refreshResult = Refresh.Gone
        server.enqueue(MockResponse.Builder().code(401).body("""{"code":"unauthorized","message":"x"}""").build())
        try { brain().call { getMe() }; fail() } catch (e: ApiError) {
            assertEquals(ApiError.Kind.Unauthorized, e.kind)
        }
        assertTrue(signedOut)
    }

    @Test fun aSecond401WithAFreshTokenDoesNotSignOut() = runTest {
        repeat(2) { server.enqueue(MockResponse.Builder().code(401).body("""{"code":"unauthorized","message":"x"}""").build()) }
        try { brain().call { getMe() }; fail() } catch (e: ApiError) {
            assertEquals(ApiError.Kind.Unauthorized, e.kind)
        }
        assertEquals(false, signedOut)
    }

    @Test fun aRefreshThatFailsOnTheNetworkDoesNotSignOut() = runTest {
        refreshResult = Refresh.Unavailable
        server.enqueue(MockResponse.Builder().code(401).body("""{"code":"unauthorized","message":"x"}""").build())
        runCatching { brain().call { getMe() } }
        assertEquals(false, signedOut)
    }

    @Test fun aRequestWithoutATokenNeverTriesToRefresh() = runTest {
        token = null
        server.enqueue(MockResponse.Builder().code(401).body("""{"code":"unauthorized","message":"x"}""").build())
        runCatching { brain().call { getMe() } }
        assertEquals(0, refreshes)
        assertEquals(false, signedOut)
    }

    @Test fun a503NeverSignsOut() = runTest {
        server.enqueue(MockResponse.Builder().code(503).body("""{"code":"jwks_unavailable","message":"later"}""").build())
        try { brain().call { getMe() }; fail() } catch (e: ApiError) {
            assertEquals(ApiError.Kind.Unavailable, e.kind)
            assertTrue(e.retryable)
        }
        assertEquals(false, signedOut)
        assertEquals(0, refreshes)
    }

    @Test fun onlyChangedFieldsAreSent() = runTest {
        server.enqueue(MockResponse.Builder().code(400).body("""{"code":"x","message":"y"}""").build())
        runCatching { brain().call { updateItem("01JDQ5Z8X3V7K2M9N4P6R8T0W1", ItemUpdate(effort = Effort.small)) } }
        assertEquals("""{"effort":"small"}""", server.takeRequest().body?.utf8())
    }

    @Test fun problemCodeIsKept() = runTest {
        server.enqueue(MockResponse.Builder().code(409).body("""{"code":"cycle","message":"loop"}""").build())
        try { brain().call { getMe() }; fail() } catch (e: ApiError) {
            assertEquals("cycle", e.code)
            assertEquals(ApiError.Kind.Conflict, e.kind)
        }
    }
}
