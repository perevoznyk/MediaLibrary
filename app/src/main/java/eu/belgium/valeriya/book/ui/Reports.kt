package eu.belgium.valeriya.book.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eu.belgium.valeriya.book.data.MediaType
import eu.belgium.valeriya.book.data.ReportRequest
import eu.belgium.valeriya.book.data.Tag

/** Launches another app's screen, or says so when the device has none for it. */
@Composable
fun <T> ActivityResultLauncher<T>.orToast(message: String = "No file picker available on this device"): (T) -> Unit {
    val context = LocalContext.current
    return { input ->
        try {
            launch(input)
        } catch (_: ActivityNotFoundException) {
            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
        }
    }
}

/** Returns a function that asks where to save the PDF and then creates it. */
@Composable
fun rememberReportSaver(vm: LibraryViewModel): (ReportRequest) -> Unit {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        vm.saveReport(uri)
    }.orToast()
    return { request ->
        // Kept in the view model: the activity may be recreated while the file dialog is open.
        vm.pendingReport = request
        pick(request.fileName)
    }
}

@Composable
fun GroupReportDialog(onCreate: (ReportRequest) -> Unit, onClose: () -> Unit) {
    var selected by remember { mutableStateOf(emptySet<MediaType>()) }
    ChoiceDialog("PDF per group", "Nothing selected means all groups.", { onCreate(ReportRequest.ByGroup(selected)) }, onClose) {
        MediaType.entries.forEach { type ->
            FilterChip(type in selected, { selected = selected.toggle(type) }, { Text(type.plural) })
        }
    }
}

@Composable
fun TagReportDialog(tags: List<Tag>, onCreate: (ReportRequest) -> Unit, onClose: () -> Unit) {
    var selected by remember { mutableStateOf(emptySet<String>()) }
    ChoiceDialog("PDF per tag", "Nothing selected means all tags.", { onCreate(ReportRequest.ByTag(selected)) }, onClose) {
        tags.forEach { tag -> TagChip(tag, tag.id in selected) { selected = selected.toggle(tag.id) } }
    }
}

private fun <T> Set<T>.toggle(value: T) = if (value in this) this - value else this + value

@Composable
private fun ChoiceDialog(title: String, hint: String, onCreate: () -> Unit, onClose: () -> Unit, chips: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(hint)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
            }
        },
        confirmButton = { TextButton({ onClose(); onCreate() }) { Text("Create PDF") } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    )
}
