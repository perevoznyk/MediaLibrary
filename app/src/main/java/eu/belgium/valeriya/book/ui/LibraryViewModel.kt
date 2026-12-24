package eu.belgium.valeriya.book.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import eu.belgium.valeriya.book.LibraryApp
import eu.belgium.valeriya.book.PdfReport
import eu.belgium.valeriya.book.importPhoto
import eu.belgium.valeriya.book.data.Backup
import eu.belgium.valeriya.book.data.BackupItem
import eu.belgium.valeriya.book.data.BackupZip
import eu.belgium.valeriya.book.data.Csv
import eu.belgium.valeriya.book.data.CsvOptions
import eu.belgium.valeriya.book.data.CsvTable
import eu.belgium.valeriya.book.data.Goal
import eu.belgium.valeriya.book.data.Item
import eu.belgium.valeriya.book.data.ItemQr
import eu.belgium.valeriya.book.data.ItemFilter
import eu.belgium.valeriya.book.data.ItemWithTags
import eu.belgium.valeriya.book.data.LibraryFilter
import eu.belgium.valeriya.book.data.LibrarySort
import eu.belgium.valeriya.book.data.LibraryTab
import eu.belgium.valeriya.book.data.LoadedBackup
import eu.belgium.valeriya.book.data.LookupResult
import eu.belgium.valeriya.book.data.LookupService
import eu.belgium.valeriya.book.data.MediaType
import eu.belgium.valeriya.book.data.OWN_PHOTO
import eu.belgium.valeriya.book.data.Ownership
import eu.belgium.valeriya.book.data.Person
import eu.belgium.valeriya.book.data.ReportRequest
import eu.belgium.valeriya.book.data.Status
import eu.belgium.valeriya.book.data.Tag
import eu.belgium.valeriya.book.data.fillSeries
import eu.belgium.valeriya.book.data.filterItems
import eu.belgium.valeriya.book.data.hasOwnPhoto
import eu.belgium.valeriya.book.data.sortItems
import eu.belgium.valeriya.book.data.reportSections
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.UnknownHostException
import java.time.LocalDate
import java.util.UUID

@Serializable
data class Draft(val item: Item, val tagIds: Set<String> = emptySet(), val isNew: Boolean = true)

sealed interface LookupState {
    data object Idle : LookupState
    data object Loading : LookupState
    data class Results(val results: List<LookupResult>) : LookupState
    data class Failed(val message: String) : LookupState
}

sealed interface CoverSearch {
    data object Closed : CoverSearch
    data object Loading : CoverSearch
    data class Found(val urls: List<String>) : CoverSearch
    data class Failed(val message: String) : CoverSearch
}

class UiMessage(val text: String, val action: String? = null, val onAction: () -> Unit = {})

class LibraryViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val dao = (app as LibraryApp).database.dao()
    private val lookupService = (app as LibraryApp).lookup
    private val covers = (app as LibraryApp).covers
    private val preferences = (app as LibraryApp).preferences
    val theme = (app as LibraryApp).theme

    init {
        // Once per start: drop the covers of items that were deleted or got another cover.
        viewModelScope.launch {
            val used = dao.items().map { it.item.coverUrl }
            withContext(Dispatchers.IO) { covers.prune(used) }
        }
    }

    private fun <T> Flow<T>.state(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    /** null while the database is still loading. */
    val items: StateFlow<List<ItemWithTags>?> = dao.observeItems().state(null)
    val tags: StateFlow<List<Tag>> = dao.observeTags().state(emptyList())
    val people: StateFlow<List<Person>> = dao.observePeople().state(emptyList())
    val goals: StateFlow<List<Goal>> = dao.observeGoals().state(emptyList())

    var filter by mutableStateOf(LibraryFilter(choices = ItemFilter.parse(preferences.getString(FILTER, null))))
        private set

    var sort by mutableStateOf(LibrarySort.entries.find { it.name == preferences.getString(SORT, null) } ?: LibrarySort.NEWEST)
        private set

    /** Remembered for the next time the app starts. */
    fun sortBy(new: LibrarySort) {
        sort = new
        preferences.edit().putString(SORT, new.name).apply()
    }

    /** The items to show, with the order they are in. */
    val visible: StateFlow<Pair<List<ItemWithTags>, LibrarySort>?> =
        combine(dao.observeItems(), snapshotFlow { filter to sort }) { items, (filter, sort) ->
            sortItems(filterItems(items, filter), sort) to sort
        }.flowOn(Dispatchers.Default).state(null)

    private val messageChannel = Channel<UiMessage>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()
    private fun say(message: UiMessage) { messageChannel.trySend(message) }

    // --- Library ---------------------------------------------------------------------------

    fun setTab(tab: LibraryTab) { filter = filter.copy(tab = tab) }
    fun setQuery(query: String) { filter = filter.copy(query = query) }

    /** Remembered for the next time the app starts. */
    fun setChoices(choices: ItemFilter) {
        filter = filter.copy(choices = choices)
        preferences.edit().putString(FILTER, choices.toJson()).apply()
    }

    // --- Tags ------------------------------------------------------------------------------

    /** Creates or updates a tag. Calls [onSaved] on success or reports the problem through [onError]. */
    fun saveTag(tag: Tag, onSaved: (Tag) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            val clean = tag.copy(name = tag.name.trim())
            val existing = dao.tagByName(clean.name)
            when {
                clean.name.isEmpty() -> onError("Enter a name")
                existing != null && existing.id != clean.id -> onError("This tag already exists")
                else -> { dao.upsertTag(clean); onSaved(clean) }
            }
        }
    }

    fun deleteTag(tag: Tag) {
        setChoices(filter.choices.copy(tagIds = filter.choices.tagIds - tag.id))
        draft?.let { draft = it.copy(tagIds = it.tagIds - tag.id) }
        viewModelScope.launch { dao.deleteTag(tag.id) }
    }

    // --- Add / edit sheet --------------------------------------------------------------------

    var draft by mutableStateOf<Draft?>(null)
        private set
    private var original: Draft? = null

    /** An unchanged cover is shown from the phone, so it also works offline. */
    val coverChanged get() = draft?.item?.coverUrl != original?.item?.coverUrl
    var lookup by mutableStateOf<LookupState>(LookupState.Idle)
        private set
    private var lookupJob: Job? = null

    init {
        // Android may close this app while the camera is open; pick up where the user left off.
        saved.get<String>(DRAFT)?.let { json ->
            val (before, current) = Json.decodeFromString<List<Draft>>(json)
            original = before
            draft = current
        }
    }

    /** Call before leaving for another app, such as the camera. */
    fun keepDraft() {
        saved[DRAFT] = Json.encodeToString(listOf(original ?: return, draft ?: return))
    }

    fun startNew(ownership: Ownership = Ownership.MINE) {
        val type = filter.tab.type ?: MediaType.BOOK
        open(Draft(Item(type = type, status = type.statuses.first(), ownership = ownership)))
    }

    fun startEdit(entry: ItemWithTags) =
        open(Draft(entry.item, entry.tags.mapTo(mutableSetOf()) { it.id }, isNew = false))

    /** Adds a scanned item, or opens it when it is already in the library. */
    fun startScanned(code: String, ownership: Ownership) {
        viewModelScope.launch {
            val shared = try {
                if (ItemQr.isItem(code)) ItemQr.decode(code) else null
            } catch (e: IllegalArgumentException) {
                say(UiMessage(e.message.orEmpty()))
                return@launch
            }
            val normal = LookupService.normalCode(shared?.isbn ?: code)
            if (shared == null && normal == null) {
                say(UiMessage("This code is not a book, a CD or a shared item"))
                return@launch
            }
            val existing = dao.items().firstOrNull { (item) ->
                (normal != null && LookupService.normalCode(item.isbn) == normal) ||
                    (shared != null && duplicateKey(item) == duplicateKey(shared))
            }
            if (existing != null) {
                startEdit(existing)
                say(UiMessage("Already in your library"))
                return@launch
            }
            if (shared != null) {
                open(Draft(shared.copy(ownership = ownership)))
                return@launch
            }
            val type = when {
                LookupService.isIsbn(code) -> MediaType.BOOK
                filter.tab == LibraryTab.GAMES -> MediaType.GAME
                else -> MediaType.CD
            }
            open(Draft(Item(type = type, status = type.statuses.first(), ownership = ownership, isbn = code)))
            if (type != MediaType.GAME) runLookup(applySingle = true)
        }
    }

    fun scannedIntoDraft(code: String) {
        updateItem { it.copy(isbn = code) }
        runLookup(applySingle = true)
    }

    private fun open(new: Draft) {
        original = new
        draft = new
        clearLookup()
    }

    fun updateDraft(change: (Draft) -> Draft) { draft = draft?.let(change) }

    fun updateItem(change: (Item) -> Item) = updateDraft { it.copy(item = change(it.item)) }

    fun setStatus(status: Status) = updateItem {
        val finishedOn = if (status == Status.FINISHED) it.finishedOn ?: LocalDate.now() else it.finishedOn
        it.copy(status = status, finishedOn = finishedOn)
    }

    fun setType(type: MediaType) {
        clearLookup()
        updateItem { it.copy(type = type) }
        draft?.let { setStatus(it.item.status.forType(type)) }
    }

    /** Closes the sheet without saving; unsaved input can be brought back from the snackbar. */
    fun closeDraft() {
        saved.remove<String>(DRAFT)
        val closed = draft
        val before = original
        draft = null
        clearLookup()
        if (closed != null && closed != before) {
            say(UiMessage("Changes not saved", "Keep editing") { draft = closed; original = before })
        }
    }

    fun saveDraft() {
        val saving = draft ?: return
        if (saving.item.title.isBlank()) return
        saved.remove<String>(DRAFT)
        draft = null
        clearLookup()
        viewModelScope.launch { dao.saveItem(saving.item.normalized(), saving.tagIds) }
    }

    fun deleteDraft() {
        val before = original ?: return
        saved.remove<String>(DRAFT)
        draft = null
        clearLookup()
        viewModelScope.launch {
            dao.deleteItem(before.item.id)
            say(UiMessage("Deleted “${before.item.title}”", "Undo") {
                viewModelScope.launch { dao.saveItem(before.item, before.tagIds) }
            })
        }
    }

    /** With [applySingle] an unambiguous answer is filled in directly. */
    fun runLookup(applySingle: Boolean = false) {
        val item = draft?.item ?: return
        val byCode = item.isbn.isNotBlank()
        val query = if (byCode) item.isbn else item.title
        if (query.isBlank()) {
            lookup = LookupState.Failed("Enter a title or ${if (item.type == MediaType.BOOK) "ISBN" else "barcode"} first.")
            return
        }
        lookupJob?.cancel()
        lookup = LookupState.Loading
        lookupJob = viewModelScope.launch {
            lookup = online(LookupState::Failed) {
                val found = lookupService.search(item.type, query.trim(), if (byCode) "" else item.creator.trim())
                if (found.isEmpty()) LookupState.Failed("Nothing found. You can fill it in yourself.") else LookupState.Results(found)
            }
            val single = (lookup as? LookupState.Results)?.results?.singleOrNull()
            if (applySingle && single != null) applyLookup(single)
        }
    }

    private inline fun <T> online(failed: (String) -> T, block: () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: UnknownHostException) {
        failed("No internet connection.")
    } catch (e: IOException) {
        failed(e.message ?: "The service did not answer.")
    } catch (_: IllegalArgumentException) { // includes malformed JSON
        failed("The service sent an unreadable answer.")
    }

    private fun knownSeries() = items.value.orEmpty().map { it.item.series }

    fun applyLookup(result: LookupResult) {
        updateItem {
            it.copy(
                title = result.title,
                creator = result.creator.ifEmpty { it.creator },
                year = result.year ?: it.year,
                coverUrl = if (it.hasOwnPhoto) it.coverUrl else result.coverUrl.ifEmpty { it.coverUrl },
                isbn = result.isbn.ifEmpty { it.isbn },
            ).let { found -> fillSeries(listOf(found), knownSeries()).single() }
        }
        clearLookup()
    }

    fun clearLookup() {
        lookupJob?.cancel()
        lookup = LookupState.Idle
    }

    // --- Cover of the item in the sheet --------------------------------------------------------

    var coverSearch by mutableStateOf<CoverSearch>(CoverSearch.Closed)
        private set
    private var coverJob: Job? = null
    var importingPhoto by mutableStateOf(false)
        private set

    fun searchCovers() {
        val item = draft?.item ?: return
        if (item.title.isBlank() && item.isbn.isBlank()) {
            coverSearch = CoverSearch.Failed("Enter a title or ISBN first.")
            return
        }
        coverSearch = CoverSearch.Loading
        coverJob?.cancel()
        coverJob = viewModelScope.launch {
            coverSearch = online(CoverSearch::Failed) {
                val urls = lookupService.bookCovers(item.isbn, item.title, item.creator)
                if (urls.isEmpty()) CoverSearch.Failed("Open Library has no cover for this book. You can use a photo instead.")
                else CoverSearch.Found(urls)
            }
        }
    }

    fun chooseCover(url: String) {
        updateItem { it.copy(coverUrl = url) }
        closeCoverSearch()
    }

    fun closeCoverSearch() {
        coverJob?.cancel()
        coverSearch = CoverSearch.Closed
    }

    private val cameraFile get() = File(getApplication<Application>().cacheDir, "camera/cover.jpg")

    private val cameraUri: Uri
        get() = getApplication<Application>().let { FileProvider.getUriForFile(it, "${it.packageName}.files", cameraFile) }

    /** The place where the camera app should put its photo. */
    fun cameraTarget(): Uri {
        cameraFile.parentFile?.mkdirs()
        cameraFile.delete()
        return cameraUri
    }

    fun photoTaken(taken: Boolean) = photoPicked(if (taken) cameraUri else null)

    fun photoPicked(uri: Uri?) {
        saved.remove<String>(DRAFT)
        val id = draft?.item?.id
        if (uri == null || id == null) return
        importingPhoto = true
        viewModelScope.launch {
            try {
                val address = OWN_PHOTO + UUID.randomUUID()
                withContext(Dispatchers.IO) {
                    val temp = File.createTempFile("photo", ".jpg", getApplication<Application>().cacheDir)
                    try {
                        importPhoto(resolver, uri, temp)
                        covers.add(address, temp)
                    } finally {
                        temp.delete()
                        cameraFile.delete()
                    }
                }
                // The sheet may show another item by now.
                if (draft?.item?.id == id) updateItem { it.copy(coverUrl = address) }
            } catch (e: IOException) {
                say(UiMessage("This photo could not be read."))
            } catch (e: SecurityException) {
                say(UiMessage("This photo could not be read."))
            } finally {
                importingPhoto = false
            }
        }
    }

    // --- Loans -----------------------------------------------------------------------------

    fun markReturned(entry: ItemWithTags) =
        endLoan(entry, entry.item.copy(lentOut = false), "“${entry.item.title}” is back home")

    fun gaveBack(entry: ItemWithTags) =
        endLoan(entry, entry.item.copy(gaveBackOn = LocalDate.now()), "Gave back “${entry.item.title}”")

    private fun endLoan(before: ItemWithTags, after: Item, text: String) {
        val tagIds = before.tags.map { it.id }
        viewModelScope.launch {
            dao.saveItem(after.normalized(), tagIds)
            say(UiMessage(text, "Undo") { viewModelScope.launch { dao.saveItem(before.item, tagIds) } })
        }
    }

    fun forgetPerson(person: Person) { viewModelScope.launch { dao.deletePerson(person.name) } }

    // --- Goal ------------------------------------------------------------------------------

    fun setGoal(year: Int, target: Int) { viewModelScope.launch { dao.upsertGoal(Goal(year, target)) } }

    // --- Import & backup ---------------------------------------------------------------------

    var pendingRestore by mutableStateOf<LoadedBackup?>(null)
        private set
    var csv by mutableStateOf<CsvTable?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    /** Extra detail for long operations. */
    var progress by mutableStateOf<String?>(null)
        private set

    private val resolver get() = getApplication<Application>().contentResolver

    private suspend fun read(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException("The file could not be opened.")
    }

    private var task: Job? = null

    /** True while a long task runs that may be stopped halfway without harm. */
    var canStop by mutableStateOf(false)
        private set

    fun stopTask() { if (canStop) task?.cancel() }

    /** Runs a file operation; every failure ends up as a message instead of a crash. */
    private fun fileTask(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        task = viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                say(UiMessage(e.message ?: "Something went wrong with this file."))
            } finally {
                busy = false
                canStop = false
                progress = null
            }
        }
    }

    private suspend fun collectCovers(items: List<ItemWithTags>): Int = try {
        covers.fetchAll(items.map { it.item.coverUrl }) { done, total -> progress = "Downloading covers: $done of $total" }
    } finally {
        progress = null
    }

    /** Builds the file in private storage first, so a failure never leaves half a file at the chosen place. */
    private suspend fun writeTo(uri: Uri, build: (OutputStream) -> Unit) = withContext(Dispatchers.IO) {
        val temp = File.createTempFile("export", null, getApplication<Application>().cacheDir)
        try {
            temp.outputStream().use(build)
            // "wt" truncates, so overwriting a longer file leaves no garbage behind.
            val out = resolver.openOutputStream(uri, "wt") ?: throw IOException("The file could not be written.")
            out.use { target -> temp.inputStream().use { it.copyTo(target) } }
        } finally {
            temp.delete()
        }
    }

    fun exportTo(uri: Uri) = fileTask {
        val items = dao.items()
        val missing = collectCovers(items)
        val backup = Backup(
            app = Backup.APP,
            version = Backup.VERSION,
            items = items.map { entry -> BackupItem(entry.item, entry.tags.map { it.name }) },
            tags = dao.tags(),
            people = dao.people(),
            goals = dao.goals(),
        )
        var images = 0
        writeTo(uri) { images = BackupZip.write(it, backup, covers::find) }
        say(UiMessage("Backup saved: ${items.size} items, $images covers" + missingText(missing)))
    }

    private fun missingText(missing: Int) = if (missing > 0) ". Covers that could not be downloaded: $missing" else ""

    private val restoreDir get() = File(getApplication<Application>().cacheDir, "restore")

    fun openBackup(uri: Uri) = fileTask {
        pendingRestore = withContext(Dispatchers.IO) {
            restoreDir.deleteRecursively()
            restoreDir.mkdirs()
            val input = resolver.openInputStream(uri) ?: throw IOException("The file could not be opened.")
            input.use { BackupZip.read(it, restoreDir) }
        }
    }

    fun cancelRestore() {
        pendingRestore = null
        viewModelScope.launch(Dispatchers.IO) { restoreDir.deleteRecursively() }
    }

    fun restore(replace: Boolean) {
        val loaded = pendingRestore ?: return
        pendingRestore = null
        fileTask {
            withContext(Dispatchers.IO) { loaded.covers.forEach { (url, file) -> covers.add(url, file) } }
            dao.restore(loaded.backup, replace)
            if (replace) {
                filter = LibraryFilter()
                setChoices(ItemFilter())
            }
            withContext(Dispatchers.IO) { restoreDir.deleteRecursively() }
            say(UiMessage("Restored ${loaded.backup.items.size} items, ${loaded.covers.size} covers"))
        }
    }

    // --- Missing covers ----------------------------------------------------------------------

    /** Goes through all books; every cover found is kept, even when stopped halfway. */
    fun findMissingCovers() = fileTask {
        canStop = true
        val missing = dao.items().map { it.item }.filter { it.type == MediaType.BOOK && covers.find(it.coverUrl) == null }
        if (missing.isEmpty()) {
            say(UiMessage("All books already have a cover"))
            return@fileTask
        }
        var added = 0
        var failures = 0
        // One book at a time, to go easy on Open Library.
        missing.forEachIndexed { i, item ->
            progress = "Book ${i + 1} of ${missing.size}, $added covers added"
            try {
                if (findCoverFor(item)) added++
                failures = 0
            } catch (e: UnknownHostException) {
                throw IOException("No internet connection. Covers added: $added")
            } catch (e: IOException) {
                if (++failures == 3) throw IOException("Open Library is not answering, try again later. Covers added: $added")
            } catch (_: IllegalArgumentException) {
                // An unreadable answer for one book should not stop the others.
            }
        }
        say(UiMessage("Covers added: $added" + if (added < missing.size) ". Not found: ${missing.size - added}" else ""))
    }

    private suspend fun findCoverFor(item: Item): Boolean {
        // Imported books already have an address that may simply not have been downloaded yet.
        if (item.coverUrl.isNotBlank() && !item.hasOwnPhoto) {
            try {
                covers.fetch(item.coverUrl)
                return true
            } catch (e: UnknownHostException) {
                // Only this address may be gone; the search below shows whether there is internet at all.
            } catch (e: IOException) {
                // There is no image at this address.
            }
        }
        val url = lookupService.findCover(item) ?: return false
        covers.fetch(url)
        dao.replaceCover(item.id, item.coverUrl, url)
        return true
    }

    // --- PDF reports -------------------------------------------------------------------------

    /** The report to create once the user has chosen a file. */
    var pendingReport: ReportRequest? = null

    /** Finished reports, to be opened in the phone's PDF viewer. */
    private val reportChannel = Channel<Uri>(Channel.BUFFERED)
    val finishedReports = reportChannel.receiveAsFlow()

    fun saveReport(uri: Uri?) {
        val request = pendingReport
        pendingReport = null
        if (uri == null || request == null) return
        fileTask {
            val sections = reportSections(request, dao.items())
            val missing = collectCovers(sections.flatMap { it.entries })
            writeTo(uri) { PdfReport(covers::find).write(request, sections, it) }
            if (missing > 0) say(UiMessage("PDF saved" + missingText(missing)))
            reportChannel.trySend(uri)
        }
    }

    fun openCsv(uri: Uri) = fileTask {
        val bytes = read(uri)
        csv = withContext(Dispatchers.Default) { Csv.parse(Csv.decode(bytes)) }
    }

    fun exportCsv(uri: Uri) = fileTask {
        val items = dao.items()
        val text = withContext(Dispatchers.Default) { Csv.export(items) }
        writeTo(uri) { it.write(text.toByteArray()) }
        say(UiMessage("Exported ${items.size} items"))
    }

    fun closeCsv() { csv = null }

    fun importCsv(options: CsvOptions, skipDuplicates: Boolean) {
        val table = csv ?: return
        csv = null
        fileTask {
            val existing = if (skipDuplicates) dao.items().mapTo(HashSet()) { duplicateKey(it.item) } else null
            val converted = withContext(Dispatchers.Default) { Csv.convert(table, options) }
            val new = converted.filter { existing?.contains(duplicateKey(it.first)) != true }
            dao.saveAll(new)
            val skipped = converted.size - new.size
            say(UiMessage("Imported ${new.size} items" + if (skipped > 0) ", skipped $skipped already in your library" else ""))
        }
    }

    private fun duplicateKey(item: Item) = Triple(item.type, item.title.lowercase(), item.creator.lowercase())

    private companion object {
        const val DRAFT = "draft"
        const val SORT = "sort"
        const val FILTER = "filter"
    }
}
