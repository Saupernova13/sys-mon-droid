package com.raavivi.sysmon

import com.raavivi.sysmon.core.data.chatindex.ChatIndexRepository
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
import com.raavivi.sysmon.core.model.StResult
import com.raavivi.sysmon.core.model.Storyline
import com.raavivi.sysmon.core.model.StorylineBuild
import com.raavivi.sysmon.core.model.StorylineEpisodes
import com.raavivi.sysmon.core.model.StorylineList
import com.raavivi.sysmon.core.model.WaConvResult
import com.raavivi.sysmon.core.net.ApiResult
import com.raavivi.sysmon.ui.chatindex.foldTerm

/** What a 404 "chat search is off" looks like to a client (the envelope's message, no `code`). */
val OFF_ERR = ApiResult.Err("chat search is off", 404)

data class SavedEntry(val id: Long, val version: Long, val terms: List<String>, val meaning: String)

/**
 * Scriptable in-memory [ChatIndexRepository]. The explore reads answer from the `*Responder` / `*Result`
 * properties; the glossary is a small real store (versions, duplicate words across entries and the rejected
 * list) so 409 handling is exercised the way the server behaves. [failNext] makes the next write fail.
 */
class FakeChatIndexRepository : ChatIndexRepository {
    var overviewResult: ApiResult<CiOverview> = ApiResult.Ok(CiOverview(indexExists = true))
    var familiesResponder: (Int) -> ApiResult<CiFamiliesPage> = { ApiResult.Ok(CiFamiliesPage()) }
    var sessionsResponder: (Long, Int) -> ApiResult<CiNodesPage> = { _, _ -> ApiResult.Ok(CiNodesPage()) }
    var childrenResponder: (Long, Int) -> ApiResult<CiNodesPage> = { _, _ -> ApiResult.Ok(CiNodesPage()) }
    var nodeResult: ApiResult<CiNodeDetail> = ApiResult.Ok(CiNodeDetail())
    var messagesResponder: (Long, Int) -> ApiResult<CiMessagesPage> = { id, _ -> ApiResult.Ok(CiMessagesPage(id, emptyList(), null)) }
    var cardsResponder: (Long, Int) -> ApiResult<CiCardsPage> = { _, _ -> ApiResult.Ok(CiCardsPage()) }
    val cardResults = HashMap<Long, ApiResult<CiCardFull>>()
    var storageResult: ApiResult<CiStorage> = ApiResult.Ok(CiStorage())
    var deleteCardResult: ApiResult<Unit> = ApiResult.Ok(Unit)
    var editOptionsResult: ApiResult<CiEditOptions> = ApiResult.Ok(CiEditOptions())

    /** Answers a save; the default hands back the card held in [cardResults], as the server answers its stored card. */
    var editResponder: (Long, CiCardEdit) -> ApiResult<CiCardFull> = { id, _ -> cardResults[id] ?: ApiResult.Err("no such card", 404) }
    val edits = mutableListOf<Pair<Long, CiCardEdit>>()
    var editOptionsCalls = 0

    val familiesCalls = mutableListOf<Int>()
    val sessionsCalls = mutableListOf<Pair<Long, Int>>()
    val childrenCalls = mutableListOf<Pair<Long, Int>>()
    val messagesCalls = mutableListOf<Pair<Long, Int>>()
    val cardsCalls = mutableListOf<Pair<Long, Int>>()
    val cardCalls = mutableListOf<Long>()
    val deletedCards = mutableListOf<Long>()
    var overviewCalls = 0
    var storageCalls = 0

    // -- the glossary store ---------------------------------------------------------------------

    val entries = mutableListOf<LexEntry>()
    val rejectedTerms = mutableListOf<LexRejected>()
    var suggestions = mutableListOf<com.raavivi.sysmon.core.model.LexSuggestion>()
    var lexiconReadResult: ApiResult.Err? = null
    var failNext: ApiResult.Err? = null
    private var nextId = 1L

    val added = mutableListOf<Pair<List<String>, String>>()
    val saved = mutableListOf<SavedEntry>()
    val deletedEntries = mutableListOf<Pair<Long, Long>>()
    val rejectCalls = mutableListOf<String>()
    val unrejectCalls = mutableListOf<String>()
    var lexiconReads = 0

    /** Put an entry in the store as it would be after another client added it. */
    fun seed(terms: List<String>, meaning: String): LexEntry {
        val e = LexEntry(id = nextId++, version = 1, terms = terms, meaning = meaning)
        entries += e
        return e
    }

    /** Another client edits [id]: the version goes up. */
    fun bump(id: Long) {
        val i = entries.indexOfFirst { it.id == id }
        entries[i] = entries[i].copy(version = entries[i].version + 1)
    }

