package com.raavivi.sysmon

import com.raavivi.sysmon.core.model.Storyline
import com.raavivi.sysmon.core.model.StorylineBuild
import com.raavivi.sysmon.core.model.StorylineCounts
import com.raavivi.sysmon.core.model.WaConvCard
import com.raavivi.sysmon.core.model.WaConvResult
import com.raavivi.sysmon.core.net.ApiResult
import com.raavivi.sysmon.ui.chatindex.BuildKind
import com.raavivi.sysmon.ui.chatindex.SL_GONE_TEXT
import com.raavivi.sysmon.ui.chatindex.SL_STALE_TEXT
import com.raavivi.sysmon.ui.chatindex.agoText
import com.raavivi.sysmon.ui.chatindex.buildKind
import com.raavivi.sysmon.ui.chatindex.buildLine
import com.raavivi.sysmon.ui.chatindex.episodeChat
import com.raavivi.sysmon.ui.chatindex.episodeRequest
import com.raavivi.sysmon.ui.chatindex.episodeTitle
import com.raavivi.sysmon.ui.chatindex.isBuilding
import com.raavivi.sysmon.ui.chatindex.isChosenName
import com.raavivi.sysmon.ui.chatindex.monthGroups
import com.raavivi.sysmon.ui.chatindex.storylineFacts
import com.raavivi.sysmon.ui.chatindex.storylineFailure
import com.raavivi.sysmon.ui.chatindex.storylineNameProblem
import com.raavivi.sysmon.ui.chatindex.storylineSpan
import com.raavivi.sysmon.ui.chatindex.storylineTitle
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Storylines tab's pure decisions: texts, name checks, month groups, the error mapping. Made-up data only. */
class StorylinesLogicTest {

    private val utc = ZoneOffset.UTC

    private fun ts(y: Int, m: Int, d: Int = 10) = LocalDate.of(y, m, d).atStartOfDay(utc).toEpochSecond()

    private fun conv(id: Long, startTs: Long, title: String = "Title $id") = WaConvResult(
        nodeId = id, chat = "27820000001@s.whatsapp.net", chatName = "Chat One", startTs = startTs, endTs = startTs + 600,
        card = WaConvCard(title = title),
    )

    // -- names ---------------------------------------------------------------------------------

    @Test
    fun `a name of 60 characters is fine and 61 is too long`() {
        assertEquals("", storylineNameProblem("a".repeat(60)))
        assertEquals("A name is at most 60 characters.", storylineNameProblem("a".repeat(61)))
        // Characters, not UTF-16 units: 60 emoji are 120 units.
        assertEquals("", storylineNameProblem("🐱".repeat(60)))
    }

    @Test
    fun `a blank name or one with a control character is refused`() {
        assertEquals("Give the storyline a name.", storylineNameProblem("   "))
        assertEquals("A name cannot contain control characters.", storylineNameProblem("Two\nlines"))
        assertEquals("A name cannot contain control characters.", storylineNameProblem("Tab\there"))
    }

    @Test
    fun `leading and trailing blanks do not count towards the limit`() {
        assertEquals("", storylineNameProblem("  " + "a".repeat(60) + "  "))
    }

    // -- the span and the facts ----------------------------------------------------------------

    @Test
    fun `the span names one month, a run of months in a year or months across years`() {
        assertEquals("Mar 2025", storylineSpan(ts(2025, 3, 2), ts(2025, 3, 28), utc))
        assertEquals("Jan – May 2025", storylineSpan(ts(2025, 1, 5), ts(2025, 5, 20), utc))
        assertEquals("Nov 2024 – Feb 2025", storylineSpan(ts(2024, 11, 5), ts(2025, 2, 20), utc))
        assertEquals("", storylineSpan(0, 0, utc))
    }

    @Test
    fun `a span with one end missing reads as that month`() {
        assertEquals("Apr 2025", storylineSpan(0, ts(2025, 4), utc))
        assertEquals("Apr 2025", storylineSpan(ts(2025, 4), 0, utc))
    }

