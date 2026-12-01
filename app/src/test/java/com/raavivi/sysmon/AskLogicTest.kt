package com.raavivi.sysmon

import com.raavivi.sysmon.core.model.WaAskAnswer
import com.raavivi.sysmon.core.model.WaAskCitation
import com.raavivi.sysmon.core.model.WaAskJob
import com.raavivi.sysmon.core.model.WaAskStep
import com.raavivi.sysmon.ui.whatsapp.ASK_GONE_TEXT
import com.raavivi.sysmon.ui.whatsapp.AnswerPart
import com.raavivi.sysmon.ui.whatsapp.AskGuide
import com.raavivi.sysmon.ui.whatsapp.AskView
import com.raavivi.sysmon.ui.whatsapp.OpenTarget
import com.raavivi.sysmon.ui.whatsapp.StepKind
import com.raavivi.sysmon.ui.whatsapp.answerSegments
import com.raavivi.sysmon.ui.whatsapp.askErrorText
import com.raavivi.sysmon.ui.whatsapp.askRequestFailed
import com.raavivi.sysmon.ui.whatsapp.askStatusText
import com.raavivi.sysmon.ui.whatsapp.askViewOf
import com.raavivi.sysmon.ui.whatsapp.canRetry
import com.raavivi.sysmon.ui.whatsapp.citationCards
import com.raavivi.sysmon.ui.whatsapp.howLabel
import com.raavivi.sysmon.ui.whatsapp.inReadingOrder
import com.raavivi.sysmon.ui.whatsapp.isFinished
import com.raavivi.sysmon.ui.whatsapp.isWorking
import com.raavivi.sysmon.ui.whatsapp.openTarget
import com.raavivi.sysmon.ui.whatsapp.shouldPoll
import com.raavivi.sysmon.ui.whatsapp.sourceDescription
import com.raavivi.sysmon.ui.whatsapp.stepLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

/** Ask's pure decisions: step labels, the answer's links, source cards, open targets, states and texts. Made-up data only. */
class AskLogicTest {

    private val jamie = "27820000001@s.whatsapp.net"
    private val feb2 = Instant.parse("2026-02-02T09:00:00Z").epochSecond
    private val feb2Moment = Instant.parse("2026-02-02T09:12:00Z").epochSecond

    private fun cite(ref: String, node: Long, at: Long? = null, title: String = "Trip plan") = WaAskCitation(
        ref = ref, node = node, chat = jamie, chatName = "Jamie Fake", title = title,
        startTs = feb2, startRowid = 4, endTs = feb2 + 600, endRowid = 9, atTs = at, atRowid = at?.let { 7 },
    )

    private fun job(state: String, answer: WaAskAnswer? = null, steps: List<WaAskStep> = emptyList(), cancel: Boolean = false, error: String? = null) =
        WaAskJob(id = 3, state = state, question = "what we decided", cancelRequested = cancel, steps = steps, answer = answer, error = error)

    // -- steps -----------------------------------------------------------------------------------

    @Test
    fun `a search step names its query, and its window as dates`() {
        val plain = stepLabel(WaAskStep("search", "new job"))
        assertEquals(StepKind.SEARCH, plain.kind)
        assertEquals("Searched \"new job\"", plain.text)
        assertEquals(
            "Searched \"new job\" from 1 Jan 2026 to 31 Jan 2026",
            stepLabel(WaAskStep("search", "new job [from 2026-01-01 to 2026-01-31]")).text,
        )
        assertEquals("Searched \"trip\" to 31 Jan 2026", stepLabel(WaAskStep("search", "trip [to 2026-01-31]")).text)
        assertEquals("Searched \"trip\" from 5 Mar 2026", stepLabel(WaAskStep("search", "trip [from 2026-03-05]")).text)
    }

    @Test
    fun `an open step reads the chat and date, a between step looks around it`() {
        val read = stepLabel(WaAskStep("open", "E1 · Jamie Fake · 2 Feb 2026"))
        assertEquals(StepKind.OPEN, read.kind)
        assertEquals("Read Jamie Fake · 2 Feb 2026", read.text)
        val around = stepLabel(WaAskStep("between", "E2 · Jamie Fake · 2 Feb 2026 -0d +14d"))
        assertEquals(StepKind.BETWEEN, around.kind)
        assertEquals("Looked around Jamie Fake · 2 Feb 2026", around.text)
    }

