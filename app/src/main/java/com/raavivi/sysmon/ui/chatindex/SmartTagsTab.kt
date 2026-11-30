package com.raavivi.sysmon.ui.chatindex

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.raavivi.sysmon.core.model.ChatOpenRequest
import com.raavivi.sysmon.core.model.SmartTag
import com.raavivi.sysmon.core.model.StResult

/**
 * Smart tags: the owner's own tags, each grouping conversations by what they are about. The list is the home; a
 * tag opens in place (Back returns to the list) with three lists to switch between: conversations to label, the
 * ones in the tag and the ones it is unsure about. Names, search words and conversation text are private.
 */
@Composable
internal fun SmartTagsTab(s: SmartTagsState, snackbar: SnackbarHostState, onOpenChat: (ChatOpenRequest) -> Unit) {
    // The moment a Yes made the tag start learning: say so once, and offer the list it found.
    val ready = s.ready
    LaunchedEffect(ready) {
        if (ready == null) return@LaunchedEffect
        try {
            val r = snackbar.showSnackbar(ready.text, actionLabel = "See them", duration = SnackbarDuration.Long)
            if (r == SnackbarResult.ActionPerformed) s.seeThem()
        } finally {
            // Also when the tab is left mid-snackbar: the moment is said once, never again on the next visit.
            if (s.ready === ready) s.consumeReady()
        }
    }
    val open = s.open
    when {
        open != null -> TagDetail(s, open, onOpenChat)
        s.phase == LoadPhase.IDLE || s.phase == LoadPhase.LOADING -> CiLoading()
        s.phase == LoadPhase.ERROR || s.phase == LoadPhase.MISSING -> CiStateBlock(
            title = "Could not load the smart tags",
            hint = s.loadError,
            actionLabel = "Retry",
            onAction = s::load,
            isError = true,
        )
        else -> TagList(s)
    }
    s.sheet?.let { TagFormSheet(s, it) }
    if (s.confirmDelete) DeleteTagDialog(s)
}

// -- the list -----------------------------------------------------------------------------------------

@Composable
private fun TagList(s: SmartTagsState) {
    if (s.tags.isEmpty()) {
        CiStateBlock(ST_EMPTY_TITLE, ST_EMPTY_HINT, actionLabel = "New tag", onAction = s::startCreate)
        return
    }
    val listState = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            // Room under the last row for the New tag button.
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(s.tags, key = { it.id }) { t -> TagRow(t) { s.openTag(t) } }
        }
        ExtendedFloatingActionButton(
            onClick = s::startCreate,
            expanded = listState.scrollingUp(),
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("New tag") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}

/** True at the top of the list and while it scrolls up: the New tag button shows its words then, only the icon while it scrolls down. */
@Composable
private fun LazyListState.scrollingUp(): Boolean {
    var index by remember(this) { mutableIntStateOf(firstVisibleItemIndex) }
    var offset by remember(this) { mutableIntStateOf(firstVisibleItemScrollOffset) }
    var up by remember(this) { mutableStateOf(true) }
    if (index != firstVisibleItemIndex) {
        up = index > firstVisibleItemIndex
        index = firstVisibleItemIndex
        offset = firstVisibleItemScrollOffset
    } else if (offset != firstVisibleItemScrollOffset) {
        up = offset > firstVisibleItemScrollOffset
        offset = firstVisibleItemScrollOffset
    }
    return up || (firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0)
}

// -- one open tag -------------------------------------------------------------------------------------

@Composable
private fun TagDetail(s: SmartTagsState, tag: SmartTag, onOpenChat: (ChatOpenRequest) -> Unit) {
    // Each list keeps its own place when the segment changes.
    val states = TagView.entries.associateWith { rememberLazyListState() }
    Column(Modifier.fillMaxSize()) {
        TagHeader(s, tag)
        ViewSwitch(s, tag)
        CiHeading(sectionTitle(s.view), Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
        TagListBody(s, tag, s.view, states.getValue(s.view), onOpenChat)
    }
}

@Composable
private fun TagHeader(s: SmartTagsState, tag: SmartTag) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tag.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(queryLine(tag), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(countLine(tag), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (tag.lost > 0) StBadge(lostNote(tag.lost))
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Tag actions") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; s.startEdit() })
                DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; s.askDelete() })
            }
        }
    }
}

/** The three lists as a full-width switch; the count rides on the two that have one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewSwitch(s: SmartTagsState, tag: SmartTag) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp)) {
        TagView.entries.forEachIndexed { i, v ->
            SegmentedButton(
                selected = s.view == v,
                onClick = { s.select(v) },
                shape = SegmentedButtonDefaults.itemShape(i, TagView.entries.size),
                enabled = viewEnabled(v, tag),
                // No check mark: the words need the width at 360 dp.
                icon = {},
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = viewSpoken(v, tag) },
            ) { Text(viewLabel(v, tag), maxLines = 1, softWrap = false) }
        }
    }
}

@Composable
private fun TagListBody(
    s: SmartTagsState,
    tag: SmartTag,
    v: TagView,
    state: LazyListState,
    onOpenChat: (ChatOpenRequest) -> Unit,
) {
    val list = s.listFor(v)
    when {
        v == TagView.MEMBERS && !tag.trained -> return TagNote(ST_UNTRAINED_NOTE)
        v == TagView.LABEL && tag.query.isBlank() -> return TagNote(ST_NO_WORDS_NOTE, "Add search words", s::startEdit)
    }
    when (list.phase) {
        LoadPhase.IDLE, LoadPhase.LOADING -> CiLoading()
        LoadPhase.ERROR, LoadPhase.MISSING -> CiStateBlock(
            title = "Could not load this list",
            hint = list.error,
            actionLabel = "Retry",
            onAction = list::reload,
            isError = true,
        )
        LoadPhase.READY -> LazyColumn(
            Modifier.fillMaxSize(),
            state = state,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (v == TagView.MAYBE) item(key = "help") { SectionHelp(ST_UNSURE_NOTE) }
            if (list.items.isEmpty()) {
                item(key = "empty") { CiStateBlock(emptyText(v), "") }
            }
            items(list.items, key = { it.nodeId }) { r -> ResultItem(s, r, onOpenChat) }
            item(key = "more") {
                LoadMoreRow(
                    visible = list.next != null,
                    loading = list.loadingMore,
                    failed = list.moreFailed,
                    label = "Show more",
                    onClick = list::loadMore,
                )
            }
        }
    }
}

private fun emptyText(v: TagView): String = when (v) {
    TagView.LABEL -> "Nothing to label right now."
    TagView.MEMBERS -> "No conversations in this tag yet."
    TagView.MAYBE -> ST_UNSURE_EMPTY
}

@Composable
private fun SectionHelp(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ResultItem(s: SmartTagsState, r: StResult, onOpenChat: (ChatOpenRequest) -> Unit) {
    val request = resultRequest(r)
    ResultRow(
        r = r,
        label = s.labelOf(r),
        busy = r.nodeId in s.pending,
        onOpen = request?.let { { onOpenChat(it) } },
        onLabel = { pressed -> s.label(r, pressed) },
    )
}

/** A short note in place of a list, with one action when there is something to do. */
@Composable
private fun TagNote(text: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (actionLabel != null && onAction != null) {
            OutlinedButton(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) { Text(actionLabel) }
        }
    }
}
