package com.raavivi.sysmon

import com.raavivi.sysmon.core.data.whatsapp.AskError
import com.raavivi.sysmon.core.data.whatsapp.AskReply
import com.raavivi.sysmon.core.model.WaAskAnswer
import com.raavivi.sysmon.core.model.WaAskJob
import com.raavivi.sysmon.core.model.WaAskStatus
import com.raavivi.sysmon.core.model.WaAskStep
import com.raavivi.sysmon.ui.whatsapp.ASK_GONE_TEXT
import com.raavivi.sysmon.ui.whatsapp.ASK_MAX_MISSES
import com.raavivi.sysmon.ui.whatsapp.ASK_POLL_MS
import com.raavivi.sysmon.ui.whatsapp.AskState
import kotlinx.coroutines.CompletableDeferred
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

/** Ask's state: one job, its polling and what ends or resumes it, over the scriptable fake repository. Made-up data only. */
@OptIn(ExperimentalCoroutinesApi::class)
class AskStateTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val repo = FakeWhatsAppRepository()
    private val changes = mutableListOf<Boolean>()
    private lateinit var ask: AskState

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repo.askStatusResult = AskReply.Ok(WaAskStatus(available = true))
        ask = AskState(repo, CoroutineScope(dispatcher), onChange = { changes += it })
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun advance(ms: Long) {
        dispatcher.scheduler.advanceTimeBy(ms)
        dispatcher.scheduler.runCurrent()
    }

    private fun job(
        id: Long, state: String, steps: Int = 0, question: String = "what we decided", cancel: Boolean = false,
        answer: WaAskAnswer? = null, error: String? = null,
    ) = WaAskJob(
        id = id, state = state, question = question, cancelRequested = cancel,
        steps = List(steps) { WaAskStep("search", "step $it") }, answer = answer, error = error,
    )

    private val done = job(1, "done", steps = 2, answer = WaAskAnswer("You decided on the lake [E1].", true, "answered", emptyList()))

    /** Ask is the mode and the Search view is on screen. */
    private fun open() {
        ask.viewShown()
        ask.setActive(true)
    }

    // -- availability ----------------------------------------------------------------------------

    @Test
    fun `Ask is offered once the status says there is a model, and withdrawn when it says no`() {
        assertFalse(ask.available)
        ask.viewShown()
        assertTrue(ask.available)
        assertEquals(listOf(false), changes)
        repo.askStatusResult = AskReply.Ok(WaAskStatus(available = false))
        ask.viewShown()
        assertFalse(ask.available)
        assertEquals(listOf(false, false), changes)
    }

    @Test
    fun `chat search being off withdraws Ask and a failed read changes nothing`() {
        ask.viewShown()
        repo.askStatusResult = AskReply.Err(AskError.Failed("Network error"))
        ask.viewShown()
        assertTrue(ask.available)
        repo.askStatusResult = AskReply.Err(AskError.Off)
        ask.viewShown()
        assertFalse(ask.available)
    }

    // -- one question ----------------------------------------------------------------------------

    @Test
    fun `a question shows a starting job at once, then follows the server's steps to the answer`() {
        open()
        val gate = CompletableDeferred<Unit>()
        repo.askStartGate = gate
        repo.askStartResult = AskReply.Ok(job(1, "starting"))
        ask.submit("  what we decided  ")
        // Before the server has answered: the question, trimmed, and no id yet.
        assertEquals("starting", ask.job!!.state)
        assertNull(ask.job!!.id)
        assertEquals("what we decided", ask.job!!.question)
        assertEquals(listOf("what we decided"), repo.askQuestions)
        gate.complete(Unit)
        assertEquals(1L, ask.job!!.id)

        val replies = ArrayDeque(listOf(job(1, "running", steps = 1), job(1, "running", steps = 2), done))
        repo.askJobResponder = { AskReply.Ok(replies.removeFirst()) }
        advance(ASK_POLL_MS)
        assertEquals(1, ask.job!!.steps.size)
        advance(ASK_POLL_MS)
        assertEquals(2, ask.job!!.steps.size)
        advance(ASK_POLL_MS)
        assertEquals("done", ask.job!!.state)
        assertEquals("You decided on the lake [E1].", ask.job!!.answer!!.text)
        // Finished: nothing keeps asking.
        advance(10 * ASK_POLL_MS)
        assertEquals(listOf(1L, 1L, 1L), repo.askJobReads)
    }

    @Test
    fun `a blank question or one asked outside Ask sends nothing`() {
        ask.viewShown()
        ask.submit("hello")
        assertTrue(repo.askQuestions.isEmpty())
        ask.setActive(true)
        ask.submit("   ")
        assertTrue(repo.askQuestions.isEmpty())
        assertNull(ask.job)
    }

    @Test
    fun `another question running is followed instead`() {
        open()
        repo.askStartResult = AskReply.Err(AskError.Busy(job(9, "running", steps = 1, question = "someone else's question")))
        ask.submit("mine")
        assertEquals(9L, ask.job!!.id)
        assertEquals("someone else's question", ask.job!!.question)
        advance(ASK_POLL_MS)
        assertEquals(listOf(9L), repo.askJobReads)
    }

    @Test
    fun `no model withdraws Ask and says so`() {
        open()
        repo.askStartResult = AskReply.Err(AskError.NoModel)
        ask.submit("hello")
        assertFalse(ask.available)
        assertNull(ask.job)
        assertEquals(listOf(false, true), changes)
    }

    @Test
    fun `a refused question puts the server's reason in the notice and shows no job`() {
        open()
        repo.askStartResult = AskReply.Err(AskError.Refused("the question is too long"))
        ask.submit("hello")
        assertNull(ask.job)
        assertEquals("the question is too long", ask.notice)
        // The next question clears it.
        repo.askStartResult = AskReply.Ok(job(2, "starting"))
        ask.submit("again")
        assertEquals("", ask.notice)
    }

    @Test
    fun `a request that fails is a failed job to try again, and trying again asks the same question`() {
        open()
        repo.askStartResult = AskReply.Err(AskError.Failed("Network error"))
        ask.submit("hello")
        assertEquals("failed", ask.job!!.state)
        assertEquals("request", ask.job!!.error)
        assertEquals("hello", ask.job!!.question)
        repo.askStartResult = AskReply.Ok(job(3, "starting", question = "hello"))
        ask.submit(ask.job!!.question)
        assertEquals(listOf("hello", "hello"), repo.askQuestions)
        assertEquals(3L, ask.job!!.id)
    }

    @Test
    fun `a reply that a mode change made stale is dropped`() {
        open()
        val gate = CompletableDeferred<Unit>()
        repo.askStartGate = gate
        repo.askStartResult = AskReply.Ok(job(1, "running"))
        ask.submit("hello")
        ask.setActive(false)
        gate.complete(Unit)
        assertNull(ask.job!!.id)
        advance(5 * ASK_POLL_MS)
        assertTrue(repo.askJobReads.isEmpty())
    }

    @Test
    fun `every question starts a new run`() {
        open()
        val before = ask.runSeq
        repo.askStartResult = AskReply.Ok(job(1, "running"))
        ask.submit("one")
        ask.submit("two")
        assertEquals(before + 2, ask.runSeq)
    }

    // -- stopping --------------------------------------------------------------------------------

    @Test
    fun `stop sends the cancel, shows it at once and ends cancelled with nothing left to poll`() {
        open()
        repo.askStartResult = AskReply.Ok(job(1, "running"))
        ask.submit("hello")
        val gate = CompletableDeferred<Unit>()
        repo.askCancelGate = gate
        repo.askCancelResult = AskReply.Ok(job(1, "cancelled", cancel = true))
        ask.cancel()
        assertTrue(ask.job!!.cancelRequested)
        assertEquals(listOf(1L), repo.askCancels)
        // A second tap while it stops sends nothing more.
        ask.cancel()
        assertEquals(listOf(1L), repo.askCancels)
        gate.complete(Unit)
        assertEquals("cancelled", ask.job!!.state)
        advance(5 * ASK_POLL_MS)
        assertTrue(repo.askJobReads.isEmpty())
    }

    @Test
    fun `stopping a job that is already gone says so`() {
        open()
        repo.askStartResult = AskReply.Ok(job(1, "running"))
        ask.submit("hello")
        repo.askCancelResult = AskReply.Err(AskError.Gone)
        ask.cancel()
        assertNull(ask.job)
        assertEquals(ASK_GONE_TEXT, ask.notice)
    }

    @Test
    fun `a job still starting on the phone cannot be stopped yet`() {
        open()
        repo.askStartGate = CompletableDeferred()
        ask.submit("hello")
        ask.cancel()
        assertTrue(repo.askCancels.isEmpty())
        assertFalse(ask.job!!.cancelRequested)
    }

    @Test
    fun `a poll that crossed the stop does not take it back`() {
        open()
        repo.askStartResult = AskReply.Ok(job(1, "running"))
        ask.submit("hello")
        repo.askCancelGate = CompletableDeferred()
        ask.cancel()
        // The reply to a poll sent before the cancel arrived says it is still going.
        repo.askJobResponder = { AskReply.Ok(job(it, "running", steps = 1)) }
        advance(ASK_POLL_MS)
        assertTrue(ask.job!!.cancelRequested)
        assertEquals(1, ask.job!!.steps.size)
    }

    // -- polling follows the screen --------------------------------------------------------------

    @Test
    fun `polling stops when the view hides and the current job is picked up again when it shows`() {
        open()
        repo.askStartResult = AskReply.Ok(job(4, "running"))
        ask.submit("hello")
        advance(ASK_POLL_MS)
        assertEquals(listOf(4L), repo.askJobReads)

        ask.viewHidden()
        advance(10 * ASK_POLL_MS)
        assertEquals(listOf(4L), repo.askJobReads)

        // The job went on without the phone: it finished while the view was away.
        repo.askStatusResult = AskReply.Ok(WaAskStatus(available = true, job = job(4, "done", steps = 3, answer = done.answer)))
        ask.viewShown()
        assertEquals("done", ask.job!!.state)
        advance(10 * ASK_POLL_MS)
        assertEquals(listOf(4L), repo.askJobReads)
    }

    @Test
    fun `coming back to a job that still runs keeps asking about it`() {
        open()
        ask.viewHidden()
        repo.askStatusResult = AskReply.Ok(WaAskStatus(available = true, job = job(6, "running", steps = 1)))
        ask.viewShown()
        assertEquals(6L, ask.job!!.id)
        advance(ASK_POLL_MS)
        assertEquals(listOf(6L), repo.askJobReads)
    }

    @Test
    fun `leaving Ask stops the polling and returning to it resumes`() {
        open()
        repo.askStartResult = AskReply.Ok(job(5, "running"))
        ask.submit("hello")
        ask.setActive(false)
        advance(10 * ASK_POLL_MS)
        assertTrue(repo.askJobReads.isEmpty())

        repo.askStatusResult = AskReply.Ok(WaAskStatus(available = true, job = job(5, "running", steps = 2)))
        ask.setActive(true)
        assertEquals(2, ask.job!!.steps.size)
        advance(ASK_POLL_MS)
        assertEquals(listOf(5L), repo.askJobReads)
    }

    @Test
    fun `nothing is read for the job while Ask is not the mode`() {
        repo.askStatusResult = AskReply.Ok(WaAskStatus(available = true, job = job(8, "running")))
        ask.viewShown()
        assertNull(ask.job)
        advance(10 * ASK_POLL_MS)
        assertTrue(repo.askJobReads.isEmpty())
    }

    // -- polling failures ------------------------------------------------------------------------

    @Test
    fun `a job that expired is no longer kept`() {
        open()
        repo.askStartResult = AskReply.Ok(job(1, "running"))
        ask.submit("hello")
        repo.askJobResponder = { AskReply.Err(AskError.Gone) }
        advance(ASK_POLL_MS)
        assertNull(ask.job)
        assertEquals(ASK_GONE_TEXT, ask.notice)
        advance(5 * ASK_POLL_MS)
        assertEquals(1, repo.askJobReads.size)
    }

    @Test
    fun `eight polls in a row that fail end in the request-failed view`() {
        open()
        repo.askStartResult = AskReply.Ok(job(1, "running", question = "hello"))
        ask.submit("hello")
        repo.askJobResponder = { AskReply.Err(AskError.Failed("Network error")) }
        repeat(ASK_MAX_MISSES - 1) { advance(ASK_POLL_MS) }
        assertEquals("running", ask.job!!.state)
        advance(ASK_POLL_MS)
        assertEquals("failed", ask.job!!.state)
        assertEquals("request", ask.job!!.error)
        assertEquals("hello", ask.job!!.question)
        advance(5 * ASK_POLL_MS)
        assertEquals(ASK_MAX_MISSES, repo.askJobReads.size)
    }

    @Test
    fun `an answered poll starts the count of failures again`() {
        open()
        repo.askStartResult = AskReply.Ok(job(1, "running"))
        ask.submit("hello")
        var n = 0
        repo.askJobResponder = {
            n++
            if (n == ASK_MAX_MISSES) AskReply.Ok(job(it, "running", steps = 1)) else AskReply.Err(AskError.Failed("Network error"))
        }
        repeat(ASK_MAX_MISSES) { advance(ASK_POLL_MS) }
        assertEquals("running", ask.job!!.state)
        // Seven more failures: still not enough in a row.
        repeat(ASK_MAX_MISSES - 1) { advance(ASK_POLL_MS) }
        assertEquals("running", ask.job!!.state)
    }
}
