package com.raavivi.sysmon.core.model

import kotlinx.serialization.Serializable

// Wire shapes of the smart tags (`/api/whatsapp/chat-search/smart-tags*`, admin). A tag is the owner's own: a
// name, the search words it starts from and the Yes / No answers it learns from. Names, search words and every
// result's text are private: nothing here is ever logged.

/** One smart tag. [version] is what an edit sends back; [lost] counts labels whose conversation no longer exists. */
@Serializable
data class SmartTag(
    val id: Long = 0,
    val name: String = "",
    val query: String = "",
    val version: Long = 1,
    val positives: Int = 0,
    val negatives: Int = 0,
    val lost: Int = 0,
    val trained: Boolean = false,
    val members: Int = 0,
    val maybe: Int = 0,
)

/** `GET .../smart-tags`, oldest first. */
@Serializable
data class SmartTagList(val tags: List<SmartTag> = emptyList())

/**
 * One conversation a tag lists. [score] is the tag's probability (0-1) and null while the tag is untrained;
 * [label] is the owner's answer (1 yes, -1 no) or null when none (always null among the unsure ones).
 */
@Serializable
data class StResult(
    val nodeId: Long = 0,
    val level: Int = 1,
    val chat: String = "",
    val family: List<String> = emptyList(),
    val chatName: String = "",
    val startTs: Long = 0,
    val startRowid: Long = 0,
    val endTs: Long = 0,
    val endRowid: Long = 0,
    val nMsgs: Int = 0,
    val card: WaConvCard? = null,
    val score: Double? = null,
    val label: Int? = null,
)

/** `GET .../{id}/members` and `.../{id}/maybe`. */
@Serializable
data class StPage(
    val total: Int = 0,
    val results: List<StResult> = emptyList(),
    val trained: Boolean = false,
)

/** `GET .../{id}/candidates`: conversations to label (no paging). */
@Serializable
data class StCandidates(val results: List<StResult> = emptyList())

/** `POST .../smart-tags`; a null [query] is left out. */
@Serializable
data class SmartTagReq(val name: String, val query: String? = null)

/** `PUT .../{id}`: the [version] the client read, and what changes. */
@Serializable
data class SmartTagPutReq(val version: Long, val name: String? = null, val query: String? = null)

/** `PUT .../{id}/labels`: [label] 1 yes, -1 no, 0 take the answer back. */
@Serializable
data class SmartTagLabelReq(val node: Long, val label: Int)
