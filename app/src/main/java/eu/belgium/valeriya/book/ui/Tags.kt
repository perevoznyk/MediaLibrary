package eu.belgium.valeriya.book.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.belgium.valeriya.book.data.Tag
import eu.belgium.valeriya.book.data.TagColors

@Composable
fun TagManagerSheet(tags: List<Tag>, vm: LibraryViewModel, onClose: () -> Unit) {
    var editing by remember { mutableStateOf<Tag?>(null) }
    var deleting by remember { mutableStateOf<Tag?>(null) }

    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Text("Tags", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                if (tags.isEmpty()) Text("No tags yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                tags.forEach { tag ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ColorDot(tag.color)
                        Text(tag.name, Modifier.weight(1f).padding(horizontal = 12.dp))
                        IconButton({ editing = tag }) { Icon(Icons.Outlined.Edit, contentDescription = "Edit ${tag.name}") }
                        IconButton({ deleting = tag }) { Icon(Icons.Outlined.Delete, contentDescription = "Delete ${tag.name}") }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Button({ editing = newTag(tags) }, Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("New tag", Modifier.padding(start = 8.dp))
            }
        }
    }

    editing?.let { tag -> TagDialog(tag, isNew = tags.none { it.id == tag.id }, vm, onSaved = {}) { editing = null } }
    deleting?.let { tag ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete “${tag.name}”?") },
            text = { Text("The tag is removed from all items. The items themselves stay.") },
            confirmButton = { TextButton({ vm.deleteTag(tag); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton({ deleting = null }) { Text("Cancel") } },
        )
    }
}

/** Starts with the first colour that no other tag uses yet. */
fun newTag(tags: List<Tag>) = Tag(
    name = "",
    color = TagColors.firstOrNull { c -> tags.none { it.color == c } } ?: TagColors[tags.size % TagColors.size],
)

@Composable
fun TagDialog(tag: Tag, isNew: Boolean, vm: LibraryViewModel, onSaved: (Tag) -> Unit, onClose: () -> Unit) {
    var name by remember { mutableStateOf(tag.name) }
    var color by remember { mutableStateOf(tag.color) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (isNew) "New tag" else "Edit tag") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Name") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                )
                Spacer(Modifier.height(12.dp))
                FlowRow {
                    TagColors.forEachIndexed { i, c ->
                        Box(
                            Modifier.size(48.dp).clip(CircleShape)
                                .selectable(selected = c == color, role = Role.RadioButton) { color = c }
                                .semantics { contentDescription = "Colour ${i + 1}" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(32.dp).background(Color(c), CircleShape), contentAlignment = Alignment.Center) {
                                if (c == color) Icon(Icons.Default.Check, contentDescription = null, tint = Color.Black)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton({
                vm.saveTag(tag.copy(name = name, color = color), onSaved = { onSaved(it); onClose() }, onError = { error = it })
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    )
}
