package eu.belgium.valeriya.book.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.belgium.valeriya.book.data.Csv
import eu.belgium.valeriya.book.data.CsvField
import eu.belgium.valeriya.book.data.CsvOptions
import eu.belgium.valeriya.book.data.CsvTable
import eu.belgium.valeriya.book.data.Item
import eu.belgium.valeriya.book.data.MediaType
import eu.belgium.valeriya.book.data.display

@Composable
fun CsvImportScreen(table: CsvTable, onCancel: () -> Unit, onImport: (CsvOptions, Boolean) -> Unit) {
    var options by remember(table) {
        val mapping = Csv.guessMapping(table.header)
        mutableStateOf(CsvOptions(mapping, flipNames = Csv.looksFlipped(table, mapping[CsvField.CREATOR])))
    }
    var skipDuplicates by remember { mutableStateOf(true) }
    val preview = remember(table, options) { Csv.convert(table, options) }
    val titleMapped = CsvField.TITLE in options.mapping

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Import CSV") },
                navigationIcon = {
                    IconButton(onCancel) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cancel import") }
                },
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Button(
                    onClick = { onImport(options, skipDuplicates) },
                    enabled = preview.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                ) { Text(if (titleMapped) "Import ${preview.size} items" else "Choose the title column first") }
            }
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Check the preview, then adjust the columns below if something is in the wrong place.")
                    preview.take(3).forEach { (item, tags) -> PreviewCard(item, tags) }
                    Text(
                        if (CsvField.TYPE in options.mapping) "Items without a media type are" else "These items are",
                        Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        MediaType.entries.forEachIndexed { i, type ->
                            SegmentedButton(
                                selected = options.defaultType == type,
                                onClick = { options = options.copy(defaultType = type) },
                                shape = SegmentedButtonDefaults.itemShape(i, MediaType.entries.size),
                                icon = {},
                            ) { Text(type.plural) }
                        }
                    }
                }
                CheckRow("Turn “Fawcett, Heather” into “Heather Fawcett”", options.flipNames) {
                    options = options.copy(flipNames = it)
                }
                CheckRow("Skip items that are already in my library", skipDuplicates) { skipDuplicates = it }
                HorizontalDivider()
            }
            items(CsvField.entries) { field ->
                MappingRow(field, table, options.mapping[field]) { column ->
                    options = options.copy(
                        mapping = if (column == null) options.mapping - field else options.mapping + (field to column),
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewCard(item: Item, tags: List<String>) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(
                    item.creator.ifEmpty { null },
                    item.year?.toString(),
                    item.status.label(item.type, item.ownership),
                    item.finishedOn?.let { "finished ${it.display()}" },
                    item.rating.takeIf { it > 0 }?.let { "$it ★" },
                    item.loanPerson.ifEmpty { null }?.let { if (item.isLent) "lent to $it" else "borrowed from $it" },
                    tags.ifEmpty { null }?.joinToString(prefix = "tags: "),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onChange)
        Text(label)
    }
}

@Composable
private fun MappingRow(field: CsvField, table: CsvTable, column: Int?, onSelect: (Int?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(field.label, Modifier.weight(1f))
        Box(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    column?.let { table.header[it] } ?: "Not used",
                    Modifier.weight(1f),
                    color = if (column == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(open, { open = false }) {
                DropdownMenuItem({ Text("Not used") }, { onSelect(null); open = false })
                table.header.forEachIndexed { i, name ->
                    // An example value tells similar columns apart.
                    val sample = remember(table) { table.rows.firstNotNullOfOrNull { it.getOrNull(i)?.trim()?.ifEmpty { null } } }
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(name)
                                if (sample != null) Text(
                                    sample.take(40),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        },
                        onClick = { onSelect(i); open = false },
                    )
                }
            }
        }
    }
}
