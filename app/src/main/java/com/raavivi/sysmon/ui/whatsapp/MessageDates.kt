package com.raavivi.sysmon.ui.whatsapp

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The date filter of the Messages mode, as pure decisions: what is selected, the unix-second window it sends
 * as `since` / `until`, and the words on its pill. No UI here; the dates are device-local days.
 */

/** How far back a preset reaches, counted in local days before today. */
enum class DatePreset(val days: Long, val label: String) {
    PAST_WEEK(7, "Past week"),
    PAST_MONTH(30, "Past month"),
    PAST_YEAR(365, "Past year"),
}

/** The date filter: none, a preset ending today, or a range of whole days picked by hand. */
sealed interface DateSel {
    data object Any : DateSel
    data class Preset(val preset: DatePreset) : DateSel

    /** Both days are inside the range; a reversed pair means the same range. */
    data class Range(val start: LocalDate, val end: LocalDate) : DateSel
}

/**
 * The `since` (inclusive) and `until` (exclusive) unix seconds of [sel] at [now] in [zone], or null for no filter.
 * A preset runs from the start of the local day N days back to the end of today; a range covers both its days
 * whole. `until` is the start of the day after, because the server excludes it.
 */
fun dateWindow(sel: DateSel, now: Instant, zone: ZoneId): Pair<Long, Long>? = when (sel) {
    DateSel.Any -> null
    is DateSel.Preset -> {
        val today = now.atZone(zone).toLocalDate()
        dayBounds(today.minusDays(sel.preset.days), today, zone)
    }
    is DateSel.Range -> dayBounds(sel.start, sel.end, zone)
}

private fun dayBounds(a: LocalDate, b: LocalDate, zone: ZoneId): Pair<Long, Long> {
    val first = if (a.isAfter(b)) b else a
    val last = if (a.isAfter(b)) a else b
    return first.atStartOfDay(zone).toEpochSecond() to last.plusDays(1).atStartOfDay(zone).toEpochSecond()
}

private val DayMonth: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val DayMonthYear: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** The pill's words: "Any time", a preset's label, or the range as "3 Feb – 9 Mar 2026" (a year at each end when they differ). */
fun dateLabel(sel: DateSel): String = when (sel) {
    DateSel.Any -> "Any time"
    is DateSel.Preset -> sel.preset.label
    is DateSel.Range -> {
        val first = if (sel.start.isAfter(sel.end)) sel.end else sel.start
        val last = if (sel.start.isAfter(sel.end)) sel.start else sel.end
        when {
            first == last -> last.format(DayMonthYear)
            first.year == last.year -> "${first.format(DayMonth)} – ${last.format(DayMonthYear)}"
            else -> "${first.format(DayMonthYear)} – ${last.format(DayMonthYear)}"
        }
    }
}
