package com.corelearnly.brain.core

/**
 * How a call failed, in the terms the UI acts on (the spec's rules):
 * 401 bad token → refresh, then sign out. 503 / network → retry, never sign
 * out. 404 also means "not yours". 409 is a conflict such as a cycle.
 */
class ApiError(val status: Int, val code: String, message: String) : Exception(message) {
    enum class Kind { Unauthorized, Unavailable, NotFound, Conflict, Invalid, Unknown }

    val kind: Kind = when (status) {
        0 -> Kind.Unavailable
        401 -> Kind.Unauthorized
        404 -> Kind.NotFound
        409 -> Kind.Conflict
        400, 422 -> Kind.Invalid
        429, 502, 503, 504 -> Kind.Unavailable
        else -> Kind.Unknown
    }

    /** Worth trying again later without the user changing anything. */
    val retryable: Boolean get() = kind == Kind.Unavailable || kind == Kind.Unknown

    override fun toString() = "ApiError($status $code: $message)"
}
