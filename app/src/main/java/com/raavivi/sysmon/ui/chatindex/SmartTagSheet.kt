package com.raavivi.sysmon.ui.chatindex

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
 * The add or edit form of a tag, as a bottom sheet: the name, the search words it starts from and a full-width
 * button above the keyboard. A refusal shows under the field it names. Names and search words are private.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TagFormSheet(s: SmartTagsState, sheet: TagSheet) {
    val f = sheet.form
    val editing = sheet.editing != null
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
            Text(if (editing) "Edit tag" else "New tag", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = f.name,
                onValueChange = f::onName,
                label = { Text("Name") },
                singleLine = true,
                enabled = !f.busy,
                isError = f.nameError.isNotEmpty(),
                supportingText = if (f.nameError.isNotEmpty()) ({ Text(f.nameError) }) else null,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = f.query,
                onValueChange = f::onQuery,
                label = { Text("Find conversations about") },
                minLines = 2,
                maxLines = 4,
                enabled = !f.busy,
                isError = f.queryError.isNotEmpty(),
                supportingText = { Text(f.queryError.ifEmpty { ST_FIND_HELP }) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                modifier = Modifier.fillMaxWidth(),
            )
            if (f.formError.isNotEmpty()) CiLiveLine(f.formError)
            Button(
                onClick = s::submitSheet,
                enabled = !f.busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(if (editing) "Save" else "Add tag") }
        }
    }
}

/** "Delete this tag?": the answers go with it. */
@Composable
internal fun DeleteTagDialog(s: SmartTagsState) {
    AlertDialog(
        onDismissRequest = s::keepTag,
        title = { Text("Delete this tag?") },
        text = { Text("Its Yes and No answers go with it.") },
        confirmButton = {
            TextButton(onClick = s::confirmDeleteTag, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = s::keepTag, modifier = Modifier.heightIn(min = 48.dp)) { Text("Keep") }
        },
    )
}
