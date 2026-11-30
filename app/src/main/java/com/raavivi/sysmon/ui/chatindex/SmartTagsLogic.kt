package com.raavivi.sysmon.ui.chatindex

import com.raavivi.sysmon.core.data.chatindex.ChatIndexError
import com.raavivi.sysmon.core.data.chatindex.chatIndexErrorOf
import com.raavivi.sysmon.core.model.ChatOpenRequest
import com.raavivi.sysmon.core.model.SmartTag
import com.raavivi.sysmon.core.model.StResult
import com.raavivi.sysmon.core.net.ApiResult
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The smart tags tab's decisions, with no UI. The server is the authority on what a tag may be (docs/API.md,
 * "smart tags"); these rules mirror it so the form can say no before a round trip. Names, search words and
 * every result's text are the owner's private text: nothing here logs.
 */

const val ST_MAX_NAME = 40
const val ST_MAX_QUERY = 500

/** A page of a tag's lists. */
const val ST_PAGE = 20

/** A yes needs this many Yes answers before a tag can start learning. */
const val ST_YES_TO_START = 2

private val NAME_CONTROL = Regex("[\\u0000-\\u001F\\u007F-\\u009F\\u2028\\u2029]")

/** Why [raw] cannot be a tag name; "" when it can. */
fun tagNameProblem(raw: String): String {
    val t = raw.trim()
    return when {
        t.isEmpty() -> "Give the tag a name."
        NAME_CONTROL.containsMatchIn(t) -> "A name cannot contain control characters."
        t.codePointCount(0, t.length) > ST_MAX_NAME -> "A name is at most $ST_MAX_NAME characters."
        else -> ""
    }
}

/** Why [raw] cannot be a tag's search words; "" when it can (no words at all is fine). */
fun tagQueryProblem(raw: String): String {
    val t = raw.trim()
    return if (t.codePointCount(0, t.length) > ST_MAX_QUERY) "Search words are at most $ST_MAX_QUERY characters." else ""
}

/** What a form may not be submitted with: a reason per field, "" for fine. */
data class TagProblems(val name: String, val query: String) {
    val any: Boolean get() = name.isNotEmpty() || query.isNotEmpty()
}

fun tagProblems(name: String, query: String) = TagProblems(tagNameProblem(name), tagQueryProblem(query))

/** The form field a failure belongs under. */
enum class TagField { NAME, QUERY, FORM }

/**
 * What a failed request says and does: [text] under [field], plus whether the tag changed under us ([reload]) or
 * is gone ([gone]).
 */
data class TagFailure(val field: TagField, val text: String, val reload: Boolean = false, val gone: Boolean = false)

const val ST_STALE_TEXT = LEX_STALE_TEXT
const val ST_DUPLICATE_TEXT = "A tag with that name already exists."
const val ST_GONE_TEXT = "That tag was deleted."
const val ST_CONV_GONE_TEXT = "That conversation is gone."

/** Which field a server reason belongs under. */
fun tagFieldOf(reason: String): TagField {
    val r = reason.lowercase(Locale.ROOT)
    return when {
        "name" in r -> TagField.NAME
        "query" in r || "search" in r || "words" in r -> TagField.QUERY
        else -> TagField.FORM
    }
}

/** Map a failed smart-tag request: duplicate to the name, stale to a reload, 404 to gone, 400 to its field. */
fun tagFailure(err: ApiResult.Err): TagFailure = when (val e = chatIndexErrorOf(err)) {
    ChatIndexError.Duplicate -> TagFailure(TagField.NAME, ST_DUPLICATE_TEXT)
    ChatIndexError.Stale -> TagFailure(TagField.FORM, ST_STALE_TEXT, reload = true)
    ChatIndexError.Missing -> TagFailure(TagField.FORM, ST_GONE_TEXT, gone = true)
    ChatIndexError.Off -> TagFailure(TagField.FORM, CHAT_SEARCH_OFF_TEXT)
    is ChatIndexError.Refused -> TagFailure(tagFieldOf(e.reason), sentence(e.reason.trim()))
    ChatIndexError.Unavailable -> TagFailure(TagField.FORM, "The tag cannot be read right now.")
    else -> TagFailure(TagField.FORM, err.message.ifBlank { "Something went wrong." })
}

// -- readouts ---------------------------------------------------------------------------------------

