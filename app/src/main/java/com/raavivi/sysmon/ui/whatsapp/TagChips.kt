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
import androidx.compose.material.icons.outlined.Timeline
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Whether the "Your tags" row is on screen: a selection to turn off, a deleted-tag note, or counts the last answer brought. */
internal fun tagRowShown(conv: ConvSearchState): Boolean = idRowShown(conv, conv.tags)

/** Whether the "Storylines" row is on screen: a selection to turn off, a gone-storyline note, or counts the last answer brought. */
internal fun storylineRowShown(conv: ConvSearchState): Boolean = idRowShown(conv, conv.storylines)

private fun idRowShown(conv: ConvSearchState, f: IdFilter): Boolean =
    f.selected.isNotEmpty() || f.goneNote || (conv.phase == SearchPhase.DONE && f.counts.isNotEmpty())

/** The owner's tag chips: "Your tags", the selected tags, Clear, then the rest, in one scrolling row like the themes. */
@Composable
internal fun TagChipsRow(conv: ConvSearchState, c: ChatColors) {
    val tags = conv.tags
    val chips = remember(tags.selected, tags.counts, tags.names) { tagChips(tags.selected, tags.counts, tags.names) }
    IdChipsRow(
        label = "Your tags",
        clearDescription = "Clear tags",
        chips = chips,
        offIcon = Icons.AutoMirrored.Outlined.Label,
        spoken = ::tagChipLabel,
        c = c,
        onPress = conv::pressTag,
        onClear = conv::clearTags,
    )
}

/** The storyline chips: "Storylines", the selected storylines, Clear, then the rest; a timeline icon tells them from the tags. */
@Composable
internal fun StorylineChipsRow(conv: ConvSearchState, c: ChatColors) {
    val f = conv.storylines
    val chips = remember(f.selected, f.counts, f.names) { storylineChips(f.selected, f.counts, f.names) }
    IdChipsRow(
        label = "Storylines",
        clearDescription = "Clear storylines",
        chips = chips,
        offIcon = Icons.Outlined.Timeline,
        spoken = ::storylineChipLabel,
        c = c,
        onPress = conv::pressStoryline,
        onClear = conv::clearStorylines,
    )
}

/**
 * One id-keyed chip row: [label], the selected chips (in pick order), Clear, then the rest, in one scrolling row
 * like the themes. [offIcon] stands in front of a chip while it is off (a check once on) so the rows read apart
 * without a new colour.
 */
@Composable
private fun IdChipsRow(
    label: String,
    clearDescription: String,
    chips: List<IdChip>,
    offIcon: ImageVector,
    spoken: (IdChip) -> String,
    c: ChatColors,
    onPress: (Long) -> Unit,
    onClear: () -> Unit,
) {
    val selectedCount = chips.count { it.selected }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        item(key = "label") { RowLabel(label, c) }
        items(chips.take(selectedCount), key = { "on:" + it.id }) { IdChipView(it, offIcon, spoken(it), c) { onPress(it.id) } }
        if (selectedCount > 0) item(key = "clear") { ClearChip(clearDescription, c, onClear) }
        items(chips.drop(selectedCount), key = { "off:" + it.id }) { IdChipView(it, offIcon, spoken(it), c) { onPress(it.id) } }
    }
}

/**
 * One chip: the theme chip's look, with [offIcon] in front while it is off (a check once on). The name is one
 * ellipsised line, the count follows in a quieter style. A screen reader hears [spoken], not the label's texts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IdChipView(chip: IdChip, offIcon: ImageVector, spoken: String, c: ChatColors, onClick: () -> Unit) {
    FilterChip(
        selected = chip.selected,
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = spoken },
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
                Icon(offIcon, contentDescription = null, tint = c.meta, modifier = Modifier.size(FilterChipDefaults.IconSize))
            }
        },
        colors = filterChipColorsFor(c),
        border = filterChipBorderFor(c, chip.selected),
    )
}