    private fun taken(terms: List<String>, ignore: Long?): Boolean {
        val held = HashSet<String>()
        entries.filter { it.id != ignore }.forEach { e -> e.terms.forEach { held += foldTerm(it) } }
        rejectedTerms.forEach { held += foldTerm(it.term) }
        return terms.any { foldTerm(it) in held }
    }

    private fun failure(): ApiResult.Err? = failNext.also { failNext = null }

    override suspend fun overview(): ApiResult<CiOverview> {
        overviewCalls++
        return overviewResult
    }

    override suspend fun families(offset: Int, limit: Int): ApiResult<CiFamiliesPage> {
        familiesCalls += offset
        return familiesResponder(offset)
    }

    override suspend fun sessions(family: Long, offset: Int, limit: Int): ApiResult<CiNodesPage> {
        sessionsCalls += family to offset
        return sessionsResponder(family, offset)
    }

    override suspend fun children(parent: Long, offset: Int, limit: Int): ApiResult<CiNodesPage> {
        childrenCalls += parent to offset
        return childrenResponder(parent, offset)
    }

    override suspend fun node(id: Long): ApiResult<CiNodeDetail> = nodeResult

    override suspend fun nodeMessages(id: Long, offset: Int, limit: Int): ApiResult<CiMessagesPage> {
        messagesCalls += id to offset
        return messagesResponder(id, offset)
    }

    override suspend fun cards(family: Long, offset: Int, limit: Int): ApiResult<CiCardsPage> {
        cardsCalls += family to offset
        return cardsResponder(family, offset)
    }

    override suspend fun card(id: Long): ApiResult<CiCardFull> {
        cardCalls += id
        return cardResults[id] ?: ApiResult.Err("no such card", 404)
    }

    override suspend fun storage(): ApiResult<CiStorage> {
        storageCalls++
        return storageResult
    }

    override suspend fun deleteCard(id: Long): ApiResult<Unit> {
        deletedCards += id
        return deleteCardResult
    }

    override suspend fun editOptions(): ApiResult<CiEditOptions> {
        editOptionsCalls++
        return editOptionsResult
    }

    override suspend fun editCard(id: Long, edit: CiCardEdit): ApiResult<CiCardFull> {
        edits += id to edit
        return editResponder(id, edit)
    }

    override suspend fun lexicon(): ApiResult<Lexicon> {
        lexiconReads++
        lexiconReadResult?.let { return it }
        return ApiResult.Ok(Lexicon(entries.toList(), rejectedTerms.toList(), suggestions.toList(), null))
    }

    override suspend fun addEntry(terms: List<String>, meaning: String): ApiResult<LexEntry> {
        added += terms to meaning
        failure()?.let { return it }
        if (taken(terms, null)) return ApiResult.Err("a word is already taken", 409, "duplicate")
        return ApiResult.Ok(seed(terms, meaning))
    }

    override suspend fun saveEntry(id: Long, version: Long, terms: List<String>, meaning: String): ApiResult<LexEntry> {
        saved += SavedEntry(id, version, terms, meaning)
        failure()?.let { return it }
        val i = entries.indexOfFirst { it.id == id }
        if (i < 0) return ApiResult.Err("no such entry", 404)
        if (entries[i].version != version) return ApiResult.Err("the entry changed", 409, "stale")
        if (taken(terms, id)) return ApiResult.Err("a word is already taken", 409, "duplicate")
        entries[i] = entries[i].copy(terms = terms, meaning = meaning, version = version + 1)
        return ApiResult.Ok(entries[i])
    }

    override suspend fun deleteEntry(id: Long, version: Long): ApiResult<Unit> {
        deletedEntries += id to version
        failure()?.let { return it }
        val i = entries.indexOfFirst { it.id == id }
        if (i < 0) return ApiResult.Err("no such entry", 404)
        if (entries[i].version != version) return ApiResult.Err("the entry changed", 409, "stale")
        entries.removeAt(i)
        return ApiResult.Ok(Unit)
    }

    override suspend fun reject(term: String): ApiResult<LexRejected> {
        rejectCalls += term
        failure()?.let { return it }
        if (taken(listOf(term), null) && rejectedTerms.none { foldTerm(it.term) == foldTerm(term) }) {
            return ApiResult.Err("a word is already taken", 409, "duplicate")
        }
        suggestions.removeAll { foldTerm(it.term) == foldTerm(term) }
        val r = LexRejected(term, 1)
        rejectedTerms += r
        return ApiResult.Ok(r)
    }

