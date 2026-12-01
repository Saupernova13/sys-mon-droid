package com.raavivi.sysmon

import com.raavivi.sysmon.core.data.whatsapp.ASK_REFUSED_FALLBACK
import com.raavivi.sysmon.core.data.whatsapp.AskError
import com.raavivi.sysmon.core.data.whatsapp.AskReply
import com.raavivi.sysmon.core.data.whatsapp.askErrorOf
import com.raavivi.sysmon.core.data.whatsapp.askReplyOf
import com.raavivi.sysmon.core.data.whatsapp.jobOf
import com.raavivi.sysmon.core.model.WaAskEnvelope
import com.raavivi.sysmon.core.model.WaAskReq
import com.raavivi.sysmon.core.model.WaAskStatus
import com.raavivi.sysmon.core.net.SysMonJson
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

/** The wire shapes of Ask (#316) and how a failed call becomes a typed error. Made-up data only. */
class AskWireTest {

    private val doneJob = """{"job": {"id": 3, "state": "done", "question": "the argument about being late",
        "cancel_requested": false, "started_at": 1764590000000, "elapsed_ms": 9120,
        "steps": [{"tool": "search", "detail": "new job"}, {"tool": "open", "detail": "E1 · Jamie Fake · 2 Feb 2026"}],
        "answer": {"text": "You argued about being late [E1] and made up [E1.4].", "found": true, "stop": "answered",
          "citations": [
            {"ref": "E1", "node": 812, "chat": "27820000001@s.whatsapp.net", "chat_name": "Jamie Fake", "title": "Running late",
             "start_ts": 1764500000, "start_rowid": 4, "end_ts": 1764500600, "end_rowid": 9, "at_ts": null, "at_rowid": null},
            {"ref": "E1.4", "node": 812, "chat": "27820000001@s.whatsapp.net", "chat_name": "Jamie Fake", "title": "Running late",
             "start_ts": 1764500000, "start_rowid": 4, "end_ts": 1764500600, "end_rowid": 9, "at_ts": 1764500300, "at_rowid": 7}]},
        "error": null}}"""

    @Test
    fun `a done job decodes with its steps and citations, a message citation with its moment`() {
        val job = SysMonJson.decodeFromString(WaAskEnvelope.serializer(), doneJob).job!!
        assertEquals(3L, job.id)
        assertEquals("done", job.state)
        assertEquals(1764590000000L, job.startedAt)
        assertEquals(9120L, job.elapsedMs)
        assertEquals(listOf("search", "open"), job.steps.map { it.tool })
        assertEquals("new job", job.steps[0].detail)
        val answer = job.answer!!
        assertTrue(answer.found)
        assertEquals("answered", answer.stop)
        assertEquals(2, answer.citations.size)
        val whole = answer.citations[0]
        assertEquals("E1", whole.ref)
        assertEquals(812L, whole.node)
        assertEquals("Jamie Fake", whole.chatName)
        assertEquals(1764500000L, whole.startTs)
        assertEquals(9L, whole.endRowid)
        assertNull(whole.atTs)
        assertEquals(1764500300L, answer.citations[1].atTs)
        assertEquals(7L, answer.citations[1].atRowid)
        assertNull(job.error)
    }

    @Test
    fun `a running job has no answer and a failed one a fixed error kind`() {
        val running = SysMonJson.decodeFromString(
            WaAskEnvelope.serializer(),
            """{"job": {"id": 4, "state": "running", "question": "q", "cancel_requested": true, "started_at": 1, "elapsed_ms": 5,
                "steps": [{"tool": "between", "detail": "E2 · Jamie Fake · 2 Feb 2026 -0d +14d"}], "answer": null, "error": null}}""",
        ).job!!
        assertEquals("running", running.state)
        assertTrue(running.cancelRequested)
        assertNull(running.answer)
        assertEquals("between", running.steps.single().tool)
        val failed = SysMonJson.decodeFromString(
            WaAskEnvelope.serializer(),
            """{"job": {"id": 5, "state": "failed", "question": "q", "steps": [], "answer": null, "error": "timed_out"}}""",
        ).job!!
        assertEquals("timed_out", failed.error)
    }

