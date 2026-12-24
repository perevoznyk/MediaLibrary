package eu.belgium.valeriya.book.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StarHalf
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.belgium.valeriya.book.data.Item
import eu.belgium.valeriya.book.data.ItemWithTags
import eu.belgium.valeriya.book.data.LookupResult
import eu.belgium.valeriya.book.data.MediaType
import eu.belgium.valeriya.book.data.Ownership
import eu.belgium.valeriya.book.data.ReportRequest
import eu.belgium.valeriya.book.data.Status
import eu.belgium.valeriya.book.data.Tag
import eu.belgium.valeriya.book.data.hasOwnPhoto
import eu.belgium.valeriya.book.data.display
import eu.belgium.valeriya.book.data.fold
import eu.belgium.valeriya.book.data.seriesKey
import eu.belgium.valeriya.book.data.shareText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun EditSheet(draft: Draft, vm: LibraryViewModel) {
    val item = draft.item
    val tags by vm.tags.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    val seriesNames = remember(items) {
        items.orEmpty().map { it.item.series }.filter(String::isNotBlank).distinctBy(::seriesKey).sortedBy(::fold)
    }
    val context = LocalContext.current
    val saveReport = rememberReportSaver(vm)
    val scan = rememberBarcodeScanner(onCode = vm::scannedIntoDraft)
    var sharing by remember { mutableStateOf(false) }
    var showingQr by rememberSaveable { mutableStateOf(false) }
    var choosingTags by rememberSaveable { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = vm::closeDraft,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(vm::closeDraft) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back without saving")
            }
            Text(
                if (draft.isNew) "Add item" else "Edit item",
                Modifier.weight(1f).padding(vertical = 8.dp),
                style = MaterialTheme.typography.titleLarge,
            )
            if (item.title.isNotBlank()) {
                Box {
                    IconButton({ sharing = true }) { Icon(Icons.Outlined.Share, contentDescription = "Share this item") }
                    DropdownMenu(sharing, { sharing = false }) {
                        DropdownMenuItem(
                            text = { Text("Share as text") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Notes, contentDescription = null) },
                            onClick = {
                                sharing = false
                                context.shareText(item.title.trim(), item.normalized().shareText())
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Show QR code") },
                            leadingIcon = { Icon(Icons.Outlined.QrCode2, contentDescription = null) },
                            onClick = { sharing = false; showingQr = true },
                        )
                    }
                }
                IconButton(
                    {
                        val entry = ItemWithTags(item.normalized(), tags.filter { it.id in draft.tagIds })
                        saveReport(ReportRequest.SingleItem(entry))
                    },
                    enabled = !vm.busy,
                ) { Icon(Icons.Outlined.PictureAsPdf, contentDescription = "Save this item as PDF") }
            }
            if (!draft.isNew) {
                IconButton(vm::deleteDraft) { Icon(Icons.Outlined.Delete, contentDescription = "Delete item") }
            }
        }
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Segments(MediaType.entries, item.type, { it.label }, vm::setType)
            Segments(Ownership.entries, item.ownership, { it.label }) { o ->
                vm.updateItem {
                    it.copy(
                        ownership = o,
                        // The person and date describe a different kind of loan now.
                        loanPerson = if (o == it.ownership) it.loanPerson else "",
                        loanDate = if (o == it.ownership) it.loanDate else null,
                        lentOut = it.lentOut && o == Ownership.MINE,
                        gaveBackOn = it.gaveBackOn.takeIf { o == Ownership.BORROWED },
                        status = if (o == Ownership.BORROWED && it.status == Status.WISHLIST) it.type.statuses.first() else it.status,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Cover(
                    item,
                    Modifier.width(84.dp).padding(top = 8.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)),
                    showTitle = false,
                    preview = vm.coverChanged,
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Field("Title *", item.title, capitalization = KeyboardCapitalization.Sentences) { v ->
                        vm.updateItem { it.copy(title = v) }
                    }
                    Field(item.type.creatorLabel, item.creator, capitalization = KeyboardCapitalization.Words) { v ->
                        vm.updateItem { it.copy(creator = v) }
                    }
                }
            }
            CoverActions(item, vm)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Field("Year", item.year?.toString().orEmpty(), Modifier.width(96.dp), KeyboardType.Number) { v ->
                    vm.updateItem { it.copy(year = v.filter(Char::isDigit).take(4).toIntOrNull()) }
                }
                if (item.type != MediaType.GAME) {
                    // Text keyboard for ISBNs: old ones can end in X.
                    Field(
                        if (item.type == MediaType.BOOK) "ISBN" else "Barcode",
                        item.isbn,
                        keyboard = if (item.type == MediaType.BOOK) KeyboardType.Ascii else KeyboardType.Number,
                        trailing = {
                            IconButton({ vm.keepDraft(); scan() }) { Icon(Icons.Outlined.QrCodeScanner, contentDescription = "Scan barcode") }
                        },
                    ) { v -> vm.updateItem { it.copy(isbn = v) } }
                }
            }
            if (item.type != MediaType.GAME) LookupSection(item, vm)

            Section("Status")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item.type.statuses.filter { it != Status.WISHLIST || item.ownership == Ownership.MINE }.forEach { s ->
                    FilterChip(item.status == s, { vm.setStatus(s) }, { Text(s.label(item.type, item.ownership)) })
                }
            }
            if (item.status == Status.FINISHED) {
                DateButton("Finished on", item.finishedOn) { d -> vm.updateItem { it.copy(finishedOn = d) } }
            }

            LoanSection(item, vm)

            TagLine(tags.filter { it.id in draft.tagIds }) { choosingTags = true }

            Section("Series")
            SeriesField(item.series, item.volume, seriesNames) { name, volume ->
                vm.updateItem { it.copy(series = name, volume = volume) }
            }

            Section("Rating")
            RatingBar(item.rating) { r -> vm.updateItem { it.copy(rating = r) } }

            if (!item.hasOwnPhoto) Field("Cover image URL", item.coverUrl, keyboard = KeyboardType.Uri) { v -> vm.updateItem { it.copy(coverUrl = v) } }
            NoteField(item.note) { v -> vm.updateItem { it.copy(note = v) } }
        }
        Button(
            onClick = vm::saveDraft,
            enabled = item.title.isNotBlank(),
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) { Text("Save") }
    }

    if (showingQr) QrDialog(item) { showingQr = false }

    if (choosingTags) {
        TagChoiceSheet(tags, draft.tagIds, vm, onSave = { ids -> vm.updateDraft { it.copy(tagIds = ids) } }) { choosingTags = false }
    }
}

