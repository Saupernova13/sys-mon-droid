package com.raavivi.sysmon.ui.whatsapp

import com.raavivi.sysmon.core.model.WaStorylineCount
import com.raavivi.sysmon.core.net.ApiResult

/**
 * The "Storylines" chips over the Conversations results: the storyline-specific numbers and words over the shared
 * id-keyed logic in IdChipsLogic.kt. Storyline names are the owner's private text: nothing here logs.
 */

/** The server filters on at most this many storylines at once. */
const val MAX_STORYLINES = 5

/** The note shown when a sixth storyline is pressed. */
const val STORYLINE_CAP_NOTE = "Up to 5 storylines at once"

/** The note shown when the server says a picked storyline is gone (the storylines were rebuilt meanwhile). */
const val STORYLINE_GONE_NOTE = "A storyline you picked is gone."

/** Press storyline [id]: it leaves the selection when in it, else joins it, up to [MAX_STORYLINES]. */
fun toggleStoryline(selected: List<Long>, id: Long): IdToggle = toggleId(selected, id, MAX_STORYLINES)

fun cleanStorylineCounts(counts: List<WaStorylineCount>): List<WaStorylineCount> = cleanIdCounts(counts)

/** The storyline chips in row order; a selected storyline the reply no longer lists keeps its last name seen, else "Storyline <id>". */
fun storylineChips(selected: List<Long>, counts: List<WaStorylineCount>, names: Map<Long, String> = emptyMap()): List<IdChip> =
    idChips(selected, counts, names, "Storyline")

/** What a screen reader says for a chip: "Weekend plans, storyline, 6 conversations". */
fun storylineChipLabel(chip: IdChip): String = idChipLabel(chip, "storyline")

/** The server's 400 for a selected storyline that no longer exists. */
fun isStorylineGone(err: ApiResult.Err): Boolean = isGone400(err, "no such storyline")
