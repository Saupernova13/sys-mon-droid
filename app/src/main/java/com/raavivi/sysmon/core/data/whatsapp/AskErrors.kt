package com.raavivi.sysmon.core.data.whatsapp

import com.raavivi.sysmon.core.model.WaAskError
import com.raavivi.sysmon.core.model.WaAskJob
import com.raavivi.sysmon.core.net.SysMonJson
import kotlinx.coroutines.CancellationException
import retrofit2.Response
import java.io.IOException

/** Why an Ask call did not give a job (`docs/API.md`, "Ask (admin)"). */
sealed interface AskError {
    /** 409 `busy`: another question runs; [job] is that one, when the body carried it. */
    data class Busy(val job: WaAskJob?) : AskError

    /** 503 `no_model`: no rewrite model is configured. */
    data object NoModel : AskError

    /** 400: the server's own fixed reason (an empty or too long question, a control character). */
    data class Refused(val reason: String) : AskError

    /** 404 on a job: unknown or expired. */
    data object Gone : AskError

    /** 404 "chat search is off". */
    data object Off : AskError

    /** Anything else: the network, a bad body, another status. [message] never carries chat text. */
    data class Failed(val message: String) : AskError
}

/** An Ask call's outcome: the body, or a typed [AskError]. */
sealed interface AskReply<out T> {
    data class Ok<T>(val value: T) : AskReply<T>
    data class Err(val error: AskError) : AskReply<Nothing>
}

/** The text shown when the server's 400 gave no usable reason. */
const val ASK_REFUSED_FALLBACK = "That question was not accepted."

/**
 * The typed error of a failed Ask call from its status and error body. The body is decoded only as an error
 * envelope; nothing in it is logged.
 */
fun askErrorOf(status: Int, raw: String?): AskError {
    val text = raw?.trim().orEmpty()
    val body = text.takeIf { it.startsWith("{") }
        ?.let { runCatching { SysMonJson.decodeFromString(WaAskError.serializer(), it) }.getOrNull() }
    val reason = body?.error?.takeIf { it.isNotBlank() }
        ?: text.takeIf { body == null && it.isNotEmpty() && it.length <= 200 && !it.startsWith("<") && !it.startsWith("{") }
    return when (status) {
        400 -> AskError.Refused(reason ?: ASK_REFUSED_FALLBACK)
        404 -> if (reason != null && reason.contains("search is off", ignoreCase = true)) AskError.Off else AskError.Gone
        409 -> if (body?.code == "busy" || body?.job != null) AskError.Busy(body?.job) else AskError.Failed("HTTP 409")
        503 -> if (body?.code == "no_model") AskError.NoModel else AskError.Failed("HTTP 503")
        else -> AskError.Failed("HTTP $status")
    }
}

/** A 2xx body as Ok; else the typed error read from the error body (read once). Nothing is logged. */
fun <T> askReplyOf(r: Response<T>): AskReply<T> {
    if (r.isSuccessful) return r.body()?.let { AskReply.Ok(it) } ?: AskReply.Err(AskError.Failed("Empty response"))
    val raw = runCatching { r.errorBody()?.string() }.getOrNull()
    return AskReply.Err(askErrorOf(r.code(), raw))
}

/**
 * Runs an Ask call. Unlike the shared safe call this never logs an exception's message: a decoding error can
 * quote the body it choked on, and the body is the answer.
 */
internal suspend fun <T> askCall(block: suspend () -> Response<T>): AskReply<T> = try {
    askReplyOf(block())
} catch (e: CancellationException) {
    throw e
} catch (e: IOException) {
    AskReply.Err(AskError.Failed("Network error"))
} catch (e: Exception) {
    AskReply.Err(AskError.Failed("Unexpected error"))
}
