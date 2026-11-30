package com.corelearnly.brain.core

import com.corelearnly.brain.api.apis.DefaultApi
import com.corelearnly.brain.api.models.Problem
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * One JSON configuration for the wire and the device cache. `explicitNulls =
 * false` means a field the user didn't change is never sent: changing a
 * classified field is a correction Brain learns from (BRIEF §2.4).
 */
val BrainJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = false
    coerceInputValues = true
}

/** Where requests get their Supabase access token. */
interface TokenSource {
    suspend fun token(): String?
    /** Refresh once after a 401. Null when it could not. */
    suspend fun refresh(): String?
    /** The refreshed token was refused too: sign out. */
    fun unauthorized()
}

object Network {
    fun client(tokens: TokenSource, debug: Boolean): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(BearerInterceptor(tokens))
        .authenticator(RefreshOnce(tokens))
        .build()

    fun api(baseUrl: String, client: OkHttpClient): DefaultApi = Retrofit.Builder()
        .baseUrl(baseUrl.trimEnd('/') + "/")
        .client(client)
        .addConverterFactory(BrainJson.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(DefaultApi::class.java)
}

private class BearerInterceptor(private val tokens: TokenSource) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val token = runBlocking { tokens.token() }
        val req = chain.request().newBuilder().apply {
            if (token != null) header("Authorization", "Bearer $token")
        }.build()
        return chain.proceed(req)
    }
}

/** 401: refresh the token once and retry; a second 401 signs out. 503 never does. */
private class RefreshOnce(private val tokens: TokenSource) : Authenticator {
    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.priorResponse != null) {
            tokens.unauthorized()
            return null
        }
        val fresh = runBlocking { runCatching { tokens.refresh() }.getOrNull() }
        if (fresh == null) {
            tokens.unauthorized()
            return null
        }
        return response.request.newBuilder().header("Authorization", "Bearer $fresh").build()
    }
}

/** Runs one generated call and turns any failure into an [ApiError]. */
class Brain(val api: DefaultApi) {
    suspend fun <T> call(block: suspend DefaultApi.() -> retrofit2.Response<T>): T = callWithStatus(block).first

    @Suppress("UNCHECKED_CAST")
    suspend fun <T> callWithStatus(block: suspend DefaultApi.() -> retrofit2.Response<T>): Pair<T, Int> {
        val res = try {
            api.block()
        } catch (e: IOException) {
            throw ApiError(0, "network", e.message ?: "Network error")
        } catch (e: SerializationException) {
            throw ApiError(600, "unreadable", "Brain sent something this app can’t read. Update the app.")
        }
        if (!res.isSuccessful) throw problem(res.code(), res.errorBody()?.string(), res.message())
        return ((res.body() ?: Unit) as T) to res.code()
    }

    companion object {
        fun problem(status: Int, body: String?, fallback: String): ApiError {
            val p = body?.let { runCatching { BrainJson.decodeFromString(Problem.serializer(), it) }.getOrNull() }
            return ApiError(status, p?.code ?: "http_$status", p?.message ?: fallback)
        }
    }
}