    @Test
    fun `a bare ref the loop was never shown reads as a conversation`() {
        assertEquals("Read a conversation", stepLabel(WaAskStep("open", "E9")).text)
        assertEquals("Looked around a conversation", stepLabel(WaAskStep("between", "E9")).text)
    }

    @Test
    fun `the folded steps say how many`() {
        assertEquals("How it found this (1 step)", howLabel(1))
        assertEquals("How it found this (4 steps)", howLabel(4))
    }

    // -- the answer's text -----------------------------------------------------------------------

    @Test
    fun `markers become numbered links by the place of their ref in the citations`() {
        val cites = listOf(cite("E3", 30), cite("E5", 50))
        val parts = answerSegments("You settled it [E5] after a long talk [E3].", cites)
        assertEquals(
            listOf(
                AnswerPart.Text("You settled it "), AnswerPart.Cite(2, "E5"),
                AnswerPart.Text(" after a long talk "), AnswerPart.Cite(1, "E3"), AnswerPart.Text("."),
            ),
            parts,
        )
    }

    @Test
    fun `a marker of several refs gives a link each, and an unknown ref is left out`() {
        val cites = listOf(cite("E3", 30), cite("E5", 50))
        assertEquals(
            listOf(AnswerPart.Text("Both "), AnswerPart.Cite(1, "E3"), AnswerPart.Cite(2, "E5"), AnswerPart.Text(".")),
            answerSegments("Both [E3, E5, E9].", cites),
        )
        assertEquals(
            listOf(AnswerPart.Text("Both "), AnswerPart.Cite(1, "E3"), AnswerPart.Text(".")),
            answerSegments("Both [E3, E3].", cites),
        )
    }

    @Test
    fun `a marker of unknown refs is dropped with the space before it`() {
        assertEquals(listOf(AnswerPart.Text("It was fine.")), answerSegments("It was fine [E9].", listOf(cite("E3", 30))))
        assertEquals(listOf(AnswerPart.Text("Plain text, no links.")), answerSegments("Plain text, no links.", emptyList()))
    }

    @Test
    fun `a message ref links by its own place`() {
        val parts = answerSegments("She said so [E3.4].", listOf(cite("E3", 30), cite("E3.4", 30, at = feb2Moment)))
        assertEquals(AnswerPart.Cite(2, "E3.4"), parts[1])
    }

    // -- reading order ---------------------------------------------------------------------------

    @Test
    fun `citations come in the order their markers first appear, then the unmarked ones`() {
        val answer = WaAskAnswer("First [E7], then [E2] and again [E7].", true, "answered", listOf(cite("E2", 2), cite("E4", 4), cite("E7", 7)))
        val ordered = inReadingOrder(job("done", answer))
        assertEquals(listOf("E7", "E2", "E4"), ordered.answer!!.citations.map { it.ref })
        // Numbering follows that order, so the links count 1, 2, 3 down the text.
        val parts = answerSegments(answer.text, ordered.answer!!.citations).filterIsInstance<AnswerPart.Cite>()
        assertEquals(listOf(1, 2, 1), parts.map { it.n })
    }

    @Test
    fun `a job with fewer than two citations or no answer is left alone`() {
        val one = job("done", WaAskAnswer("x [E1]", true, "answered", listOf(cite("E1", 1))))
        assertEquals(one, inReadingOrder(one))
        val none = job("running")
        assertEquals(none, inReadingOrder(none))
    }

    // -- cards and targets -----------------------------------------------------------------------

    @Test
    fun `a citation opens its conversation span, a message citation that moment alone`() {
        assertEquals(OpenTarget(jamie, feb2, feb2 + 600, "Jamie Fake"), openTarget(cite("E3", 30)))
        assertEquals(OpenTarget(jamie, feb2Moment, feb2Moment, "Jamie Fake"), openTarget(cite("E3.4", 30, at = feb2Moment)))
    }

