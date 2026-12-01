package com.raavivi.sysmon.core.model

import kotlinx.serialization.Serializable

// Wire shapes of Ask (`/api/whatsapp/chat-search/ask*`, sys-mon #316): a local model answers a question about
// the chat history and cites the conversations it read. The question, the steps and the answer are chat text:
// nothing here is ever logged, stored or put in a URL.

/** `POST .../ask`: the question, 1 to 500 characters. */
@Serializable
data class WaAskReq(val question: String)

/** `GET .../ask`: whether a rewrite model is configured, and the current job (running, or finished and not yet expired). */
@Serializable
data class WaAskStatus(val available: Boolean = false, val job: WaAskJob? = null)

/**
 * One question's run. [state] is `starting`, `running`, `done`, `cancelled` or `failed`; [startedAt] is unix
 * milliseconds; [answer] is null until `done`; [error] is a fixed kind once `failed`. [id] is null only for the
 * phone's own local "starting" job, before the server has answered.
 */
@Serializable
data class WaAskJob(
    val id: Long? = null,
    val state: String = "starting",
    val question: String = "",
    val cancelRequested: Boolean = false,
    val startedAt: Long = 0,
    val elapsedMs: Long = 0,
    val steps: List<WaAskStep> = emptyList(),
    val answer: WaAskAnswer? = null,
    val error: String? = null,
)

/** A tool call of the loop: [tool] is `search`, `open` or `between`; [detail] is the query or the episode it read. */
@Serializable
data class WaAskStep(val tool: String = "", val detail: String = "")

/** The answer: [text] holds `[E3]` markers; [found] is false for a "not found" answer; [stop] is `answered` or `step_limit`. */
@Serializable
data class WaAskAnswer(
    val text: String = "",
    val found: Boolean = false,
    val stop: String = "",
    val citations: List<WaAskCitation> = emptyList(),
)

/**
 * A cited conversation (`ref` `E3`) or message (`E3.4`, with [atTs] / [atRowid] set). [startTs] and [endTs] are the
 * conversation's span in unix seconds.
 */
@Serializable
data class WaAskCitation(
    val ref: String = "",
    val node: Long = 0,
    val chat: String = "",
    val chatName: String = "",
    val title: String = "",
    val startTs: Long = 0,
    val startRowid: Long = 0,
    val endTs: Long = 0,
    val endRowid: Long = 0,
    val atTs: Long? = null,
    val atRowid: Long? = null,
)

/** The 202 answer of `POST` and `DELETE`, and the answer of `GET .../ask/{id}`. */
@Serializable
data class WaAskEnvelope(val job: WaAskJob? = null)

/** An error body: a 409's `job` is the one that is running. No error ever carries the question. */
@Serializable
data class WaAskError(
    val ok: Boolean = false,
    val error: String? = null,
    val code: String? = null,
    val job: WaAskJob? = null,
)
