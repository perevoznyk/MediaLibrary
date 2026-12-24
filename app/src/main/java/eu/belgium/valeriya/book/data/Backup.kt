package eu.belgium.valeriya.book.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

@Serializable
data class BackupItem(
    val item: Item,
    val tags: List<String> = emptyList(),
    /** Path of the cover image inside the backup zip. */
    val cover: String? = null,
)

@Serializable
data class Backup(
    val app: String,
    val version: Int,
    val items: List<BackupItem>,
    val tags: List<Tag> = emptyList(),
    val people: List<Person> = emptyList(),
    val goals: List<Goal> = emptyList(),
) {
    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        const val APP = "eu.belgium.valeriya.book"
        const val VERSION = 2

        private val json = Json {
            prettyPrint = true
            encodeDefaults = true
            ignoreUnknownKeys = true
        }

        /** @throws IllegalArgumentException with a readable message when the text is not a usable backup. */
        fun parse(text: String): Backup {
            val backup = try {
                json.decodeFromString(serializer(), text.removePrefix("\uFEFF"))
            } catch (e: SerializationException) {
                throw IllegalArgumentException("This file is not a valid library backup.", e)
            } catch (e: java.time.DateTimeException) {
                throw IllegalArgumentException("This backup contains an invalid date.", e)
            }
            require(backup.app == APP) { "This file is not a backup of this app." }
            require(backup.version <= VERSION) { "This backup was made by a newer version of the app." }
            if (backup.version >= 2) return backup
            // Older backups have no series yet.
            val items = fillSeries(backup.items.map { it.item })
            return backup.copy(items = backup.items.zip(items) { old, item -> old.copy(item = item) })
        }
    }
}
