package com.raavivi.sysmon

import com.raavivi.sysmon.core.model.SmartTag
import com.raavivi.sysmon.core.model.StResult
import com.raavivi.sysmon.core.model.WaConvCard
import com.raavivi.sysmon.core.net.ApiResult
import com.raavivi.sysmon.ui.chatindex.CHAT_SEARCH_OFF_TEXT
import com.raavivi.sysmon.ui.chatindex.ST_DUPLICATE_TEXT
import com.raavivi.sysmon.ui.chatindex.ST_GONE_TEXT
import com.raavivi.sysmon.ui.chatindex.ST_STALE_TEXT
import com.raavivi.sysmon.ui.chatindex.TagField
import com.raavivi.sysmon.ui.chatindex.TagView
import com.raavivi.sysmon.ui.chatindex.becameTrained
import com.raavivi.sysmon.ui.chatindex.countLine
import com.raavivi.sysmon.ui.chatindex.defaultView
import com.raavivi.sysmon.ui.chatindex.lostNote
import com.raavivi.sysmon.ui.chatindex.nextLabel
import com.raavivi.sysmon.ui.chatindex.probabilityText
import com.raavivi.sysmon.ui.chatindex.queryLine
import com.raavivi.sysmon.ui.chatindex.readyText
import com.raavivi.sysmon.ui.chatindex.resultChat
import com.raavivi.sysmon.ui.chatindex.resultRequest
import com.raavivi.sysmon.ui.chatindex.resultTitle
import com.raavivi.sysmon.ui.chatindex.tagFailure
import com.raavivi.sysmon.ui.chatindex.tagNameProblem
import com.raavivi.sysmon.ui.chatindex.tagProblems
import com.raavivi.sysmon.ui.chatindex.tagQueryProblem
import com.raavivi.sysmon.ui.chatindex.viewEnabled
import com.raavivi.sysmon.ui.chatindex.viewLabel
import com.raavivi.sysmon.ui.chatindex.viewSpoken
import com.raavivi.sysmon.ui.chatindex.yesNeeded
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The smart tags tab's decisions with no UI. Made-up names and words only. */
class SmartTagsLogicTest {

    private fun tag(
        positives: Int = 0,
        negatives: Int = 0,
        members: Int = 0,
        maybe: Int = 0,
        lost: Int = 0,
        trained: Boolean = false,
        query: String = "",
    ) = SmartTag(id = 1, name = "Pets", query = query, positives = positives, negatives = negatives, members = members, maybe = maybe, lost = lost, trained = trained)

    // -- validation ------------------------------------------------------------------------------------

    @Test
    fun `a name is 1 to 40 characters after trimming`() {
        assertEquals("", tagNameProblem("a"))
        assertEquals("", tagNameProblem("a".repeat(40)))
        assertEquals("A name is at most 40 characters.", tagNameProblem("a".repeat(41)))
        assertEquals("Give the tag a name.", tagNameProblem(""))
        assertEquals("Give the tag a name.", tagNameProblem("   "))
        assertEquals("", tagNameProblem("  " + "a".repeat(40) + "  "))
    }

    @Test
    fun `a name may not hold a control character`() {
        assertEquals("A name cannot contain control characters.", tagNameProblem("a\u0007b"))
        assertEquals("A name cannot contain control characters.", tagNameProblem("a\nb"))
        assertEquals("A name cannot contain control characters.", tagNameProblem("a\tb"))
        assertEquals("", tagNameProblem("a b"))
    }

    @Test
    fun `a name counts characters, not code units`() {
        assertEquals("", tagNameProblem("🐱".repeat(40)))
        assertEquals("A name is at most 40 characters.", tagNameProblem("🐱".repeat(41)))
    }

    @Test
    fun `search words are optional and up to 500 characters`() {
        assertEquals("", tagQueryProblem(""))
        assertEquals("", tagQueryProblem("x".repeat(500)))
        assertEquals("Search words are at most 500 characters.", tagQueryProblem("x".repeat(501)))
        assertEquals("", tagQueryProblem(" " + "x".repeat(500) + " "))
    }

