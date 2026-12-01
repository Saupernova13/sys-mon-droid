package com.raavivi.sysmon.ui.whatsapp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.raavivi.sysmon.core.data.whatsapp.AskError
import com.raavivi.sysmon.core.data.whatsapp.AskReply
import com.raavivi.sysmon.core.data.whatsapp.WhatsAppRepository
import com.raavivi.sysmon.core.model.WaAskJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The Ask mode of the Search view (#316): ask a question in words, watch the local model work (its steps as they
 * arrive), read the answer with its links, stop it. It owns one job's snapshot and the polling of it. A job lives
 * in the server's memory; the phone keeps only the snapshot it is showing, in memory: the question, the steps and
 * the answer are never logged, saved or put in a URL. Port of the web whatsapp-search-ask.js.
 *
 * The phone polls only while the Search view is shown ([viewShown] / [viewHidden]) and Ask is the mode
 * ([setActive]); a job outlives both on the server, and coming back asks for the current one and picks it up.
 * An epoch drops every reply that a newer question, a mode change or leaving the screen has made stale.
 *
 * [onChange] is called when Ask became offered or stopped being offered ([noModel]: a start was refused because
 * no model is configured), so the Search view can rebuild its modes and leave Ask for Conversations.
 */
class AskState(
    private val repo: WhatsAppRepository,
    private val scope: CoroutineScope,
    private val pollMs: Long = ASK_POLL_MS,
    private val onChange: (noModel: Boolean) -> Unit = {},
) {
    /** The server has a model to answer with. Unknown (false) until the first status read lands. */
    var available by mutableStateOf(false)
        private set

    /** The snapshot on screen; null for the empty state. */
    var job by mutableStateOf<WaAskJob?>(null)
        private set

    /** A fixed line over the empty state: an expired job, or a 400's reason. */
    var notice by mutableStateOf("")
        private set

    /** Counts the questions asked, so the screen starts a new one at the top. */
    var runSeq by mutableIntStateOf(0)
        private set

    private var viewOpen = false
    private var active = false
    private var epoch = 0
    private var statusSeq = 0
    private var misses = 0
    private var pollJob: Job? = null

    private fun current(mine: Int): Boolean = active && viewOpen && mine == epoch

    // -- lifecycle -----------------------------------------------------------------------------

    /** The Search view is on screen: read whether Ask is on offer, and pick up the current job when Ask is the mode. */
    fun viewShown() {
        viewOpen = true
        read()
    }

    /** The Search view left the screen: nothing keeps asking; coming back resumes. */
    fun viewHidden() {
        viewOpen = false
        stopPoll()
        epoch++
        statusSeq++
    }

    /** Ask became the mode, or stopped being it: the polling follows. */
    fun setActive(on: Boolean) {
        if (on == active) return
        active = on
        stopPoll()
        epoch++
        if (on && viewOpen) read()
    }

    /** One status read: whether Ask is offered; when it is the mode, also the current job. A failed read changes nothing. */
    private fun read() {
        val seq = ++statusSeq
        val follow = active
        val mine = if (follow) ++epoch else epoch
        scope.launch {
            when (val r = repo.askStatus()) {
                is AskReply.Ok -> {
                    if (seq != statusSeq) return@launch
                    applyAvailable(r.value.available)
                    if (follow && available && current(mine)) r.value.job?.let { show(it, mine) }
                }
                is AskReply.Err -> when (r.error) {
                    AskError.Off, AskError.NoModel, AskError.Gone -> if (seq == statusSeq) applyAvailable(false)
                    else -> Unit
                }
            }
        }
    }

    private fun applyAvailable(on: Boolean, noModel: Boolean = false) {
        if (!on) job = null
        if (on == available && !noModel) return
        available = on
        onChange(noModel)
    }

    // -- one job -------------------------------------------------------------------------------

    /** Show a snapshot; keep asking about it while it is going. */
    private fun show(next: WaAskJob, mine: Int) {
        misses = 0
        // A cancel the phone sent shows at once; a poll that crossed it must not take it back.
        val keep = job?.let { it.id != null && it.id == next.id && it.cancelRequested } == true
        job = inReadingOrder(if (keep && !isFinished(next.state)) next.copy(cancelRequested = true) else next)
        notice = ""
        if (shouldPoll(job)) schedule(mine)
    }

    private fun schedule(mine: Int) {
        pollJob?.cancel()
        pollJob = scope.launch {
            delay(pollMs)
            poll(mine)
        }
    }

    private suspend fun poll(mine: Int) {
        // This poll is no longer waiting: the next one is scheduled from its answer, and a stale answer is dropped by the epoch.
        pollJob = null
        if (!current(mine)) return
        val id = job?.id ?: return
        when (val r = repo.askJob(id)) {
            is AskReply.Ok -> if (current(mine)) show(r.value, mine)
            is AskReply.Err -> {
                if (!current(mine)) return
                if (r.error == AskError.Gone) {
                    job = null
                    notice = ASK_GONE_TEXT
                } else if (++misses >= ASK_MAX_MISSES) {
                    job = askRequestFailed(job?.question.orEmpty())
                } else {
                    schedule(mine)
                }
            }
        }
    }

    private fun stopPoll() {
        pollJob?.cancel()
        pollJob = null
    }

    /** Ask [question]: a starting job is shown at once, then replaced by what the server says. */
    fun submit(question: String) {
        val q = question.trim()
        if (q.isEmpty() || !active) return
        stopPoll()
        val mine = ++epoch
        runSeq++
        misses = 0
        notice = ""
        job = WaAskJob(id = null, state = "starting", question = q)
        scope.launch {
            when (val r = repo.askStart(q)) {
                is AskReply.Ok -> if (current(mine)) show(r.value, mine)
                is AskReply.Err -> {
                    if (!current(mine)) return@launch
                    when (val e = r.error) {
                        // One at a time: follow the one that runs.
                        is AskError.Busy -> e.job?.let { show(it, mine) } ?: run { job = askRequestFailed(q) }
                        AskError.NoModel -> {
                            job = null
                            applyAvailable(false, noModel = true)
                        }
                        is AskError.Refused -> {
                            job = null
                            notice = e.reason
                        }
                        else -> job = askRequestFailed(q)
                    }
                }
            }
        }
    }

    /** Stop the running job: "Stopping…" shows at once, then the server's word. */
    fun cancel() {
        val now = job ?: return
        val id = now.id ?: return
        if (!shouldPoll(now) || now.cancelRequested) return
        val mine = epoch
        job = now.copy(cancelRequested = true)
        scope.launch {
            when (val r = repo.askCancel(id)) {
                is AskReply.Ok -> if (current(mine)) {
                    stopPoll()
                    show(r.value, mine)
                }
                // Gone: nothing left to stop.
                is AskReply.Err -> if (current(mine) && r.error == AskError.Gone) {
                    stopPoll()
                    job = null
                    notice = ASK_GONE_TEXT
                }
            }
        }
    }
}
