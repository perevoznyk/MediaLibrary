package eu.belgium.valeriya.book.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import eu.belgium.valeriya.book.data.FilterOption
import eu.belgium.valeriya.book.data.Tag
import eu.belgium.valeriya.book.data.fold

/** A full-height screen to tick any number of options. Nothing changes until "Save selection". */
@Composable
fun ChoiceSheet(
    title: String,
    options: List<FilterOption>,
    initial: Set<String>,
    onSave: (Set<String>) -> Unit,
    onClose: () -> Unit,
    /** Shows a button to add an option; the function it is given ticks the new one. */
    addLabel: String? = null,
    onAdd: ((select: (String) -> Unit) -> Unit)? = null,
) {
    var selected by remember { mutableStateOf(initial) }
    var search by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxHeight().imePadding()) {
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back without saving the selection")
                }
                Text(title, Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
            }
            if (options.size > 8) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    label = { Text("Search") },
                    singleLine = true,
                )
            }
            val shown = options.filter { fold(search.trim()) in fold(it.label) }
            LazyColumn(Modifier.weight(1f).padding(vertical = 8.dp)) {
                if (options.isEmpty()) item { Text("Nothing here yet.", Modifier.padding(16.dp)) }
                items(shown, key = { it.key }) { option ->
                    Row(
                        Modifier.fillMaxWidth()
                            .toggleable(option.key in selected, role = Role.Checkbox) {
                                selected = if (it) selected + option.key else selected - option.key
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Checkbox(option.key in selected, onCheckedChange = null)
                        option.color?.let { ColorDot(it) }
                        Text(option.label)
                    }
                }
            }
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (addLabel != null && onAdd != null) {
                    OutlinedButton({ onAdd { selected = selected + it } }) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Text(addLabel, Modifier.padding(start = 4.dp))
                    }
                }
                Button({ onSave(selected); onClose() }, Modifier.weight(1f)) { Text("Save selection") }
            }
        }
    }
}

/** Chooses the tags of one item. */
@Composable
fun TagChoiceSheet(tags: List<Tag>, initial: Set<String>, vm: LibraryViewModel, onSave: (Set<String>) -> Unit, onClose: () -> Unit) {
    var selectNew by remember { mutableStateOf<((String) -> Unit)?>(null) }
    ChoiceSheet(
        title = "Choose tags",
        options = tags.map { FilterOption(it.id, it.name, it.color) },
        initial = initial,
        onSave = onSave,
        onClose = onClose,
        addLabel = "New tag",
        onAdd = { selectNew = it },
    )
    selectNew?.let { select ->
        TagDialog(remember { newTag(tags) }, isNew = true, vm = vm, onSaved = { select(it.id) }) { selectNew = null }
    }
}
