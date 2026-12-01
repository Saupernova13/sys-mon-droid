package com.raavivi.sysmon.ui.whatsapp

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.raavivi.sysmon.core.model.WaAskJob

/**
 * The Ask mode's pane (#316): the empty state, then one job as the view its state calls for. The primary action of
 * each state is pinned at the bottom, in the thumb's reach: Stop while it works, "Ask another" once it is done.
 * Everything above scrolls and keeps its place when a source opens its chat and the user comes back.
 *
 * [onFill] puts an example in the field (never sends it); [onAskAnother] empties the field and opens the keyboard.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AskResults(
    vm: WhatsAppViewModel,
    c: ChatColors,
    onAskAnother: () -> Unit,
    onFill: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ask = vm.search.ask
    val job = ask.job
    val reduced = rememberReducedMotion()
    Column(modifier) {
        // The pane first, the pinned action under it.
        Column(Modifier.weight(1f)) {
            if (job == null) AskEmpty(ask.notice, c, onFill)
            // A new question starts a new list, at the top.
            else key(ask.runSeq) { AskJobList(vm, job, c, reduced) }
        }
        if (job != null) {
            val working = isWorking(job)
            // Not while the keyboard is up: the bar would float above it and cover the answer.
            if (working || !WindowInsets.isImeVisible) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    if (working) {
                        OutlinedButton(
                            onClick = ask::cancel,
                            enabled = job.id != null && !job.cancelRequested,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            border = BorderStroke(1.dp, c.accent.copy(alpha = 0.5f)),
                        ) { Text("Stop", style = chatSecondaryStyle(c.accent, FontWeight.SemiBold)) }
                    } else {
                        Button(
                            onClick = onAskAnother,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                        ) { Text("Ask another", style = chatSecondaryStyle(c.onAccent, FontWeight.SemiBold)) }
                    }
                }
            }
        }
    }
}

/** Nothing asked yet, never blank: what Ask is, three examples that only fill the field, and the caveat. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AskEmpty(notice: String, c: ChatColors, onFill: (String) -> Unit) {
    ScrollingState {
        if (notice.isNotEmpty()) {
            InfoBanner(notice, c, Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite })
        }
        CenteredNote(Icons.Filled.AutoAwesome, ASK_EMPTY_LINE, "", c) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                for (q in AskExamples) SearchPill(q, on = false, c = c, onClick = { onFill(q) })
            }
            Text(ASK_CAVEAT, style = chatSecondaryStyle(c.meta))
        }
    }
}

/**
 * One job. The question (SemiBold, secondary size) leads; then, by state: the status line, the steps as they come
 * and the answer's skeleton; or the answer card, its sources and the folded steps; or a note with what to do next.
 */
@Composable
private fun AskJobList(vm: WhatsAppViewModel, job: WaAskJob, c: ChatColors, reduced: Boolean) {
    val s = vm.search
    val view = askViewOf(job)
    val working = view == AskView.STARTING || view == AskView.RUNNING
    // Only an answer that arrives while this screen watches gets its entrance; one that is already there just is.
    var watched by remember { mutableStateOf(false) }
    LaunchedEffect(working) { if (working) watched = true }
    val hideKeyboard = rememberHideKeyboard()
    val open: (OpenTarget) -> Unit = { target ->
        hideKeyboard()
        vm.openCitation(target)
    }
    LazyColumn(
        state = rememberSearchListState(s, SearchMode.ASK),
        modifier = Modifier.fillMaxSize().hideKeyboardOnScroll(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "question") {
            Text(job.question, style = chatSecondaryStyle(c.ink, FontWeight.SemiBold))
        }
        when (view) {
            AskView.STARTING, AskView.RUNNING -> {
                item(key = "status") {
                    Text(askStatusText(job), style = chatSecondaryStyle(c.meta), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                if (job.steps.isNotEmpty()) item(key = "steps") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        job.steps.forEachIndexed { i, step -> key(i) { AskStepRow(step, c, reduced) } }
                    }
                }
                item(key = "skeleton") { AskSkeleton(c, reduced) }
            }
            AskView.FOUND -> {
                val answer = job.answer
                if (answer != null) {
                    val cards = citationCards(answer.citations)
                    item(key = "answer") {
                        AskAnswerCard(answer, c, animate = watched, reduced = reduced) { ref ->
                            answer.citations.firstOrNull { it.ref == ref }?.let { open(openTarget(it)) }
                        }
                    }
                    if (cards.isNotEmpty()) item(key = "sources") {
                        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Sources", style = chatSecondaryStyle(c.ink, FontWeight.SemiBold))
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                for (card in cards) {
                                    AskSourceCard(card, vm.searchChatName(card.chat, card.chatName), c, open)
                                }
                            }
                        }
                    }
                }
                howItem(job, c)
            }
            AskView.NOT_FOUND -> {
                item(key = "note") {
                    AskNoteCard(job.answer?.text?.takeIf { it.isNotBlank() } ?: ASK_NOT_FOUND_TEXT, Icons.Filled.SearchOff, c, strong = true, padding = 24)
                }
                item(key = "conversations") {
                    TextButton(onClick = { s.askAsSearch(job.question) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Try a conversation search", style = chatSecondaryStyle(c.accent, FontWeight.SemiBold))
                    }
                }
                howItem(job, c)
            }
            AskView.CANCELLED, AskView.FAILED -> {
                item(key = "note") {
                    val text = if (view == AskView.CANCELLED) ASK_STOPPED_TEXT else askErrorText(job.error)
                    AskNoteCard(text, Icons.Filled.Info, c, strong = false)
                }
                if (canRetry(job)) item(key = "retry") {
                    TextButton(onClick = { s.ask.submit(job.question) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Try again", style = chatSecondaryStyle(c.accent, FontWeight.SemiBold))
                    }
                }
                howItem(job, c)
            }
        }
    }
}

/** The folded steps under an answer or a note; nothing when there were none. */
private fun LazyListScope.howItem(job: WaAskJob, c: ChatColors) {
    if (job.steps.isEmpty()) return
    item(key = "how") { AskHow(job.steps, c) }
}
