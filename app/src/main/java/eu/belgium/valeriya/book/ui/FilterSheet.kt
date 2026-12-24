package eu.belgium.valeriya.book.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.belgium.valeriya.book.data.FilterOption
import eu.belgium.valeriya.book.data.ItemFilter
import eu.belgium.valeriya.book.data.ItemWithTags
import eu.belgium.valeriya.book.data.RatingFilter
import eu.belgium.valeriya.book.data.filterOptions

private class Picker(val title: String, val options: List<FilterOption>, val selected: Set<String>, val change: (Set<String>) -> ItemFilter)

/** Every change shows in the library at once. */
@Composable
fun FilterSheet(filter: ItemFilter, items: List<ItemWithTags>, resultCount: Int, onChange: (ItemFilter) -> Unit, onClose: () -> Unit) {
    val options = remember(items) { filterOptions(items) }
    var picking by remember { mutableStateOf<Picker?>(null) }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Filter", Modifier.weight(1f).padding(vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
            if (filter.count > 0) TextButton({ onChange(ItemFilter()) }) { Text("Clear all") }
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            listOf(
                Picker("Author", options.authors, filter.authors) { filter.copy(authors = it) },
                Picker("Tag", options.tags, filter.tagIds) { filter.copy(tagIds = it) },
                Picker("Series", options.series, filter.series) { filter.copy(series = it) },
            ).forEach { picker -> PickerRow(picker) { picking = picker } }
            if (filter.tagIds.size > 1) {
                Row(
                    Modifier.fillMaxWidth().clickable { onChange(filter.copy(matchAllTags = !filter.matchAllTags)) }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Only items with all these tags", Modifier.weight(1f))
                    Switch(filter.matchAllTags, { onChange(filter.copy(matchAllTags = it)) })
                }
            }
            Title("Status")
            Chips {
                options.statuses.forEach { (status, label) ->
                    val selected = status in filter.statuses
                    FilterChip(selected, {
                        onChange(filter.copy(statuses = if (selected) filter.statuses - status else filter.statuses + status))
                    }, { Text(label) })
                }
            }
            Title("Rating")
            Chips {
                RatingFilter.entries.forEach { rating ->
                    val selected = rating == filter.rating
                    FilterChip(selected, { onChange(filter.copy(rating = rating.takeUnless { selected })) }, { Text(rating.label) })
                }
            }
        }
        Button(onClose, Modifier.fillMaxWidth().padding(16.dp)) { Text(if (resultCount == 1) "Show 1 item" else "Show $resultCount items") }
    }
    picking?.let { ChoiceSheet(it.title, it.options, it.selected, onSave = { keys -> onChange(it.change(keys)) }, onClose = { picking = null }) }
}

@Composable
private fun Title(text: String) = Text(
    text,
    Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun Chips(content: @Composable () -> Unit) =
    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
private fun PickerRow(picker: Picker, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(picker.title, style = MaterialTheme.typography.titleMedium)
        Text(
            picker.options.filter { it.key in picker.selected }.joinToString { it.label }.ifEmpty { "Any" },
            Modifier.weight(1f),
            color = if (picker.selected.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}
