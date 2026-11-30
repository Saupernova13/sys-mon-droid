package com.raavivi.sysmon.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

// Wire shapes of the WhatsApp search routes (`/api/whatsapp/search*`, `/api/whatsapp/chat-search*`).
// Query text, snippets and card text are private: nothing here is ever logged.

/** What the server actually searched for; the client highlights it the same way. */
@Serializable
data class WaSearchTerm(
    val text: String = "",
    val prefix: Boolean = false,
    val phrase: Boolean = false,
    val negated: Boolean = false,
    val indexable: Boolean = true,
)

/** One message hit. [snippet] wraps the matched words in `\u0002`..`\u0003`; [voice] is a voice-note transcript hit. */
@Serializable
data class WaSearchRow(
    val chatJid: String = "",
    val chatName: String = "",
    val msgId: String = "",
    val ts: Long = 0,
    val snippet: String = "",
    val voice: Boolean = false,
)

/** `GET /api/whatsapp/search`; [nextOffset] is absent on the last page, [totalCapped] means "1000+". */
@Serializable
data class WaSearchResponse(
    val results: List<WaSearchRow> = emptyList(),
    val total: Int = 0,
    val totalCapped: Boolean = false,
    val nextOffset: Int? = null,
    val terms: List<WaSearchTerm> = emptyList(),
    val engine: String = "",
)

/** The cards the server wrote for a topic; [ofParent] when it is the parent topic's card on a sub-topic result. */
@Serializable
data class WaConvCard(
    val id: Long = 0,
    val title: String = "",
    val summary: String = "",
    val ofParent: Boolean = false,
    /** Unix seconds of the owner's last edit; null for a card never edited. */
    val editedAt: Long? = null,
    /** The card's themes (names, writer's order); empty for a card written before themes. */
    val facets: List<String> = emptyList(),
)

/** A sub-topic result's parent topic. */
@Serializable
data class WaConvCrumb(
    val nodeId: Long = 0,
    val level: Int = 1,
    val startTs: Long = 0,
    val endTs: Long = 0,
    val nMsgs: Int = 0,
)

/** One preview line of a conversation result. */
@Serializable
data class WaConvLine(
    val chatJid: String = "",
    val msgId: String = "",
    val ts: Long = 0,
    val fromMe: Boolean = false,
    val senderName: String = "",
    val text: String = "",
)

/** A conversation (topic or sub-topic node) a conversation search found. */
@Serializable
data class WaConvResult(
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
    val breadcrumb: WaConvCrumb? = null,
    val score: Double = 0.0,
    val preview: List<WaConvLine> = emptyList(),
    val card: WaConvCard? = null,
    /** In a deep search, which readings of the query this result met: any of "time", "acts", "people". */
    val matched: List<String> = emptyList(),
)

/** What a deep search read from the query: [time] a range in unix seconds (inclusive), [acts] stems like "argu". */
@Serializable
data class WaRewrite(
    val source: String = "",
    val topic: String? = null,
    val acts: List<String> = emptyList(),
    val people: List<WaRewritePerson> = emptyList(),
    val time: WaRewriteTime? = null,
    val expansions: List<String> = emptyList(),
    val imagined: String? = null,
    /** With a rewrite model set up on the server: "used", "loading" or "failed"; null without one. */
    val model: String? = null,
)

@Serializable
data class WaRewritePerson(val name: String = "", val chats: Int = 0)

@Serializable
data class WaRewriteTime(val phrase: String = "", val from: Long = 0L, val to: Long = 0L)