    @Test
    fun `the status says whether Ask is on offer and carries the current job`() {
        val off = SysMonJson.decodeFromString(WaAskStatus.serializer(), """{"available": false, "job": null}""")
        assertFalse(off.available)
        assertNull(off.job)
        val on = SysMonJson.decodeFromString(
            WaAskStatus.serializer(),
            """{"available": true, "job": {"id": 2, "state": "starting", "question": "q"}}""",
        )
        assertTrue(on.available)
        assertEquals(2L, on.job!!.id)
        assertEquals("starting", on.job!!.state)
    }

    @Test
    fun `the request body carries only the question`() {
        assertEquals("""{"question":"what we decided"}""", SysMonJson.encodeToString(WaAskReq.serializer(), WaAskReq("what we decided")))
    }

    private fun error(code: Int, body: String) = Response.error<WaAskEnvelope>(code, body.toResponseBody("application/json".toMediaType()))

    private fun errorOf(code: Int, body: String): AskError = (askReplyOf(error(code, body)) as AskReply.Err).error

    @Test
    fun `a 409 busy carries the running job`() {
        val e = errorOf(409, """{"ok": false, "error": "another question is running", "code": "busy",
            "job": {"id": 7, "state": "running", "question": "q", "steps": [], "answer": null}}""") as AskError.Busy
        assertEquals(7L, e.job!!.id)
        assertEquals("running", e.job!!.state)
    }

    @Test
    fun `a 409 busy without its job is still busy`() {
        val e = errorOf(409, """{"ok": false, "error": "busy", "code": "busy"}""")
        assertEquals(AskError.Busy(null), e)
    }

    @Test
    fun `a 503 no_model is its own error and any other 503 is a failure`() {
        assertEquals(AskError.NoModel, errorOf(503, """{"ok": false, "error": "no model", "code": "no_model"}"""))
        assertEquals(AskError.Failed("HTTP 503"), errorOf(503, """{"ok": false, "error": "down"}"""))
    }

    @Test
    fun `a 400 keeps the server's fixed reason, from an envelope or a plain string`() {
        assertEquals(AskError.Refused("the question is empty"), errorOf(400, """{"ok": false, "error": "the question is empty"}"""))
        assertEquals(AskError.Refused("the question is too long"), errorOf(400, "the question is too long"))
        assertEquals(AskError.Refused(ASK_REFUSED_FALLBACK), errorOf(400, ""))
        assertEquals(AskError.Refused(ASK_REFUSED_FALLBACK), errorOf(400, "<html>nope</html>"))
    }

    @Test
    fun `a 404 on a job is gone and the off message on the status is off`() {
        assertEquals(AskError.Gone, errorOf(404, """{"ok": false, "error": "no such job"}"""))
        assertEquals(AskError.Gone, errorOf(404, ""))
        assertEquals(AskError.Off, errorOf(404, """{"ok": false, "error": "chat search is off"}"""))
    }

    @Test
    fun `other statuses are a failure naming only the status`() {
        assertEquals(AskError.Failed("HTTP 500"), askErrorOf(500, """{"ok": false, "error": "boom, the question was: secret"}"""))
        assertEquals(AskError.Failed("HTTP 401"), askErrorOf(401, null))
    }

    @Test
    fun `a 2xx body is Ok and its envelope's job is the result`() {
        val ok = askReplyOf(Response.success(SysMonJson.decodeFromString(WaAskEnvelope.serializer(), doneJob)))
        assertEquals(3L, (ok.jobOf() as AskReply.Ok).value.id)
        val empty = AskReply.Ok(WaAskEnvelope(job = null)).jobOf()
        assertTrue(empty is AskReply.Err && empty.error is AskError.Failed)
    }
}
