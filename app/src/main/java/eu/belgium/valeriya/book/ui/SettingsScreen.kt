package eu.belgium.valeriya.book.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.belgium.valeriya.book.data.ReportRequest
import java.time.LocalDate

@Composable
fun SettingsScreen(vm: LibraryViewModel) {
    val people by vm.people.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()
    var choosingGroups by rememberSaveable { mutableStateOf(false) }
    var managingTags by rememberSaveable { mutableStateOf(false) }
    var choosingTags by rememberSaveable { mutableStateOf(false) }
    val saveReport = rememberReportSaver(vm)
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let(vm::exportTo)
    }.orToast()
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::openBackup) }.orToast()
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let(vm::exportCsv)
    }.orToast()
    val openCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::openCsv) }.orToast()

    Column(Modifier.statusBarsPadding().verticalScroll(rememberScrollState())) {
        Text("Settings", Modifier.padding(16.dp), style = MaterialTheme.typography.headlineMedium)
        if (vm.busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(vm.progress.orEmpty(), Modifier.weight(1f).padding(vertical = 8.dp))
                if (vm.canStop) TextButton(vm::stopTask) { Text("Stop") }
            }
        }

        Header("Theme")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            ThemeMode.entries.forEachIndexed { i, mode ->
                SegmentedButton(
                    selected = vm.theme.mode == mode,
                    onClick = { vm.theme.choose(mode) },
                    shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                    label = { Text(mode.label) },
                )
            }
        }

        Header("Backup")
        Entry(Icons.Outlined.FileUpload, "Full backup", "One ZIP file with all data and cover images", !vm.busy) {
            export("library-backup-${LocalDate.now()}.zip")
        }
        // File managers label files inconsistently, so the picker shows everything.
        Entry(Icons.Outlined.FileDownload, "Restore backup", "From a ZIP file, or an older JSON backup", !vm.busy) {
            openBackup(arrayOf("*/*"))
        }

        Header("Tags")
        Entry(Icons.Outlined.Sell, "Edit tags", "Add, rename, recolour or delete tags", true) { managingTags = true }

        Header("Covers")
        Entry(
            Icons.Outlined.ImageSearch,
            "Find missing covers",
            "Checks all books and adds covers from Open Library",
            !vm.busy,
            vm::findMissingCovers,
        )

        Header("PDF reports")
        Entry(Icons.Outlined.PictureAsPdf, "All items", "One list, sorted by title", !vm.busy) { saveReport(ReportRequest.AllItems) }
        Entry(Icons.Outlined.Category, "Per group", "Books, games and CDs", !vm.busy) { choosingGroups = true }
        Entry(Icons.AutoMirrored.Outlined.Label, "Per tag", "All tags, or the ones you pick", !vm.busy && tags.isNotEmpty()) {
            choosingTags = true
        }
        Text(
            "For a single item, open it and tap the PDF icon at the top.",
            Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Header("CSV")
        Entry(Icons.Outlined.TableChart, "Import CSV", "For example your Bookshelf export; you choose what each column means", !vm.busy) {
            openCsv(arrayOf("*/*"))
        }
        Entry(Icons.Outlined.GridOn, "Export CSV", "All items as a table, for a spreadsheet or another app", !vm.busy) {
            exportCsv("library-${LocalDate.now()}.csv")
        }

        if (people.isNotEmpty()) {
            Header("Remembered names")
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                people.forEach { person ->
                    InputChip(false, { vm.forgetPerson(person) }, { Text(person.name) }, trailingIcon = {
                        Icon(Icons.Default.Close, contentDescription = "Forget ${person.name}", Modifier.size(18.dp))
                    })
                }
            }
        }

        Text(
            "Your library is stored only on this phone. The internet is used for lookups and cover images, nothing else. " +
                "Uninstalling the app deletes the library, so export a backup now and then.",
            Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (managingTags) TagManagerSheet(tags, vm) { managingTags = false }
    if (choosingGroups) GroupReportDialog(saveReport) { choosingGroups = false }
    if (choosingTags) TagReportDialog(tags, saveReport) { choosingTags = false }

    vm.pendingRestore?.let { loaded ->
        AlertDialog(
            onDismissRequest = vm::cancelRestore,
            title = { Text("Restore ${loaded.backup.items.size} items and ${loaded.covers.size} covers?") },
            text = {
                Text(
                    "Merge adds the backup to your library and overwrites items that are in both.\n\n" +
                        "Replace deletes your current library first. This cannot be undone.",
                )
            },
            confirmButton = { TextButton({ vm.restore(replace = false) }) { Text("Merge") } },
            dismissButton = {
                TextButton({ vm.restore(replace = true) }) { Text("Replace", color = MaterialTheme.colorScheme.error) }
                TextButton(vm::cancelRestore) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun Header(text: String) = Text(
    text,
    Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary,
)

@Composable
private fun Entry(icon: ImageVector, title: String, text: String, enabled: Boolean, onClick: () -> Unit) = ListItem(
    headlineContent = { Text(title) },
    supportingContent = { Text(text) },
    leadingContent = { Icon(icon, contentDescription = null) },
    modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
)
