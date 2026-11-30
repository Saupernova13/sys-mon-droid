package com.raavivi.sysmon.ui.chatindex

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.raavivi.sysmon.core.model.ChatOpenRequest
import com.raavivi.sysmon.core.model.Storyline

// The Storylines tab's rows: the build bar, a storyline in the list and a conversation on the timeline with its
// rail. Everything shown is private text and never logged.

/** The icon of the build bar's state. */
private fun buildIcon(k: BuildKind): ImageVector = when (k) {
    BuildKind.IDLE -> Icons.Filled.CheckCircle
    BuildKind.RUNNING -> Icons.Filled.Sync
    BuildKind.QUEUED -> Icons.Filled.Schedule
    BuildKind.FAILED -> Icons.Filled.ErrorOutline
}

/**
 * The build bar over the list: the state of the last build with an icon, a progress line while it runs or waits,
 * Update now and an overflow with Rebuild from scratch. Both actions are off while it runs or waits.
 */
@Composable
internal fun BuildBar(s: StorylinesState) {
    val b = s.build
    val kind = buildKind(b)
    val now = remember(b, s.phase) { System.currentTimeMillis() / 1000.0 }
    val enabled = !s.building && !s.asking
    var menu by remember { mutableStateOf(false) }
    OutlinedCard(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(
                    buildIcon(kind),
                    contentDescription = null,
                    tint = if (kind == BuildKind.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(buildLine(b, now), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
            if (s.building) LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = s::updateNow, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Update now")
                }
                Spacer(Modifier.weight(1f))
                Box {
                    IconButton(onClick = { menu = true }, enabled = enabled, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More update actions")
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Rebuild from scratch") }, onClick = { menu = false; s.askRebuild() })
                    }
                }
            }
        }
    }
}

/**
 * A storyline's name: the owner's or the model's in the normal colour, an automatic one muted and italic (it is only
 * its words).
 */
@Composable
internal fun StorylineName(s: Storyline, large: Boolean, modifier: Modifier = Modifier) {
    val chosen = isChosenName(s)
    Text(
        storylineTitle(s),
        style = if (large) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
        color = if (chosen) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        fontStyle = if (chosen) FontStyle.Normal else FontStyle.Italic,
        maxLines = if (large) 3 else 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** One storyline of the list: its name, then "6 conversations · 2 chats · Jan – May 2025". The whole card opens it. */
@Composable
internal fun StorylineCard(s: Storyline, onClick: () -> Unit) {
    OutlinedCard(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            StorylineName(s, large = false)
            Text(
                storylineFacts(s),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// -- the timeline ---------------------------------------------------------------------------------

/** The dot sits at the first text line of a row: 12 dp padding plus half of a 20 dp line, less its radius. */
private val DOT_CENTER = 22.dp
private val DOT_SIZE = 10.dp

/** The rail column: a 2 dp line through it (from the row above, to the row below) and, when [dot], a ring at the first text line. */
@Composable
private fun Rail(above: Boolean, below: Boolean, dot: Boolean) {
    val line = MaterialTheme.colorScheme.outlineVariant
    val ring = MaterialTheme.colorScheme.primary
    val fill = MaterialTheme.colorScheme.background
    Box(
        Modifier.width(24.dp).fillMaxHeight().drawBehind {
            val x = size.width / 2
            val cy = if (dot) DOT_CENTER.toPx() else 0f
            val w = 2.dp.toPx()
            if (above) drawLine(line, Offset(x, 0f), Offset(x, cy), w)
            if (below) drawLine(line, Offset(x, cy), Offset(x, size.height), w)
        },
    ) {
        if (dot) {
            Box(
                Modifier.padding(top = DOT_CENTER - DOT_SIZE / 2).align(Alignment.TopCenter).size(DOT_SIZE)
                    .background(fill, CircleShape).border(2.dp, ring, CircleShape),
            )
        }
    }
}

/** A month's sticky label ("March 2025"); the rail runs through it when the timeline carries on from the group above. */
@Composable
internal fun MonthHeader(g: MonthGroup) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(MaterialTheme.colorScheme.background).padding(start = 16.dp)) {
        Rail(above = g.continues, below = true, dot = false)
        Text(
            g.label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 4.dp),
        )
    }
}

/**
 * One conversation of the timeline: the rail with its dot, the chat, the dates and the card title, and a chevron.
 * The whole row (48 dp at least) opens the chat at that conversation.
 */
@Composable
internal fun TimelineItem(row: TimelineRow, onOpenChat: (ChatOpenRequest) -> Unit) {
    val r = row.conv
    val request = episodeRequest(r)
    Row(
        Modifier.fillMaxWidth()
            .height(IntrinsicSize.Min)
            .heightIn(min = 48.dp)
            .then(if (request != null) Modifier.clickable(onClickLabel = "Open chat") { onOpenChat(request) } else Modifier)
            .padding(start = 16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Rail(above = row.above, below = row.below, dot = true)
        Column(Modifier.weight(1f).padding(start = 12.dp, top = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(episodeChat(r), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(episodeRange(r), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(episodeTitle(r), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterVertically).padding(horizontal = 8.dp),
        )
    }
}
