package com.raavivi.sysmon.ui.chatindex

import com.raavivi.sysmon.core.data.chatindex.ChatIndexError
import com.raavivi.sysmon.core.data.chatindex.chatIndexErrorOf
import com.raavivi.sysmon.core.model.ChatOpenRequest
import com.raavivi.sysmon.core.model.MODEL_UNAVAILABLE
import com.raavivi.sysmon.core.model.Storyline
import com.raavivi.sysmon.core.model.StorylineBuild
import com.raavivi.sysmon.core.model.WaConvResult
import com.raavivi.sysmon.core.model.WaPos
import com.raavivi.sysmon.core.net.ApiResult
import java.time.Instant
import java.time.ZoneId

/**
 * The Storylines tab's decisions, with no UI: the build line and its icon, the facts under a name, name checks,
 * the timeline's month groups and rail, and what a failed request says. The server is the authority on a name
 * (docs/API.md, "storylines"); these rules mirror it so the sheet can say no before a round trip. Names and every
 * result's text are the owner's private text: nothing here logs.
 */

const val SL_MAX_NAME = 60

/** A page of a storyline's timeline. */
const val SL_PAGE = 20

/** How often the build state is read while it runs or waits. */
const val SL_POLL_MS = 3_000L

/** Failed reads in a row after which polling stops (the server is away; Refresh reads again). */
const val SL_POLL_GIVE_UP = 5

private val NAME_CONTROL = Regex("[\\u0000-\\u001F\\u007F-\\u009F\\u2028\\u2029]")

/** Why [raw] cannot be a storyline name; "" when it can. */
fun storylineNameProblem(raw: String): String {
    val t = raw.trim()
    return when {
        t.isEmpty() -> "Give the storyline a name."
        NAME_CONTROL.containsMatchIn(t) -> "A name cannot contain control characters."
        t.codePointCount(0, t.length) > SL_MAX_NAME -> "A name is at most $SL_MAX_NAME characters."
        else -> ""
    }
}

const val SL_STALE_TEXT = LEX_STALE_TEXT
const val SL_GONE_TEXT = "That storyline is gone (the storylines were rebuilt)."
const val SL_EMPTY_TITLE = "No storylines yet"
const val SL_EMPTY_HINT = "They appear once conversations about one subject recur over weeks."
const val SL_NO_EPISODES = "No conversations."
const val SL_REBUILD_TITLE = "Rebuild every storyline?"
const val SL_REBUILD_TEXT =
    "They are grouped again from the start. Names you gave stay only where a storyline keeps most of its conversations."

/** What a failed storyline request says, and whether the storyline changed under us ([reload]) or is gone ([gone]). */
data class StorylineFailure(val text: String, val reload: Boolean = false, val gone: Boolean = false)

/** Map a failed request: stale to a reload, 404 to gone, 400 to the server's reason. */
fun storylineFailure(err: ApiResult.Err): StorylineFailure = when (val e = chatIndexErrorOf(err)) {
    ChatIndexError.Stale -> StorylineFailure(SL_STALE_TEXT, reload = true)
    ChatIndexError.Missing -> StorylineFailure(SL_GONE_TEXT, gone = true)
    ChatIndexError.Off -> StorylineFailure(CHAT_SEARCH_OFF_TEXT)
    is ChatIndexError.Refused -> StorylineFailure(sentence(e.reason.trim()))
    ChatIndexError.Unavailable -> StorylineFailure("The storylines cannot be read right now.")
    else -> StorylineFailure(err.message.ifBlank { "Something went wrong." })
}

// -- the build bar --------------------------------------------------------------------------------

/** Which icon the build bar shows. */
enum class BuildKind { IDLE, RUNNING, QUEUED, FAILED }

/** Running or waiting: the actions are off and the state is read every [SL_POLL_MS]. */
fun isBuilding(b: StorylineBuild): Boolean = b.state == "running" || b.state == "queued"

fun buildKind(b: StorylineBuild): BuildKind = when {
    b.state == "running" -> BuildKind.RUNNING
    b.state == "queued" -> BuildKind.QUEUED
    b.error != null && !onlyNamingFailed(b) -> BuildKind.FAILED
    else -> BuildKind.IDLE
}

/** The build worked but the naming model could not start: the names are the words, nothing else failed. */
private fun onlyNamingFailed(b: StorylineBuild): Boolean = b.error == MODEL_UNAVAILABLE && b.builtAt != null

/** "just now", "1 minute ago", "12 minutes ago", "3 hours ago", "2 days ago". */
fun agoText(thenSec: Double, nowSec: Double): String {
    val s = (nowSec - thenSec).toLong().coerceAtLeast(0)
    fun unit(n: Long, one: String) = if (n == 1L) "1 $one ago" else "$n ${one}s ago"
    return when {
        s < 60 -> "just now"
        s < 3_600 -> unit(s / 60, "minute")
        s < 86_400 -> unit(s / 3_600, "hour")
        else -> unit(s / 86_400, "day")
    }
}

private fun storylinesCount(n: Int) = if (n == 1) "1 storyline" else "$n storylines"

/**
 * The build bar's one line: "Updating…", "Update queued", "Last update failed (kind)", "Updated 12 minutes ago · 14
 * storylines" (the count only when the build reported one, then "named by the model" when it named some, or "naming
 * model unavailable") or "Not built yet".
 */