/** One line, however many tags there are: it scrolls sideways. */
@Composable
private fun TagLine(tags: List<Tag>, onEdit: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (tags.isEmpty()) Text("No tags", color = MaterialTheme.colorScheme.onSurfaceVariant)
            tags.forEach { tag ->
                ColorDot(tag.color)
                Text(tag.name, Modifier.padding(end = 6.dp), maxLines = 1)
            }
        }
        OutlinedButton(onEdit) { Text("Choose tags") }
    }
}

@Composable
private fun Section(text: String) =
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun <T> Segments(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                icon = {},
            ) { Text(label(option)) }
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    keyboard: KeyboardType = KeyboardType.Text,
    trailing: (@Composable () -> Unit)? = null,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier,
        label = { Text(label, maxLines = 1) },
        trailingIcon = trailing,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, capitalization = capitalization),
    )
}

@Composable
private fun LookupSection(item: Item, vm: LibraryViewModel) {
    val state = vm.lookup
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(vm::runLookup, Modifier.fillMaxWidth(), enabled = state != LookupState.Loading) {
            if (state == LookupState.Loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Icon(Icons.Default.Search, contentDescription = null, Modifier.size(18.dp))
            Text(
                "Lookup by " + when {
                    item.isbn.isBlank() -> "title"
                    item.type == MediaType.BOOK -> "ISBN"
                    else -> "barcode"
                },
                Modifier.padding(start = 8.dp),
            )
        }
        when (state) {
            is LookupState.Failed -> Text(state.message, color = MaterialTheme.colorScheme.error)
            is LookupState.Results -> Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(12.dp),
            ) {
                Column {
                    Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Tap the right one", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                        TextButton(vm::clearLookup) { Text("Close") }
                    }
                    state.results.forEach { LookupRow(it, item.type) { vm.applyLookup(it) } }
                }
            }
            else -> Unit
        }
    }
}

