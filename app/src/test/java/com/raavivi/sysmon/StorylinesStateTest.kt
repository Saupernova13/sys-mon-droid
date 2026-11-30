package com.raavivi.sysmon

import com.raavivi.sysmon.core.model.Storyline
import com.raavivi.sysmon.core.model.StorylineBuild
import com.raavivi.sysmon.core.model.StorylineCounts
import com.raavivi.sysmon.core.model.WaConvCard
import com.raavivi.sysmon.core.model.WaConvResult
import com.raavivi.sysmon.core.net.ApiResult
import com.raavivi.sysmon.ui.chatindex.CHAT_SEARCH_OFF_TEXT
import com.raavivi.sysmon.ui.chatindex.ChatIndexState
import com.raavivi.sysmon.ui.chatindex.CiTab
import com.raavivi.sysmon.ui.chatindex.LoadPhase
import com.raavivi.sysmon.ui.chatindex.SL_GONE_TEXT
import com.raavivi.sysmon.ui.chatindex.SL_POLL_GIVE_UP
import com.raavivi.sysmon.ui.chatindex.SL_STALE_TEXT
import com.raavivi.sysmon.ui.chatindex.StorylinesState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The Storylines tab's state over the fake store: list, open, rename, reset, update and rebuild, polling, paging. Made-up data only. */
@OptIn(ExperimentalCoroutinesApi::class)
class StorylinesStateTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val repo = FakeChatIndexRepository()
    private val messages = mutableListOf<String>()
    private var off = false
    private lateinit var st: StorylinesState

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        st = StorylinesState(repo, CoroutineScope(dispatcher), { off = true }, { messages += it })
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun conv(id: Long) = WaConvResult(
        nodeId = id, chat = "27820000001@s.whatsapp.net", chatName = "Chat One", startTs = 1_700_000_000 + id * 86_400,
        endTs = 1_700_000_600 + id * 86_400, card = WaConvCard(title = "Conversation $id"),
    )

    /** A storyline with [n] conversations on its timeline. */
    private fun seeded(n: Int = 3, owner: Boolean = false): Storyline {
        val s = repo.seedStoryline("Weekend plans", owner = owner, episodes = n)
        repo.storylineEpisodeRows[s.id] = (1L..n).map { conv(it) }
        return s
    }

    // -- the list ------------------------------------------------------------------------------

    @Test
    fun `loading shows the storylines and the build state`() {
        repo.seedStoryline("Pets")
        repo.seedStoryline("Trips")
        repo.storylineBuild = StorylineBuild(builtAt = 1_700_000_000.0, counts = StorylineCounts(2))
        st.load()
        assertEquals(LoadPhase.READY, st.phase)
        assertEquals(listOf("Pets", "Trips"), st.storylines.map { it.name })
        assertEquals(2, st.build.counts?.shown)
        assertNull(st.open)
        assertFalse(st.building)
    }

    @Test
    fun `a 404 chat search is off marks the screen off`() {
        repo.storylinesReadResult = OFF_ERR
        st.load()
        assertTrue(off)
        assertEquals(LoadPhase.ERROR, st.phase)
        assertEquals(CHAT_SEARCH_OFF_TEXT, st.loadError)
    }

    @Test
    fun `another failed load is an error with its words, not off`() {
        repo.storylinesReadResult = ApiResult.Err("Network error: down")
        st.load()
        assertFalse(off)
        assertEquals(LoadPhase.ERROR, st.phase)
        assertEquals("Network error: down", st.loadError)
    }

    @Test
    fun `the tab is between Smart tags and Storage and loads on its first open`() {
        val order = CiTab.entries.map { it.name }
        assertEquals(order.indexOf("SMART_TAGS") + 1, order.indexOf("STORYLINES"))
        assertEquals(order.indexOf("STORYLINES") + 1, order.indexOf("STORAGE"))
        val screen = ChatIndexState(repo, CoroutineScope(dispatcher)) { }
        screen.start()
        assertEquals(0, repo.storylineReads)
        screen.select(CiTab.STORYLINES)
        assertEquals(1, repo.storylineReads)
        screen.select(CiTab.OVERVIEW)
        screen.select(CiTab.STORYLINES)
        assertEquals(1, repo.storylineReads)
    }

    @Test
    fun `Back inside the tab steps out of an open storyline first`() {
        seeded()
        val screen = ChatIndexState(repo, CoroutineScope(dispatcher)) { }
        screen.start()
        screen.select(CiTab.STORYLINES)
        assertFalse(screen.handlesBack)
        screen.storylines.openStoryline(screen.storylines.storylines.single())
        assertTrue(screen.handlesBack)
        assertTrue(screen.back())
        assertNull(screen.storylines.open)
        assertFalse(screen.back())
    }

    // -- open ----------------------------------------------------------------------------------

    @Test
    fun `opening a storyline reads its timeline and Back returns to the list`() {
        seeded()
        st.load()
        st.openStoryline(st.storylines.single())
        assertEquals("Weekend plans", st.open?.name)
        assertEquals(listOf(1L, 2L, 3L), st.timeline.items.map { it.nodeId })
        assertTrue(st.handlesBack)
        assertTrue(st.back())
        assertNull(st.open)
        assertFalse(st.back())
    }

    @Test
    fun `the timeline pages 20 at a time and never repeats a conversation`() {
        seeded(45)
        st.load()
        st.openStoryline(st.storylines.single())
        assertEquals(20, st.timeline.items.size)
        assertEquals(20, st.timeline.next)
        st.timeline.loadMore()
        assertEquals(40, st.timeline.items.size)
        st.timeline.loadMore()
        assertEquals(45, st.timeline.items.size)
        assertNull(st.timeline.next)
        assertEquals(45, st.timeline.items.map { it.nodeId }.toSet().size)
        assertEquals(listOf(1L to 0, 1L to 20, 1L to 40), repo.episodeCalls)
    }

    @Test
    fun `a storyline left empty by a rebuild has an empty timeline`() {
        val s = repo.seedStoryline("Empty", episodes = 0)
        st.load()
        st.openStoryline(s)
        assertEquals(LoadPhase.READY, st.timeline.phase)
        assertTrue(st.timeline.items.isEmpty())
        assertNull(st.timeline.next)
    }

    @Test
    fun `a 404 on the timeline goes back to the list and says why`() {
        val s = seeded()
        st.load()
        repo.storylineList.clear()
        st.openStoryline(s)
        assertNull(st.open)
        assertEquals(listOf(SL_GONE_TEXT), messages)
        assertTrue(st.storylines.isEmpty())
    }

    @Test
    fun `reading the list again drops an open storyline that is gone`() {
        val s = seeded()
        st.load()
        st.openStoryline(s)
        repo.storylineList.clear()
        st.load()
        assertNull(st.open)
        assertEquals(listOf(SL_GONE_TEXT), messages)
    }

    @Test
    fun `reading the list again reads a grown timeline again and leaves an unchanged one`() {
        val s = seeded()
        st.load()
        st.openStoryline(s)
        assertEquals(1, repo.episodeCalls.size)
        st.load()
        assertEquals(1, repo.episodeCalls.size)
        repo.storylineList[0] = repo.storylineList[0].copy(episodes = 4, lastTs = 1_710_000_000)
        repo.storylineEpisodeRows[s.id] = (1L..4L).map { conv(it) }
        st.load()
        assertEquals(2, repo.episodeCalls.size)
        assertEquals(4, st.timeline.items.size)
        assertEquals(4, st.open?.episodes)
    }

    // -- rename --------------------------------------------------------------------------------

    @Test
    fun `renaming sends the version read and makes the name the owner's`() {
        val s = seeded()
        st.load()
        st.openStoryline(st.storylines.single())
        st.startRename()
        assertEquals("Weekend plans", st.sheet!!.form.name)
        st.sheet!!.form.onName("  Beach weekends  ")
        st.submitRename()
        assertEquals(listOf(Triple(s.id, 1L, "Beach weekends")), repo.renames)
        assertNull(st.sheet)
        assertEquals("Beach weekends", st.open?.name)
        assertEquals("owner", st.open?.nameSource)
        assertEquals("Beach weekends", st.storylines.single().name)
        assertEquals(2L, st.open?.version)
    }

    @Test
    fun `an invalid name says why and sends nothing`() {
        seeded()
        st.load()
        st.openStoryline(st.storylines.single())
        st.startRename()
        val f = st.sheet!!.form
        f.onName("")
        st.submitRename()
        assertEquals("Give the storyline a name.", f.error)
        f.onName("a".repeat(61))
        st.submitRename()
        assertEquals("A name is at most 60 characters.", f.error)
        f.onName("a".repeat(60))
        assertEquals("", f.error)
        assertTrue(repo.renames.isEmpty())
        assertNotNull(st.sheet)
    }

    @Test
    fun `a server refusal shows under the field and keeps the sheet`() {
        seeded()
        st.load()
        st.openStoryline(st.storylines.single())
        st.startRename()
        st.sheet!!.form.onName("Fine")
        repo.failNext = ApiResult.Err("name has a control character", 400)
        st.submitRename()
        assertEquals("Name has a control character", st.sheet!!.form.error)
        assertFalse(st.sheet!!.form.busy)
    }

    @Test
    fun `a stale rename reloads, closes the sheet and says it changed elsewhere`() {
        val s = seeded()
        st.load()
        st.openStoryline(st.storylines.single())
        st.startRename()
        repo.bumpStoryline(s.id)
        st.sheet!!.form.onName("Mine")
        st.submitRename()
        assertNull(st.sheet)
        assertEquals(listOf(SL_STALE_TEXT), messages)
        // The tab shows the newest version, so a second try goes through.
        assertEquals(2L, st.open?.version)
        st.startRename()
        st.sheet!!.form.onName("Mine")
        st.submitRename()
        assertEquals("Mine", st.open?.name)
    }

    @Test
    fun `renaming a storyline that is gone goes back to the list`() {
        val s = seeded()
        st.load()
        st.openStoryline(st.storylines.single())
        st.startRename()
        st.sheet!!.form.onName("Mine")
        repo.storylineList.clear()
        st.submitRename()
        assertNull(st.open)
        assertNull(st.sheet)
        assertEquals(listOf(SL_GONE_TEXT), messages)
        assertTrue(st.storylines.isEmpty())
        assertEquals(1, repo.renames.size)
        assertEquals(s.id, repo.renames.single().first)
    }

    @Test
    fun `Use the automatic name drops an owner name and does nothing for an automatic one`() {
        val owner = seeded(owner = true)
        st.load()
        st.openStoryline(st.storylines.single())
        st.resetName()
        assertEquals(listOf(owner.id to 1L), repo.nameResets)
        assertEquals("auto", st.open?.nameSource)
        assertEquals("Automatic ${owner.id}", st.open?.name)
        st.resetName()
        assertEquals(1, repo.nameResets.size)
    }

    @Test
    fun `a stale reset reloads and says so`() {
        val s = seeded(owner = true)
        st.load()
        st.openStoryline(st.storylines.single())
        repo.bumpStoryline(s.id)
        st.resetName()
        assertEquals(listOf(SL_STALE_TEXT), messages)
        assertEquals(2L, st.open?.version)
    }

    @Test
    fun `Back closes the rename sheet before the storyline`() {
        seeded()
        st.load()
        st.openStoryline(st.storylines.single())
        st.startRename()
        assertTrue(st.back())
        assertNull(st.sheet)
        assertNotNull(st.open)
        assertTrue(st.back())
        assertNull(st.open)
    }

    // -- update and rebuild --------------------------------------------------------------------

    @Test
    fun `Update now asks for an incremental build and the bar shows it queued`() {
        st.load()
        st.updateNow()
        assertEquals(listOf(false), repo.rebuildCalls)
        assertTrue(st.building)
        assertEquals("queued", st.build.state)
        // Both actions are off while it waits.
        st.updateNow()
        st.askRebuild()
        assertEquals(1, repo.rebuildCalls.size)
        assertFalse(st.confirmRebuild)
    }

    @Test
    fun `Rebuild from scratch asks first and Keep sends nothing`() {
        st.load()
        st.askRebuild()
        assertTrue(st.confirmRebuild)
        st.keepStorylines()
        assertFalse(st.confirmRebuild)
        assertTrue(repo.rebuildCalls.isEmpty())
        st.askRebuild()
        st.confirmRebuildAll()
        assertFalse(st.confirmRebuild)
        assertEquals(listOf(true), repo.rebuildCalls)
        assertTrue(st.building)
        assertTrue(st.build.full)
    }

    @Test
    fun `a refused update says why and the bar stays`() {
        st.load()
        repo.failNext = ApiResult.Err("the build could not start", 400)
        st.updateNow()
        assertEquals(listOf("The build could not start"), messages)
        assertFalse(st.building)
        assertFalse(st.asking)
    }

    @Test
    fun `an update asked while the build already runs sends nothing`() {
        repo.storylineBuild = StorylineBuild(state = "running")
        st.load()
        st.updateNow()
        assertTrue(repo.rebuildCalls.isEmpty())
    }

    // -- polling -------------------------------------------------------------------------------

    @Test
    fun `polling reads until the build is idle and then stops, with the list fresh`() = runTest {
        repo.seedStoryline("Pets")
        repo.storylineBuild = StorylineBuild(state = "running")
        st.load()
        assertEquals(1, repo.storylineReads)
        repo.queuedBuilds += StorylineBuild(state = "running")
        repo.queuedBuilds += StorylineBuild(state = "idle", builtAt = 1_700_000_000.0, counts = StorylineCounts(2))
        repo.seedStoryline("Trips")

        st.pollWhileBuilding()

        // Two polls: still running, then idle; no read after that.
        assertEquals(3, repo.storylineReads)
        assertFalse(st.building)
        assertEquals(listOf("Pets", "Trips"), st.storylines.map { it.name })
        assertEquals(2, st.build.counts?.shown)
        st.pollWhileBuilding()
        assertEquals(3, repo.storylineReads)
    }

    @Test
    fun `polling gives up after five failed reads in a row`() = runTest {
        repo.storylineBuild = StorylineBuild(state = "running")
        st.load()
        val start = repo.storylineReads
        repo.storylinesReadResult = ApiResult.Err("down", code = 503)
        st.pollWhileBuilding()
        assertEquals("five failures, then it stops", start + SL_POLL_GIVE_UP, repo.storylineReads)
        assertTrue("the last known state still shows", st.building)
    }

    @Test
    fun `polling an idle build reads nothing`() = runTest {
        st.load()
        val reads = repo.storylineReads
        st.pollWhileBuilding()
        assertEquals(reads, repo.storylineReads)
    }
}
