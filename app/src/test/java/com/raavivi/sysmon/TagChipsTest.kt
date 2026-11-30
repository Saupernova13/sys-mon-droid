package com.raavivi.sysmon

import com.raavivi.sysmon.core.model.WaChatSearchResponse
import com.raavivi.sysmon.core.model.WaConvResult
import com.raavivi.sysmon.core.model.WaSmartTagCount
import com.raavivi.sysmon.core.net.ApiResult
import com.raavivi.sysmon.core.net.SysMonJson
import com.raavivi.sysmon.ui.whatsapp.ConvSearchState
import com.raavivi.sysmon.ui.whatsapp.MAX_TAGS
import com.raavivi.sysmon.ui.whatsapp.SearchPhase
import com.raavivi.sysmon.ui.whatsapp.TagChip
import com.raavivi.sysmon.ui.whatsapp.cleanTagCounts
import com.raavivi.sysmon.ui.whatsapp.isTagGone
import com.raavivi.sysmon.ui.whatsapp.tagChipLabel
import com.raavivi.sysmon.ui.whatsapp.tagChips
import com.raavivi.sysmon.ui.whatsapp.toggleTag
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The "Your tags" chips over the Conversations results: pure logic, the state's reruns and the wire shape. Made-up tags only. */
@OptIn(ExperimentalCoroutinesApi::class)
class TagChipsTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val repo = FakeWhatsAppRepository()
    private lateinit var conv: ConvSearchState

    private fun counts(vararg c: Triple<Long, String, Int>) = c.map { WaSmartTagCount(it.first, it.second, it.third) }

    private fun answer(vararg c: Triple<Long, String, Int>) =
        ApiResult.Ok(WaChatSearchResponse(results = listOf(WaConvResult(nodeId = 1, nMsgs = 4)), tagCounts = counts(*c)))

    private val gone = ApiResult.Err("no such smart tag", code = 400)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        conv = ConvSearchState(repo, CoroutineScope(dispatcher), { }, { })
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    // -- logic ----------------------------------------------------------------------------------

    @Test
    fun `a press adds a tag and a second press takes it off`() {
        val on = toggleTag(emptyList(), 3)
        assertEquals(listOf(3L), on.selected)
        assertFalse(on.capped)
        assertEquals(listOf(3L, 7L), toggleTag(on.selected, 7).selected)
        assertEquals(emptyList<Long>(), toggleTag(on.selected, 3).selected)
    }

    @Test
    fun `a sixth tag is refused and the selection stays`() {
        val five = List(MAX_TAGS) { it + 1L }
        val sixth = toggleTag(five, 99)
        assertTrue(sixth.capped)
        assertEquals(five, sixth.selected)
        assertEquals(five.drop(1), toggleTag(five, 1).selected)
    }

    @Test
    fun `counts drop bad ids, blank names, zero counts and repeated ids but keep the server's order`() {
        val raw = counts(
            Triple(3L, "Weekend plans", 6), Triple(0L, "Zero id", 2), Triple(-1L, "Negative", 2),
            Triple(4L, " ", 2), Triple(5L, "Empty", 0), Triple(3L, "Weekend again", 9), Triple(7L, "Money", 1),
        )
        assertEquals(counts(Triple(3L, "Weekend plans", 6), Triple(7L, "Money", 1)), cleanTagCounts(raw))
    }

    @Test
    fun `chips list the selected first in pick order, then the rest in the server's order`() {
        val chips = tagChips(listOf(7L, 3L), counts(Triple(3L, "Weekend plans", 6), Triple(5L, "Family", 4), Triple(7L, "Money", 2)))
        assertEquals(
            listOf(TagChip(7, "Money", 2, true), TagChip(3, "Weekend plans", 6, true), TagChip(5, "Family", 4, false)),
            chips,
        )
    }

    @Test
    fun `a selected tag the reply no longer lists stays with count 0 and its last name`() {
        val chips = tagChips(listOf(9L, 8L), counts(Triple(5L, "Family", 4)), mapOf(9L to "Old name"))
        assertEquals(
            listOf(TagChip(9, "Old name", 0, true), TagChip(8, "Tag 8", 0, true), TagChip(5, "Family", 4, false)),
            chips,
        )
    }

    @Test
    fun `a chip reads its name, that it is the owner's tag and how many conversations`() {
        assertEquals("Weekend plans, your tag, 6 conversations", tagChipLabel(TagChip(3, "Weekend plans", 6, false)))
        assertEquals("Weekend plans, your tag, 1 conversation", tagChipLabel(TagChip(3, "Weekend plans", 1, true)))
    }

    @Test
    fun `only a 400 about a missing smart tag means a tag is gone`() {
        assertTrue(isTagGone(ApiResult.Err("no such smart tag", code = 400)))
        assertFalse(isTagGone(ApiResult.Err("bad request", code = 400)))
        assertFalse(isTagGone(ApiResult.Err("no such smart tag", code = 404)))
        assertFalse(isTagGone(ApiResult.Err("no such smart tag")))
    }

    // -- state ----------------------------------------------------------------------------------

    @Test
    fun `a search with no tag sends none and keeps the counts the answer brought`() {
        repo.chatSearchResult = answer(Triple(3L, "Weekend plans", 6))
        conv.run("cinema night")
        assertEquals(listOf(emptyList<Long>()), repo.chatSearchTags)
        assertEquals(counts(Triple(3L, "Weekend plans", 6)), conv.tags.counts)
        assertTrue(conv.tags.selected.isEmpty())
    }

    @Test
    fun `pressing a tag runs the same query with its id`() {
        repo.chatSearchResult = answer(Triple(3L, "Weekend plans", 6), Triple(7L, "Money", 2))
        conv.run("cinema night")
        conv.pressTag(7)
        conv.pressTag(3)
        assertEquals(listOf(emptyList(), listOf(7L), listOf(7L, 3L)), repo.chatSearchTags)
        assertEquals(listOf(7L, 3L), conv.tags.selected)
        assertEquals(listOf("cinema night", "cinema night", "cinema night"), repo.chatSearchQueries)
    }

    @Test
    fun `the same query keeps the tags and a new one drops them`() {
        repo.chatSearchResult = answer(Triple(3L, "Weekend plans", 6))
        conv.run("cinema night")
        conv.pressTag(3)
        conv.run("cinema night")
        assertEquals(listOf(3L), repo.chatSearchTags.last())
        assertEquals("Weekend plans", conv.tags.names[3L])
        conv.run("a different night")
        assertEquals(emptyList<Long>(), repo.chatSearchTags.last())
        assertTrue(conv.tags.selected.isEmpty())
    }

    @Test
    fun `a sixth press does not search and shows the note, the next press hides it`() {
        repo.chatSearchResult = answer(Triple(1L, "a", 9))
        conv.run("cinema night")
        for (id in 1L..5L) conv.pressTag(id)
        val searches = repo.chatSearchQueries.size
        val seq = conv.tags.capNoteSeq

        conv.pressTag(6)

        assertEquals(searches, repo.chatSearchQueries.size)
        assertEquals(5, conv.tags.selected.size)
        assertTrue(conv.tags.capNote)
        assertEquals(seq + 1, conv.tags.capNoteSeq)
        conv.pressTag(1)
        assertFalse(conv.tags.capNote)
        assertEquals(listOf(2L, 3L, 4L, 5L), conv.tags.selected)
    }

    @Test
    fun `Clear empties the tags and runs again without them`() {
        repo.chatSearchResult = answer(Triple(3L, "Weekend plans", 6))
        conv.run("cinema night")
        conv.pressTag(3)
        conv.clearTags()
        assertTrue(conv.tags.selected.isEmpty())
        assertEquals(emptyList<Long>(), repo.chatSearchTags.last())
        assertEquals(3, repo.chatSearchQueries.size)
    }

    @Test
    fun `Clear filters empties both selections and runs once`() {
        repo.chatSearchResult = answer(Triple(3L, "Weekend plans", 6))
        conv.run("cinema night")
        conv.pressTag(3)
        conv.pressTheme("planning")
        val searches = repo.chatSearchQueries.size

        conv.clearFilters()

        assertEquals(searches + 1, repo.chatSearchQueries.size)
        assertTrue(conv.tags.selected.isEmpty())
        assertTrue(conv.selectedThemes.isEmpty())
        assertEquals(emptyList<Long>(), repo.chatSearchTags.last())
        assertEquals(emptyList<String>(), repo.chatSearchThemes.last())
    }

    @Test
    fun `the tags and the themes both reach the call`() {
        repo.chatSearchResult = answer(Triple(3L, "Weekend plans", 6))
        conv.run("cinema night")
        conv.pressTheme("planning")
        conv.pressTag(3)
        assertEquals(listOf("planning"), repo.chatSearchThemes.last())
        assertEquals(listOf(3L), repo.chatSearchTags.last())
    }

    @Test
    fun `a deleted tag drops the selection, says so and runs the query once more`() {
        repo.chatSearchResult = answer(Triple(3L, "Weekend plans", 6))
        conv.run("cinema night")
        repo.chatSearchResults += gone
        conv.pressTag(3)

        assertTrue(conv.tags.selected.isEmpty())
        assertTrue(conv.tags.goneNote)
        assertEquals(SearchPhase.DONE, conv.phase)
        assertFalse(conv.filtering)
        // run, the press that was refused, then exactly one more without the tag.
        assertEquals(listOf(emptyList(), listOf(3L), emptyList()), repo.chatSearchTags)

        // The note stays until the next chip press.
        assertTrue(conv.tags.goneNote)
        conv.pressTag(3)
        assertFalse(conv.tags.goneNote)
    }

    @Test
    fun `a second 400 is shown as an error and does not loop`() {
        repo.chatSearchResult = answer(Triple(3L, "Weekend plans", 6))
        conv.run("cinema night")
        repo.chatSearchResults += gone
        repo.chatSearchResults += gone
        conv.pressTag(3)

        assertEquals(3, repo.chatSearchQueries.size)
        assertEquals(SearchPhase.ERROR, conv.phase)
        assertEquals("no such smart tag", conv.error)
    }

    @Test
    fun `a new query clears the gone note`() {
        repo.chatSearchResult = answer(Triple(3L, "Weekend plans", 6))
        conv.run("cinema night")
        repo.chatSearchResults += gone
        conv.pressTag(3)
        conv.run("a different night")
        assertFalse(conv.tags.goneNote)
    }

    // -- wire -----------------------------------------------------------------------------------

    @Test
    fun `tag counts decode, and default to empty when absent`() {
        val raw = """{"results":[],"tag_counts":[{"id":3,"name":"Weekend plans","count":6},{"id":7,"name":"Money","count":2}]}"""
        val r = SysMonJson.decodeFromString(WaChatSearchResponse.serializer(), raw)
        assertEquals(counts(Triple(3L, "Weekend plans", 6), Triple(7L, "Money", 2)), r.tagCounts)

        val old = SysMonJson.decodeFromString(WaChatSearchResponse.serializer(), """{"results":[]}""")
        assertTrue(old.tagCounts.isEmpty())
    }
}