    @Test
    fun `citations fold into one card per conversation with message moments at their local time`() {
        val cites = listOf(
            cite("E3", 30), cite("E8", 80, title = ""), cite("E3.4", 30, at = feb2Moment),
        )
        val cards = citationCards(cites, ZoneOffset.UTC)
        assertEquals(listOf(30L, 80L), cards.map { it.node })
        val first = cards[0]
        assertEquals(listOf(1, 3), first.numbers)
        assertEquals("Trip plan", first.title)
        assertEquals("2 Feb 2026", first.date)
        assertEquals(OpenTarget(jamie, feb2, feb2 + 600, "Jamie Fake"), first.target)
        val moment = first.moments.single()
        assertEquals("E3.4", moment.ref)
        assertEquals(3, moment.n)
        assertEquals("09:12", moment.time)
        assertEquals(OpenTarget(jamie, feb2Moment, feb2Moment, "Jamie Fake"), moment.target)
        assertEquals(listOf(2), cards[1].numbers)
        assertTrue(cards[1].moments.isEmpty())
    }

    @Test
    fun `a card reads out its number, title, chat and date`() {
        val card = citationCards(listOf(cite("E3", 30)), ZoneOffset.UTC).single()
        assertEquals("Source 1: Trip plan, Jamie Fake, 2 Feb 2026", sourceDescription(card, "Jamie Fake"))
        val two = citationCards(listOf(cite("E3", 30), cite("E3.4", 30, at = feb2Moment)), ZoneOffset.UTC).single()
        assertEquals("Sources 1, 2: Trip plan, Jamie Fake, 2 Feb 2026", sourceDescription(two, "Jamie Fake"))
    }

    // -- states and texts ------------------------------------------------------------------------

    @Test
    fun `each state is its own view`() {
        val found = WaAskAnswer("ok", true, "answered", listOf(cite("E1", 1)))
        val notFound = WaAskAnswer("Nothing like that.", false, "answered")
        assertEquals(AskView.STARTING, askViewOf(job("starting")))
        assertEquals(AskView.RUNNING, askViewOf(job("running")))
        assertEquals(AskView.FOUND, askViewOf(job("done", found)))
        assertEquals(AskView.NOT_FOUND, askViewOf(job("done", notFound)))
        assertEquals(AskView.NOT_FOUND, askViewOf(job("done", null)))
        assertEquals(AskView.CANCELLED, askViewOf(job("cancelled")))
        assertEquals(AskView.FAILED, askViewOf(job("failed", error = "timed_out")))
    }

    @Test
    fun `only a job the server holds that is still going is polled`() {
        assertTrue(shouldPoll(job("starting")))
        assertTrue(shouldPoll(job("running")))
        for (done in listOf("done", "cancelled", "failed")) {
            assertFalse(shouldPoll(job(done)))
            assertTrue(isFinished(done))
        }
        // The phone's own starting job has no id yet: nothing to ask about.
        assertFalse(shouldPoll(WaAskJob(id = null, state = "starting", question = "q")))
        assertFalse(shouldPoll(null))
        assertTrue(isWorking(WaAskJob(id = null, state = "starting", question = "q")))
        assertFalse(isWorking(job("done")))
    }

    @Test
    fun `the status line follows the job`() {
        assertEquals("Starting the local model…", askStatusText(job("starting")))
        assertEquals("Thinking…", askStatusText(job("running")))
        assertEquals("Working…", askStatusText(job("running", steps = listOf(WaAskStep("search", "x")))))
        assertEquals("Stopping…", askStatusText(job("running", cancel = true)))
        assertEquals("", askStatusText(job("done")))
    }

    @Test
    fun `a failed job says a fixed text per kind and retries unless there is no index`() {
        assertEquals("The local model could not be started.", askErrorText("model_down"))
        assertEquals("That took too long. Try a shorter question.", askErrorText("timed_out"))
        assertEquals("There is no chat index yet.", askErrorText("no_index"))
        assertEquals("That did not go through.", askErrorText("request"))
        assertEquals("Something went wrong.", askErrorText("whatever the server sent"))
        assertEquals("Something went wrong.", askErrorText(null))
        assertTrue(canRetry(job("failed", error = "timed_out")))
        assertFalse(canRetry(job("failed", error = "no_index")))
        assertTrue(canRetry(job("cancelled")))
    }

    @Test
    fun `a request that never reached the server is a failed job to try again`() {
        val failed = askRequestFailed("q")
        assertEquals(AskView.FAILED, askViewOf(failed))
        assertEquals("q", failed.question)
        assertEquals("That did not go through.", askErrorText(failed.error))
        assertTrue(canRetry(failed))
    }

    @Test
    fun `the guide has a row per tip and the gone text is fixed`() {
        assertEquals(3, AskGuide.size)
        assertEquals("That answer is no longer kept.", ASK_GONE_TEXT)
    }
}
