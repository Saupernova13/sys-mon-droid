package com.raavivi.sysmon.core.data.chatindex

import com.raavivi.sysmon.core.model.CiCardEdit
import com.raavivi.sysmon.core.model.CiCardFull
import com.raavivi.sysmon.core.model.CiCardsPage
import com.raavivi.sysmon.core.model.CiEditOptions
import com.raavivi.sysmon.core.model.CiFamiliesPage
import com.raavivi.sysmon.core.model.CiMessagesPage
import com.raavivi.sysmon.core.model.CiNodeDetail
import com.raavivi.sysmon.core.model.CiNodesPage
import com.raavivi.sysmon.core.model.CiOverview
import com.raavivi.sysmon.core.model.CiStorage
import com.raavivi.sysmon.core.model.LexEntry
import com.raavivi.sysmon.core.model.LexRejected
import com.raavivi.sysmon.core.model.Lexicon
import com.raavivi.sysmon.core.model.SmartTag
import com.raavivi.sysmon.core.model.StCandidates
import com.raavivi.sysmon.core.model.StPage
import com.raavivi.sysmon.core.model.Storyline
import com.raavivi.sysmon.core.model.StorylineBuild
import com.raavivi.sysmon.core.model.StorylineEpisodes
import com.raavivi.sysmon.core.model.StorylineList
import com.raavivi.sysmon.core.net.ApiResult

/**
 * The chat index explorer and the private-words glossary (admin). Every failure is an [ApiResult.Err] carrying
 * the status and the envelope's `code`; [chatIndexErrorOf] turns it into a typed reason. Everything read here is
 * private chat content: callers never log it.
 */
interface ChatIndexRepository {
    suspend fun overview(): ApiResult<CiOverview>

    /** One page of chats, most messages first; a page's `nextOffset` is the next [offset], null on the last. */
    suspend fun families(offset: Int, limit: Int = FAMILIES_PAGE): ApiResult<CiFamiliesPage>

    /** The sessions of chat [family]. */
    suspend fun sessions(family: Long, offset: Int, limit: Int = NODES_PAGE): ApiResult<CiNodesPage>

    /** The children of node [parent] (topics of a session, sub-topics of a topic). */
    suspend fun children(parent: Long, offset: Int, limit: Int = NODES_PAGE): ApiResult<CiNodesPage>

    suspend fun node(id: Long): ApiResult<CiNodeDetail>

    /** A node's messages, oldest first; deleted ones are left out. 503: the message store cannot be read. */
    suspend fun nodeMessages(id: Long, offset: Int, limit: Int = MESSAGES_PAGE): ApiResult<CiMessagesPage>

    suspend fun cards(family: Long, offset: Int, limit: Int = CARDS_PAGE): ApiResult<CiCardsPage>
    suspend fun card(id: Long): ApiResult<CiCardFull>
    suspend fun storage(): ApiResult<CiStorage>

    /** Delete a card the owner asked for. 409 `not_manual`: a topic card cannot be deleted; 404: already gone. */
    suspend fun deleteCard(id: Long): ApiResult<Unit>

    /** What a card edit may name; 404 when chat search is off. */
    suspend fun editOptions(): ApiResult<CiEditOptions>

    /** Replace a card with [edit]; 200 answers the saved card. 409 `stale` (changed since read) or `not_done` (failed card). */
    suspend fun editCard(id: Long, edit: CiCardEdit): ApiResult<CiCardFull>

    suspend fun lexicon(): ApiResult<Lexicon>
    suspend fun addEntry(terms: List<String>, meaning: String): ApiResult<LexEntry>

    /** Replace an entry; [version] is the one the client read (409 `stale` when it moved on). */
    suspend fun saveEntry(id: Long, version: Long, terms: List<String>, meaning: String): ApiResult<LexEntry>
    suspend fun deleteEntry(id: Long, version: Long): ApiResult<Unit>
    suspend fun reject(term: String): ApiResult<LexRejected>
    suspend fun unreject(term: String): ApiResult<Unit>

    // -- smart tags ---------------------------------------------------------------------------------

    suspend fun smartTags(): ApiResult<List<SmartTag>>

    /** 400 with the reason; 409 `duplicate` when a tag has that name (any case). */
    suspend fun addSmartTag(name: String, query: String): ApiResult<SmartTag>

    /** Rename or re-word a tag; [version] is the one the client read (409 `stale`; 409 `duplicate`; 404 gone). */
    suspend fun saveSmartTag(id: Long, version: Long, name: String, query: String): ApiResult<SmartTag>
    suspend fun deleteSmartTag(id: Long): ApiResult<Unit>

    /** Answer for conversation [node]: [label] 1 yes, -1 no, 0 take it back. The reply is the tag with new counts. */
    suspend fun labelSmartTag(id: Long, node: Long, label: Int): ApiResult<SmartTag>
    suspend fun smartTagMembers(id: Long, offset: Int, limit: Int = TAG_PAGE): ApiResult<StPage>
    suspend fun smartTagMaybe(id: Long, offset: Int, limit: Int = TAG_PAGE): ApiResult<StPage>

    /** Conversations to label; 400 when the tag has no search words. */
    suspend fun smartTagCandidates(id: Long, limit: Int = TAG_PAGE): ApiResult<StCandidates>

    // -- storylines ---------------------------------------------------------------------------------

    /** The storylines (newest last episode first) and the state of the build behind them. */
    suspend fun storylines(): ApiResult<StorylineList>

    /** One page of a storyline's conversations in time order; 404 when the storyline is gone. */
    suspend fun storylineEpisodes(id: Long, offset: Int, limit: Int = TAG_PAGE): ApiResult<StorylineEpisodes>

    /** Rename; [version] is the one the client read (400 with the reason; 409 `stale`; 404 gone). */
    suspend fun renameStoryline(id: Long, version: Long, name: String): ApiResult<Storyline>

    /** Back to the automatic name; [version] as for [renameStoryline]. */
    suspend fun resetStorylineName(id: Long, version: Long): ApiResult<Storyline>

    /** Ask for a build now ([full]: group everything again); the answer is the build's state. */
    suspend fun rebuildStorylines(full: Boolean): ApiResult<StorylineBuild>

    companion object {
        const val TAG_PAGE = 20
        const val FAMILIES_PAGE = 50
        const val NODES_PAGE = 100
        const val MESSAGES_PAGE = 50
        const val CARDS_PAGE = 50
    }
}