/** `GET /api/whatsapp/chat-search`; [degraded] is `"keyword"` when no embedder answered (served with a 503). */
@Serializable
data class WaChatSearchResponse(
    val results: List<WaConvResult> = emptyList(),
    val tookMs: Double = 0.0,
    val reranked: Boolean = false,
    val degraded: String? = null,
    /** The owner's own cards that matched, beside [results] and never among them (best first, at most 5). */
    val yourCards: List<WaYourCard> = emptyList(),
    /** How many cards of the pool carry each theme, most first; counts what the filter left. */
    val facetCounts: List<WaFacetCount> = emptyList(),
    /** The owner's trained smart tags the results belong to, most first (never with a count of 0). */
    val tagCounts: List<WaSmartTagCount> = emptyList(),
    /** The storylines the results belong to, counted without the storyline filter itself so the others stay pickable. */
    val storylineCounts: List<WaStorylineCount> = emptyList(),
    /** "deep" when the careful reading ran; then [rewrite] says what was read. */
    val mode: String? = null,
    val rewrite: WaRewrite? = null,
)

/** `GET /api/whatsapp/chat-search/similar?node=`: the conversations most like node [of], shaped like search results. */
@Serializable
data class WaSimilarResponse(
    val of: Long = 0,
    val results: List<WaConvResult> = emptyList(),
    val tookMs: Long = 0,
)

/** One theme of [WaChatSearchResponse.facetCounts] and how many conversations carry it. */
@Serializable
data class WaFacetCount(val name: String = "", val count: Int = 0)

/**
 * One filter chip's count: a smart tag of [WaChatSearchResponse.tagCounts] (the owner's own tag) or a storyline of
 * [WaChatSearchResponse.storylineCounts], and how many results belong to it. Its name is private.
 */
@Serializable
data class WaSmartTagCount(val id: Long = 0, val name: String = "", val count: Int = 0)

/** A storyline's count: the same wire shape as a tag's (`{id, name, count}`), so the one chip row serves both. */
typealias WaStorylineCount = WaSmartTagCount

/** One act in a topic card (a kind of speech act); [intensity] is 0..5, [resolved] whether it was settled. */
@Serializable
data class WaCardAct(val kind: String = "", val intensity: Int = 0, val resolved: Boolean = false)

/** A facet of a topic card with the writer's [confidence] (0..1). */
@Serializable
data class WaCardFacet(val name: String = "", val confidence: Double = 0.0)

/** A detail line of a card: who said it, of which [kinds], and the text. */
@Serializable
data class WaCardDetailItem(val kinds: List<String> = emptyList(), val who: String = "", val text: String = "")

/** A private word of the conversation and what it meant there. */
@Serializable
data class WaCardLex(val term: String = "", val meaning: String = "")

/** A key moment; the message reference is absent when the card cannot point at one message. */
@Serializable
data class WaCardMoment(
    val kind: String = "",
    val oneLine: String = "",
    val said: String = "",
    val chatJid: String? = null,
    val msgId: String? = null,
    val ts: Long? = null,
)

/** A sub-topic's own card. */
@Serializable
data class WaSubCard(
    val title: String = "",
    val summary: String = "",
    val said: List<String> = emptyList(),
    val meant: List<String> = emptyList(),
    val acts: List<WaCardAct> = emptyList(),
    val facets: List<WaCardFacet> = emptyList(),
    val details: List<WaCardDetailItem> = emptyList(),
)

/** A topic's full card. */
@Serializable
data class WaTopicCard(
    val title: String = "",
    val summary: String = "",
    val said: List<String> = emptyList(),
    val meant: List<String> = emptyList(),
    val topics: List<String> = emptyList(),
    val acts: List<WaCardAct> = emptyList(),
    val facets: List<WaCardFacet> = emptyList(),
    val entities: List<String> = emptyList(),
    val recallQueries: List<String> = emptyList(),
    val details: List<WaCardDetailItem> = emptyList(),
    val lexicon: List<WaCardLex> = emptyList(),
)

