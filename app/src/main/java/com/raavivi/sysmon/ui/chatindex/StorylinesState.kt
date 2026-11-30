package com.raavivi.sysmon.ui.chatindex

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.raavivi.sysmon.core.data.chatindex.ChatIndexRepository
import com.raavivi.sysmon.core.data.chatindex.isChatSearchOff
import com.raavivi.sysmon.core.model.Storyline
import com.raavivi.sysmon.core.model.StorylineBuild
import com.raavivi.sysmon.core.model.StorylineEpisodes
import com.raavivi.sysmon.core.model.WaConvResult
import com.raavivi.sysmon.core.net.ApiResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The rename sheet's one field: a name, with the reason under it after a refusal. */
class StorylineForm(initialName: String = "") {
    var name by mutableStateOf(initialName)
        private set
    var error by mutableStateOf("")
        private set
    var busy by mutableStateOf(false)

    fun onName(v: String) {
        name = v
        error = ""
    }

    /** Check the name; true when it may be sent. */
    fun validate(): Boolean {
        error = storylineNameProblem(name)
        return error.isEmpty()
    }

    fun show(text: String) {
        error = text
    }
}

/** The open rename sheet; [editing] is the storyline as read (its version goes with the save). */
class StorylineSheet(val editing: Storyline, val form: StorylineForm)

/**
 * The Storylines tab: the list with its build bar, and one open storyline with its timeline of conversations.
 * The build runs on the server; while it runs or waits the UI calls [pollWhileBuilding], which reads the list
 * every [SL_POLL_MS] until it is idle (the list is then fresh). A 409 `stale` reloads and says "Changed
 * elsewhere — reloaded"; a 404 on the open storyline goes back to the list. Names and conversation text are
 * private: never logged. [onMessage] shows the snackbar.
 */
