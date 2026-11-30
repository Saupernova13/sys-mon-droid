package com.raavivi.sysmon.ui.chatindex

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.raavivi.sysmon.core.model.ChatOpenRequest
import com.raavivi.sysmon.core.model.Storyline

/**
 * Storylines: the subjects the server found recurring over weeks, each a timeline of conversations. The list is
 * the home, under a build bar (the server groups them in the background; the list is read every 3 s while that
 * runs, and only while this tab is on screen). A storyline opens in place (Back returns to the list). Names and
 * conversation text are private.
 */
@Composable
internal fun StorylinesTab(s: StorylinesState, onOpenChat: (ChatOpenRequest) -> Unit) {
    // Poll while the build runs or waits; leaving the tab or the screen leaves this composition and stops it.
    LaunchedEffect(s.building) { s.pollWhileBuilding() }
    val open = s.open
    when {
        open != null -> StorylineDetail(s, open, onOpenChat)
        s.phase == LoadPhase.IDLE || s.phase == LoadPhase.LOADING -> CiLoading()
        s.phase == LoadPhase.ERROR || s.phase == LoadPhase.MISSING -> CiStateBlock(
            title = "Could not load the storylines",
            hint = s.loadError,
            actionLabel = "Retry",
            onAction = s::load,
            isError = true,
        )
        else -> StorylineList(s)
    }
    s.sheet?.let { StorylineRenameSheet(s, it) }
    if (s.confirmRebuild) RebuildDialog(s)
}

// -- the list -------------------------------------------------------------------------------------

@Composable
private fun StorylineList(s: StorylinesState) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "build") { BuildBar(s) }
        val idle = !s.building && !s.asking
        if (s.storylines.isEmpty()) {
            item(key = "empty") {
                CiStateBlock(
                    SL_EMPTY_TITLE,
                    SL_EMPTY_HINT,
                    actionLabel = if (idle) "Update now" else null,
                    onAction = if (idle) s::updateNow else null,
                )
            }
        }
        items(s.storylines, key = { it.id }) { st -> StorylineCard(st) { s.openStoryline(st) } }
    }
}

// -- one open storyline ---------------------------------------------------------------------------

@Composable
private fun StorylineDetail(s: StorylinesState, storyline: Storyline, onOpenChat: (ChatOpenRequest) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        StorylineHeader(s, storyline)
        Timeline(s, onOpenChat)
    }
}

@Composable
private fun StorylineHeader(s: StorylinesState, storyline: Storyline) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            StorylineName(storyline, large = true)
            Text(storylineFacts(storyline), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Storyline actions") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; s.startRename() })
                if (isChosenName(storyline)) {
                    DropdownMenuItem(text = { Text("Use the automatic name") }, onClick = { menu = false; s.resetName() })
                }
            }
        }
    }
}

/** The conversations in time order under sticky month labels, 20 a page. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Timeline(s: StorylinesState, onOpenChat: (ChatOpenRequest) -> Unit) {
    val list = s.timeline
    when (list.phase) {
        LoadPhase.IDLE, LoadPhase.LOADING -> CiLoading()
        LoadPhase.ERROR, LoadPhase.MISSING -> CiStateBlock(
            title = "Could not load this storyline",
            hint = list.error,
            actionLabel = "Retry",
            onAction = list::reload,
            isError = true,
        )
        LoadPhase.READY -> {
            val groups = remember(list.items, list.next) { monthGroups(list.items, hasMore = list.next != null) }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                if (list.items.isEmpty()) item(key = "empty") { CiStateBlock(SL_NO_EPISODES, "") }
                groups.forEachIndexed { i, g ->
                    stickyHeader(key = "month:$i:${g.key}") { MonthHeader(g) }
                    items(g.rows, key = { it.conv.nodeId }) { row -> TimelineItem(row, onOpenChat) }
                }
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
}