    @Test
    fun `problems are reported per field`() {
        val p = tagProblems("", "x".repeat(501))
        assertTrue(p.any)
        assertEquals("Give the tag a name.", p.name)
        assertEquals("Search words are at most 500 characters.", p.query)
        assertFalse(tagProblems("Pets", "cats").any)
    }

    // -- readouts --------------------------------------------------------------------------------------

    @Test
    fun `a trained tag reads its conversations, yes and no`() {
        assertEquals("13 conversations · 5 yes · 2 no", countLine(tag(trained = true, members = 13, positives = 5, negatives = 2)))
        assertEquals("1 conversation · 2 yes · 0 no", countLine(tag(trained = true, members = 1, positives = 2)))
    }

    @Test
    fun `an untrained tag says how many yes it needs`() {
        assertEquals("Needs 2 yes to start", countLine(tag()))
        assertEquals("Needs 1 yes to start", countLine(tag(positives = 1)))
        assertEquals("Needs 2 yes to start · 2 no", countLine(tag(negatives = 2)))
        assertEquals("Needs 1 yes to start · 1 no", countLine(tag(positives = 1, negatives = 1)))
    }

    @Test
    fun `the yes still needed never drops below one`() {
        assertEquals(2, yesNeeded(0))
        assertEquals(1, yesNeeded(1))
        assertEquals(1, yesNeeded(2))
        assertEquals(1, yesNeeded(9))
    }

    @Test
    fun `the lost note pluralises and is empty for none`() {
        assertEquals("", lostNote(0))
        assertEquals("1 label lost", lostNote(1))
        assertEquals("3 labels lost", lostNote(3))
    }

    @Test
    fun `the search words line says when there are none`() {
        assertEquals("No search words", queryLine(tag()))
        assertEquals("No search words", queryLine(tag(query = "   ")))
        assertEquals("cats dogs", queryLine(tag(query = " cats dogs ")))
    }

    @Test
    fun `the probability is a rounded percentage, none when null`() {
        assertNull(probabilityText(null))
        assertEquals("72%", probabilityText(0.72))
        assertEquals("72%", probabilityText(0.7249))
        assertEquals("73%", probabilityText(0.726))
        assertEquals("0%", probabilityText(0.0))
        assertEquals("100%", probabilityText(1.0))
        assertEquals("100%", probabilityText(1.2))
    }

    // -- the toggle ------------------------------------------------------------------------------------

    @Test
    fun `pressing an answer sets it and pressing it again takes it back`() {
        assertEquals(1, nextLabel(null, 1))
        assertEquals(1, nextLabel(0, 1))
        assertEquals(0, nextLabel(1, 1))
        assertEquals(-1, nextLabel(null, -1))
        assertEquals(0, nextLabel(-1, -1))
    }

    @Test
    fun `pressing the other answer switches to it`() {
        assertEquals(-1, nextLabel(1, -1))
        assertEquals(1, nextLabel(-1, 1))
    }

    @Test
    fun `a tag becomes trained only on the change`() {
        assertTrue(becameTrained(tag(), tag(trained = true)))
        assertFalse(becameTrained(tag(trained = true), tag(trained = true)))
        assertFalse(becameTrained(tag(), tag()))
        assertFalse(becameTrained(tag(trained = true), tag()))
    }

    @Test
    fun `the ready line names the tag and what it found`() {
        assertEquals("Pets is ready: it found 13 conversations", readyText("Pets", 13))
        assertEquals("Pets is ready: it found 1 conversation", readyText("Pets", 1))
    }

    // -- the lists -------------------------------------------------------------------------------------

    @Test
    fun `segment texts carry counts and a spoken form drops the short name`() {
        val t = tag(trained = true, members = 13, maybe = 4)
        assertEquals("Label these", viewLabel(TagView.LABEL, t))
        assertEquals("In tag 13", viewLabel(TagView.MEMBERS, t))
        assertEquals("Unsure 4", viewLabel(TagView.MAYBE, t))
        assertEquals("Label these", viewSpoken(TagView.LABEL, t))
        assertEquals("In this tag, 13", viewSpoken(TagView.MEMBERS, t))
        assertEquals("Might belong, 4", viewSpoken(TagView.MAYBE, t))
    }

