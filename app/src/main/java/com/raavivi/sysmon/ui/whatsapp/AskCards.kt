package com.raavivi.sysmon.ui.whatsapp

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.raavivi.sysmon.core.model.WaAskAnswer
import com.raavivi.sysmon.core.model.WaAskStep

/*
 * The parts of an Ask answer's screen (AskResults.kt puts them in order): the send button, a step of the loop, the
 * answer's skeleton, the answer card with its numbered links, a source card, a note and the folded steps. Three
 * chat text styles and two weights; 8 dp inside a group, 16 between items; cards are 16 dp rounded, c.inBg.
 * The question, the steps and the answer are chat text: held in state only, never logged.
 */

/** The send button at the end of the field: 48 dp, accent when there is a question to send. */
@Composable
internal fun AskSendButton(enabled: Boolean, c: ChatColors, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp)) {
        Icon(Icons.Filled.ArrowUpward, contentDescription = "Ask", tint = if (enabled) c.accent else c.meta)
    }
}

private fun stepIcon(kind: StepKind): ImageVector = when (kind) {
    StepKind.SEARCH -> Icons.Filled.Search
    StepKind.OPEN -> Icons.Filled.Visibility
    StepKind.BETWEEN -> Icons.Filled.DateRange
}

/** One step of the loop: a small icon and what it did, in the meta colour. A new one fades in (plain under reduced motion). */
@Composable
internal fun AskStepRow(step: WaAskStep, c: ChatColors, reduced: Boolean) {
    val label = stepLabel(step)
    val shown = remember { MutableTransitionState(reduced).apply { targetState = true } }
    AnimatedVisibility(shown, enter = fadeIn(tween(200))) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Icon(stepIcon(label.kind), contentDescription = null, tint = c.meta, modifier = Modifier.padding(top = 1.dp).size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(label.text, style = chatSecondaryStyle(c.meta))
        }
    }
}

/** Two pulsing lines where the answer will be; the pulse stops under reduced motion. */
@Composable
internal fun AskSkeleton(c: ChatColors, reduced: Boolean) {
    val pulse = if (reduced) 0.6f else {
        val t = rememberInfiniteTransition(label = "ask-skeleton")
        val a by t.animateFloat(0.4f, 0.8f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "alpha")
        a
    }
    Column(Modifier.fillMaxWidth().clearAndSetSemantics { }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().height(16.dp).alpha(pulse).clip(RoundedCornerShape(8.dp)).background(c.inBg))
        Box(Modifier.fillMaxWidth(0.6f).height(16.dp).alpha(pulse).clip(RoundedCornerShape(8.dp)).background(c.inBg))
    }
}

/** The answer's words, each `[E3]` marker a small accent number that opens its source. */
private fun answerText(answer: WaAskAnswer, c: ChatColors, onCite: (String) -> Unit): AnnotatedString = buildAnnotatedString {
    val pill = SpanStyle(color = c.accent, fontWeight = FontWeight.SemiBold, background = c.accent.copy(alpha = 0.15f))
    for (part in answerSegments(answer.text, answer.citations)) {
        when (part) {
            is AnswerPart.Text -> append(part.text)
            is AnswerPart.Cite -> withLink(
                LinkAnnotation.Clickable(part.ref, TextLinkStyles(pill)) { onCite(part.ref) },
            ) { append(" ${part.n} ") }
        }
    }
}

/**
 * The answer, the one thing to notice: a 24 dp card with the text and its numbered links. When [animate] it
 * enters with a 240 ms fade and an 8 dp rise (the fade alone under reduced motion); else it is just there.
 */
@Composable
internal fun AskAnswerCard(answer: WaAskAnswer, c: ChatColors, animate: Boolean, reduced: Boolean, onCite: (String) -> Unit) {
    val rise = with(LocalDensity.current) { 8.dp.roundToPx() }
    val shown = remember { MutableTransitionState(!animate).apply { targetState = true } }
    AnimatedVisibility(
        shown,
        enter = if (reduced) fadeIn(tween(240)) else fadeIn(tween(240)) + slideInVertically(tween(240)) { rise },
    ) {
        Text(
            answerText(answer, c, onCite),
            style = chatBodyStyle(c.ink),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.inBg).padding(24.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** A source's number, an accent ring. */
@Composable
private fun NumberBadge(n: Int, c: ChatColors) {
    Box(Modifier.size(24.dp).border(1.dp, c.accent, CircleShape), contentAlignment = Alignment.Center) {
        Text("$n", style = chatMetaStyle(c.accent).copy(fontWeight = FontWeight.SemiBold))
    }
}

/**
 * One cited conversation: its number(s), title, chat and date; a button per cited message ("A message at 09:12");
 * "Show in chat". [who] is the chat's display name. The buttons are siblings of the described row, never inside it.
 */
@Composable
internal fun AskSourceCard(card: CitationCard, who: String, c: ChatColors, onOpen: (OpenTarget) -> Unit) {
    val meta = listOf(if (card.title.isNotBlank()) who else "", card.date).filter { it.isNotBlank() }.joinToString(" · ")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.inBg).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = sourceDescription(card, who) },
            verticalAlignment = Alignment.Top,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { for (n in card.numbers) NumberBadge(n, c) }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    card.title.ifBlank { who },
                    style = chatBodyStyle(c.ink).copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (meta.isNotEmpty()) Text(meta, style = chatSecondaryStyle(c.meta), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        for (m in card.moments) {
            TextButton(
                onClick = { onOpen(m.target) },
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Source ${m.n}: a message at ${m.time}" },
            ) {
                Text("A message at ${m.time}", style = chatSecondaryStyle(c.accent, FontWeight.SemiBold))
            }
        }
        ShowInChatButton(c) { onOpen(card.target) }
    }
}

/**
 * A fixed note in a card: a neutral icon and its words. A model that failed or was stopped is not an error to
 * paint red, so this stays in the meta (or ink) colour.
 */
@Composable
internal fun AskNoteCard(text: String, icon: ImageVector, c: ChatColors, strong: Boolean, padding: Int = 16) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.inBg).padding(padding.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, contentDescription = null, tint = c.meta, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(16.dp))
        Text(text, style = chatBodyStyle(if (strong) c.ink else c.meta))
    }
}

/** "How it found this (N steps)": a 48 dp row that unfolds the steps under the answer. */
@Composable
internal fun AskHow(steps: List<WaAskStep>, c: ChatColors) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .semantics { role = Role.Button }
                .clickable(onClickLabel = if (open) "Hide the steps" else "Show the steps") { open = !open },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(howLabel(steps.size), style = chatSecondaryStyle(c.meta, FontWeight.SemiBold), modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null, tint = c.meta)
        }
        if (open) {
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (step in steps) AskStepRow(step, c, reduced = true)
            }
        }
    }
}
