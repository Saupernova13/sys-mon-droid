package com.raavivi.sysmon.ui.chatindex

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp

/**
 * The rename form of a storyline, as a bottom sheet: one field (1 to 60 characters, the reason under it after a
 * refusal) and a full-width Save above the keyboard. Names are private.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StorylineRenameSheet(s: StorylinesState, sheet: StorylineSheet) {
    val f = sheet.form
    ModalBottomSheet(
        onDismissRequest = s::dismissSheet,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Rename storyline", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = f.name,
                onValueChange = f::onName,
                label = { Text("Name") },
                singleLine = true,
                enabled = !f.busy,
                isError = f.error.isNotEmpty(),
                supportingText = { Text(f.error.ifEmpty { "1 to $SL_MAX_NAME characters" }) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { s.submitRename() }),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = s::submitRename,
                enabled = !f.busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Save") }
        }
    }
}

/** "Rebuild every storyline?": they are grouped again from the start. */
@Composable
internal fun RebuildDialog(s: StorylinesState) {
    AlertDialog(
        onDismissRequest = s::keepStorylines,
        title = { Text(SL_REBUILD_TITLE) },
        text = { Text(SL_REBUILD_TEXT) },
        confirmButton = {
            TextButton(onClick = s::confirmRebuildAll, modifier = Modifier.heightIn(min = 48.dp)) { Text("Rebuild") }
        },
        dismissButton = {
            TextButton(onClick = s::keepStorylines, modifier = Modifier.heightIn(min = 48.dp)) { Text("Keep") }
        },
    )
}
