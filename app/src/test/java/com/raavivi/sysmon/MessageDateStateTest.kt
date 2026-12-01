package com.raavivi.sysmon

import com.raavivi.sysmon.ui.whatsapp.DatePreset
import com.raavivi.sysmon.ui.whatsapp.DateSel
import com.raavivi.sysmon.ui.whatsapp.SEARCH_DEBOUNCE_MS
import com.raavivi.sysmon.ui.whatsapp.SearchChip
import com.raavivi.sysmon.ui.whatsapp.SearchMode
import com.raavivi.sysmon.ui.whatsapp.WhatsAppSearch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

/** The Messages date filter through the Search view state: what the query asks for, clearing, counting. Made-up data only. */
@OptIn(ExperimentalCoroutinesApi::class)
class MessageDateStateTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val repo = FakeWhatsAppRepository()
    private val zone = ZoneId.of("Africa/Johannesburg")
    private val clock = Clock.fixed(LocalDate.of(2026, 3, 10).atTime(15, 30).atZone(zone).toInstant(), zone)

    private lateinit var search: WhatsAppSearch

    private fun start(y: Int, m: Int, d: Int): Long = LocalDate.of(y, m, d).atStartOfDay(zone).toEpochSecond()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        search = WhatsAppSearch(repo, CoroutineScope(dispatcher), { null }, {}, {}, clock = clock)
        search.onQueryChange("cinema")
        dispatcher.scheduler.advanceTimeBy(SEARCH_DEBOUNCE_MS + 1)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `a query with no date filter sends no since or until`() {
        assertNull(repo.searchCalls.last().since)
        assertNull(repo.searchCalls.last().until)
    }

    @Test
    fun `pressing a preset reruns the search with its window`() {
        val before = repo.searchCalls.size

        search.pressDate(DateSel.Preset(DatePreset.PAST_WEEK))

        assertEquals(before + 1, repo.searchCalls.size)
        assertEquals(start(2026, 3, 3), repo.searchCalls.last().since)
        assertEquals(start(2026, 3, 11), repo.searchCalls.last().until)
    }

    @Test
    fun `a picked range reruns the search and keeps the other chips`() {
        search.pressChip(SearchChip.THEIRS)

        search.pressDate(DateSel.Range(LocalDate.of(2026, 2, 3), LocalDate.of(2026, 3, 9)))

        val call = repo.searchCalls.last()
        assertEquals(start(2026, 2, 3), call.since)
        assertEquals(start(2026, 3, 10), call.until)
        assertEquals(false, call.fromMe)
    }

    @Test
    fun `Any time clears the window`() {
        search.pressDate(DateSel.Preset(DatePreset.PAST_MONTH))

        search.pressDate(DateSel.Any)

        assertNull(repo.searchCalls.last().since)
        assertNull(repo.searchCalls.last().until)
        assertEquals(0, search.activeFilters)
    }

    @Test
    fun `the date counts as a filter and Clear all clears it with the chips`() {
        search.pressChip(SearchChip.PHOTOS)
        search.pressDate(DateSel.Preset(DatePreset.PAST_YEAR))
        assertEquals(2, search.activeFilters)

        search.clearAllFilters()

        assertEquals(0, search.activeFilters)
        assertEquals(DateSel.Any, search.messages.chips.date)
        assertNull(repo.searchCalls.last().since)
        assertNull(repo.searchCalls.last().media)
    }

    @Test
    fun `the date survives a trip to another mode and back`() {
        search.pressDate(DateSel.Preset(DatePreset.PAST_MONTH))

        search.setMode(SearchMode.TAGS)
        search.setMode(SearchMode.MESSAGES)

        assertEquals(DateSel.Preset(DatePreset.PAST_MONTH), search.messages.chips.date)
        assertEquals(1, search.activeFilters)
    }

    @Test
    fun `the next page keeps the first page's window`() {
        repo.searchResponder = { c ->
            if (c.offset == null) {
                com.raavivi.sysmon.core.net.ApiResult.Ok(com.raavivi.sysmon.core.model.WaSearchResponse(nextOffset = 100))
            } else {
                com.raavivi.sysmon.core.net.ApiResult.Ok(com.raavivi.sysmon.core.model.WaSearchResponse())
            }
        }
        search.pressDate(DateSel.Preset(DatePreset.PAST_WEEK))
        val first = repo.searchCalls.last()

        search.loadMore()

        val more = repo.searchCalls.last()
        assertEquals(100, more.offset)
        assertEquals(first.since, more.since)
        assertEquals(first.until, more.until)
        assertTrue(more.since != null)
    }
}
