package com.raavivi.sysmon.ui.chatindex

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.raavivi.sysmon.core.data.chatindex.ChatIndexRepository
import com.raavivi.sysmon.core.data.chatindex.isChatSearchOff
import com.raavivi.sysmon.core.model.SmartTag
import com.raavivi.sysmon.core.model.StPage
import com.raavivi.sysmon.core.model.StResult
import com.raavivi.sysmon.core.net.ApiResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The add or edit form of a tag: a name and its search words, with a reason under each field after a refusal. */
class SmartTagForm(initialName: String = "", initialQuery: String = "") {
    var name by mutableStateOf(initialName)
        private set
    var query by mutableStateOf(initialQuery)
        private set
    var nameError by mutableStateOf("")
        private set
    var queryError by mutableStateOf("")
        private set
    var formError by mutableStateOf("")
        private set
    var busy by mutableStateOf(false)

    fun onName(v: String) {
        name = v
        nameError = ""
    }

    fun onQuery(v: String) {
        query = v
        queryError = ""
    }

    /** Check the whole form; true when it may be sent. */
    fun validate(): Boolean {
        formError = ""
        val bad = tagProblems(name, query)
        nameError = bad.name
        queryError = bad.query
        return !bad.any
    }

    fun show(f: TagFailure) {
        when (f.field) {
            TagField.NAME -> nameError = f.text
            TagField.QUERY -> queryError = f.text
            TagField.FORM -> formError = f.text
        }
    }
}

/** The open form sheet: [editing] is the tag being edited (with the version it was read at), null when adding. */
class TagSheet(val editing: SmartTag?, val form: SmartTagForm)

/** The moment a Yes made a tag start learning: what the snackbar says and offers. */
data class TagReady(val tagId: Long, val text: String)

/**
 * The Smart tags tab: the list of tags, and one open tag with its three lists (conversations to label, the ones in
 * the tag, the unsure ones). Every action is its own request. A label write answers the tag with its new counts;
 * the model retrained, so the three lists are read again keeping what was loaded. A 409 `stale` reloads and says
 * "Changed elsewhere — reloaded"; a 409 `duplicate` marks the name; a 404 on the tag goes back to the list. Names,
 * search words and conversation text are private: never logged. [onMessage] shows the snackbar.
 */
