package com.raavivi.sysmon

import com.raavivi.sysmon.core.model.SmartTag
import com.raavivi.sysmon.core.model.SmartTagLabelReq
import com.raavivi.sysmon.core.model.SmartTagList
import com.raavivi.sysmon.core.model.SmartTagPutReq
import com.raavivi.sysmon.core.model.SmartTagReq
import com.raavivi.sysmon.core.model.StCandidates
import com.raavivi.sysmon.core.model.StPage
import com.raavivi.sysmon.core.net.SysMonJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The smart tag wire shapes against the documented JSON (sys-mon #412 / #414), with made-up data. */
class SmartTagsWireTest {

    @Test
    fun `a tag list decodes oldest first with every count`() {
        val l = SysMonJson.decodeFromString(
            SmartTagList.serializer(),
            """{"tags":[{"id":3,"name":"Pets","query":"cats dogs","version":4,"positives":5,"negatives":2,"lost":1,
              |"trained":true,"members":13,"maybe":4},
              |{"id":7,"name":"Trips","query":"","version":1,"positives":0,"negatives":0,"lost":0,"trained":false,"members":0,"maybe":0}]}""".trimMargin(),
        )
        assertEquals(2, l.tags.size)
        val t = l.tags[0]
        assertEquals(3L, t.id)
        assertEquals("cats dogs", t.query)
        assertEquals(4L, t.version)
        assertEquals(5, t.positives)
        assertEquals(2, t.negatives)
        assertEquals(1, t.lost)
        assertTrue(t.trained)
        assertEquals(13, t.members)
        assertEquals(4, t.maybe)
        assertFalse(l.tags[1].trained)
    }

    @Test
    fun `a tag with fields missing reads as an empty one`() {
        val t = SysMonJson.decodeFromString(SmartTag.serializer(), """{"id":9,"name":"x"}""")
        assertEquals(9L, t.id)
        assertEquals("", t.query)
        assertEquals(0, t.members)
        assertFalse(t.trained)
    }

    @Test
    fun `a page decodes the probability and the answer of each result`() {
        val p = SysMonJson.decodeFromString(
            StPage.serializer(),
            """{"total":30,"trained":true,"results":[
              |{"node_id":42,"level":1,"chat":"27820000001@s.whatsapp.net","family":["27820000001@s.whatsapp.net"],"chat_name":"Chat One",
              |"start_ts":1700000000,"start_rowid":5,"end_ts":1700000600,"end_rowid":9,"n_msgs":12,
              |"card":{"id":8,"title":"Beach trip","summary":"A plan."},"score":0.723,"label":1},
              |{"node_id":43,"chat":"27820000001@s.whatsapp.net","start_ts":1700001000,"score":0.5,"label":null}]}""".trimMargin(),
        )
        assertEquals(30, p.total)
        assertTrue(p.trained)
        val r = p.results[0]
        assertEquals(42L, r.nodeId)
        assertEquals("Chat One", r.chatName)
        assertEquals(1_700_000_000L, r.startTs)
        assertEquals(12, r.nMsgs)
        assertEquals("Beach trip", r.card?.title)
        assertEquals(0.723, r.score!!, 1e-9)
        assertEquals(1, r.label)
        assertNull(p.results[1].label)
        assertNull(p.results[1].card)
    }

    @Test
    fun `candidates have no score while the tag is untrained`() {
        val c = SysMonJson.decodeFromString(
            StCandidates.serializer(),
            """{"results":[{"node_id":50,"chat":"27820000001@s.whatsapp.net","start_ts":1700000000,"score":null,"label":null},
              |{"node_id":51,"chat":"27820000001@s.whatsapp.net","start_ts":1700000100,"label":-1}]}""".trimMargin(),
        )
        assertEquals(2, c.results.size)
        assertNull(c.results[0].score)
        assertNull(c.results[1].score)
        assertEquals(-1, c.results[1].label)
    }

    @Test
    fun `an empty page is zero results`() {
        val p = SysMonJson.decodeFromString(StPage.serializer(), """{"total":0,"results":[],"trained":false}""")
        assertEquals(0, p.total)
        assertTrue(p.results.isEmpty())
        assertFalse(p.trained)
    }

    // -- request bodies --------------------------------------------------------------------------------

    @Test
    fun `an add body sends the name and the words, leaving out none`() {
        assertEquals("""{"name":"Pets","query":"cats"}""", SysMonJson.encodeToString(SmartTagReq.serializer(), SmartTagReq("Pets", "cats")))
        assertEquals("""{"name":"Pets"}""", SysMonJson.encodeToString(SmartTagReq.serializer(), SmartTagReq("Pets")))
    }

    @Test
    fun `an edit body carries the version, and empty words clear them`() {
        assertEquals(
            """{"version":3,"name":"Pets","query":""}""",
            SysMonJson.encodeToString(SmartTagPutReq.serializer(), SmartTagPutReq(3, "Pets", "")),
        )
    }

    @Test
    fun `a label body sends the node and the label, zero included`() {
        assertEquals("""{"node":42,"label":1}""", SysMonJson.encodeToString(SmartTagLabelReq.serializer(), SmartTagLabelReq(42, 1)))
        assertEquals("""{"node":42,"label":-1}""", SysMonJson.encodeToString(SmartTagLabelReq.serializer(), SmartTagLabelReq(42, -1)))
        assertEquals("""{"node":42,"label":0}""", SysMonJson.encodeToString(SmartTagLabelReq.serializer(), SmartTagLabelReq(42, 0)))
    }
}
