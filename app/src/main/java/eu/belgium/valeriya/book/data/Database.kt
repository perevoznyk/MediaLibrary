package eu.belgium.valeriya.book.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

class Converters {
    @TypeConverter fun dateToLong(date: LocalDate?): Long? = date?.toEpochDay()
    @TypeConverter fun longToDate(day: Long?): LocalDate? = day?.let(LocalDate::ofEpochDay)
}

@Dao
abstract class LibraryDao {
    @Transaction
    @Query("SELECT * FROM items ORDER BY createdAt DESC, title")
    abstract fun observeItems(): Flow<List<ItemWithTags>>

    @Transaction
    @Query("SELECT * FROM items ORDER BY createdAt DESC, title")
    abstract suspend fun items(): List<ItemWithTags>

    @Query("SELECT * FROM tags ORDER BY name")
    abstract fun observeTags(): Flow<List<Tag>>

    @Query("SELECT * FROM tags ORDER BY name")
    abstract suspend fun tags(): List<Tag>

    @Query("SELECT id FROM tags")
    abstract suspend fun tagIds(): List<String>

    @Query("SELECT * FROM tags WHERE name = :name LIMIT 1")
    abstract suspend fun tagByName(name: String): Tag?

    @Query("SELECT * FROM people ORDER BY lastUsed DESC")
    abstract fun observePeople(): Flow<List<Person>>

    @Query("SELECT * FROM people")
    abstract suspend fun people(): List<Person>

    @Query("SELECT * FROM goals")
    abstract fun observeGoals(): Flow<List<Goal>>

    @Query("SELECT * FROM goals")
    abstract suspend fun goals(): List<Goal>

    @Upsert abstract suspend fun upsertItem(item: Item)
    @Upsert abstract suspend fun upsertTag(tag: Tag)
    @Upsert abstract suspend fun upsertGoal(goal: Goal)

    /** Replaces the row, so a name typed with different capitals takes the newest spelling. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putPerson(person: Person)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertItemTags(refs: List<ItemTag>)

    /** Only touches the item if its cover was not changed in the meantime. */
    @Query("UPDATE items SET coverUrl = :new WHERE id = :id AND coverUrl = :old")
    abstract suspend fun replaceCover(id: String, old: String, new: String)

    @Query("DELETE FROM item_tags WHERE itemId = :itemId")
    abstract suspend fun clearItemTags(itemId: String)

    @Query("DELETE FROM items WHERE id = :id")
    abstract suspend fun deleteItem(id: String)

    @Query("DELETE FROM tags WHERE id = :id")
    abstract suspend fun deleteTag(id: String)

    @Query("DELETE FROM people WHERE name = :name")
    abstract suspend fun deletePerson(name: String)

    @Query("DELETE FROM items") abstract suspend fun deleteAllItems()
    @Query("DELETE FROM tags") abstract suspend fun deleteAllTags()
    @Query("DELETE FROM people") abstract suspend fun deleteAllPeople()
    @Query("DELETE FROM goals") abstract suspend fun deleteAllGoals()

    @Transaction
    open suspend fun saveItem(item: Item, tagIds: Collection<String>) {
        upsertItem(item)
        clearItemTags(item.id)
        // Undo can bring back an item whose tag was deleted in the meantime.
        val existing = tagIds()
        insertItemTags(tagIds.filter(existing::contains).map { ItemTag(item.id, it) })
        if (item.loanPerson.isNotBlank()) putPerson(Person(item.loanPerson))
    }

    /** Saves items whose tags are given by name, creating the tags that do not exist yet. */
    @Transaction
    open suspend fun saveAll(entries: List<Pair<Item, List<String>>>) {
        val idByName = tags().associateTo(HashMap()) { it.name.lowercase() to it.id }
        for ((item, tagNames) in entries) {
            val ids = tagNames.map(String::trim).filter(String::isNotEmpty).map { name ->
                idByName[name.lowercase()] ?: run {
                    // SQLite's NOCASE only folds ASCII, so ask the database before inserting.
                    val tag = tagByName(name)
                        ?: Tag(name = name, color = TagColors[idByName.size % TagColors.size]).also { upsertTag(it) }
                    idByName[name.lowercase()] = tag.id
                    tag.id
                }
            }
            saveItem(item, ids.distinct())
        }
    }

    @Transaction
    open suspend fun restore(backup: Backup, replace: Boolean) {
        if (replace) {
            deleteAllItems()
            deleteAllTags()
            deleteAllPeople()
            deleteAllGoals()
        }
        for (tag in backup.tags) if (tagByName(tag.name) == null) upsertTag(tag)
        saveAll(backup.items.map { it.item.normalized() to it.tags })
        // After the items: saving those stamps their people as "just used".
        backup.people.forEach { putPerson(it) }
        val existing = goals().map { it.year }
        backup.goals.filter { it.year !in existing }.forEach { upsertGoal(it) }
    }
}

@Database(
    entities = [Item::class, Tag::class, ItemTag::class, Person::class, Goal::class],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun dao(): LibraryDao
}

/** Adds the series, and reads it from the titles and notes of the books that are already there. */
object AddSeries : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `items` ADD COLUMN `series` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `items` ADD COLUMN `volume` REAL")
        val books = buildList {
            db.query("SELECT id, title, note FROM items WHERE type = 'BOOK' ORDER BY createdAt DESC").use {
                while (it.moveToNext()) add(Item(id = it.getString(0), title = it.getString(1), note = it.getString(2)))
            }
        }
        for (book in fillSeries(books)) {
            if (book.series.isNotEmpty()) {
                db.execSQL("UPDATE items SET series = ?, volume = ? WHERE id = ?", arrayOf<Any?>(book.series, book.volume, book.id))
            }
        }
    }
}