class SmartTagsState(
    private val repo: ChatIndexRepository,
    private val scope: CoroutineScope,
    private val onOff: () -> Unit,
    private val onMessage: (String) -> Unit = {},
) {
    var phase by mutableStateOf(LoadPhase.IDLE)
        private set
    var loadError by mutableStateOf("")
        private set
    var tags by mutableStateOf<List<SmartTag>>(emptyList())
        private set

    /** The tag open in the tab, else null (the list shows). */
    var open by mutableStateOf<SmartTag?>(null)
        private set
    var view by mutableStateOf(TagView.LABEL)
        private set

    /** The form sheet, else null. */
    var sheet by mutableStateOf<TagSheet?>(null)
        private set
    var confirmDelete by mutableStateOf(false)
        private set
    var deleting by mutableStateOf(false)
        private set

    /** Set by a Yes that made an untrained tag start learning; the screen shows it once and consumes it. */
    var ready by mutableStateOf<TagReady?>(null)
        private set

    /** Answers being written: conversation node to the label being set. Their toggles are off and show it. */
    var pending by mutableStateOf<Map<Long, Int>>(emptyMap())
        private set

    private var epoch = 0

    private fun pageOf(r: ApiResult<StPage>, offset: Int): ApiResult<PageOf<StResult>> = when (r) {
        is ApiResult.Ok -> {
            val got = offset + r.value.results.size
            ApiResult.Ok(PageOf(r.value.results, if (r.value.results.isNotEmpty() && got < r.value.total) got else null))
        }
        is ApiResult.Err -> r
    }

    private val none: ApiResult<PageOf<StResult>> = ApiResult.Ok(PageOf(emptyList(), null))

    /** Conversations to label: the tag's search words are what finds them, so none without words. */
    val labelList = PagedList<StResult>(scope, { it.nodeId }, onOff) { _ ->
        val t = open
        if (t == null || t.query.isBlank()) none
        else when (val r = repo.smartTagCandidates(t.id, ST_PAGE)) {
            is ApiResult.Ok -> ApiResult.Ok(PageOf(r.value.results, null))
            is ApiResult.Err -> r
        }
    }

    /** The conversations in the tag, most likely first. */
    val membersList = PagedList<StResult>(scope, { it.nodeId }, onOff) { offset ->
        val t = open
        if (t == null || !t.trained) none else pageOf(repo.smartTagMembers(t.id, offset, ST_PAGE), offset)
    }

    /** The conversations the tag is unsure about. */
    val maybeList = PagedList<StResult>(scope, { it.nodeId }, onOff) { offset ->
        val t = open
        if (t == null || !t.trained) none else pageOf(repo.smartTagMaybe(t.id, offset, ST_PAGE), offset)
    }

    fun listFor(v: TagView): PagedList<StResult> = when (v) {
        TagView.LABEL -> labelList
        TagView.MEMBERS -> membersList
        TagView.MAYBE -> maybeList
    }

    // -- the list ----------------------------------------------------------------------------------

    /** Read the tags (and the open tag's lists again, when one is open). */
    fun load() {
        val mine = ++epoch
        phase = LoadPhase.LOADING
        loadError = ""
        scope.launch {
            val r = repo.smartTags()
            if (mine != epoch) return@launch
            when (r) {
                is ApiResult.Ok -> {
                    tags = r.value
                    phase = LoadPhase.READY
                    syncOpen()
                }
                is ApiResult.Err -> {
                    if (isChatSearchOff(r)) onOff()
                    loadError = loadErrorText(r)
                    phase = LoadPhase.ERROR
                }
            }
        }
    }

    /** The tag shown follows the list just read: its newest self and lists, or back to the list when it is gone. */
    private fun syncOpen() {
        val o = open ?: return
        val fresh = tags.firstOrNull { it.id == o.id }
        if (fresh == null) {
            closeTag()
            onMessage(ST_GONE_TEXT)
        } else {
            open = fresh
            reloadLists()
        }
    }

    /** Read just the tags, quietly (after a write): a failure leaves what shows. */
    private suspend fun reloadTags() {
        when (val r = repo.smartTags()) {
            is ApiResult.Ok -> {
                tags = r.value
                syncOpen()
            }
            is ApiResult.Err -> if (isChatSearchOff(r)) onOff()
        }
    }

    // -- open / back -------------------------------------------------------------------------------

    fun openTag(t: SmartTag) {
        open = t
        view = defaultView(t)
        pending = emptyMap()
        reloadLists()
    }

    private fun closeTag() {
        open = null
        sheet = null
        confirmDelete = false
        pending = emptyMap()
        labelList.cancel()
        membersList.cancel()
        maybeList.cancel()
    }

    /** One step back: close the sheet, else the open tag. False when the list was already showing. */
    fun back(): Boolean = when {
        sheet != null -> {
            sheet = null
            true
        }
        open != null -> {
            closeTag()
            true
        }
        else -> false
    }

    val handlesBack: Boolean get() = open != null

    fun select(v: TagView) {
        val t = open ?: return
        if (viewEnabled(v, t)) view = v
    }

    /** "See them": the snackbar's action after a tag started learning. */
    fun seeThem() {
        ready = null
        select(TagView.MEMBERS)
    }

    fun consumeReady() {
        ready = null
    }

    private fun reloadLists() {
        labelList.reload()
        membersList.reload()
        maybeList.reload()
    }

    /** The model retrained: read the three lists again, keeping how far each was loaded. */
    private fun refreshLists() {
        labelList.refreshTo(labelList.items.size)
        membersList.refreshTo(membersList.items.size)
        maybeList.refreshTo(maybeList.items.size)
    }

    private fun applyTag(t: SmartTag) {
        tags = tags.map { if (it.id == t.id) t else it }
        if (open?.id == t.id) open = t
    }

    // -- the form sheet ----------------------------------------------------------------------------

    fun startCreate() {
        sheet = TagSheet(null, SmartTagForm())
    }

    fun startEdit() {
        val t = open ?: return
        sheet = TagSheet(t, SmartTagForm(t.name, t.query))
    }

    fun dismissSheet() {
        if (sheet?.form?.busy == true) return
        sheet = null
    }

    fun submitSheet() {
        val s = sheet ?: return
        val f = s.form
        if (f.busy || !f.validate()) return
        val name = f.name.trim()
        val query = f.query.trim()
        val editing = s.editing
        f.busy = true
        scope.launch {
            if (editing == null) {
                when (val r = repo.addSmartTag(name, query)) {
                    is ApiResult.Ok -> {
                        f.busy = false
                        if (sheet === s) sheet = null
                        tags = tags + r.value
                        phase = LoadPhase.READY
                        openTag(r.value)
                    }
                    is ApiResult.Err -> fail(s, tagFailure(r), r)
                }
            } else {
                when (val r = repo.saveSmartTag(editing.id, editing.version, name, query)) {
                    is ApiResult.Ok -> {
                        f.busy = false
                        if (sheet === s) sheet = null
                        applyTag(r.value)
                        if (r.value.query != editing.query) reloadLists()
                    }
                    is ApiResult.Err -> fail(s, tagFailure(r), r)
                }
            }
        }
    }

    /** A form write was refused: show why under its field, or (stale, gone) close it and fix what shows. */
    private suspend fun fail(s: TagSheet, f: TagFailure, err: ApiResult.Err) {
        s.form.busy = false
        if (isChatSearchOff(err)) onOff()
        when {
            f.reload || f.gone -> {
                if (sheet === s) sheet = null
                // A deleted tag is announced by the reload that finds it gone.
                if (f.reload) onMessage(f.text)
                reloadTags()
            }
            else -> s.form.show(f)
        }
    }

    // -- delete ------------------------------------------------------------------------------------

    fun askDelete() {
        if (open != null && !deleting) confirmDelete = true
    }

    fun keepTag() {
        confirmDelete = false
    }

    fun confirmDeleteTag() {
        val t = open ?: return
        confirmDelete = false
        if (deleting) return
        deleting = true
        scope.launch {
            val r = repo.deleteSmartTag(t.id)
            deleting = false
            when (r) {
                is ApiResult.Ok -> {
                    tags = tags.filter { it.id != t.id }
                    if (open?.id == t.id) closeTag()
                    onMessage("Tag deleted")
                }
                is ApiResult.Err -> {
                    if (isChatSearchOff(r)) onOff()
                    val f = tagFailure(r)
                    onMessage(f.text)
                    if (f.gone) {
                        tags = tags.filter { it.id != t.id }
                        if (open?.id == t.id) closeTag()
                    }
                }
            }
        }
    }

    // -- labels ------------------------------------------------------------------------------------

    /** The answer shown for [r]: the one being written, else the one it carries (0 for none). */
    fun labelOf(r: StResult): Int = pending[r.nodeId] ?: r.label ?: 0

    /** Press Yes (1) or No (-1) on [r]: pressing the pressed one takes the answer back. */
    fun label(r: StResult, pressed: Int) {
        val t = open ?: return
        if (r.nodeId in pending) return
        val next = nextLabel(labelOf(r), pressed)
        pending = pending + (r.nodeId to next)
        scope.launch {
            val res = repo.labelSmartTag(t.id, r.nodeId, next)
            if (open?.id != t.id) {
                pending = pending - r.nodeId
                return@launch
            }
            when (res) {
                is ApiResult.Ok -> {
                    // The row keeps the new answer from here on, not the old one until the lists are read again.
                    val answered = next.takeIf { it != 0 }
                    for (l in listOf(labelList, membersList, maybeList)) {
                        l.update { if (it.nodeId == r.nodeId) it.copy(label = answered) else it }
                    }
                    pending = pending - r.nodeId
                    val before = open ?: t
                    applyTag(res.value)
                    if (becameTrained(before, res.value)) {
                        ready = TagReady(t.id, readyText(res.value.name, res.value.members))
                    }
                    refreshLists()
                }
                is ApiResult.Err -> {
                    pending = pending - r.nodeId
                    labelFailed(t, res)
                }
            }
        }
    }

    private suspend fun labelFailed(t: SmartTag, err: ApiResult.Err) {
        if (isChatSearchOff(err)) onOff()
        val f = tagFailure(err)
        if (!f.gone) {
            onMessage(f.text)
            return
        }
        // A 404 is the tag, or just that conversation: read the tags to tell which.
        reloadTags()
        if (tags.any { it.id == t.id }) onMessage(ST_CONV_GONE_TEXT)
    }
}
