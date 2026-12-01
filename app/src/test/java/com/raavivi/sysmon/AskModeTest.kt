package com.raavivi.sysmon

import com.raavivi.sysmon.core.data.whatsapp.AskError
import com.raavivi.sysmon.core.data.whatsapp.AskReply
import com.raavivi.sysmon.core.model.WaAskJob
import com.raavivi.sysmon.core.model.WaAskStatus
import com.raavivi.sysmon.core.model.WaChatSearchStatus
import com.raavivi.sysmon.core.net.ApiResult
import com.raavivi.sysmon.ui.whatsapp.ASK_POLL_MS
import com.raavivi.sysmon.ui.whatsapp.ASK_UNAVAILABLE_TEXT
import com.raavivi.sysmon.ui.whatsapp.SEARCH_DEBOUNCE_MS
import com.raavivi.sysmon.ui.whatsapp.SearchMode
import com.raavivi.sysmon.ui.whatsapp.SearchModePrefs
import com.raavivi.sysmon.ui.whatsapp.WhatsAppSearch
import com.raavivi.sysmon.ui.whatsapp.activeFilterCount
import com.raavivi.sysmon.ui.whatsapp.modeHasFilters
import com.raavivi.sysmon.ui.whatsapp.TagFilters
import com.raavivi.sysmon.ui.whatsapp.ChipSel
import com.raavivi.sysmon.ui.whatsapp.key
import com.raavivi.sysmon.ui.whatsapp.searchModeOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Ask as one of the Search view's modes: when it is offered, what the field and the keyboard do in it, how it is left. Made-up data only. */
@OptIn(ExperimentalCoroutinesApi::class)
class AskModeTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val repo = FakeWhatsAppRepository()

    private val chatOn = ApiResult.Ok(WaChatSearchStatus(enabled = true, auto = true, nodeVectors = 50))

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repo.chatSearchStatusResult = chatOn
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun advance(ms: Long) {
        dispatcher.scheduler.advanceTimeBy(ms)
        dispatcher.scheduler.runCurrent()
    }

    private class MemPrefs(var mode: String? = null) : SearchModePrefs {
        override suspend fun load(): String? = mode
        override suspend fun save(key: String) { mode = key }
    }

    private fun search(prefs: SearchModePrefs = MemPrefs()) =
        WhatsAppSearch(repo, CoroutineScope(dispatcher), { null }, {}, {}, prefs)

    private fun askOn() {
        repo.askStatusResult = AskReply.Ok(WaAskStatus(available = true))
    }

    private fun running(id: Long) = WaAskJob(id = id, state = "running", question = "what we decided")

    @Test
    fun `Ask is offered between Conversations and Messages once the server has a model`() {
        askOn()
        val s = search()
        s.viewShown()
        assertEquals(listOf(SearchMode.CONVERSATIONS, SearchMode.ASK, SearchMode.MESSAGES, SearchMode.TAGS), s.modes)
        assertEquals(SearchMode.CONVERSATIONS, s.mode)
        s.viewHidden()
    }

    @Test
    fun `without a model the switch is what it was`() {
        val s = search()
        s.viewShown()
        assertEquals(listOf(SearchMode.CONVERSATIONS, SearchMode.MESSAGES, SearchMode.TAGS), s.modes)
        s.setMode(SearchMode.ASK)
        assertEquals(SearchMode.CONVERSATIONS, s.mode)
        s.viewHidden()
    }

    @Test
    fun `Ask needs Conversations, so with chat search off it is not offered`() {
        askOn()
        repo.chatSearchStatusResult = ApiResult.Ok(WaChatSearchStatus(enabled = false))
        val s = search()
        s.viewShown()
        assertFalse(SearchMode.ASK in s.modes)
        s.viewHidden()
    }

    @Test
    fun `a saved Ask that is not offered resolves to Conversations without being forgotten, and wins once it is`() {
        val prefs = MemPrefs(mode = "ask")
        val s = search(prefs)
        s.viewShown()
        assertEquals(SearchMode.CONVERSATIONS, s.mode)
        assertEquals("ask", prefs.mode)
        // The model comes up (the next time the view shows): the saved choice is back.
        askOn()
        s.viewHidden()
        s.viewShown()
        assertEquals(SearchMode.ASK, s.mode)
        s.viewHidden()
    }

    @Test
    fun `picking Ask saves its key and starts following the current job`() {
        askOn()
        val prefs = MemPrefs()
        val s = search(prefs)
        s.viewShown()
        repo.askStatusResult = AskReply.Ok(WaAskStatus(available = true, job = running(2)))
        s.setMode(SearchMode.ASK)
        assertEquals(SearchMode.ASK, s.mode)
        assertEquals("ask", prefs.mode)
        assertEquals(2L, s.ask.job!!.id)
        advance(ASK_POLL_MS)
        assertEquals(listOf(2L), repo.askJobReads)
        s.viewHidden()
    }

    @Test
    fun `typing a question runs no search and the keyboard's Send asks it`() {
        askOn()
        val s = search()
        s.viewShown()
        s.setMode(SearchMode.ASK)
        s.onQueryChange("what we decided about the trip")
        advance(10 * SEARCH_DEBOUNCE_MS)
        assertTrue(repo.chatSearchQueries.isEmpty())
        assertTrue(repo.searchCalls.isEmpty())
        assertTrue(repo.askQuestions.isEmpty())
        s.submit()
        assertEquals(listOf("what we decided about the trip"), repo.askQuestions)
        assertTrue(repo.chatSearchQueries.isEmpty())
        // A question is not a recent query.
        assertTrue(s.recent.isEmpty())
        s.viewHidden()
    }

    @Test
    fun `leaving Ask stops the polling and clears no saved choice`() {
        askOn()
        val s = search()
        s.viewShown()
        repo.askStartResult = AskReply.Ok(running(3))
        s.setMode(SearchMode.ASK)
        s.onQueryChange("hello")
        s.submit()
        advance(ASK_POLL_MS)
        assertEquals(listOf(3L), repo.askJobReads)
        s.setMode(SearchMode.MESSAGES)
        advance(10 * ASK_POLL_MS)
        assertEquals(listOf(3L), repo.askJobReads)
        s.viewHidden()
    }

    @Test
    fun `hiding the Search view stops the polling and showing it resumes`() {
        askOn()
        val s = search()
        s.viewShown()
        repo.askStartResult = AskReply.Ok(running(3))
        s.setMode(SearchMode.ASK)
        s.onQueryChange("hello")
        s.submit()
        s.viewHidden()
        advance(10 * ASK_POLL_MS)
        assertTrue(repo.askJobReads.isEmpty())
        repo.askStatusResult = AskReply.Ok(WaAskStatus(available = true, job = running(3)))
        s.viewShown()
        advance(ASK_POLL_MS)
        assertEquals(listOf(3L), repo.askJobReads)
        s.viewHidden()
    }

    @Test
    fun `a start that finds no model falls back to Conversations with a note, and picking a mode clears the note`() {
        askOn()
        val s = search()
        s.viewShown()
        s.setMode(SearchMode.ASK)
        repo.askStartResult = AskReply.Err(AskError.NoModel)
        s.onQueryChange("hello")
        s.submit()
        assertEquals(SearchMode.CONVERSATIONS, s.mode)
        assertFalse(SearchMode.ASK in s.modes)
        assertEquals(ASK_UNAVAILABLE_TEXT, s.modeNote)
        s.setMode(SearchMode.MESSAGES)
        assertNull(s.modeNote)
        s.viewHidden()
    }

    @Test
    fun `try a conversation search runs the same words as conversations`() {
        askOn()
        val s = search()
        s.viewShown()
        s.setMode(SearchMode.ASK)
        s.askAsSearch("the trip we planned")
        assertEquals(SearchMode.CONVERSATIONS, s.mode)
        assertEquals("the trip we planned", s.query)
        assertEquals(listOf("the trip we planned"), repo.chatSearchQueries)
        s.viewHidden()
    }

    @Test
    fun `asking another empties the field only in Ask`() {
        askOn()
        val s = search()
        s.viewShown()
        s.onQueryChange("kept")
        s.clearQuestion()
        assertEquals("kept", s.query)
        s.setMode(SearchMode.ASK)
        s.clearQuestion()
        assertEquals("", s.query)
        s.viewHidden()
    }

    @Test
    fun `a text query from outside leaves Ask for Conversations`() {
        askOn()
        val s = search()
        s.viewShown()
        s.setMode(SearchMode.ASK)
        s.openFor("jamie")
        assertEquals(SearchMode.CONVERSATIONS, s.mode)
        assertEquals("jamie", s.query)
        s.viewHidden()
    }

    @Test
    fun `Ask has no filters, and its key round-trips`() {
        assertFalse(modeHasFilters(SearchMode.ASK))
        assertEquals(0, activeFilterCount(SearchMode.ASK, ChipSel(), TagFilters(), "topic"))
        assertEquals("ask", SearchMode.ASK.key)
        assertEquals(SearchMode.ASK, searchModeOf("ask"))
    }
}
