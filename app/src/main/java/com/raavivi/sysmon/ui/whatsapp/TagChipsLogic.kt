package com.raavivi.sysmon.ui.whatsapp

import com.raavivi.sysmon.core.model.WaSmartTagCount
import com.raavivi.sysmon.core.net.ApiResult

/**
 * The decisions behind the "Your tags" chips over the Conversations results, with no UI: the selection and its
 * cap, the chip order, the texts. Tag names are the owner's private text: nothing here logs.
 */

/** The server filters on at most this many smart tags at once. */
const val MAX_TAGS = 5

/** The note shown when a sixth tag is pressed. */
const val TAG_CAP_NOTE = "Up to 5 tags at once"

/** The note shown when the server says a picked tag was deleted meanwhile. */
const val TAG_GONE_NOTE = "A tag you picked was deleted."

/** The selection after a press: [capped] when a sixth tag was refused (the selection is then unchanged). */
data class TagToggle(val selected: List<Long>, val capped: Boolean = false)

/** One chip: the tag, how many results belong to it, and whether it is on. */
data class TagChip(val id: Long, val name: String, val count: Int, val selected: Boolean)

/** Press tag [id]: it leaves the selection when in it, else joins it, up to [MAX_TAGS]. */
fun toggleTag(selected: List<Long>, id: Long): TagToggle {
    if (id <= 0) return TagToggle(selected)
    if (id in selected) return TagToggle(selected - id)
    if (selected.size >= MAX_TAGS) return TagToggle(selected, capped = true)
    return TagToggle(selected + id)
}

/** The server's counts without bad ids, blank names, non-positive counts and repeated ids (the first is kept), in its order. */
fun cleanTagCounts(counts: List<WaSmartTagCount>): List<WaSmartTagCount> {
    val seen = HashSet<Long>()
    return counts.filter { it.id > 0 && it.name.isNotBlank() && it.count > 0 && seen.add(it.id) }
}

/**
 * The chips in row order: the selected ones first (in the order they were picked); a selected tag the reply no
 * longer lists stays with count 0 and the last name seen ([names], else "Tag <id>") so it can be turned off; then
 * the rest in the server's order.
 */
fun tagChips(selected: List<Long>, counts: List<WaSmartTagCount>, names: Map<Long, String> = emptyMap()): List<TagChip> {
    val byId = counts.associateBy { it.id }
    val on = selected.map { id ->
        val c = byId[id]
        TagChip(id, c?.name ?: names[id]?.takeIf { it.isNotBlank() } ?: "Tag $id", c?.count ?: 0, selected = true)
    }
    val rest = counts.filter { it.id !in selected }.map { TagChip(it.id, it.name, it.count, selected = false) }
    return on + rest
}

/** What a screen reader says for a chip: "Weekend plans, your tag, 6 conversations". */
fun tagChipLabel(chip: TagChip): String =
    "${chip.name}, your tag, ${chip.count} ${if (chip.count == 1) "conversation" else "conversations"}"

/** The server's 400 for a selected tag that no longer exists. */
fun isTagGone(err: ApiResult.Err): Boolean =
    err.code == 400 && err.message.contains("no such smart tag", ignoreCase = true)
