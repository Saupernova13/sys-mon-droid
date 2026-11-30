package com.raavivi.sysmon.ui.whatsapp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Whether the "Your tags" row is on screen: a selection to turn off, a deleted-tag note, or counts the last answer brought. */
internal fun tagRowShown(conv: ConvSearchState): Boolean =
    conv.tags.selected.isNotEmpty() || conv.tags.goneNote || (conv.phase == SearchPhase.DONE && conv.tags.counts.isNotEmpty())

/** The owner's tag chips: "Your tags", the selected tags, Clear, then the rest, in one scrolling row like the themes. */
@Composable
internal fun TagChipsRow(conv: ConvSearchState, c: ChatColors) {
    val tags = conv.tags
    val chips = remember(tags.selected, tags.counts, tags.names) { tagChips(tags.selected, tags.counts, tags.names) }
    val selectedCount = tags.selected.size
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        item(key = "label") { RowLabel("Your tags", c) }
        items(chips.take(selectedCount), key = { "on:" + it.id }) { TagChipView(it, c) { conv.pressTag(it.id) } }
        if (selectedCount > 0) item(key = "clear") { ClearChip("Clear tags", c, conv::clearTags) }
        items(chips.drop(selectedCount), key = { "off:" + it.id }) { TagChipView(it, c) { conv.pressTag(it.id) } }
    }
}

/**
 * One tag: the theme chip's look, with a tag icon in front while it is off (a check once on) so the two rows read
 * apart without a new colour. The name is one ellipsised line, the count follows in a quieter style.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TagChipView(chip: TagChip, c: ChatColors, onClick: () -> Unit) {
    FilterChip(
        selected = chip.selected,
        onClick = onClick,
        // The chip reads "Weekend plans, your tag, 6 conversations"; the label's own texts stay out of the reading.
        modifier = Modifier.semantics { contentDescription = tagChipLabel(chip) },
        label = {
            Row(Modifier.clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically) {
                Text(chip.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp))
                Spacer(Modifier.width(6.dp))
                Text(chip.count.toString(), style = MaterialTheme.typography.labelMedium, color = c.meta)
            }
        },
        leadingIcon = {
            if (chip.selected) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize))
            } else {
                Icon(Icons.AutoMirrored.Outlined.Label, contentDescription = null, tint = c.meta, modifier = Modifier.size(FilterChipDefaults.IconSize))
            }
        },
        colors = filterChipColorsFor(c),
        border = filterChipBorderFor(c, chip.selected),
    )
}
