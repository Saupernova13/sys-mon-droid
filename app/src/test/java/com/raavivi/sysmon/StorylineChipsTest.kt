package com.raavivi.sysmon

import com.raavivi.sysmon.core.model.WaChatSearchResponse
import com.raavivi.sysmon.core.model.WaConvResult
import com.raavivi.sysmon.core.model.WaSmartTagCount
import com.raavivi.sysmon.core.model.WaStorylineCount
import com.raavivi.sysmon.core.net.ApiResult
import com.raavivi.sysmon.core.net.SysMonJson
import com.raavivi.sysmon.ui.whatsapp.ConvSearchState
import com.raavivi.sysmon.ui.whatsapp.FilterKind
import com.raavivi.sysmon.ui.whatsapp.IdChip
import com.raavivi.sysmon.ui.whatsapp.MAX_STORYLINES
import com.raavivi.sysmon.ui.whatsapp.SearchPhase
import com.raavivi.sysmon.ui.whatsapp.cleanStorylineCounts
import com.raavivi.sysmon.ui.whatsapp.emptyFilterState
import com.raavivi.sysmon.ui.whatsapp.isStorylineGone
import com.raavivi.sysmon.ui.whatsapp.isTagGone
import com.raavivi.sysmon.ui.whatsapp.storylineChipLabel
import com.raavivi.sysmon.ui.whatsapp.storylineChips
import com.raavivi.sysmon.ui.whatsapp.toggleStoryline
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

