package com.raavivi.sysmon

import com.raavivi.sysmon.core.model.Storyline
import com.raavivi.sysmon.core.model.StorylineBuildReply
import com.raavivi.sysmon.core.model.StorylineEpisodes
import com.raavivi.sysmon.core.model.StorylineList
import com.raavivi.sysmon.core.model.StorylineRebuildReq
import com.raavivi.sysmon.core.model.StorylineRenameReq
import com.raavivi.sysmon.core.net.SysMonJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The storyline wire shapes against the documented JSON (sys-mon #315), with made-up data. */
class StorylinesWireTest {

    @Test
    fun `the list decodes each storyline and the build behind it`() {
        val l = SysMonJson.decodeFromString(
            StorylineList.serializer(),
            """{"storylines":[
              |{"id":4,"name":"Weekend plans","name_source":"owner","version":3,"episodes":6,"chats":2,"first_ts":1700000000,"last_ts":1705000000},
              |{"id":9,"name":"Pets","name_source":"auto","version":1,"episodes":2,"chats":1,"first_ts":1701000000,"last_ts":1702000000}],
              |"build":{"state":"idle","built_at":1706000000.5,"full":false,"counts":{"shown":2,"hidden":1},"error":null}}""".trimMargin(),
        )
        assertEquals(2, l.storylines.size)
        val s = l.storylines[0]
        assertEquals(4L, s.id)
        assertEquals("owner", s.nameSource)
        assertEquals(3L, s.version)
        assertEquals(6, s.episodes)
        assertEquals(2, s.chats)
        assertEquals(1_700_000_000L, s.firstTs)
        assertEquals(1_705_000_000L, s.lastTs)
        assertEquals("auto", l.storylines[1].nameSource)
        assertEquals("idle", l.build.state)
        assertEquals(1_706_000_000.5, l.build.builtAt!!, 0.0)
        assertEquals(2, l.build.counts?.shown)
        assertNull(l.build.error)
    }

    @Test
    fun `a build that is running, never finished or failed decodes`() {
        val running = SysMonJson.decodeFromString(
            StorylineList.serializer(),
            """{"storylines":[],"build":{"state":"running","built_at":null,"full":true,"counts":null,"error":null}}""",
        ).build
        assertEquals("running", running.state)
        assertNull(running.builtAt)
        assertTrue(running.full)
        assertNull(running.counts)

        val failed = SysMonJson.decodeFromString(
            StorylineList.serializer(),
            """{"storylines":[],"build":{"state":"idle","built_at":1706000000,"error":"embedder"}}""",
        ).build
        assertEquals("embedder", failed.error)
        assertEquals(1_706_000_000.0, failed.builtAt!!, 0.0)
        assertEquals(0, failed.named)
        assertNull(failed.naming)
    }

    @Test
    fun `a model-named storyline and the naming fields of the build decode`() {
        val l = SysMonJson.decodeFromString(
            StorylineList.serializer(),
            """{"storylines":[{"id":5,"name":"Job hunt","name_source":"model","version":2}],
              |"build":{"state":"idle","built_at":1706000000,"full":false,"counts":{"shown":1},"named":1,"naming":"model","error":null}}""".trimMargin(),
        )
        assertEquals("model", l.storylines[0].nameSource)
        assertEquals(1, l.build.named)
        assertEquals("model", l.build.naming)
    }

    @Test
    fun `a reply with fields missing reads as an empty list and an idle build`() {
        val l = SysMonJson.decodeFromString(StorylineList.serializer(), "{}")
        assertTrue(l.storylines.isEmpty())
        assertEquals("idle", l.build.state)
        val s = SysMonJson.decodeFromString(Storyline.serializer(), """{"id":9,"name":"x"}""")
        assertEquals("auto", s.nameSource)
        assertEquals(0, s.episodes)
    }

    @Test
    fun `episodes decode as search results in time order with the total`() {
        val p = SysMonJson.decodeFromString(
            StorylineEpisodes.serializer(),
            """{"total":30,"results":[
              |{"node_id":42,"level":1,"chat":"27820000001@s.whatsapp.net","chat_name":"Chat One","start_ts":1700000000,"start_rowid":5,
              |"end_ts":1700000600,"end_rowid":9,"n_msgs":12,"score":0.0,"card":{"id":8,"title":"Beach trip","summary":"A plan."}},
              |{"node_id":43,"chat":"27820000001@s.whatsapp.net","start_ts":1700100000}]}""".trimMargin(),
        )
        assertEquals(30, p.total)
        assertEquals(listOf(42L, 43L), p.results.map { it.nodeId })
        assertEquals("Beach trip", p.results[0].card?.title)
        assertEquals(1_700_100_000L, p.results[1].startTs)
        assertNull(p.results[1].card)
    }

    @Test
    fun `the rename and rebuild bodies carry their fields, a full rebuild always says so`() {
        assertEquals(
            """{"version":3,"name":"Beach weekends"}""",
            SysMonJson.encodeToString(StorylineRenameReq.serializer(), StorylineRenameReq(3, "Beach weekends")),
        )
        assertEquals("""{"full":false}""", SysMonJson.encodeToString(StorylineRebuildReq.serializer(), StorylineRebuildReq(false)))
        assertEquals("""{"full":true}""", SysMonJson.encodeToString(StorylineRebuildReq.serializer(), StorylineRebuildReq(true)))
    }

    @Test
    fun `the rebuild answer carries the build`() {
        val r = SysMonJson.decodeFromString(StorylineBuildReply.serializer(), """{"build":{"state":"queued","full":true}}""")
        assertEquals("queued", r.build.state)
        assertTrue(r.build.full)
        assertFalse(SysMonJson.decodeFromString(StorylineBuildReply.serializer(), "{}").build.full)
    }
}
