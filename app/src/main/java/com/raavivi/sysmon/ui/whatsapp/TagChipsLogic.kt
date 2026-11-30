package com.raavivi.sysmon.ui.whatsapp

import com.raavivi.sysmon.core.model.WaSmartTagCount
import com.raavivi.sysmon.core.net.ApiResult

/**
 * The "Your tags" chips over the Conversations results: the tag-specific numbers and words over the shared
 * id-keyed logic in IdChipsLogic.kt. Tag names are the owner's private text: nothing here logs.
 */

/** The server filters on at most this many smart tags at once. */
const val MAX_TAGS = 5

/** The note shown when a sixth tag is pressed. */
const val TAG_CAP_NOTE = "Up to 5 tags at once"

/** The note shown when the server says a picked tag was deleted meanwhile. */
const val TAG_GONE_NOTE = "A tag you picked was deleted."

typealias TagToggle = IdToggle
typealias TagChip = IdChip

/** Press tag [id]: it leaves the selection when in it, else joins it, up to [MAX_TAGS]. */
fun toggleTag(selected: List<Long>, id: Long): TagToggle = toggleId(selected, id, MAX_TAGS)

fun cleanTagCounts(counts: List<WaSmartTagCount>): List<WaSmartTagCount> = cleanIdCounts(counts)

/** The tag chips in row order; a selected tag the reply no longer lists keeps its last name seen, else "Tag <id>". */
fun tagChips(selected: List<Long>, counts: List<WaSmartTagCount>, names: Map<Long, String> = emptyMap()): List<TagChip> =
    idChips(selected, counts, names, "Tag")

/** What a screen reader says for a chip: "Weekend plans, your tag, 6 conversations". */
fun tagChipLabel(chip: TagChip): String = idChipLabel(chip, "your tag")

/** The server's 400 for a selected tag that no longer exists. */
fun isTagGone(err: ApiResult.Err): Boolean = isGone400(err, "no such smart tag")