    @Test
    fun `the facts line counts conversations and chats, then the span`() {
        val s = Storyline(id = 1, name = "x", episodes = 6, chats = 2, firstTs = ts(2025, 1, 5), lastTs = ts(2025, 5, 20))
        assertEquals("6 conversations · 2 chats · Jan – May 2025", storylineFacts(s, utc))
        assertEquals("1 conversation · 1 chat · Jan – May 2025", storylineFacts(s.copy(episodes = 1, chats = 1), utc))
        assertEquals("6 conversations · 2 chats", storylineFacts(s.copy(firstTs = 0, lastTs = 0), utc))
    }

    @Test
    fun `an owner or model name reads as a name, the words do not, and a blank one reads as its id`() {
        assertTrue(isChosenName(Storyline(nameSource = "owner")))
        assertTrue(isChosenName(Storyline(nameSource = "model")))
        assertFalse(isChosenName(Storyline(nameSource = "auto")))
        assertEquals("Storyline 7", storylineTitle(Storyline(id = 7, name = "  ")))
        assertEquals("Pets", storylineTitle(Storyline(id = 7, name = " Pets ")))
    }

    // -- the build bar -------------------------------------------------------------------------

    @Test
    fun `relative time steps from seconds to days`() {
        val now = 1_000_000.0
        assertEquals("just now", agoText(now - 30, now))
        assertEquals("1 minute ago", agoText(now - 60, now))
        assertEquals("12 minutes ago", agoText(now - 720, now))
        assertEquals("1 hour ago", agoText(now - 3_600, now))
        assertEquals("5 hours ago", agoText(now - 5 * 3_600, now))
        assertEquals("2 days ago", agoText(now - 2 * 86_400, now))
        assertEquals("just now", agoText(now + 100, now))
    }

    @Test
    fun `the build line says what the build is doing`() {
        val now = 1_000_000.0
        assertEquals("Updating…", buildLine(StorylineBuild(state = "running"), now))
        assertEquals("Update queued", buildLine(StorylineBuild(state = "queued"), now))
        assertEquals("Last update failed (embedder)", buildLine(StorylineBuild(error = "embedder"), now))
        assertEquals("Not built yet", buildLine(StorylineBuild(), now))
        assertEquals(
            "Updated 12 minutes ago · 14 storylines",
            buildLine(StorylineBuild(builtAt = now - 720, counts = StorylineCounts(shown = 14)), now),
        )
        assertEquals("Updated 12 minutes ago · 1 storyline", buildLine(StorylineBuild(builtAt = now - 720, counts = StorylineCounts(1)), now))
        assertEquals("Updated 12 minutes ago", buildLine(StorylineBuild(builtAt = now - 720), now))
    }

    @Test
    fun `a build the model named says so and only named ones count`() {
        val now = 1_000_000.0
        val built = StorylineBuild(builtAt = now - 720, counts = StorylineCounts(shown = 4))
        assertEquals("Updated 12 minutes ago · 4 storylines · named by the model", buildLine(built.copy(naming = "model", named = 3), now))
        assertEquals("Updated 12 minutes ago · 4 storylines", buildLine(built.copy(naming = "model", named = 0), now))
        assertEquals("Updated 12 minutes ago · 4 storylines", buildLine(built.copy(naming = "terms", named = 0), now))
    }

    @Test
    fun `a naming model that could not start leaves a good build, not a failed one`() {
        val now = 1_000_000.0
        val built = StorylineBuild(builtAt = now - 720, counts = StorylineCounts(shown = 4), naming = "terms", error = "model_unavailable")
        assertEquals("Updated 12 minutes ago · 4 storylines · naming model unavailable", buildLine(built, now))
        assertEquals(BuildKind.IDLE, buildKind(built))
        // With no good build behind it, it is a failure like any other.
        assertEquals("Last update failed (model_unavailable)", buildLine(built.copy(builtAt = null), now))
        assertEquals(BuildKind.FAILED, buildKind(built.copy(builtAt = null)))
    }

    @Test
    fun `a running or queued build wins over an old error`() {
        val now = 1_000_000.0
        assertEquals("Updating…", buildLine(StorylineBuild(state = "running", error = "x"), now))
        assertEquals(BuildKind.RUNNING, buildKind(StorylineBuild(state = "running", error = "x")))
    }

