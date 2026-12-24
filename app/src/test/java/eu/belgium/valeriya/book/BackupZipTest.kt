package eu.belgium.valeriya.book

import eu.belgium.valeriya.book.data.Backup
import eu.belgium.valeriya.book.data.BackupItem
import eu.belgium.valeriya.book.data.BackupZip
import eu.belgium.valeriya.book.data.CoverStore
import eu.belgium.valeriya.book.data.Goal
import eu.belgium.valeriya.book.data.Item
import eu.belgium.valeriya.book.data.ItemWithTags
import eu.belgium.valeriya.book.data.MediaType
import eu.belgium.valeriya.book.data.Ownership
import eu.belgium.valeriya.book.data.Person
import eu.belgium.valeriya.book.data.ReportRequest
import eu.belgium.valeriya.book.data.Tag
import eu.belgium.valeriya.book.data.reportSections
import okhttp3.OkHttpClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupZipTest {
    @get:Rule val folder = TemporaryFolder()

    private val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte()) + ByteArray(5000) { (it * 31).toByte() }
    private val url = "http://covers.example/1.png"
    private val backup = Backup(
        Backup.APP, Backup.VERSION,
        listOf(BackupItem(Item(id = "a", title = "With cover", coverUrl = url), listOf("Cosy")), BackupItem(Item(id = "b", title = "Without"))),
        listOf(Tag("t", "Cosy", 1)), listOf(Person("Anna", 1)), listOf(Goal(2026, 20)),
    )

    private fun store(name: String) = CoverStore(File(folder.root, name), OkHttpClient())
    private fun read(bytes: ByteArray) = BackupZip.read(bytes.inputStream(), folder.newFolder())

    private fun zipped(): ByteArray {
        val store = store("old").apply { add(url, folder.newFile().apply { writeBytes(png) }) }
        return ByteArrayOutputStream().also { assertEquals(1, BackupZip.write(it, backup, store::find)) }.toByteArray()
    }

    @Test fun zipCarriesDataAndImagesToAnotherPhone() {
        val loaded = read(zipped())
        assertEquals(backup, loaded.backup.copy(items = loaded.backup.items.map { it.copy(cover = null) }))
        assertTrue(loaded.backup.items[0].cover!!.endsWith(".png"))
        val fresh = store("new")
        loaded.covers.forEach { (address, file) -> fresh.add(address, file) }
        assertArrayEquals(png, fresh.find(url)!!.readBytes())
        fresh.prune(emptyList())
        assertTrue("a new photo of an unsaved item is kept", fresh.find(url) != null)
        fresh.prune(listOf(url), olderThan = Long.MAX_VALUE)
        assertTrue("a used cover is kept", fresh.find(url) != null)
        fresh.prune(emptyList(), olderThan = Long.MAX_VALUE)
        assertNull(fresh.find(url))
    }

    @Test fun plainJsonBackupsStillWork() = assertEquals(backup, read(backup.toJson().toByteArray()).backup)

    @Test fun unusableFilesAreRejected() {
        val zip = zipped()
        assertThrows(IllegalArgumentException::class.java) { read(zip.copyOf(zip.size / 2)) }
        assertThrows(IllegalArgumentException::class.java) { read(ByteArray(0)) }
        val other = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { it.putNextEntry(ZipEntry("x.txt")); it.write(1) }
        }
        assertThrows(IllegalArgumentException::class.java) { read(other.toByteArray()) }
    }

    @Test fun pathsOutsideTheWorkFolderAreIgnored() {
        val work = File(folder.root, "deep/work").apply { mkdirs() }
        val evil = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                zip.putNextEntry(ZipEntry("covers/../../evil.png")); zip.write(png)
                zip.putNextEntry(ZipEntry("library.json")); zip.write(backup.toJson().toByteArray())
            }
        }
        BackupZip.read(evil.toByteArray().inputStream(), work)
        assertTrue(folder.root.walk().none { it.name == "evil.png" })
    }

    @Test fun reportSections() {
        val cosy = Tag("t1", "Cosy", 1)
        val cats = Tag("t2", "cats", 2)
        val b = ItemWithTags(Item(title = "b"), listOf(cosy, cats))
        val a = ItemWithTags(Item(title = "A", type = MediaType.CD), listOf(cosy))
        val c = ItemWithTags(Item(title = "c"), emptyList())
        val gone = ItemWithTags(Item(title = "gone", ownership = Ownership.BORROWED, gaveBackOn = LocalDate.now()), emptyList())
        fun sections(request: ReportRequest) = reportSections(request, listOf(b, a, c, gone)).map { it.title to it.entries }
        assertEquals(listOf(null to listOf(a, b, c)), sections(ReportRequest.AllItems))
        assertEquals(listOf("Books" to listOf(b, c), "CDs" to listOf(a)), sections(ReportRequest.ByGroup()))
        assertEquals(listOf("CDs" to listOf(a)), sections(ReportRequest.ByGroup(setOf(MediaType.CD))))
        assertEquals(listOf("cats" to listOf(b), "Cosy" to listOf(a, b), "Without tag" to listOf(c)), sections(ReportRequest.ByTag()))
        assertEquals(listOf("cats" to listOf(b)), sections(ReportRequest.ByTag(setOf("t2"))))
        assertEquals("Le-café-2.pdf", ReportRequest.SingleItem(ItemWithTags(Item(title = "Le café / 2?"), emptyList())).fileName)
    }

    @Test fun cleaningUpNeverDisturbsAPhotoBeingStored() {
        val dir = java.nio.file.Files.createTempDirectory("covers").toFile()
        val source = java.io.File.createTempFile("photo", ".jpg").apply { writeBytes(ByteArray(20_000)) }
        val store = CoverStore(dir, okhttp3.OkHttpClient())
        val cleaner = kotlin.concurrent.thread { while (!Thread.currentThread().isInterrupted) store.prune(emptyList()) }
        try {
            repeat(3_000) { i ->
                store.add("photo:${i % 20}", source)
                assertTrue(store.find("photo:${i % 20}") != null)
            }
        } finally {
            cleaner.interrupt()
            cleaner.join()
            dir.deleteRecursively()
            source.delete()
        }
    }
}
