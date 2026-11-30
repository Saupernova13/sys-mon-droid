package com.raavivi.sysmon.ui.whatsapp

import com.raavivi.sysmon.core.model.WaSmartTagCount
import com.raavivi.sysmon.core.net.ApiResult

/**
 * The decisions behind the id-keyed chip rows over the Conversations results ("Your tags" and "Storylines"), with
 * no UI: the selection and its cap, the chip order, the texts. Both rows share the wire shape `{id, name, count}`
 * ([WaSmartTagCount]). Names are the owner's private text: nothing here logs.
 */

/** The selection after a press: [capped] when one past the cap was refused (the selection is then unchanged). */
data class IdToggle(val selected: List<Long>, val capped: Boolean = false)

/** One chip: the item, how many results belong to it, and whether it is on. */
data class IdChip(val id: Long, val name: String, val count: Int, val selected: Boolean)

/** Press [id]: it leaves the selection when in it, else joins it, up to [max]. */
fun toggleId(selected: List<Long>, id: Long, max: Int): IdToggle {
    if (id <= 0) return IdToggle(selected)
    if (id in selected) return IdToggle(selected - id)
    if (selected.size >= max) return IdToggle(selected, capped = true)
    return IdToggle(selected + id)
}

/** The server's counts without bad ids, blank names, non-positive counts and repeated ids (the first is kept), in its order. */
fun cleanIdCounts(counts: List<WaSmartTagCount>): List<WaSmartTagCount> {
    val seen = HashSet<Long>()
    return counts.filter { it.id > 0 && it.name.isNotBlank() && it.count > 0 && seen.add(it.id) }
}

/**
 * The chips in row order: the selected ones first (in the order they were picked); a selected item the reply no
 * longer lists stays with count 0 and the last name seen ([names], else "[fallback] <id>") so it can be turned
 * off; then the rest in the server's order.
 */
fun idChips(selected: List<Long>, counts: List<WaSmartTagCount>, names: Map<Long, String>, fallback: String): List<IdChip> {
    val byId = counts.associateBy { it.id }
    val on = selected.map { id ->
        val c = byId[id]
        IdChip(id, c?.name ?: names[id]?.takeIf { it.isNotBlank() } ?: "$fallback $id", c?.count ?: 0, selected = true)
    }
    val rest = counts.filter { it.id !in selected }.map { IdChip(it.id, it.name, it.count, selected = false) }
    return on + rest
}

/** What a screen reader says for a chip: "Weekend plans, your tag, 6 conversations" ([kind] is "your tag" or "storyline"). */
fun idChipLabel(chip: IdChip, kind: String): String =
    "${chip.name}, $kind, ${chip.count} ${if (chip.count == 1) "conversation" else "conversations"}"

/** The server's 400 whose reason contains [reason] ("no such smart tag", "no such storyline"). */
fun isGone400(err: ApiResult.Err, reason: String): Boolean =
    err.code == 400 && err.message.contains(reason, ignoreCase = true)
