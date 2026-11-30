package com.raavivi.sysmon.ui.chatindex

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.raavivi.sysmon.core.model.SmartTag
import com.raavivi.sysmon.core.model.StResult
import com.raavivi.sysmon.core.model.WaPos

// The smart tags tab's rows: a tag in the list, a conversation with its Yes | No answer, and a small outlined
// badge. Everything shown is private text and never logged.

/** A small outlined pill: a probability ("72%") or "1 label lost". */
@Composable
internal fun StBadge(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

/** One tag of the list: its name, then how many conversations it holds (or what it needs) and the lost note. */
@Composable
internal fun TagRow(t: SmartTag, onClick: () -> Unit) {
    OutlinedCard(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(t.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    countLine(t),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (t.lost > 0) StBadge(lostNote(t.lost))
            }
        }
    }
}

/**
 * One conversation: the chat, when it was and (once the tag has learned) how likely it belongs, its card title,
 * and a Yes | No toggle. Tapping the text opens the chat there. While [busy] the toggle is off and shows [label],
 * the answer being written.
 */
@Composable
internal fun ResultRow(r: StResult, label: Int, busy: Boolean, onOpen: (() -> Unit)?, onLabel: (Int) -> Unit) {
    OutlinedCard(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(
                Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .then(if (onOpen != null) Modifier.clickable(onClickLabel = "Open chat", onClick = onOpen) else Modifier),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(resultChat(r), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        rangeText(WaPos(r.startTs, r.startRowid), WaPos(r.endTs, r.endRowid)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    probabilityText(r.score)?.let { StBadge(it) }
                }
                Text(resultTitle(r), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                YesNo(label = label, enabled = !busy, onPress = onLabel)
            }
        }
    }
}

/** The two-segment Yes | No toggle: pressing the pressed one takes the answer back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YesNo(label: Int, enabled: Boolean, onPress: (Int) -> Unit) {
    val yes = label == 1
    val no = label == -1
    MultiChoiceSegmentedButtonRow {
        SegmentedButton(
            checked = yes,
            onCheckedChange = { onPress(1) },
            shape = SegmentedButtonDefaults.itemShape(0, 2),
            enabled = enabled,
            colors = SegmentedButtonDefaults.colors(
                activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
            icon = { AnswerIcon(yes) { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(SegmentedButtonDefaults.IconSize)) } },
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = if (yes) "Yes, selected" else "Yes" },
        ) { Text("Yes") }
        SegmentedButton(
            checked = no,
            onCheckedChange = { onPress(-1) },
            shape = SegmentedButtonDefaults.itemShape(1, 2),
            enabled = enabled,
            icon = { AnswerIcon(no) { Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(SegmentedButtonDefaults.IconSize)) } },
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = if (no) "No, selected" else "No" },
        ) { Text("No") }
    }
}

/** The check or close mark, drawn only while its answer is the one given (the default icon animates its width). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnswerIcon(on: Boolean, mark: @Composable () -> Unit) {
    SegmentedButtonDefaults.Icon(active = on, activeContent = mark)
}