    @Test
    fun `an untrained tag starts on label these and has no unsure list`() {
        assertEquals(TagView.LABEL, defaultView(tag()))
        assertEquals(TagView.MEMBERS, defaultView(tag(trained = true)))
        assertFalse(viewEnabled(TagView.MAYBE, tag()))
        assertTrue(viewEnabled(TagView.MAYBE, tag(trained = true)))
        assertTrue(viewEnabled(TagView.LABEL, tag()))
        assertTrue(viewEnabled(TagView.MEMBERS, tag()))
    }

    // -- result rows -----------------------------------------------------------------------------------

    @Test
    fun `a result opens its chat at the start, none without a chat or time`() {
        val r = StResult(nodeId = 5, chat = "27820000001@s.whatsapp.net", chatName = "Chat One", startTs = 1_700_000_000)
        val req = resultRequest(r)!!
        assertEquals("27820000001@s.whatsapp.net", req.jid)
        assertEquals(1_700_000_000L, req.ts)
        assertNull(req.msgId)
        assertEquals("Chat One", req.name)
        assertNull(resultRequest(r.copy(chat = "")))
        assertNull(resultRequest(r.copy(startTs = 0)))
    }

    @Test
    fun `a result reads its card title and chat name with fallbacks`() {
        val r = StResult(nodeId = 5, chat = "27820000001@s.whatsapp.net", chatName = " Chat One ", card = WaConvCard(title = " Beach trip "))
        assertEquals("Beach trip", resultTitle(r))
        assertEquals("Chat One", resultChat(r))
        assertEquals("Untitled conversation", resultTitle(r.copy(card = null)))
        assertEquals("27820000001", resultChat(r.copy(chatName = "")))
    }

    // -- errors ----------------------------------------------------------------------------------------

    @Test
    fun `a duplicate marks the name field`() {
        val f = tagFailure(ApiResult.Err("a tag has that name", 409, "duplicate"))
        assertEquals(TagField.NAME, f.field)
        assertEquals(ST_DUPLICATE_TEXT, f.text)
        assertFalse(f.reload)
    }

    @Test
    fun `stale asks for a reload with the changed-elsewhere text`() {
        val f = tagFailure(ApiResult.Err("changed", 409, "stale"))
        assertTrue(f.reload)
        assertEquals(ST_STALE_TEXT, f.text)
        assertEquals("Changed elsewhere — reloaded", f.text)
    }

    @Test
    fun `a 404 is a deleted tag, but not chat search being off`() {
        val gone = tagFailure(ApiResult.Err("no such tag", 404))
        assertTrue(gone.gone)
        assertEquals("That tag was deleted.", gone.text)
        assertEquals(ST_GONE_TEXT, gone.text)
        val off = tagFailure(OFF_ERR)
        assertFalse(off.gone)
        assertEquals(CHAT_SEARCH_OFF_TEXT, off.text)
    }

    @Test
    fun `a 400 shows its reason under the field it names, else the form`() {
        val name = tagFailure(ApiResult.Err("name is too long", 400))
        assertEquals(TagField.NAME, name.field)
        assertEquals("Name is too long", name.text)
        assertEquals(TagField.QUERY, tagFailure(ApiResult.Err("query is too long", 400)).field)
        assertEquals(TagField.QUERY, tagFailure(ApiResult.Err("the tag has no search words", 400)).field)
        assertEquals(TagField.FORM, tagFailure(ApiResult.Err("a session cannot be labelled", 400)).field)
    }

    @Test
    fun `any other failure shows its words on the form`() {
        val f = tagFailure(ApiResult.Err("Network error: down"))
        assertEquals(TagField.FORM, f.field)
        assertEquals("Network error: down", f.text)
        assertEquals("Something went wrong.", tagFailure(ApiResult.Err("")).text)
    }
}