    @Test
    fun `the icon follows the state and only running or queued is building`() {
        assertEquals(BuildKind.IDLE, buildKind(StorylineBuild()))
        assertEquals(BuildKind.QUEUED, buildKind(StorylineBuild(state = "queued")))
        assertEquals(BuildKind.FAILED, buildKind(StorylineBuild(error = "boom")))
        assertFalse(isBuilding(StorylineBuild()))
        assertFalse(isBuilding(StorylineBuild(error = "boom")))
        assertTrue(isBuilding(StorylineBuild(state = "running")))
        assertTrue(isBuilding(StorylineBuild(state = "queued")))
    }

    // -- the timeline --------------------------------------------------------------------------

    @Test
    fun `rows group by month across a year with the rail running through`() {
        val rows = listOf(
            conv(1, ts(2024, 11, 5)), conv(2, ts(2024, 12, 1)), conv(3, ts(2024, 12, 20)),
            conv(4, ts(2025, 1, 2)),
        )
        val g = monthGroups(rows, hasMore = false, zone = utc)
        assertEquals(listOf("November 2024", "December 2024", "January 2025"), g.map { it.label })
        assertEquals(listOf(1, 2, 1), g.map { it.rows.size })
        assertEquals(listOf(false, true, true), g.map { it.continues })
        val flat = g.flatMap { it.rows }
        // The line starts at the first dot and ends at the last.
        assertEquals(listOf(false, true, true, true), flat.map { it.above })
        assertEquals(listOf(true, true, true, false), flat.map { it.below })
    }

    @Test
    fun `the same month of two years is two groups`() {
        val g = monthGroups(listOf(conv(1, ts(2024, 3)), conv(2, ts(2025, 3))), hasMore = false, zone = utc)
        assertEquals(listOf("March 2024", "March 2025"), g.map { it.label })
    }

    @Test
    fun `more to load keeps the line running below the last row`() {
        val flat = monthGroups(listOf(conv(1, ts(2025, 3)), conv(2, ts(2025, 3, 20))), hasMore = true, zone = utc).flatMap { it.rows }
        assertEquals(listOf(true, true), flat.map { it.below })
    }

    @Test
    fun `no rows make no groups`() {
        assertTrue(monthGroups(emptyList(), hasMore = false, zone = utc).isEmpty())
    }

    @Test
    fun `a row reads its chat, its card title and opens the chat at its start`() {
        val c = conv(5, ts(2025, 3), "Beach plans")
        assertEquals("Chat One", episodeChat(c))
        assertEquals("Beach plans", episodeTitle(c))
        val req = episodeRequest(c)!!
        assertEquals("27820000001@s.whatsapp.net", req.jid)
        assertEquals(ts(2025, 3), req.ts)
        assertNull(req.msgId)
        assertEquals("Chat One", req.name)
    }

    @Test
    fun `a row with no name, title or time falls back`() {
        val c = WaConvResult(nodeId = 6, chat = "27820000002@s.whatsapp.net")
        assertEquals("27820000002", episodeChat(c))
        assertEquals("Untitled conversation", episodeTitle(c))
        assertNull(episodeRequest(c))
        assertNull(episodeRequest(conv(7, ts(2025, 3)).copy(chat = "")))
    }

    // -- failures ------------------------------------------------------------------------------

    @Test
    fun `a failed request maps to stale, gone or the server's reason`() {
        val stale = storylineFailure(ApiResult.Err("the storyline changed", 409, "stale"))
        assertEquals(SL_STALE_TEXT, stale.text)
        assertTrue(stale.reload)
        val gone = storylineFailure(ApiResult.Err("no such storyline", 404))
        assertEquals(SL_GONE_TEXT, gone.text)
        assertTrue(gone.gone)
        val refused = storylineFailure(ApiResult.Err("name is empty", 400))
        assertEquals("Name is empty", refused.text)
        assertFalse(refused.reload || refused.gone)
        assertEquals("Turn on WhatsApp chat search to use this.", storylineFailure(ApiResult.Err("chat search is off", 404)).text)
        assertEquals("Network error: down", storylineFailure(ApiResult.Err("Network error: down")).text)
    }
}