private fun plural(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

/** How many yes are still needed before the tag starts learning. */
fun yesNeeded(positives: Int): Int = maxOf(1, ST_YES_TO_START - positives)

/**
 * The tag's one-line state: "13 conversations · 5 yes · 2 no"; while untrained "Needs 2 yes to start" (and
 * " · 2 no" when any).
 */
fun countLine(t: SmartTag): String = if (t.trained) {
    "${plural(t.members, "conversation", "conversations")} · ${t.positives} yes · ${t.negatives} no"
} else {
    "Needs ${yesNeeded(t.positives)} yes to start" + if (t.negatives > 0) " · ${t.negatives} no" else ""
}

/** "1 label lost" / "3 labels lost"; "" for none. A label is lost when its conversation is gone. */
fun lostNote(lost: Int): String = if (lost <= 0) "" else plural(lost, "label lost", "labels lost")

/** A tag's search words as shown under its name. */
fun queryLine(t: SmartTag): String = t.query.trim().ifEmpty { "No search words" }

/** The probability as a percentage ("72%"); null when the tag has none (untrained). */
fun probabilityText(score: Double?): String? = score?.let { "${(it.coerceIn(0.0, 1.0) * 100).roundToInt()}%" }

/** The answer to send: pressing the answer already given takes it back (0). */
fun nextLabel(current: Int?, pressed: Int): Int = if (current == pressed) 0 else pressed

/** A Yes answer that made an untrained tag start learning: the moment worth a word. */
fun becameTrained(before: SmartTag, after: SmartTag): Boolean = !before.trained && after.trained

/** "Mark at least 2 conversations Yes to start." */
const val ST_UNTRAINED_NOTE = "Mark at least $ST_YES_TO_START conversations Yes to start."
const val ST_NO_WORDS_NOTE = "Give the tag search words to get conversations to label."
const val ST_UNSURE_NOTE = "The tag is unsure about these. Your answers teach it."
const val ST_UNSURE_EMPTY = "Nothing to review."
const val ST_FIND_HELP = "Search words the tag starts from. You label the results; the tag learns from your labels."
const val ST_EMPTY_TITLE = "No smart tags yet"
const val ST_EMPTY_HINT =
    "A smart tag groups conversations by what they're about. Give it a name and a few search words, then answer Yes or No on what it finds."

/** "Cats is ready: it found 13 conversations". */
fun readyText(name: String, found: Int): String = "$name is ready: it found ${plural(found, "conversation", "conversations")}"

/** The three lists of an open tag. */
enum class TagView(val short: String) { LABEL("Label these"), MEMBERS("In tag"), MAYBE("Unsure") }

/** The segment's text: the count rides along for the two that have one. */
fun viewLabel(v: TagView, t: SmartTag): String = when (v) {
    TagView.LABEL -> v.short
    TagView.MEMBERS -> "${v.short} ${t.members}"
    TagView.MAYBE -> "${v.short} ${t.maybe}"
}

/** What TalkBack hears for a segment (the short text drops the long name). */
fun viewSpoken(v: TagView, t: SmartTag): String = when (v) {
    TagView.LABEL -> "Label these"
    TagView.MEMBERS -> "In this tag, ${t.members}"
    TagView.MAYBE -> "Might belong, ${t.maybe}"
}

/** The heading over a list: the long name the segment shortens. */
fun sectionTitle(v: TagView): String = when (v) {
    TagView.LABEL -> "Label these"
    TagView.MEMBERS -> "In this tag"
    TagView.MAYBE -> "Might belong"
}

/** The list an opened tag starts on: the ones to label until it has learned, then what it holds. */
fun defaultView(t: SmartTag): TagView = if (t.trained) TagView.MEMBERS else TagView.LABEL

/** Unsure only makes sense once the tag has learned something. */
fun viewEnabled(v: TagView, t: SmartTag): Boolean = v != TagView.MAYBE || t.trained

/** The request to open the chat at the start of a listed conversation. */
fun resultRequest(r: StResult): ChatOpenRequest? =
    if (r.chat.isBlank() || r.startTs <= 0) null else ChatOpenRequest(jid = r.chat, ts = r.startTs, msgId = null, name = r.chatName)

/** A result row's headline: its card's title, else "Untitled conversation". */
fun resultTitle(r: StResult): String = r.card?.title?.trim().orEmpty().ifEmpty { "Untitled conversation" }

/** A result row's chat name (a chat with none reads as its id's start). */
fun resultChat(r: StResult): String = r.chatName.trim().ifEmpty { r.chat.substringBefore('@').ifEmpty { "Chat" } }
