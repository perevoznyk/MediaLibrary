package eu.belgium.valeriya.book.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.belgium.valeriya.book.data.Item
import eu.belgium.valeriya.book.data.ItemWithTags
import eu.belgium.valeriya.book.data.ItemFilter
import eu.belgium.valeriya.book.data.LibrarySort
import eu.belgium.valeriya.book.data.LibraryTab
import eu.belgium.valeriya.book.data.Ownership
import eu.belgium.valeriya.book.data.Tag
import eu.belgium.valeriya.book.data.display
import eu.belgium.valeriya.book.data.firstTag
import eu.belgium.valeriya.book.data.ratingText
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun LibraryScreen(vm: LibraryViewModel) {
    val all by vm.items.collectAsStateWithLifecycle()
    val visible by vm.visible.collectAsStateWithLifecycle()
    val filter = vm.filter
    val choices = remember(filter.choices, all) { filter.choices.knownIn(all.orEmpty()) }
    var filtering by rememberSaveable { mutableStateOf(false) }
    var borrowedTab by rememberSaveable { mutableStateOf(false) }
    var suggesting by rememberSaveable { mutableStateOf(false) }
    val loans = filter.tab == LibraryTab.LOANS
    val newOwnership = if (loans && borrowedTab) Ownership.BORROWED else Ownership.MINE
    val scan = rememberBarcodeScanner(itemCodes = true) { vm.startScanned(it, newOwnership) }

    Column(Modifier.imePadding()) {
        LibraryTabs(
            selected = filter.tab,
            loanCount = all.orEmpty().count { it.item.isLent || it.item.isBorrowed },
            onSelect = vm::setTab,
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val shown = visible?.first
            when {
                shown == null -> Unit // the local database answers within a few frames
                loans -> LoansContent(shown, borrowedTab, { borrowedTab = it }, vm)
                shown.isEmpty() && (filter.query.isNotBlank() || choices.count > 0) ->
                    EmptyState("Nothing matches", if (choices.count > 0) "Change or clear the filter, or try another search." else "Try another search.")
                shown.isEmpty() ->
                    EmptyState("Nothing here yet", "Scan a barcode or tap + to add an item, or bring over your Bookshelf export in Settings.")
                else -> CoverGrid(shown, visible?.second ?: vm.sort, vm::startEdit)
            }
        }
        // Search, tags and + sit at the bottom, within reach of the thumb.
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.padding(vertical = 8.dp)) {
                if (!loans) ListOptionsBar(choices.count, vm, { suggesting = true }) { filtering = true }
                Row(
                    Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SearchField(filter.query, vm::setQuery, Modifier.weight(1f))
                    FilledTonalIconButton(scan, Modifier.size(52.dp)) {
                        Icon(Icons.Outlined.QrCodeScanner, contentDescription = "Add by scanning a barcode or shared QR code")
                    }
                    FloatingActionButton(
                        onClick = { vm.startNew(newOwnership) },
                        elevation = FloatingActionButtonDefaults.bottomAppBarFabElevation(),
                    ) { Icon(Icons.Default.Add, contentDescription = "Add item") }
                }
            }
        }
    }

    if (suggesting) {
        SuggestSheet(all.orEmpty(), onOpen = { suggesting = false; vm.startEdit(it) }) { suggesting = false }
    }
    if (filtering) {
        FilterSheet(choices, all.orEmpty().filter { !it.item.isArchived }, visible?.first.orEmpty().size, vm::setChoices) { filtering = false }
    }
}

