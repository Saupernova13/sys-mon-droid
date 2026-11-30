package com.raavivi.sysmon.core.data.chatindex

import com.raavivi.sysmon.core.data.whatsapp.emptyResult
import com.raavivi.sysmon.core.model.CiCardEdit
import com.raavivi.sysmon.core.model.CiCardFull
import com.raavivi.sysmon.core.model.CiCardsPage
import com.raavivi.sysmon.core.model.CiEditOptions
import com.raavivi.sysmon.core.model.CiFamiliesPage
import com.raavivi.sysmon.core.model.CiMessage
import com.raavivi.sysmon.core.model.CiMessagesPage
import com.raavivi.sysmon.core.model.CiMessagesWire
import com.raavivi.sysmon.core.model.CiNodeDetail
import com.raavivi.sysmon.core.model.CiNodesPage
import com.raavivi.sysmon.core.model.CiOverview
import com.raavivi.sysmon.core.model.CiStorage
import com.raavivi.sysmon.core.model.LexEntry
import com.raavivi.sysmon.core.model.LexEntryPutReq
import com.raavivi.sysmon.core.model.LexEntryReq
import com.raavivi.sysmon.core.model.LexRejected
import com.raavivi.sysmon.core.model.LexTermReq
import com.raavivi.sysmon.core.model.Lexicon
import com.raavivi.sysmon.core.model.SmartTag
import com.raavivi.sysmon.core.model.SmartTagLabelReq
import com.raavivi.sysmon.core.model.SmartTagPutReq
import com.raavivi.sysmon.core.model.SmartTagReq
import com.raavivi.sysmon.core.model.StCandidates
import com.raavivi.sysmon.core.model.StPage
import com.raavivi.sysmon.core.model.Storyline
import com.raavivi.sysmon.core.model.StorylineBuild
import com.raavivi.sysmon.core.model.StorylineEpisodes
import com.raavivi.sysmon.core.model.StorylineList
import com.raavivi.sysmon.core.model.StorylineRebuildReq
import com.raavivi.sysmon.core.model.StorylineRenameReq
import com.raavivi.sysmon.core.model.toWaMessage
import com.raavivi.sysmon.core.net.ApiProvider
import com.raavivi.sysmon.core.net.ApiResult
import com.raavivi.sysmon.core.net.safeCall
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** [ChatIndexRepository] over the sys-mon REST API. */
class HttpChatIndexRepository(private val api: ApiProvider) : ChatIndexRepository {

    override suspend fun overview(): ApiResult<CiOverview> = safeCall { api.api.ciOverview() }

    override suspend fun families(offset: Int, limit: Int): ApiResult<CiFamiliesPage> =
        safeCall { api.api.ciFamilies(offset, limit) }

    override suspend fun sessions(family: Long, offset: Int, limit: Int): ApiResult<CiNodesPage> =
        safeCall { api.api.ciNodes(family = family, parent = null, offset = offset, limit = limit) }

    override suspend fun children(parent: Long, offset: Int, limit: Int): ApiResult<CiNodesPage> =
        safeCall { api.api.ciNodes(family = null, parent = parent, offset = offset, limit = limit) }

    override suspend fun node(id: Long): ApiResult<CiNodeDetail> = safeCall { api.api.ciNode(id) }

    override suspend fun nodeMessages(id: Long, offset: Int, limit: Int): ApiResult<CiMessagesPage> =
        when (val r = safeCall { api.api.ciNodeMessages(id, offset, limit) }) {
            is ApiResult.Ok -> ApiResult.Ok(messagesPageOf(r.value))
            is ApiResult.Err -> r
        }

    override suspend fun cards(family: Long, offset: Int, limit: Int): ApiResult<CiCardsPage> =
        safeCall { api.api.ciCards(family, offset, limit) }

    override suspend fun card(id: Long): ApiResult<CiCardFull> = safeCall { api.api.ciCard(id) }

    override suspend fun storage(): ApiResult<CiStorage> = safeCall { api.api.ciStorage() }

    override suspend fun deleteCard(id: Long): ApiResult<Unit> =
        when (val r = safeCall { api.api.waCardDelete(id) }) {
            is ApiResult.Ok -> emptyResult(r.value)
            is ApiResult.Err -> r
        }

    override suspend fun editOptions(): ApiResult<CiEditOptions> = safeCall { api.api.waCardEditOptions() }

