package eu.belgium.valeriya.book.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.belgium.valeriya.book.data.parseVolume
import eu.belgium.valeriya.book.data.seriesKey
import eu.belgium.valeriya.book.data.volumeText

@Composable
fun SeriesField(series: String, volume: Float?, existing: List<String>, onChange: (String, Float?) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    // What is typed, such as "1." on the way to "1.5", is kept as long as it means the stored volume.
    var typed by rememberSaveable { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton({ choosing = true }, Modifier.weight(1f)) {
            Text(series.ifBlank { "Choose series" }, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        OutlinedTextField(
            value = if (parseVolume(typed) == volume) typed else volume?.let(::volumeText).orEmpty(),
            onValueChange = { new ->
                typed = new.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                onChange(series, parseVolume(typed))
            },
            modifier = Modifier.width(104.dp),
            enabled = series.isNotBlank(),
            label = { Text("Volume", maxLines = 1) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
    }
    if (choosing) {
        SeriesDialog(existing, series.isNotBlank(), { name ->
            choosing = false
            // The volume belongs to the series it was entered for.
            onChange(name, volume.takeIf { name.isNotBlank() && (series.isBlank() || name == series) })
        }) { choosing = false }
    }
}

@Composable
private fun SeriesDialog(existing: List<String>, canRemove: Boolean, onChoose: (String) -> Unit, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val key = seriesKey(text)
    val matches = existing.filter { key in seriesKey(it) }
    val name = text.trim()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Series") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Search or new name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                LazyColumn(Modifier.padding(top = 8.dp).heightIn(max = 320.dp)) {
                    if (name.isNotEmpty() && existing.none { it.equals(name, ignoreCase = true) }) item(key = "+new") {
                        Choice("Create “$name”", MaterialTheme.colorScheme.primary) { onChoose(name) }
                    }
                    items(matches) { series -> Choice(series, MaterialTheme.colorScheme.onSurface) { onChoose(series) } }
                    if (existing.isEmpty() && name.isEmpty()) item(key = "+empty") { Text("Type the name of the first series.") }
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text("Cancel") } },
        dismissButton = { if (canRemove) TextButton({ onChoose("") }) { Text("Remove series") } },
    )
}

@Composable
private fun Choice(text: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) =
    Text(text, Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp), color = color)