/** `GET /api/whatsapp/chat-search/card?node=`; [ofParent] when the card is the parent topic's, for a sub-topic result. */
@Serializable
data class WaCardDetail(
    val id: Long = 0,
    val ofParent: Boolean = false,
    val card: WaTopicCard = WaTopicCard(),
    val subtopics: List<WaSubCard> = emptyList(),
    val moments: List<WaCardMoment> = emptyList(),
    /** `auto` for a topic's card, `manual` for one the owner asked for. */
    val origin: String = "auto",
    /** A manual card's description, else null. */
    val instruction: String? = null,
    /** The picked messages' ids; empty for a topic card. */
    val msgIds: List<String> = emptyList(),
    /** Unix seconds of the owner's last edit; null for a card never edited. */
    val editedAt: Long? = null,
)

/** The transcriber's counts; only `pending` is shown. */
@Serializable
data class WaVoiceNotesStatus(val pending: Int? = null)

/** The topic-card run's state (counts and timings only, never a card). [lastError] is a kind string (or `{kind}`). */
@Serializable
data class WaCardsStatus(
    val configured: Boolean = false,
    val requested: Boolean = false,
    val auto: Boolean = false,
    val mode: String = "",
    val eligiblePending: Int? = null,
    val done: Int? = null,
    val breakUntil: Double? = null,
    val nextWindowStart: Double? = null,
    val lastError: JsonElement? = null,
)

/** `GET /api/whatsapp/chat-search/status`; `{"enabled": false}` when the feature is off. */
@Serializable
data class WaChatSearchStatus(
    val enabled: Boolean = false,
    val auto: Boolean? = null,
    val runRequested: Boolean = false,
    val messagesIndexed: Long? = null,
    val messagesTotal: Long? = null,
    val nodeVectors: Long = 0,
    val voiceNotes: WaVoiceNotesStatus? = null,
    val cards: WaCardsStatus? = null,
)

/** Answer of the index / cards run and stop routes; only the flags the caller may read. */
@Serializable
data class WaRunResponse(val runRequested: Boolean = false, val cardsRequested: Boolean = false)

/** The result a "Found it" verdict names, as the search returned it. */
@Serializable
data class WaPickHit(
    val family: List<String>,
    val startTs: Long,
    val startRowid: Long,
    val endTs: Long,
    val endRowid: Long,
)

/** `POST /api/whatsapp/chat-search/pick`: [hit] and [rank] go with `found` only. */
@Serializable
data class WaPickReq(
    val q: String,
    val verdict: String,
    val hit: WaPickHit? = null,
    val rank: Int? = null,
    val shown: Int,
)

/** How many queries are marked each way. */
@Serializable
data class WaPickCounts(val found: Int = 0, val notHere: Int = 0)

/** A chat the topic-card writer works on: its [topics] big enough to card and how many of them are [carded]. Names are private. */
@Serializable
data class WaCardChat(val jid: String = "", val name: String = "", val topics: Int = 0, val carded: Int = 0)

/** Where each card setting's value comes from: `"settings"` (saved) or `"env"` (the server's environment). */
@Serializable
data class WaCardSettingsSource(
    val window: String = "",
    val chats: String = "",
    val minMsgs: String = "",
    /** `"settings"`, `"env"` or `"default"`. */
    val facets: String = "",
)

/**
 * `GET`/`PUT /api/whatsapp/chat-search/cards/settings`. [window] is `HH:MM-HH:MM` or empty (no window);
 * [probe] is only there when the read asked for one chat.
 */
@Serializable
data class WaCardSettings(
    val window: String = "",
    val minMsgs: Int = 10,
    val chats: List<WaCardChat> = emptyList(),
    /** The themes in force, and the built-in list (what "Use the built-in list" restores). */
    val facets: List<String> = emptyList(),
    val defaultFacets: List<String> = emptyList(),
    val source: WaCardSettingsSource? = null,
    val probe: WaCardChat? = null,
)

/** The `PUT` body: only the fields that changed (a null one is left out of the JSON). */
@Serializable
data class WaCardSettingsPatch(
    val window: String? = null,
    val chats: List<String>? = null,
    val minMsgs: Int? = null,
    val facets: List<String>? = null,
)