@Composable
private fun LookupRow(result: LookupResult, type: MediaType, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(
            Item(type = type, title = result.title, coverUrl = result.coverUrl),
            Modifier.width(40.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(4.dp)),
            showTitle = false,
            preview = true,
        )
        Column(Modifier.padding(start = 12.dp)) {
            Text(result.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(result.creator.ifEmpty { null }, result.year?.toString()).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LoanSection(item: Item, vm: LibraryViewModel) {
    val today = LocalDate.now()
    if (item.ownership == Ownership.MINE) {
        // Something on the wishlist cannot be lent out.
        if (item.status == Status.WISHLIST) return
        SwitchRow("Lent out", item.lentOut) { on ->
            vm.updateItem { it.copy(lentOut = on, loanDate = if (on) it.loanDate ?: today else null) }
        }
        if (!item.lentOut) return
        PersonPicker("Lent to", item, vm)
        DateButton("Since", item.loanDate) { d -> vm.updateItem { it.copy(loanDate = d) } }
    } else {
        PersonPicker("Borrowed from", item, vm)
        DateButton("Since", item.loanDate ?: today) { d -> vm.updateItem { it.copy(loanDate = d) } }
        SwitchRow("I still have it", item.gaveBackOn == null) { on ->
            vm.updateItem { it.copy(gaveBackOn = if (on) null else today) }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked, onChange)
    }
}

@Composable
private fun PersonPicker(label: String, item: Item, vm: LibraryViewModel) {
    val people by vm.people.collectAsStateWithLifecycle()
    // Once there are names to tap, the text field only appears for a new one.
    var typing by rememberSaveable(item.id) { mutableStateOf(false) }
    val known = people.any { it.name.equals(item.loanPerson, ignoreCase = true) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Section(label)
        if (people.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            people.forEach { person ->
                FilterChip(
                    selected = !typing && person.name.equals(item.loanPerson, ignoreCase = true),
                    onClick = { typing = false; vm.updateItem { it.copy(loanPerson = person.name) } },
                    label = { Text(person.name) },
                )
            }
            AssistChip({ typing = true; vm.updateItem { it.copy(loanPerson = "") } }, { Text("Someone else") }, leadingIcon = {
                Icon(Icons.Default.Add, contentDescription = null, Modifier.size(18.dp))
            })
        }
        if (typing || people.isEmpty() || (item.loanPerson.isNotBlank() && !known)) {
            Field("Name", item.loanPerson, capitalization = KeyboardCapitalization.Words) { v ->
                typing = true
                vm.updateItem { it.copy(loanPerson = v) }
            }
        }
    }
}

@Composable
private fun DateButton(label: String, date: LocalDate?, onPick: (LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        TextButton({ open = true }) {
            Icon(Icons.Outlined.CalendarToday, contentDescription = null, Modifier.size(18.dp))
            Text(date?.display() ?: "Pick a date", Modifier.padding(start = 8.dp))
        }
    }
    if (open) {
        // The picker works in UTC midnights.
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (date ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    open = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton({ open = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}

/** Tap a star for a full rating, tap the same star again for a half, and once more to clear it. */
@Composable
private fun RatingBar(rating: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        for (star in 1..5) {
            IconButton({
                onChange(
                    when (rating) {
                        star.toFloat() -> star - 0.5f
                        star - 0.5f -> 0f
                        else -> star.toFloat()
                    },
                )
            }) {
                Icon(
                    when {
                        rating >= star -> Icons.Default.Star
                        rating >= star - 0.5f -> Icons.AutoMirrored.Filled.StarHalf
                        else -> Icons.Outlined.StarOutline
                    },
                    contentDescription = "$star stars",
                    tint = if (rating >= star - 0.5f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        if (rating > 0) Text("$rating", Modifier.padding(start = 8.dp))
    }
}

/** Opens Android's share sheet. */
private fun Context.shareText(subject: String, text: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, subject)
        .putExtra(Intent.EXTRA_TEXT, text)
    startActivity(Intent.createChooser(send, null))
}

@Composable
private fun NoteField(note: String, onChange: (String) -> Unit) {
    val context = LocalContext.current
    var cleared by rememberSaveable { mutableStateOf("") }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = note,
            onValueChange = onChange,
            modifier = Modifier.weight(1f),
            label = { Text("Note") },
            minLines = 3,
            maxLines = 6,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Column(Modifier.padding(top = 8.dp)) {
            IconButton({ context.copyNote(note) }, enabled = note.isNotBlank()) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy note")
            }
            if (note.isEmpty() && cleared.isNotEmpty()) {
                IconButton({ onChange(cleared); cleared = "" }) {
                    Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo clearing the note")
                }
            } else {
                IconButton({ cleared = note; onChange("") }, enabled = note.isNotEmpty()) {
                    Icon(Icons.AutoMirrored.Outlined.Backspace, contentDescription = "Clear note")
                }
            }
        }
    }
}

private fun Context.copyNote(note: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Note", note))
    // Newer Android versions show their own confirmation.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(this, "Note copied", Toast.LENGTH_SHORT).show()
}