class StorylinesState(
    private val repo: ChatIndexRepository,
    private val scope: CoroutineScope,
    private val onOff: () -> Unit,
    private val onMessage: (String) -> Unit = {},
    private val pollMs: Long = SL_POLL_MS,
) {
    var phase by mutableStateOf(LoadPhase.IDLE)
        private set
    var loadError by mutableStateOf("")
        private set
    var storylines by mutableStateOf<List<Storyline>>(emptyList())
        private set
    var build by mutableStateOf(StorylineBuild())
        private set

    /** An Update now / Rebuild request is in flight. */
    var asking by mutableStateOf(false)
        private set

    /** "Rebuild every storyline?" is showing. */
    var confirmRebuild by mutableStateOf(false)
        private set

    /** The storyline open in the tab, else null (the list shows). */
    var open by mutableStateOf<Storyline?>(null)
        private set

    /** The rename sheet, else null. */
    var sheet by mutableStateOf<StorylineSheet?>(null)
        private set

    /** The open storyline's conversations in time order. */
    val timeline = PagedList<WaConvResult>(scope, { it.nodeId }, onOff) { offset ->
        val s = open
        if (s == null) {
            ApiResult.Ok(PageOf(emptyList(), null))
        } else when (val r = repo.storylineEpisodes(s.id, offset, SL_PAGE)) {
            is ApiResult.Ok -> ApiResult.Ok(pageOf(r.value, offset))
            is ApiResult.Err -> {
                if (r.code == 404 && !isChatSearchOff(r)) gone()
                r
            }
        }
    }

    private var epoch = 0

    private fun pageOf(p: StorylineEpisodes, offset: Int): PageOf<WaConvResult> {
        val got = offset + p.results.size
        return PageOf(p.results, if (p.results.isNotEmpty() && got < p.total) got else null)
    }

    /** The build is running or waiting: Update now and Rebuild are off and the list is polled. */
    val building: Boolean get() = isBuilding(build)

    val handlesBack: Boolean get() = open != null

    // -- the list ----------------------------------------------------------------------------------

    /** Read the storylines and the build state (and the open storyline's timeline again, when one is open). */
    fun load() {
        val mine = ++epoch
        phase = LoadPhase.LOADING
        loadError = ""
        scope.launch {
            val r = repo.storylines()
            if (mine != epoch) return@launch
            when (r) {
                is ApiResult.Ok -> {
                    apply(r.value.storylines, r.value.build)
                    phase = LoadPhase.READY
                }
                is ApiResult.Err -> {
                    if (isChatSearchOff(r)) onOff()
                    loadError = loadErrorText(r)
                    phase = LoadPhase.ERROR
                }
            }
        }
    }

    private fun apply(list: List<Storyline>, b: StorylineBuild) {
        storylines = list
        build = b
        syncOpen()
    }

    /** Read just the list and the build, quietly: a failure leaves what shows. True when the read worked. */
    private suspend fun readQuietly(): Boolean {
        val mine = epoch
        return when (val r = repo.storylines()) {
            is ApiResult.Ok -> {
                if (mine == epoch) {
                    apply(r.value.storylines, r.value.build)
                    if (phase != LoadPhase.READY) phase = LoadPhase.READY
                }
                true
            }
            is ApiResult.Err -> {
                if (isChatSearchOff(r)) onOff()
                false
            }
        }
    }

    /**
     * While the build runs or waits, read the list every poll interval; returns when it is idle (the list is then
     * fresh), or after [SL_POLL_GIVE_UP] failed reads in a row (the server is away: Refresh asks again). Cancelling
     * the caller (the tab or screen left) stops it.
     */
    suspend fun pollWhileBuilding() {
        var failed = 0
        while (building && failed < SL_POLL_GIVE_UP) {
            delay(pollMs)
            failed = if (readQuietly()) 0 else failed + 1
        }
    }

    /** The open storyline follows the list just read: its newest summary, its timeline again when it grew, or back to the list when gone. */
    private fun syncOpen() {
        val o = open ?: return
        val fresh = storylines.firstOrNull { it.id == o.id }
        when {
            fresh == null -> {
                closeStoryline()
                onMessage(SL_GONE_TEXT)
            }
            fresh.episodes != o.episodes || fresh.lastTs != o.lastTs -> {
                open = fresh
                timeline.reload()
            }
            else -> open = fresh
        }
    }

    // -- update / rebuild --------------------------------------------------------------------------

    /** "Update now": ask for a build; the bar then shows it and the UI polls. */
    fun updateNow() = ask(full = false)

    /** "Rebuild from scratch" was chosen: ask first. */
    fun askRebuild() {
        if (!building && !asking) confirmRebuild = true
    }

    fun keepStorylines() {
        confirmRebuild = false
    }

    fun confirmRebuildAll() {
        confirmRebuild = false
        ask(full = true)
    }

    private fun ask(full: Boolean) {
        if (building || asking) return
        asking = true
        scope.launch {
            when (val r = repo.rebuildStorylines(full)) {
                is ApiResult.Ok -> build = r.value
                is ApiResult.Err -> {
                    if (isChatSearchOff(r)) onOff()
                    onMessage(storylineFailure(r).text)
                }
            }
            asking = false
        }
    }

    // -- open / back -------------------------------------------------------------------------------

    fun openStoryline(s: Storyline) {
        open = s
        timeline.reload()
    }

    private fun closeStoryline() {
        open = null
        sheet = null
        timeline.cancel()
    }

    /** One step back: close the sheet, else the open storyline. False when the list was already showing. */
    fun back(): Boolean = when {
        sheet != null -> {
            sheet = null
            true
        }
        open != null -> {
            closeStoryline()
            true
        }
        else -> false
    }

    /** A 404 on the open storyline: back to the list, say why, and read the list so it is right. */
    private fun gone() {
        if (open == null) return
        closeStoryline()
        onMessage(SL_GONE_TEXT)
        scope.launch { readQuietly() }
    }

    // -- rename ------------------------------------------------------------------------------------

    fun startRename() {
        val s = open ?: return
        sheet = StorylineSheet(s, StorylineForm(s.name))
    }

    fun dismissSheet() {
        if (sheet?.form?.busy == true) return
        sheet = null
    }

    fun submitRename() {
        val sh = sheet ?: return
        val f = sh.form
        if (f.busy || !f.validate()) return
        val name = f.name.trim()
        f.busy = true
        scope.launch {
            when (val r = repo.renameStoryline(sh.editing.id, sh.editing.version, name)) {
                is ApiResult.Ok -> {
                    f.busy = false
                    if (sheet === sh) sheet = null
                    applyStoryline(r.value)
                }
                is ApiResult.Err -> failRename(sh, r)
            }
        }
    }

    private suspend fun failRename(sh: StorylineSheet, err: ApiResult.Err) {
        sh.form.busy = false
        if (isChatSearchOff(err)) onOff()
        val f = storylineFailure(err)
        when {
            f.gone -> gone()
            f.reload -> {
                if (sheet === sh) sheet = null
                onMessage(f.text)
                readQuietly()
            }
            else -> sh.form.show(f.text)
        }
    }

    /** "Use the automatic name": drop the owner's or the model's name. */
    fun resetName() {
        val s = open ?: return
        if (!isChosenName(s)) return
        scope.launch {
            when (val r = repo.resetStorylineName(s.id, s.version)) {
                is ApiResult.Ok -> applyStoryline(r.value)
                is ApiResult.Err -> {
                    if (isChatSearchOff(r)) onOff()
                    val f = storylineFailure(r)
                    if (f.gone) {
                        gone()
                    } else {
                        onMessage(f.text)
                        if (f.reload) readQuietly()
                    }
                }
            }
        }
    }

    private fun applyStoryline(s: Storyline) {
        storylines = storylines.map { if (it.id == s.id) s else it }
        if (open?.id == s.id) open = s
    }
}