@Composable
private fun LibraryTabs(selected: LibraryTab, loanCount: Int, onSelect: (LibraryTab) -> Unit) {
    PrimaryTabRow(selectedTabIndex = selected.ordinal) {
        LibraryTab.entries.forEach { tab ->
            Tab(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Row(
                    Modifier.height(48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(tab.label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    if (tab == LibraryTab.LOANS && loanCount > 0) {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) { Text("$loanCount") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, modifier: Modifier) {
    val focus = LocalFocusManager.current
    TextField(
        value = query,
        onValueChange = onChange,
        modifier = modifier,
        placeholder = { Text("Search", maxLines = 1) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton({ onChange("") }) { Icon(Icons.Default.Close, contentDescription = "Clear search") }
            }
        },
        singleLine = true,
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
    )
}

@Composable
private fun ListOptionsBar(filterCount: Int, vm: LibraryViewModel, onSuggest: () -> Unit, onFilter: () -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "sort") { SortChip(vm.sort, vm::sortBy) }
        item(key = "filter") {
            FilterChip(filterCount > 0, onFilter, { Text(if (filterCount > 0) "Filter ($filterCount)" else "Filter") }, leadingIcon = {
                Icon(Icons.Outlined.FilterList, contentDescription = null, Modifier.size(18.dp))
            })
        }
        if (filterCount > 0) item(key = "clear") {
            AssistChip({ vm.setChoices(ItemFilter()) }, { Text("Clear") }, leadingIcon = {
                Icon(Icons.Default.Close, contentDescription = null, Modifier.size(18.dp))
            })
        }
        if (vm.filter.tab == LibraryTab.ALL || vm.filter.tab == LibraryTab.BOOKS) item(key = "suggest") {
            AssistChip(onClick = onSuggest, label = { Text("Read next") }, leadingIcon = {
                Icon(Icons.Outlined.Lightbulb, contentDescription = null, Modifier.size(18.dp))
            })
        }
    }
}

@Composable
private fun SortChip(sort: LibrarySort, onSort: (LibrarySort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        AssistChip(onClick = { open = true }, label = { Text(sort.short) }, leadingIcon = {
            Icon(Icons.AutoMirrored.Outlined.Sort, contentDescription = "Sorted by", Modifier.size(18.dp))
        })
        DropdownMenu(open, { open = false }) {
            LibrarySort.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    leadingIcon = { RadioButton(selected = option == sort, onClick = null) },
                    onClick = { open = false; onSort(option) },
                )
            }
        }
    }
}

@Composable
fun TagChip(tag: Tag, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(tag.name, maxLines = 1) },
        leadingIcon = { ColorDot(tag.color) },
    )
}

@Composable
private fun CoverGrid(entries: List<ItemWithTags>, sort: LibrarySort, onOpen: (ItemWithTags) -> Unit) {
    // A new order starts at the top.
    val state = rememberSaveable(sort, saver = LazyGridState.Saver) { LazyGridState() }
    LazyVerticalGrid(
        state = state,
        columns = GridCells.Adaptive(minSize = 100.dp),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(entries, key = { it.item.id }) { entry -> GridCard(entry, sort) { onOpen(entry) } }
    }
}

@Composable
private fun GridCard(entry: ItemWithTags, sort: LibrarySort, onClick: () -> Unit) {
    val item = entry.item
    Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "Edit", onClick = onClick)) {
        Box {
            Cover(item, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)))
            LoanBadge(item, Modifier.align(Alignment.TopEnd))
        }
        Text(
            item.title,
            Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            Modifier.padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                sortedValue(entry, sort),
                Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            entry.tags.take(4).forEach { ColorDot(it.color, Modifier.size(8.dp)) }
        }
    }
}

/** Shows what the grid is sorted by, or else the status. */
private fun sortedValue(entry: ItemWithTags, sort: LibrarySort): String = with(entry.item) {
    when (sort) {
        LibrarySort.AUTHOR -> creator
        LibrarySort.TAG -> entry.firstTag?.name.orEmpty()
        LibrarySort.YEAR -> year?.toString().orEmpty()
        LibrarySort.RATING -> if (rating > 0) ratingText else ""
        LibrarySort.NEWEST, LibrarySort.STATUS -> ""
    }.ifEmpty { status.label(type, ownership) }
}