/** The "Storylines" chips over the Conversations results: pure logic, the state's reruns and the wire shape. Made-up storylines only. */
@OptIn(ExperimentalCoroutinesApi::class)
class StorylineChipsTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val repo = FakeWhatsAppRepository()
    private lateinit var conv: ConvSearchState

    private fun counts(vararg c: Triple<Long, String, Int>) = c.map { WaStorylineCount(it.first, it.second, it.third) }

    private fun answer(
        storylines: List<WaStorylineCount> = emptyList(),
        tags: List<WaSmartTagCount> = emptyList(),
    ) = ApiResult.Ok(
        WaChatSearchResponse(results = listOf(WaConvResult(nodeId = 1, nMsgs = 4)), storylineCounts = storylines, tagCounts = tags),
    )

    private val gone = ApiResult.Err("no such storyline", code = 400)
    private val tagGone = ApiResult.Err("no such smart tag", code = 400)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        conv = ConvSearchState(repo, CoroutineScope(dispatcher), { }, { })
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    // -- logic ---------------------------------------------------------------------------------

    @Test
    fun `a press adds a storyline, a second takes it off, a sixth is refused`() {
        val on = toggleStoryline(emptyList(), 3)
        assertEquals(listOf(3L), on.selected)
        assertEquals(emptyList<Long>(), toggleStoryline(on.selected, 3).selected)
        val five = List(MAX_STORYLINES) { it + 1L }
        val sixth = toggleStoryline(five, 99)
        assertTrue(sixth.capped)
        assertEquals(five, sixth.selected)
    }

    @Test
    fun `counts drop bad ids, blank names, zero counts and repeated ids but keep the server's order`() {
        val raw = counts(
            Triple(3L, "Weekend plans", 6), Triple(0L, "Zero id", 2), Triple(4L, " ", 2),
            Triple(5L, "Empty", 0), Triple(3L, "Again", 9), Triple(7L, "Money", 1),
        )
        assertEquals(counts(Triple(3L, "Weekend plans", 6), Triple(7L, "Money", 1)), cleanStorylineCounts(raw))
    }

    @Test
    fun `chips list the selected first in pick order, a vanished one keeps its last name, then the rest`() {
        val chips = storylineChips(
            listOf(9L, 3L), counts(Triple(3L, "Weekend plans", 6), Triple(5L, "Family", 4)), mapOf(9L to "Old name"),
        )
        assertEquals(
            listOf(IdChip(9, "Old name", 0, true), IdChip(3, "Weekend plans", 6, true), IdChip(5, "Family", 4, false)),
            chips,
        )
        assertEquals("Storyline 8", storylineChips(listOf(8L), emptyList())[0].name)
    }

    @Test
    fun `a chip reads its name, that it is a storyline and how many conversations`() {
        assertEquals("Weekend plans, storyline, 6 conversations", storylineChipLabel(IdChip(3, "Weekend plans", 6, false)))
        assertEquals("Weekend plans, storyline, 1 conversation", storylineChipLabel(IdChip(3, "Weekend plans", 1, true)))
    }

    @Test
    fun `only a 400 about a missing storyline means a storyline is gone`() {
        assertTrue(isStorylineGone(ApiResult.Err("no such storyline", code = 400)))
        assertFalse(isStorylineGone(ApiResult.Err("no such smart tag", code = 400)))
        assertFalse(isStorylineGone(ApiResult.Err("no such storyline", code = 404)))
        assertFalse(isTagGone(ApiResult.Err("no such storyline", code = 400)))
    }

    @Test
    fun `the empty state names the one kind that is on, or filters when more than one is`() {
        assertNull(emptyFilterState(themes = false, tags = false, storylines = false))
        assertEquals(
            "No conversations in these storylines" to "Clear storylines",
            emptyFilterState(false, false, true)!!.let { it.title to it.button },
        )
        assertEquals(FilterKind.STORYLINES, emptyFilterState(false, false, true)!!.kind)
        assertEquals("No conversations in these tags" to "Clear tags", emptyFilterState(false, true, false)!!.let { it.title to it.button })
        assertEquals(
            "No conversations with these themes" to "Clear themes",
            emptyFilterState(true, false, false)!!.let { it.title to it.button },
        )
        for ((t, g, s) in listOf(Triple(true, true, false), Triple(true, false, true), Triple(false, true, true), Triple(true, true, true))) {
            val e = emptyFilterState(t, g, s)!!
            assertEquals(FilterKind.ALL, e.kind)
            assertEquals("No conversations match these filters", e.title)
            assertEquals("Clear filters", e.button)
        }
    }

    // -- state ---------------------------------------------------------------------------------

    @Test
    fun `a search with no storyline sends none and keeps the counts the answer brought`() {
        repo.chatSearchResult = answer(counts(Triple(3L, "Weekend plans", 6)))
        conv.run("cinema night")
        assertEquals(listOf(emptyList<Long>()), repo.chatSearchStorylines)
        assertEquals(counts(Triple(3L, "Weekend plans", 6)), conv.storylines.counts)
        assertTrue(conv.storylines.selected.isEmpty())
    }

    @Test
    fun `pressing a storyline runs the same query with its id, any of several`() {
        repo.chatSearchResult = answer(counts(Triple(3L, "Weekend plans", 6), Triple(7L, "Money", 2)))
        conv.run("cinema night")
        conv.pressStoryline(7)
        conv.pressStoryline(3)
        assertEquals(listOf(emptyList(), listOf(7L), listOf(7L, 3L)), repo.chatSearchStorylines)
        assertEquals(listOf(7L, 3L), conv.storylines.selected)
        assertEquals(List(3) { "cinema night" }, repo.chatSearchQueries)
    }

    @Test
    fun `the same query keeps the storylines and a new one drops all three kinds`() {
        repo.chatSearchResult = answer(counts(Triple(3L, "Weekend plans", 6)), listOf(WaSmartTagCount(5, "Family", 2)))
        conv.run("cinema night")
        conv.pressStoryline(3)
        conv.pressTag(5)
        conv.pressTheme("planning")
        conv.run("cinema night")
        assertEquals(listOf(3L), repo.chatSearchStorylines.last())
        assertEquals(listOf(5L), repo.chatSearchTags.last())
        assertEquals(listOf("planning"), repo.chatSearchThemes.last())
        assertEquals("Weekend plans", conv.storylines.names[3L])

        conv.run("a different night")
        assertEquals(emptyList<Long>(), repo.chatSearchStorylines.last())
        assertEquals(emptyList<Long>(), repo.chatSearchTags.last())
        assertEquals(emptyList<String>(), repo.chatSearchThemes.last())
        assertTrue(conv.storylines.selected.isEmpty())
        assertTrue(conv.tags.selected.isEmpty())
        assertTrue(conv.selectedThemes.isEmpty())
    }

    @Test
    fun `a sixth press does not search and shows the note, the next press hides it`() {
        repo.chatSearchResult = answer(counts(Triple(1L, "a", 9)))
        conv.run("cinema night")
        for (id in 1L..5L) conv.pressStoryline(id)
        val searches = repo.chatSearchQueries.size
        val seq = conv.storylines.capNoteSeq

        conv.pressStoryline(6)

        assertEquals(searches, repo.chatSearchQueries.size)
        assertEquals(5, conv.storylines.selected.size)
        assertTrue(conv.storylines.capNote)
        assertEquals(seq + 1, conv.storylines.capNoteSeq)
        conv.pressStoryline(1)
        assertFalse(conv.storylines.capNote)
        assertEquals(listOf(2L, 3L, 4L, 5L), conv.storylines.selected)
    }

    @Test
    fun `Clear empties the storylines and runs again without them`() {
        repo.chatSearchResult = answer(counts(Triple(3L, "Weekend plans", 6)))
        conv.run("cinema night")
        conv.pressStoryline(3)
        conv.clearStorylines()
        assertTrue(conv.storylines.selected.isEmpty())
        assertEquals(emptyList<Long>(), repo.chatSearchStorylines.last())
        assertEquals(3, repo.chatSearchQueries.size)
        // Nothing selected: no more searches.
        conv.clearStorylines()
        assertEquals(3, repo.chatSearchQueries.size)
    }

    @Test
    fun `Clear filters empties all three selections and runs once`() {
        repo.chatSearchResult = answer(counts(Triple(3L, "Weekend plans", 6)), listOf(WaSmartTagCount(5, "Family", 2)))
        conv.run("cinema night")
        conv.pressStoryline(3)
        conv.pressTag(5)
        conv.pressTheme("planning")
        val searches = repo.chatSearchQueries.size

        conv.clearFilters()

        assertEquals(searches + 1, repo.chatSearchQueries.size)
        assertTrue(conv.storylines.selected.isEmpty())
        assertTrue(conv.tags.selected.isEmpty())
        assertTrue(conv.selectedThemes.isEmpty())
        assertEquals(emptyList<Long>(), repo.chatSearchStorylines.last())
    }

    @Test
    fun `Clear filters with only a storyline on still runs`() {
        repo.chatSearchResult = answer(counts(Triple(3L, "Weekend plans", 6)))
        conv.run("cinema night")
        conv.pressStoryline(3)
        val searches = repo.chatSearchQueries.size
        conv.clearFilters()
        assertEquals(searches + 1, repo.chatSearchQueries.size)
        assertTrue(conv.storylines.selected.isEmpty())
    }

    @Test
    fun `a gone storyline drops the selection, says so and runs the query once more`() {
        repo.chatSearchResult = answer(counts(Triple(3L, "Weekend plans", 6)))
        conv.run("cinema night")
        repo.chatSearchResults += gone
        conv.pressStoryline(3)

        assertTrue(conv.storylines.selected.isEmpty())
        assertTrue(conv.storylines.goneNote)
        assertEquals(SearchPhase.DONE, conv.phase)
        assertFalse(conv.filtering)
        // run, the press that was refused, then exactly one more without the storyline.
        assertEquals(listOf(emptyList(), listOf(3L), emptyList()), repo.chatSearchStorylines)

        // The note stays until the next press.
        assertTrue(conv.storylines.goneNote)
        conv.pressStoryline(3)
        assertFalse(conv.storylines.goneNote)
    }

    @Test
    fun `a gone storyline keeps the tags and themes picked with it`() {
        repo.chatSearchResult = answer(counts(Triple(3L, "Weekend plans", 6)), listOf(WaSmartTagCount(5, "Family", 2)))
        conv.run("cinema night")
        conv.pressTag(5)
        conv.pressTheme("planning")
        repo.chatSearchResults += gone
        conv.pressStoryline(3)
        assertEquals(listOf(5L), conv.tags.selected)
        assertEquals(listOf("planning"), conv.selectedThemes)
        assertEquals(listOf(5L), repo.chatSearchTags.last())
        assertEquals(emptyList<Long>(), repo.chatSearchStorylines.last())
    }

    @Test
    fun `a gone tag and a gone storyline each rerun once`() {
        repo.chatSearchResult = answer(counts(Triple(3L, "Weekend plans", 6)), listOf(WaSmartTagCount(5, "Family", 2)))
        conv.run("cinema night")
        conv.pressTag(5)
        repo.chatSearchResults += tagGone
        repo.chatSearchResults += gone
        conv.pressStoryline(3)
        assertEquals(SearchPhase.DONE, conv.phase)
        assertTrue(conv.tags.goneNote)
        assertTrue(conv.storylines.goneNote)
        assertTrue(conv.tags.selected.isEmpty())
        assertTrue(conv.storylines.selected.isEmpty())
        assertEquals(emptyList<Long>(), repo.chatSearchTags.last())
        assertEquals(emptyList<Long>(), repo.chatSearchStorylines.last())
    }

    @Test
    fun `a second 400 is shown as an error and does not loop`() {
        repo.chatSearchResult = answer(counts(Triple(3L, "Weekend plans", 6)))
        conv.run("cinema night")
        repo.chatSearchResults += gone
        repo.chatSearchResults += gone
        conv.pressStoryline(3)

        assertEquals(3, repo.chatSearchQueries.size)
        assertEquals(SearchPhase.ERROR, conv.phase)
        assertEquals("no such storyline", conv.error)
    }

    @Test
    fun `a press of another kind clears the gone note`() {
        repo.chatSearchResult = answer(counts(Triple(3L, "Weekend plans", 6)))
        conv.run("cinema night")
        repo.chatSearchResults += gone
        conv.pressStoryline(3)
        assertTrue(conv.storylines.goneNote)
        conv.pressTheme("planning")
        assertFalse(conv.storylines.goneNote)
    }

    @Test
    fun `a new query clears the gone note`() {
        repo.chatSearchResult = answer(counts(Triple(3L, "Weekend plans", 6)))
        conv.run("cinema night")
        repo.chatSearchResults += gone
        conv.pressStoryline(3)
        conv.run("a different night")
        assertFalse(conv.storylines.goneNote)
    }

    // -- wire ----------------------------------------------------------------------------------

    @Test
    fun `storyline counts decode, and default to empty when absent`() {
        val raw = """{"results":[],"storyline_counts":[{"id":3,"name":"Weekend plans","count":6},{"id":7,"name":"Money","count":2}]}"""
        val r = SysMonJson.decodeFromString(WaChatSearchResponse.serializer(), raw)
        assertEquals(counts(Triple(3L, "Weekend plans", 6), Triple(7L, "Money", 2)), r.storylineCounts)
        assertTrue(r.tagCounts.isEmpty())

        val old = SysMonJson.decodeFromString(WaChatSearchResponse.serializer(), """{"results":[]}""")
        assertTrue(old.storylineCounts.isEmpty())
    }
}
