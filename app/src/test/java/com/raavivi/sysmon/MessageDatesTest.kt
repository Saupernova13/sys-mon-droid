package com.raavivi.sysmon

import com.raavivi.sysmon.ui.whatsapp.ChipSel
import com.raavivi.sysmon.ui.whatsapp.DatePreset
import com.raavivi.sysmon.ui.whatsapp.DateSel
import com.raavivi.sysmon.ui.whatsapp.SearchChip
import com.raavivi.sysmon.ui.whatsapp.chipFilters
import com.raavivi.sysmon.ui.whatsapp.dateLabel
import com.raavivi.sysmon.ui.whatsapp.dateWindow
import com.raavivi.sysmon.ui.whatsapp.messageFilterCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The Messages date filter's window and labels, at a fixed clock and zone. */
class MessageDatesTest {

    private val zone = ZoneId.of("Africa/Johannesburg")

    private fun at(y: Int, m: Int, d: Int, hour: Int = 15): Instant =
        LocalDate.of(y, m, d).atTime(hour, 30).atZone(zone).toInstant()

    private fun start(y: Int, m: Int, d: Int): Long = LocalDate.of(y, m, d).atStartOfDay(zone).toEpochSecond()

    @Test
    fun `Any time has no window`() {
        assertNull(dateWindow(DateSel.Any, at(2026, 3, 10), zone))
    }

    @Test
    fun `past week runs from seven days back to the end of today`() {
        val w = dateWindow(DateSel.Preset(DatePreset.PAST_WEEK), at(2026, 3, 10), zone)!!

        assertEquals(start(2026, 3, 3), w.first)
        assertEquals(start(2026, 3, 11), w.second)
    }

    @Test
    fun `past month crosses a month boundary`() {
        val w = dateWindow(DateSel.Preset(DatePreset.PAST_MONTH), at(2026, 3, 10), zone)!!

        assertEquals(start(2026, 2, 8), w.first)
        assertEquals(start(2026, 3, 11), w.second)
    }

    @Test
    fun `past year crosses a year boundary and counts a leap day`() {
        val w = dateWindow(DateSel.Preset(DatePreset.PAST_YEAR), at(2026, 1, 5), zone)!!

        assertEquals(start(2025, 1, 5), w.first)
        assertEquals(start(2026, 1, 6), w.second)

        val leap = dateWindow(DateSel.Preset(DatePreset.PAST_YEAR), at(2028, 12, 31), zone)!!
        assertEquals(start(2028, 1, 1), leap.first)
        assertEquals(start(2029, 1, 1), leap.second)
    }

    @Test
    fun `a preset uses the local day, not the UTC one`() {
        // 00:30 local on the 10th is still the 9th in UTC.
        val now = LocalDate.of(2026, 3, 10).atTime(0, 30).atZone(zone).toInstant()

        val w = dateWindow(DateSel.Preset(DatePreset.PAST_WEEK), now, zone)!!

        assertEquals(start(2026, 3, 3), w.first)
        assertEquals(start(2026, 3, 11), w.second)
    }

    @Test
    fun `a range covers both of its days whole`() {
        val w = dateWindow(DateSel.Range(LocalDate.of(2026, 2, 3), LocalDate.of(2026, 3, 9)), at(2026, 6, 1), zone)!!

        assertEquals(start(2026, 2, 3), w.first)
        // The server excludes until, so it is the start of the day after the last day.
        assertEquals(start(2026, 3, 10), w.second)
    }

    @Test
    fun `a reversed range is the same range`() {
        val fwd = dateWindow(DateSel.Range(LocalDate.of(2026, 2, 3), LocalDate.of(2026, 3, 9)), at(2026, 6, 1), zone)
        val rev = dateWindow(DateSel.Range(LocalDate.of(2026, 3, 9), LocalDate.of(2026, 2, 3)), at(2026, 6, 1), zone)

        assertEquals(fwd, rev)
    }

    @Test
    fun `a one day range spans exactly that day`() {
        val day = LocalDate.of(2026, 3, 9)

        val w = dateWindow(DateSel.Range(day, day), at(2026, 6, 1), zone)!!

        assertEquals(24 * 60 * 60L, w.second - w.first)
    }

    @Test
    fun `labels read in words`() {
        assertEquals("Any time", dateLabel(DateSel.Any))
        assertEquals("Past week", dateLabel(DateSel.Preset(DatePreset.PAST_WEEK)))
        assertEquals("Past month", dateLabel(DateSel.Preset(DatePreset.PAST_MONTH)))
        assertEquals("Past year", dateLabel(DateSel.Preset(DatePreset.PAST_YEAR)))
        assertEquals("3 Feb – 9 Mar 2026", dateLabel(DateSel.Range(LocalDate.of(2026, 2, 3), LocalDate.of(2026, 3, 9))))
        assertEquals("3 Feb 2025 – 9 Mar 2026", dateLabel(DateSel.Range(LocalDate.of(2025, 2, 3), LocalDate.of(2026, 3, 9))))
        assertEquals("3 Feb – 9 Mar 2026", dateLabel(DateSel.Range(LocalDate.of(2026, 3, 9), LocalDate.of(2026, 2, 3))))
        assertEquals("9 Mar 2026", dateLabel(DateSel.Range(LocalDate.of(2026, 3, 9), LocalDate.of(2026, 3, 9))))
    }

    @Test
    fun `the chip filters carry the window and the count and none include the date`() {
        val sel = ChipSel(sender = SearchChip.MINE, date = DateSel.Preset(DatePreset.PAST_WEEK))

        val f = chipFilters(sel, at(2026, 3, 10), zone)

        assertEquals(true, f.fromMe)
        assertEquals(start(2026, 3, 3), f.since)
        assertEquals(start(2026, 3, 11), f.until)
        assertEquals(2, messageFilterCount(sel))
        assertEquals(false, ChipSel(date = DateSel.Preset(DatePreset.PAST_YEAR)).none)
        assertNull(chipFilters(ChipSel(), at(2026, 3, 10), zone).since)
    }
}
