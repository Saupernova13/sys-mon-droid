package com.raavivi.sysmon.ui.whatsapp

import com.raavivi.sysmon.core.model.WaAskCitation
import com.raavivi.sysmon.core.model.WaAskJob
import com.raavivi.sysmon.core.model.WaAskStep
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The decisions behind Ask mode (#316), with no UI: the fixed texts, what a job's steps and state say, the
 * answer's text cut into words and numbered citation links, the citations grouped into one card per conversation,
 * and where a citation opens. A port of the web dashboard's whatsapp-search-ask-state.js. The question, the steps
 * and the answer are chat text: nothing here logs or stores them.
 */

/** How often a running job is asked about (the API doc's polling advice). */
const val ASK_POLL_MS = 700L

/** Poll failures in a row before the phone stops asking. */
const val ASK_MAX_MISSES = 8

const val ASK_PLACEHOLDER = "Ask about your chats"
const val ASK_EMPTY_LINE = "Ask in your own words. The local model searches your chats, reads them and answers with links."
const val ASK_CAVEAT = "Answers can be wrong: open the sources to check."
val AskExamples = listOf("what we decided about the trip", "the argument right after the holiday", "when we last talked about money")
const val ASK_GONE_TEXT = "That answer is no longer kept."
const val ASK_UNAVAILABLE_TEXT = "Ask needs the local model, and it is not set up."
const val ASK_STOPPED_TEXT = "Stopped."
const val ASK_NOT_FOUND_TEXT = "Nothing found."

/** The guide's rows for Ask. */
val AskGuide = listOf(
    GuideRow("Ask in your own words", "A whole question works best, e.g. what we decided about the trip"),
    GuideRow("Name two steps if you remember them", "e.g. the argument right after the holiday: it finds the holiday, then reads what came next"),
    GuideRow("Check the linked conversations", "Answers can be wrong: open a source to read the real messages"),
)

/** What a failed job says: a fixed text per kind, whatever the server sent. */
fun askErrorText(kind: String?): String = when (kind) {
    "model_down" -> "The local model could not be started."
    "model_failed" -> "The model did not give a usable answer. Try asking it differently."
    "timed_out" -> "That took too long. Try a shorter question."
    "no_index" -> "There is no chat index yet."
    "store" -> "The chats could not be read."
    "request" -> "That did not go through."
    else -> "Something went wrong."
}

fun isFinished(state: String): Boolean = state == "done" || state == "cancelled" || state == "failed"

/** A job the server holds that is still going: keep asking about it. */
fun shouldPoll(job: WaAskJob?): Boolean = job != null && job.id != null && !isFinished(job.state)

/** The job is going (or about to): the thin progress bar shows and Stop is the action. */
fun isWorking(job: WaAskJob?): Boolean = job != null && !isFinished(job.state)

/** "Try again" makes sense unless the cause is not the question's (there is no index to search). */
fun canRetry(job: WaAskJob): Boolean = !(job.state == "failed" && job.error == "no_index")

/** Which view a job is. */
enum class AskView { STARTING, RUNNING, FOUND, NOT_FOUND, CANCELLED, FAILED }

fun askViewOf(job: WaAskJob): AskView = when (job.state) {
    "done" -> if (job.answer?.found == true) AskView.FOUND else AskView.NOT_FOUND
    "cancelled" -> AskView.CANCELLED
    "failed" -> AskView.FAILED
    "starting" -> AskView.STARTING
    else -> AskView.RUNNING
}

/** The status line of a job that is still going; "" when it is not. */
fun askStatusText(job: WaAskJob): String = when {
    isFinished(job.state) -> ""
    job.cancelRequested -> "Stopping…"
    job.state == "starting" -> "Starting the local model…"
    job.steps.isNotEmpty() -> "Working…"
    else -> "Thinking…"
}

/** The failed job the phone shows for a question that never reached the server, or a poll that gave up. */
fun askRequestFailed(question: String): WaAskJob = WaAskJob(id = null, state = "failed", question = question, error = "request")

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val ISO_DAY = Regex("""\d{4}-\d{2}-\d{2}""")

/** "2026-01-31" as "31 Jan 2026"; anything else as it is. */
private fun day(iso: String): String {
    if (!ISO_DAY.matches(iso)) return iso
    return "${iso.substring(8).toInt()} ${MONTHS[iso.substring(5, 7).toInt() - 1]} ${iso.substring(0, 4)}"
}

private val WINDOW = Regex("""^(.*) \[((?:from \d{4}-\d{2}-\d{2})?(?: ?to \d{4}-\d{2}-\d{2})?)]$""")
private val EPISODE = Regex("""^E\d+ · """)
private val DAYS = Regex(""" -\d+d \+\d+d$""")

enum class StepKind { SEARCH, OPEN, BETWEEN }

/** One step as a line: its kind (for the icon) and its words. */
data class StepLabel(val kind: StepKind, val text: String)

/**
 * A search is `Searched "new job"`, with `from X to Y` when it had a window; an open `Read <chat> · <date>`; a
 * between `Looked around <chat> · <date>`. A ref the loop was never shown (no chat in the detail) reads as "a
 * conversation".
 */
fun stepLabel(step: WaAskStep): StepLabel {
    val detail = step.detail
    if (step.tool == "search") {
        val m = WINDOW.find(detail)
        val query = m?.groupValues?.get(1) ?: detail
        val span = m?.groupValues?.get(2)?.let { w -> ISO_DAY.replace(w) { day(it.value) } }.orEmpty()
        return StepLabel(StepKind.SEARCH, "Searched \"$query\"" + if (span.isNotEmpty()) " $span" else "")
    }
    val where = if (EPISODE.containsMatchIn(detail)) detail.replace(EPISODE, "").replace(DAYS, "") else "a conversation"
    return if (step.tool == "between") StepLabel(StepKind.BETWEEN, "Looked around $where") else StepLabel(StepKind.OPEN, "Read $where")
}

/** "How it found this (3 steps)". */
fun howLabel(n: Int): String = "How it found this ($n ${if (n == 1) "step" else "steps"})"

// `[E3]`, `[E3.4]` or `[E3, E5]`: a marker of real citations (the server strips the unknown ones).
private val MARKER = Regex("""\[(E\d+(?:\.\d+)?(?:\s*,\s*E\d+(?:\.\d+)?)*)]""")

private fun refsOf(marker: MatchResult): List<String> = marker.groupValues[1].split(',').map { it.trim() }

/** A part of the answer's text: words, or a numbered link to the citation [ref] (the n-th of the answer's citations). */
sealed interface AnswerPart {
    data class Text(val text: String) : AnswerPart
    data class Cite(val n: Int, val ref: String) : AnswerPart
}

/**
 * The answer's text as parts, `n` being the place of the ref in [citations] (1, 2, ...). A marker whose refs are
 * all unknown is dropped with the space before it.
 */
fun answerSegments(text: String, citations: List<WaAskCitation>): List<AnswerPart> {
    val number = HashMap<String, Int>()
    citations.forEachIndexed { i, c -> number.putIfAbsent(c.ref, i + 1) }
    val out = mutableListOf<AnswerPart>()
    fun push(t: String) {
        if (t.isEmpty()) return
        // Words either side of a dropped marker are one run of text.
        val prev = out.lastOrNull()
        if (prev is AnswerPart.Text) out[out.lastIndex] = AnswerPart.Text(prev.text + t) else out += AnswerPart.Text(t)
    }
    var last = 0
    for (m in MARKER.findAll(text)) {
        val refs = refsOf(m).distinct().filter { it in number }
        val before = text.substring(last, m.range.first)
        push(if (refs.isNotEmpty()) before else before.removeSuffix(" "))
        for (ref in refs) out += AnswerPart.Cite(number.getValue(ref), ref)
        last = m.range.last + 1
    }
    push(text.substring(last))
    return out
}

/**
 * The job with its answer's citations in reading order: the order their markers first appear in the text, then
 * the ones the text never marks, as they came. The link numbers then count 1, 2, 3 down the answer.
 */
fun inReadingOrder(job: WaAskJob): WaAskJob {
    val a = job.answer ?: return job
    if (a.citations.size < 2) return job
    val rank = LinkedHashMap<String, Int>()
    for (m in MARKER.findAll(a.text)) for (ref in refsOf(m)) rank.putIfAbsent(ref, rank.size)
    val placed = a.citations.mapIndexed { i, c -> (rank[c.ref] ?: (rank.size + i)) to c }
    return job.copy(answer = a.copy(citations = placed.sortedBy { it.first }.map { it.second }))
}

/** Where a citation opens: a conversation's span, or for a message citation that moment alone. */
data class OpenTarget(val chat: String, val startTs: Long, val endTs: Long, val chatName: String)

fun openTarget(c: WaAskCitation): OpenTarget {
    val at = c.atTs
    return OpenTarget(c.chat, at ?: c.startTs, at ?: c.endTs, c.chatName)
}

/** A message citation folded into its conversation's card: "A message at 09:12". */
data class AskMoment(val ref: String, val n: Int, val time: String, val target: OpenTarget)

/** One cited conversation; [numbers] are the link numbers of every citation the card holds. */
data class CitationCard(
    val node: Long,
    val chat: String,
    val chatName: String,
    val title: String,
    val date: String,
    val target: OpenTarget,
    val numbers: List<Int>,
    val moments: List<AskMoment>,
)

private val CardDayFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** "2 Feb 2026" of a unix time in [zone]. */
fun askDate(unix: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochSecond(unix).atZone(zone).format(CardDayFmt)

/**
 * The citations as cards, one per conversation in first-cited order. A message citation (`E3.4`) folds into its
 * conversation's card as a moment with its local time.
 */
fun citationCards(citations: List<WaAskCitation>, zone: ZoneId = ZoneId.systemDefault()): List<CitationCard> {
    val cards = LinkedHashMap<Long, CitationCard>()
    citations.forEachIndexed { i, c ->
        val n = i + 1
        val card = cards[c.node] ?: CitationCard(
            node = c.node,
            chat = c.chat,
            chatName = c.chatName,
            title = c.title,
            date = if (c.startTs > 0) askDate(c.startTs, zone) else "",
            target = openTarget(c.copy(atTs = null)),
            numbers = emptyList(),
            moments = emptyList(),
        )
        val at = c.atTs
        cards[c.node] = card.copy(
            numbers = card.numbers + n,
            moments = if (at != null) card.moments + AskMoment(c.ref, n, waClock(at, zone), openTarget(c)) else card.moments,
        )
    }
    return cards.values.toList()
}

/** What a screen reader says for a source card: "Source 1: Trip plan, Jamie Fake, 2 Feb 2026". */
fun sourceDescription(card: CitationCard, who: String): String {
    val nums = card.numbers.joinToString(", ")
    val label = if (card.numbers.size == 1) "Source $nums" else "Sources $nums"
    return listOf(card.title, who, card.date).filter { it.isNotBlank() }.joinToString(", ", prefix = "$label: ")
}