    override suspend fun unreject(term: String): ApiResult<Unit> {
        unrejectCalls += term
        failure()?.let { return it }
        if (!rejectedTerms.removeAll { foldTerm(it.term) == foldTerm(term) }) return ApiResult.Err("not rejected", 404)
        return ApiResult.Ok(Unit)
    }

    // -- smart tags -----------------------------------------------------------------------------

    val tags = mutableListOf<SmartTag>()

    /** What each tag's three lists hold, scripted per tag; paging slices them the way the server does. */
    val tagMembers = HashMap<Long, List<StResult>>()
    val tagMaybe = HashMap<Long, List<StResult>>()
    val tagCandidates = HashMap<Long, List<StResult>>()
    val tagLabels = HashMap<Long, MutableMap<Long, Int>>()
    var tagsReadResult: ApiResult.Err? = null
    var tagsReads = 0
    val labelCalls = mutableListOf<Triple<Long, Long, Int>>()
    val memberCalls = mutableListOf<Pair<Long, Int>>()
    val maybeCalls = mutableListOf<Pair<Long, Int>>()
    val candidateCalls = mutableListOf<Long>()
    val addedTags = mutableListOf<Pair<String, String>>()
    val savedTags = mutableListOf<Triple<Long, Long, Pair<String, String>>>()
    val deletedTags = mutableListOf<Long>()
    private var nextTagId = 1L

    fun seedTag(name: String, query: String = ""): SmartTag {
        val t = SmartTag(id = nextTagId++, name = name, query = query)
        tags += t
        return t
    }

    /** Another client changes tag [id]: its version goes up. */
    fun bumpTag(id: Long) {
        val i = tags.indexOfFirst { it.id == id }
        tags[i] = tags[i].copy(version = tags[i].version + 1)
    }

    private fun page(all: List<StResult>, offset: Int, limit: Int, trained: Boolean) =
        StPage(total = all.size, results = all.drop(offset).take(limit), trained = trained)

    override suspend fun smartTags(): ApiResult<List<SmartTag>> {
        tagsReads++
        tagsReadResult?.let { return it }
        return ApiResult.Ok(tags.toList())
    }

    override suspend fun addSmartTag(name: String, query: String): ApiResult<SmartTag> {
        addedTags += name to query
        failure()?.let { return it }
        if (tags.any { it.name.equals(name, ignoreCase = true) }) return ApiResult.Err("a tag has that name", 409, "duplicate")
        return ApiResult.Ok(seedTag(name, query))
    }

    override suspend fun saveSmartTag(id: Long, version: Long, name: String, query: String): ApiResult<SmartTag> {
        savedTags += Triple(id, version, name to query)
        failure()?.let { return it }
        val i = tags.indexOfFirst { it.id == id }
        if (i < 0) return ApiResult.Err("no such tag", 404)
        if (tags[i].version != version) return ApiResult.Err("the tag changed", 409, "stale")
        if (tags.any { it.id != id && it.name.equals(name, ignoreCase = true) }) return ApiResult.Err("a tag has that name", 409, "duplicate")
        tags[i] = tags[i].copy(name = name, query = query, version = version + 1)
        return ApiResult.Ok(tags[i])
    }

    override suspend fun deleteSmartTag(id: Long): ApiResult<Unit> {
        deletedTags += id
        failure()?.let { return it }
        if (!tags.removeAll { it.id == id }) return ApiResult.Err("no such tag", 404)
        return ApiResult.Ok(Unit)
    }

    override suspend fun labelSmartTag(id: Long, node: Long, label: Int): ApiResult<SmartTag> {
        labelCalls += Triple(id, node, label)
        failure()?.let { return it }
        val i = tags.indexOfFirst { it.id == id }
        if (i < 0) return ApiResult.Err("no such tag", 404)
        val labels = tagLabels.getOrPut(id) { mutableMapOf() }
        if (label == 0) labels.remove(node) else labels[node] = label
        val pos = labels.values.count { it == 1 }
        val trained = pos >= 2
        tags[i] = tags[i].copy(
            positives = pos,
            negatives = labels.values.count { it == -1 },
            trained = trained,
            members = if (trained) tagMembers[id].orEmpty().size else 0,
            maybe = if (trained) tagMaybe[id].orEmpty().size else 0,
            version = tags[i].version + 1,
        )
        return ApiResult.Ok(tags[i])
    }

    /** A listed row as it reads now: the label the owner gave it. */
    private fun labelled(id: Long, rows: List<StResult>) =
        rows.map { it.copy(label = tagLabels[id]?.get(it.nodeId)) }