    override suspend fun editCard(id: Long, edit: CiCardEdit): ApiResult<CiCardFull> =
        safeCall { api.api.waCardEdit(id, edit) }

    override suspend fun lexicon(): ApiResult<Lexicon> = safeCall { api.api.lexicon() }

    override suspend fun addEntry(terms: List<String>, meaning: String): ApiResult<LexEntry> =
        safeCall { api.api.lexiconAdd(LexEntryReq(terms, meaning)) }

    override suspend fun saveEntry(id: Long, version: Long, terms: List<String>, meaning: String): ApiResult<LexEntry> =
        safeCall { api.api.lexiconSave(id, LexEntryPutReq(terms, meaning, version)) }

    override suspend fun deleteEntry(id: Long, version: Long): ApiResult<Unit> =
        when (val r = safeCall { api.api.lexiconDelete(id, version) }) {
            is ApiResult.Ok -> emptyResult(r.value)
            is ApiResult.Err -> r
        }

    override suspend fun reject(term: String): ApiResult<LexRejected> =
        safeCall { api.api.lexiconReject(LexTermReq(term)) }

    override suspend fun unreject(term: String): ApiResult<Unit> =
        when (val r = safeCall { api.api.lexiconUnreject(LexTermReq(term)) }) {
            is ApiResult.Ok -> emptyResult(r.value)
            is ApiResult.Err -> r
        }

    override suspend fun smartTags(): ApiResult<List<SmartTag>> =
        when (val r = safeCall { api.api.smartTags() }) {
            is ApiResult.Ok -> ApiResult.Ok(r.value.tags)
            is ApiResult.Err -> r
        }

    override suspend fun addSmartTag(name: String, query: String): ApiResult<SmartTag> =
        safeCall { api.api.smartTagAdd(SmartTagReq(name, query)) }

    override suspend fun saveSmartTag(id: Long, version: Long, name: String, query: String): ApiResult<SmartTag> =
        safeCall { api.api.smartTagSave(id, SmartTagPutReq(version, name, query)) }

    override suspend fun deleteSmartTag(id: Long): ApiResult<Unit> =
        when (val r = safeCall { api.api.smartTagDelete(id) }) {
            is ApiResult.Ok -> emptyResult(r.value)
            is ApiResult.Err -> r
        }

    override suspend fun labelSmartTag(id: Long, node: Long, label: Int): ApiResult<SmartTag> =
        safeCall { api.api.smartTagLabel(id, SmartTagLabelReq(node, label)) }

    override suspend fun smartTagMembers(id: Long, offset: Int, limit: Int): ApiResult<StPage> =
        safeCall { api.api.smartTagMembers(id, limit, offset) }

    override suspend fun smartTagMaybe(id: Long, offset: Int, limit: Int): ApiResult<StPage> =
        safeCall { api.api.smartTagMaybe(id, limit, offset) }

    override suspend fun smartTagCandidates(id: Long, limit: Int): ApiResult<StCandidates> =
        safeCall { api.api.smartTagCandidates(id, limit) }

    override suspend fun storylines(): ApiResult<StorylineList> = safeCall { api.api.storylines() }

    override suspend fun storylineEpisodes(id: Long, offset: Int, limit: Int): ApiResult<StorylineEpisodes> =
        safeCall { api.api.storylineEpisodes(id, limit, offset) }

    override suspend fun renameStoryline(id: Long, version: Long, name: String): ApiResult<Storyline> =
        safeCall { api.api.storylineRename(id, StorylineRenameReq(version, name)) }

    override suspend fun resetStorylineName(id: Long, version: Long): ApiResult<Storyline> =
        safeCall { api.api.storylineResetName(id, version) }

    override suspend fun rebuildStorylines(full: Boolean): ApiResult<StorylineBuild> =
        when (val r = safeCall { api.api.storylineRebuild(StorylineRebuildReq(full)) }) {
            is ApiResult.Ok -> ApiResult.Ok(r.value.build)
            is ApiResult.Err -> r
        }
}

/** The wire page as app messages: each wacli row through [toWaMessage], keeping its `rowid` (0 when absent). */
internal fun messagesPageOf(w: CiMessagesWire): CiMessagesPage = CiMessagesPage(
    nodeId = w.nodeId,
    messages = w.messages.map { row ->
        CiMessage(rowid = row["rowid"]?.jsonPrimitive?.longOrNull ?: 0L, message = row.toWaMessage())
    },
    nextOffset = w.nextOffset,
)