@Composable
private fun LoanBadge(item: Item, modifier: Modifier) {
    val (text, background, foreground) = when {
        item.isLent -> Triple("Lent", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
        item.isBorrowed -> Triple("Borrowed", MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.onTertiary)
        else -> return
    }
    val spoken = if (item.isLent) "Lent to ${item.person}" else "Borrowed from ${item.person}"
    Text(
        text,
        modifier
            .background(background, RoundedCornerShape(topEnd = 8.dp, bottomStart = 8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .semantics { contentDescription = spoken },
        color = foreground,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
    )
}

private val Item.person get() = loanPerson.ifBlank { "someone" }

@Composable
private fun LoansContent(
    entries: List<ItemWithTags>,
    borrowedTab: Boolean,
    onSwitch: (Boolean) -> Unit,
    vm: LibraryViewModel,
) {
    val lent = entries.filter { it.item.isLent }.sortedBy { it.item.loanDate }
    val borrowed = entries.filter { it.item.isBorrowed }.sortedBy { it.item.loanDate }
    val givenBack = entries.filter { it.item.isArchived }.sortedByDescending { it.item.gaveBackOn }
    var showHistory by rememberSaveable { mutableStateOf(false) }

    Column {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(12.dp)) {
            listOf("Lent Out (${lent.size})" to false, "Borrowed (${borrowed.size})" to true).forEachIndexed { i, (label, value) ->
                SegmentedButton(
                    selected = borrowedTab == value,
                    onClick = { onSwitch(value) },
                    shape = SegmentedButtonDefaults.itemShape(i, 2),
                    icon = {},
                ) { Text(label) }
            }
        }
        val active = if (borrowedTab) borrowed else lent
        val history = if (borrowedTab) givenBack else emptyList()
        if (active.isEmpty() && history.isEmpty()) {
            val searching = vm.filter.query.isNotBlank()
            EmptyState(
                if (searching) "No loan matches" else if (borrowedTab) "Nothing borrowed" else "Nothing lent out",
                if (searching) "Try another search."
                else if (borrowedTab) "Tap + to add something you borrowed." else "Open an item and switch on “Lent out”.",
            )
        } else LazyColumn(contentPadding = PaddingValues(bottom = 12.dp)) {
            items(active, key = { it.item.id }) { entry ->
                LoanRow(entry, vm::startEdit) {
                    FilledTonalButton(
                        onClick = { if (borrowedTab) vm.gaveBack(entry) else vm.markReturned(entry) },
                        contentPadding = PaddingValues(horizontal = 14.dp),
                    ) { Text(if (borrowedTab) "Gave Back" else "Mark Returned") }
                }
            }
            if (history.isNotEmpty()) {
                item(key = "history") {
                    Row(
                        Modifier.fillMaxWidth().clickable { showHistory = !showHistory }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Given back (${history.size})", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        Icon(
                            if (showHistory) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (showHistory) "Hide" else "Show",
                        )
                    }
                }
                if (showHistory) items(history, key = { it.item.id }) { LoanRow(it, vm::startEdit) {} }
            }
        }
    }
}

@Composable
private fun LoanRow(entry: ItemWithTags, onOpen: (ItemWithTags) -> Unit, action: @Composable () -> Unit) {
    val item = entry.item
    Column(Modifier.clickable(onClickLabel = "Edit") { onOpen(entry) }) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(item, Modifier.width(52.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp)), showTitle = false)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    if (item.isLent) "To ${item.person}" else "From ${item.person}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    item.gaveBackOn?.let { "Gave back ${it.display()}" } ?: item.loanDate?.let { "${it.display()} · ${daysAgo(it)}" }.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            action()
        }
        HorizontalDivider(Modifier.padding(start = 80.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

private fun daysAgo(date: LocalDate): String = when (val days = ChronoUnit.DAYS.between(date, LocalDate.now())) {
    0L -> "today"
    1L -> "1 day"
    else -> "$days days"
}