fun buildLine(b: StorylineBuild, nowSec: Double): String = when {
    b.state == "running" -> "Updating…"
    b.state == "queued" -> "Update queued"
    b.error != null && !onlyNamingFailed(b) -> "Last update failed (${b.error})"
    b.builtAt != null -> buildList {
        add("Updated ${agoText(b.builtAt, nowSec)}")
        b.counts?.let { add(storylinesCount(it.shown)) }
        if (b.naming == "model" && b.named > 0) add("named by the model")
        if (onlyNamingFailed(b)) add("naming model unavailable")
    }.joinToString(" · ")
    else -> "Not built yet"
}

// -- a storyline's facts --------------------------------------------------------------------------

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val MONTHS_LONG = listOf(
    "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December",
)

private fun plural(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

/**
 * The months a storyline spans: "Mar 2025" for one month, "Jan – May 2025" within a year and "Nov 2024 – Feb 2025"
 * across years; "" when it has no time.
 */
fun storylineSpan(firstTs: Long, lastTs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    if (firstTs <= 0 && lastTs <= 0) return ""
    val a = Instant.ofEpochSecond(if (firstTs > 0) firstTs else lastTs).atZone(zone)
    val b = Instant.ofEpochSecond(if (lastTs > 0) maxOf(lastTs, firstTs) else firstTs).atZone(zone)
    val from = MONTHS[a.monthValue - 1]
    val to = MONTHS[b.monthValue - 1]
    return when {
        a.year == b.year && a.monthValue == b.monthValue -> "$from ${a.year}"
        a.year == b.year -> "$from – $to ${a.year}"
        else -> "$from ${a.year} – $to ${b.year}"
    }
}

/** "6 conversations · 2 chats · Jan – May 2025". */
fun storylineFacts(s: Storyline, zone: ZoneId = ZoneId.systemDefault()): String = listOf(
    plural(s.episodes, "conversation", "conversations"),
    plural(s.chats, "chat", "chats"),
    storylineSpan(s.firstTs, s.lastTs, zone),
).filter { it.isNotEmpty() }.joinToString(" · ")

/**
 * The name reads as a name: the owner's, or the one the local model wrote ("Use the automatic name" goes back to the
 * words). An automatic one is only its words and reads muted and italic.
 */
fun isChosenName(s: Storyline): Boolean = s.nameSource == "owner" || s.nameSource == "model"

/** A name that is blank (it should not be) reads as "Storyline <id>". */
fun storylineTitle(s: Storyline): String = s.name.trim().ifEmpty { "Storyline ${s.id}" }

// -- the timeline ---------------------------------------------------------------------------------

/** One conversation row of the timeline; [above] / [below] say where the rail line runs on from this row's dot. */
data class TimelineRow(val conv: WaConvResult, val above: Boolean, val below: Boolean)

/** One month's rows under its sticky label ("March 2025"); [continues] when the rail runs on from the group above. */
data class MonthGroup(val key: String, val label: String, val rows: List<TimelineRow>, val continues: Boolean)

/**
 * The rows in time order grouped by month of their start. The rail line starts at the first dot and ends at the
 * last, unless [hasMore] (the last row is not the last conversation).
 */
fun monthGroups(rows: List<WaConvResult>, hasMore: Boolean, zone: ZoneId = ZoneId.systemDefault()): List<MonthGroup> {
    val out = mutableListOf<MonthGroup>()
    var current: MutableList<TimelineRow>? = null
    var key = ""
    var label = ""
    fun flush() {
        current?.let { out += MonthGroup(key, label, it, continues = out.isNotEmpty()) }
    }
    rows.forEachIndexed { i, r ->
        val d = Instant.ofEpochSecond(r.startTs).atZone(zone)
        val k = "${d.year}-${d.monthValue}"
        if (k != key || current == null) {
            flush()
            current = mutableListOf()
            key = k
            label = if (r.startTs > 0) "${MONTHS_LONG[d.monthValue - 1]} ${d.year}" else "Undated"
        }
        current!!.add(TimelineRow(r, above = i > 0, below = i < rows.lastIndex || hasMore))
    }
    flush()
    return out
}

/** A timeline row's chat name (a chat with none reads as its id's start). */
fun episodeChat(r: WaConvResult): String = r.chatName.trim().ifEmpty { r.chat.substringBefore('@').ifEmpty { "Chat" } }

/** A timeline row's date range. */
fun episodeRange(r: WaConvResult, zone: ZoneId = ZoneId.systemDefault()): String =
    rangeText(WaPos(r.startTs, r.startRowid), WaPos(r.endTs, r.endRowid), zone)

/** A timeline row's headline: its card's title, else "Untitled conversation". */
fun episodeTitle(r: WaConvResult): String = r.card?.title?.trim().orEmpty().ifEmpty { "Untitled conversation" }

/** The request to open the chat at the start of a listed conversation; null when it names no chat or time. */
fun episodeRequest(r: WaConvResult): ChatOpenRequest? =
    if (r.chat.isBlank() || r.startTs <= 0) null else ChatOpenRequest(jid = r.chat, ts = r.startTs, msgId = null, name = r.chatName)
