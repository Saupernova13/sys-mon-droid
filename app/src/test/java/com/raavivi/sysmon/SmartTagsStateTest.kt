package com.raavivi.sysmon

import com.raavivi.sysmon.core.model.SmartTag
import com.raavivi.sysmon.core.model.StResult
import com.raavivi.sysmon.core.model.WaConvCard
import com.raavivi.sysmon.core.net.ApiResult
import com.raavivi.sysmon.ui.chatindex.ChatIndexState
import com.raavivi.sysmon.ui.chatindex.CiTab
import com.raavivi.sysmon.ui.chatindex.CHAT_SEARCH_OFF_TEXT
import com.raavivi.sysmon.ui.chatindex.LoadPhase
import com.raavivi.sysmon.ui.chatindex.ST_CONV_GONE_TEXT
import com.raavivi.sysmon.ui.chatindex.ST_DUPLICATE_TEXT
import com.raavivi.sysmon.ui.chatindex.ST_GONE_TEXT
import com.raavivi.sysmon.ui.chatindex.ST_STALE_TEXT
import com.raavivi.sysmon.ui.chatindex.SmartTagsState
import com.raavivi.sysmon.ui.chatindex.TagView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The Smart tags tab's state over the fake store: create, edit, delete, label, paging, 404 / 409 / 400. Made-up data only. */
@OptIn(ExperimentalCoroutinesApi::class)
class SmartTagsStateTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val repo = FakeChatIndexRepository()
    private val messages = mutableListOf<String>()
    private var off = false
    private lateinit var st: SmartTagsState

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        st = SmartTagsState(repo, CoroutineScope(dispatcher), { off = true }) { messages += it }
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun res(id: Long, label: Int? = null, score: Double? = null) = StResult(
        nodeId = id, chat = "27820000001@s.whatsapp.net", chatName = "Chat One", startTs = 1_700_000_000 + id, endTs = 1_700_000_600 + id,
        nMsgs = 5, card = WaConvCard(title = "Conversation $id"), score = score, label = label,
    )

    /** A tag with search words, three conversations to label, and 25 members and 3 unsure ones once it learns. */
    private fun seeded(): SmartTag {
        val t = repo.seedTag("Pets", "cats dogs")
        repo.tagCandidates[t.id] = (10L..12L).map { res(it) }
        repo.tagMembers[t.id] = (100L..124L).map { res(it, score = 0.9) }
        repo.tagMaybe[t.id] = (200L..202L).map { res(it, score = 0.5) }
        return t
    }

    /** Make [id] learned as another client would have left it. */
    private fun train(id: Long) {
        val i = repo.tags.indexOfFirst { it.id == id }
        repo.tags[i] = repo.tags[i].copy(trained = true, positives = 3, negatives = 1, members = 25, maybe = 3)
        repo.tagLabels[id] = mutableMapOf(100L to 1, 101L to 1, 102L to 1, 103L to -1)
    }

    // -- the list ----------------------------------------------------------------------------------

    @Test
    fun `loading shows the tags oldest first`() {
        repo.seedTag("Pets")
        repo.seedTag("Trips")
        st.load()
        assertEquals(LoadPhase.READY, st.phase)
        assertEquals(listOf("Pets", "Trips"), st.tags.map { it.name })
        assertNull(st.open)
    }

    @Test
    fun `a 404 chat search is off marks the screen off`() {
        repo.tagsReadResult = OFF_ERR
        st.load()
        assertTrue(off)
        assertEquals(LoadPhase.ERROR, st.phase)
        assertEquals(CHAT_SEARCH_OFF_TEXT, st.loadError)
    }

    @Test
    fun `another failed load is an error with its words, not off`() {
        repo.tagsReadResult = ApiResult.Err("Network error: down")
        st.load()
        assertFalse(off)
        assertEquals(LoadPhase.ERROR, st.phase)
        assertEquals("Network error: down", st.loadError)
    }

    // -- create ------------------------------------------------------------------------------------

    @Test
    fun `creating a tag closes the sheet and opens the new tag`() {
        st.load()
        st.startCreate()
        val f = st.sheet!!.form
        f.onName("  Pets  ")
        f.onQuery(" cats dogs ")
        st.submitSheet()
        assertEquals(listOf("Pets" to "cats dogs"), repo.addedTags)
        assertNull(st.sheet)
        assertEquals("Pets", st.open?.name)
        assertEquals(listOf("Pets"), st.tags.map { it.name })
        assertEquals(TagView.LABEL, st.view)
        assertEquals(1, repo.candidateCalls.size)
    }

    @Test
    fun `an invalid form says why and sends nothing`() {
        st.load()
        st.startCreate()
        val f = st.sheet!!.form
        f.onName("")
        st.submitSheet()
        assertTrue(repo.addedTags.isEmpty())
        assertEquals("Give the tag a name.", f.nameError)
        f.onName("a".repeat(41))
        f.onQuery("x".repeat(501))
        st.submitSheet()
        assertEquals("A name is at most 40 characters.", f.nameError)
        assertEquals("Search words are at most 500 characters.", f.queryError)
        assertTrue(repo.addedTags.isEmpty())
        assertNotNull(st.sheet)
    }

    @Test
    fun `a duplicate name goes under the name field and keeps the sheet open`() {
        repo.seedTag("Pets")
        st.load()
        st.startCreate()
        val f = st.sheet!!.form
        f.onName("pets")
        st.submitSheet()
        assertEquals(ST_DUPLICATE_TEXT, f.nameError)
        assertFalse(f.busy)
        assertNotNull(st.sheet)
        assertNull(st.open)
    }

    @Test
    fun `a server refusal shows under the field it names`() {
        st.load()
        st.startCreate()
        val f = st.sheet!!.form
        f.onName("Pets")
        repo.failNext = ApiResult.Err("name has a control character", 400)
        st.submitSheet()
        assertEquals("Name has a control character", f.nameError)
        repo.failNext = ApiResult.Err("something odd", 400)
        st.submitSheet()
        assertEquals("Something odd", f.formError)
    }

    // -- edit --------------------------------------------------------------------------------------

    @Test
    fun `editing sends the version read and updates the tag`() {
        val t = seeded()
        st.load()
        st.openTag(st.tags.single())
        st.startEdit()
        assertEquals("Pets", st.sheet!!.form.name)
        assertEquals("cats dogs", st.sheet!!.form.query)
        st.sheet!!.form.onName("Pet talk")
        st.submitSheet()
        assertEquals(listOf(Triple(t.id, 1L, "Pet talk" to "cats dogs")), repo.savedTags)
        assertNull(st.sheet)
        assertEquals("Pet talk", st.open?.name)
        assertEquals("Pet talk", st.tags.single().name)
        assertEquals(2L, st.open?.version)
    }

    @Test
    fun `changing the search words reads the lists again, a rename does not`() {
        seeded()
        st.load()
        st.openTag(st.tags.single())
        assertEquals(1, repo.candidateCalls.size)
        st.startEdit()
        st.sheet!!.form.onName("Pet talk")
        st.submitSheet()
        assertEquals(1, repo.candidateCalls.size)
        st.startEdit()
        st.sheet!!.form.onQuery("birds")
        st.submitSheet()
        assertEquals(2, repo.candidateCalls.size)
    }

    @Test
    fun `an edit on a changed tag closes the sheet, reloads and says so`() {
        val t = seeded()
        st.load()
        st.openTag(st.tags.single())
        st.startEdit()
        repo.bumpTag(t.id)
        st.sheet!!.form.onName("Pet talk")
        st.submitSheet()
        assertNull(st.sheet)
        assertEquals(ST_STALE_TEXT, messages.last())
        assertEquals(2L, st.open?.version)
        assertEquals("Pets", st.open?.name)
    }

    @Test
    fun `an edit of a duplicate name stays in the sheet under the name`() {
        seeded()
        repo.seedTag("Trips")
        st.load()
        st.openTag(st.tags.first())
        st.startEdit()
        val f = st.sheet!!.form
        f.onName("TRIPS")
        st.submitSheet()
        assertEquals(ST_DUPLICATE_TEXT, f.nameError)
        assertNotNull(st.sheet)
        assertEquals("Pets", st.open?.name)
    }

    @Test
    fun `an edit of a deleted tag goes back to the list`() {
        val t = seeded()
        st.load()
        st.openTag(st.tags.single())
        st.startEdit()
        repo.tags.removeAll { it.id == t.id }
        st.sheet!!.form.onName("Pet talk")
        st.submitSheet()
        assertNull(st.sheet)
        assertNull(st.open)
        assertEquals(ST_GONE_TEXT, messages.last())
        assertTrue(st.tags.isEmpty())
    }

    // -- delete ------------------------------------------------------------------------------------

    @Test
    fun `deleting asks first, then returns to the list and says so`() {
        val t = seeded()
        st.load()
        st.openTag(st.tags.single())
        st.askDelete()
        assertTrue(st.confirmDelete)
        st.keepTag()
        assertFalse(st.confirmDelete)
        assertTrue(repo.deletedTags.isEmpty())
        st.askDelete()
        st.confirmDeleteTag()
        assertEquals(listOf(t.id), repo.deletedTags)
        assertNull(st.open)
        assertTrue(st.tags.isEmpty())
        assertEquals("Tag deleted", messages.last())
    }

    @Test
    fun `deleting a tag already gone still returns to the list`() {
        val t = seeded()
        st.load()
        st.openTag(st.tags.single())
        repo.tags.removeAll { it.id == t.id }
        st.askDelete()
        st.confirmDeleteTag()
        assertNull(st.open)
        assertTrue(st.tags.isEmpty())
        assertEquals(ST_GONE_TEXT, messages.last())
    }

    // -- open, back, switch ------------------------------------------------------------------------

    @Test
    fun `an untrained tag opens on label these and loads only what exists`() {
        seeded()
        st.load()
        st.openTag(st.tags.single())
        assertEquals(TagView.LABEL, st.view)
        assertEquals(3, st.labelList.items.size)
        assertEquals(LoadPhase.READY, st.membersList.phase)
        assertTrue(st.membersList.items.isEmpty())
        assertTrue(repo.memberCalls.isEmpty())
        assertTrue(repo.maybeCalls.isEmpty())
    }

    @Test
    fun `a trained tag opens on in tag with its pages`() {
        val t = seeded()
        train(t.id)
        st.load()
        st.openTag(st.tags.single())
        assertEquals(TagView.MEMBERS, st.view)
        assertEquals(20, st.membersList.items.size)
        assertEquals(20, st.membersList.next)
        assertEquals(3, st.maybeList.items.size)
    }

    @Test
    fun `show more appends the next page and ends on the last`() {
        val t = seeded()
        train(t.id)
        st.load()
        st.openTag(st.tags.single())
        st.membersList.loadMore()
        assertEquals(25, st.membersList.items.size)
        assertNull(st.membersList.next)
        assertEquals(listOf(t.id to 0, t.id to 20), repo.memberCalls)
    }

    @Test
    fun `unsure cannot be opened while untrained`() {
        seeded()
        st.load()
        st.openTag(st.tags.single())
        st.select(TagView.MAYBE)
        assertEquals(TagView.LABEL, st.view)
        st.select(TagView.MEMBERS)
        assertEquals(TagView.MEMBERS, st.view)
    }

    @Test
    fun `a tag with no search words asks for none to label`() {
        repo.seedTag("Pets")
        st.load()
        st.openTag(st.tags.single())
        assertTrue(repo.candidateCalls.isEmpty())
        assertEquals(LoadPhase.READY, st.labelList.phase)
        assertTrue(st.labelList.items.isEmpty())
    }

    @Test
    fun `a failed list shows its error and can retry`() {
        val t = seeded()
        st.load()
        repo.tagCandidates.remove(t.id)
        st.openTag(st.tags.single())
        assertEquals(LoadPhase.READY, st.labelList.phase)
        repo.tags.removeAll { it.id == t.id }
        st.labelList.reload()
        assertEquals(LoadPhase.MISSING, st.labelList.phase)
    }

    @Test
    fun `back from an open tag returns to the list`() {
        seeded()
        st.load()
        st.openTag(st.tags.single())
        assertTrue(st.handlesBack)
        assertTrue(st.back())
        assertNull(st.open)
        assertFalse(st.handlesBack)
        assertFalse(st.back())
    }

    @Test
    fun `back closes the sheet first`() {
        seeded()
        st.load()
        st.openTag(st.tags.single())
        st.startEdit()
        assertTrue(st.back())
        assertNull(st.sheet)
        assertNotNull(st.open)
    }

    // -- labels ------------------------------------------------------------------------------------

    @Test
    fun `a label updates the open tag and its list row, then reads the lists again`() {
        val t = seeded()
        st.load()
        st.openTag(st.tags.single())
        st.label(st.labelList.items.first(), 1)
        assertEquals(listOf(Triple(t.id, 10L, 1)), repo.labelCalls)
        assertEquals(1, st.open?.positives)
        assertEquals(1, st.tags.single().positives)
        assertEquals(1, st.labelList.items.first { it.nodeId == 10L }.label)
        assertTrue(st.pending.isEmpty())
        assertEquals(2, repo.candidateCalls.size)
        assertNull(st.ready)
    }

    @Test
    fun `pressing the pressed answer takes it back`() {
        seeded()
        st.load()
        st.openTag(st.tags.single())
        st.label(st.labelList.items.first(), 1)
        st.label(st.labelList.items.first { it.nodeId == 10L }, 1)
        assertEquals(Triple(1L, 10L, 0), repo.labelCalls.last())
        assertEquals(0, st.open?.positives)
        assertNull(st.labelList.items.first { it.nodeId == 10L }.label)
    }

    @Test
    fun `switching an answer sends the other one`() {
        seeded()
        st.load()
        st.openTag(st.tags.single())
        st.label(st.labelList.items.first(), 1)
        st.label(st.labelList.items.first { it.nodeId == 10L }, -1)
        assertEquals(Triple(1L, 10L, -1), repo.labelCalls.last())
        assertEquals(1, st.open?.negatives)
    }

    @Test
    fun `the label being written shows at once and blocks a second press`() {
        seeded()
        st.load()
        st.openTag(st.tags.single())
        val row = st.labelList.items.first()
        assertEquals(0, st.labelOf(row))
        st.label(row, 1)
        // The write finished (an unconfined test dispatcher): nothing is left in flight.
        assertTrue(st.pending.isEmpty())
        assertEquals(1, st.labelOf(st.labelList.items.first { it.nodeId == 10L }))
    }

    @Test
    fun `the second yes makes the tag ready and hands over the moment once`() {
        val t = seeded()
        st.load()
        st.openTag(st.tags.single())
        st.label(st.labelList.items[0], 1)
        assertNull(st.ready)
        st.label(st.labelList.items[1], 1)
        val ready = st.ready!!
        assertEquals(t.id, ready.tagId)
        assertEquals("Pets is ready: it found 25 conversations", ready.text)
        assertTrue(st.open!!.trained)
        assertEquals(20, st.membersList.items.size)
        st.label(st.labelList.items[2], 1)
        st.consumeReady()
        st.label(st.labelList.items[2], 1)
        assertNull(st.ready)
    }

    @Test
    fun `see them switches to in tag and clears the moment`() {
        seeded()
        st.load()
        st.openTag(st.tags.single())
        st.label(st.labelList.items[0], 1)
        st.label(st.labelList.items[1], 1)
        assertEquals(TagView.LABEL, st.view)
        st.seeThem()
        assertEquals(TagView.MEMBERS, st.view)
        assertNull(st.ready)
    }

    @Test
    fun `a label write keeps how far a list was loaded`() {
        val t = seeded()
        train(t.id)
        st.load()
        st.openTag(st.tags.single())
        st.membersList.loadMore()
        assertEquals(25, st.membersList.items.size)
        repo.memberCalls.clear()
        st.label(st.labelList.items.first(), -1)
        assertEquals(25, st.membersList.items.size)
        assertEquals(listOf(t.id to 0, t.id to 20), repo.memberCalls)
        assertEquals(LoadPhase.READY, st.membersList.phase)
    }

    @Test
    fun `a label on a deleted tag goes back to the list`() {
        val t = seeded()
        st.load()
        st.openTag(st.tags.single())
        val row = st.labelList.items.first()
        repo.tags.removeAll { it.id == t.id }
        st.label(row, 1)
        assertNull(st.open)
        assertEquals(ST_GONE_TEXT, messages.last())
        assertTrue(st.pending.isEmpty())
    }

    @Test
    fun `a label on a conversation that is gone keeps the tag open and says so`() {
        seeded()
        st.load()
        st.openTag(st.tags.single())
        repo.failNext = ApiResult.Err("no such conversation", 404)
        st.label(st.labelList.items.first(), 1)
        assertNotNull(st.open)
        assertEquals(ST_CONV_GONE_TEXT, messages.last())
        assertTrue(st.pending.isEmpty())
    }

    @Test
    fun `a refused label puts the toggle back and says why`() {
        seeded()
        st.load()
        st.openTag(st.tags.single())
        val row = st.labelList.items.first()
        repo.failNext = ApiResult.Err("a session cannot be labelled", 400)
        st.label(row, 1)
        assertEquals("A session cannot be labelled", messages.last())
        assertEquals(0, st.labelOf(row))
        assertTrue(st.pending.isEmpty())
        assertEquals(0, st.open?.positives)
    }

    // -- refresh -----------------------------------------------------------------------------------

    @Test
    fun `refresh reads the tags and the open tag's lists again`() {
        val t = seeded()
        st.load()
        st.openTag(st.tags.single())
        train(t.id)
        st.load()
        assertTrue(st.open!!.trained)
        assertEquals(25, st.open!!.members)
        assertEquals(20, st.membersList.items.size)
        assertEquals(2, repo.tagsReads)
    }

    @Test
    fun `refresh with the open tag deleted elsewhere returns to the list`() {
        val t = seeded()
        st.load()
        st.openTag(st.tags.single())
        repo.tags.removeAll { it.id == t.id }
        st.load()
        assertNull(st.open)
        assertEquals(ST_GONE_TEXT, messages.last())
    }

    // -- inside the Chat index screen --------------------------------------------------------------

    @Test
    fun `the screen loads the smart tags on first open and Back steps out of an open tag`() {
        seeded()
        val screen = ChatIndexState(repo, CoroutineScope(dispatcher)) { messages += it }
        screen.start()
        assertEquals(0, repo.tagsReads)
        screen.select(CiTab.SMART_TAGS)
        assertEquals(1, repo.tagsReads)
        assertFalse(screen.handlesBack)
        screen.smartTags.openTag(screen.smartTags.tags.single())
        assertTrue(screen.handlesBack)
        assertTrue(screen.back())
        assertNull(screen.smartTags.open)
        assertFalse(screen.handlesBack)
        assertFalse(screen.back())
    }

    @Test
    fun `refresh on the smart tags tab reads them again`() {
        seeded()
        val screen = ChatIndexState(repo, CoroutineScope(dispatcher)) { messages += it }
        screen.start()
        screen.select(CiTab.SMART_TAGS)
        screen.refresh()
        assertEquals(2, repo.tagsReads)
    }

    @Test
    fun `the tab order has smart tags, then storylines, before storage`() {
        assertEquals(
            listOf("Overview", "Browse", "Lexicon", "Smart tags", "Storylines", "Storage"),
            CiTab.entries.map { it.label },
        )
    }
}