    override suspend fun smartTagMembers(id: Long, offset: Int, limit: Int): ApiResult<StPage> {
        memberCalls += id to offset
        if (tags.none { it.id == id }) return ApiResult.Err("no such tag", 404)
        return ApiResult.Ok(page(labelled(id, tagMembers[id].orEmpty()), offset, limit, tags.first { it.id == id }.trained))
    }

    override suspend fun smartTagMaybe(id: Long, offset: Int, limit: Int): ApiResult<StPage> {
        maybeCalls += id to offset
        if (tags.none { it.id == id }) return ApiResult.Err("no such tag", 404)
        return ApiResult.Ok(page(tagMaybe[id].orEmpty(), offset, limit, tags.first { it.id == id }.trained))
    }

    override suspend fun smartTagCandidates(id: Long, limit: Int): ApiResult<StCandidates> {
        candidateCalls += id
        val t = tags.firstOrNull { it.id == id } ?: return ApiResult.Err("no such tag", 404)
        if (t.query.isBlank()) return ApiResult.Err("the tag has no search words", 400)
        return ApiResult.Ok(StCandidates(labelled(id, tagCandidates[id].orEmpty()).take(limit)))
    }

    // -- storylines -----------------------------------------------------------------------------

    val storylineList = mutableListOf<Storyline>()
    var storylineBuild = StorylineBuild()

    /** Answers the next storylines() reads, one each, then the last one stays; lets a test script a build finishing. */
    val queuedBuilds = ArrayDeque<StorylineBuild>()
    var storylinesReadResult: ApiResult.Err? = null
    var storylineReads = 0

    /** What each storyline's timeline holds; paging slices it the way the server does. */
    val storylineEpisodeRows = HashMap<Long, List<WaConvResult>>()
    val episodeCalls = mutableListOf<Pair<Long, Int>>()
    val renames = mutableListOf<Triple<Long, Long, String>>()
    val nameResets = mutableListOf<Pair<Long, Long>>()
    val rebuildCalls = mutableListOf<Boolean>()
    private var nextStorylineId = 1L

    fun seedStoryline(name: String, owner: Boolean = false, episodes: Int = 3): Storyline {
        val s = Storyline(
            id = nextStorylineId++, name = name, nameSource = if (owner) "owner" else "auto", episodes = episodes,
            chats = 1, firstTs = 1_700_000_000, lastTs = 1_705_000_000,
        )
        storylineList += s
        return s
    }

    /** Another client renames storyline [id]: its version goes up. */
    fun bumpStoryline(id: Long) {
        val i = storylineList.indexOfFirst { it.id == id }
        storylineList[i] = storylineList[i].copy(version = storylineList[i].version + 1)
    }

    override suspend fun storylines(): ApiResult<StorylineList> {
        storylineReads++
        storylinesReadResult?.let { return it }
        queuedBuilds.removeFirstOrNull()?.let { storylineBuild = it }
        return ApiResult.Ok(StorylineList(storylineList.toList(), storylineBuild))
    }

    override suspend fun storylineEpisodes(id: Long, offset: Int, limit: Int): ApiResult<StorylineEpisodes> {
        episodeCalls += id to offset
        if (storylineList.none { it.id == id }) return ApiResult.Err("no such storyline", 404)
        val all = storylineEpisodeRows[id].orEmpty()
        return ApiResult.Ok(StorylineEpisodes(total = all.size, results = all.drop(offset).take(limit)))
    }

    override suspend fun renameStoryline(id: Long, version: Long, name: String): ApiResult<Storyline> {
        renames += Triple(id, version, name)
        failure()?.let { return it }
        val i = storylineList.indexOfFirst { it.id == id }
        if (i < 0) return ApiResult.Err("no such storyline", 404)
        if (storylineList[i].version != version) return ApiResult.Err("the storyline changed", 409, "stale")
        storylineList[i] = storylineList[i].copy(name = name, nameSource = "owner", version = version + 1)
        return ApiResult.Ok(storylineList[i])
    }

    override suspend fun resetStorylineName(id: Long, version: Long): ApiResult<Storyline> {
        nameResets += id to version
        failure()?.let { return it }
        val i = storylineList.indexOfFirst { it.id == id }
        if (i < 0) return ApiResult.Err("no such storyline", 404)
        if (storylineList[i].version != version) return ApiResult.Err("the storyline changed", 409, "stale")
        storylineList[i] = storylineList[i].copy(name = "Automatic $id", nameSource = "auto", version = version + 1)
        return ApiResult.Ok(storylineList[i])
    }

    override suspend fun rebuildStorylines(full: Boolean): ApiResult<StorylineBuild> {
        rebuildCalls += full
        failure()?.let { return it }
        storylineBuild = StorylineBuild(state = "queued", full = full)
        return ApiResult.Ok(storylineBuild)
    }
}
