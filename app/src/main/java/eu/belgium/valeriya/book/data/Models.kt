package eu.belgium.valeriya.book.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation
import androidx.room.ColumnInfo
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.LocalDate
import java.util.UUID

enum class MediaType(val label: String, val plural: String, val creatorLabel: String) {
    BOOK("Book", "Books", "Author"),
    GAME("Game", "Games", "Studio / developer"),
    CD("CD", "CDs", "Artist");

    val statuses: List<Status>
        get() = if (this == BOOK) {
            listOf(Status.TO_READ, Status.READING, Status.FINISHED, Status.WISHLIST)
        } else {
            listOf(Status.OWNED, Status.PLAYING, Status.COMPLETED, Status.WISHLIST)
        }
}

enum class Status {
    TO_READ, READING, FINISHED, OWNED, PLAYING, COMPLETED, WISHLIST;

    /** The equivalent status after an item's media type changes (e.g. Reading -> Playing). */
    fun forType(type: MediaType): Status {
        if (this in type.statuses) return this
        return when (this) {
            TO_READ -> OWNED
            READING -> PLAYING
            FINISHED -> COMPLETED
            OWNED -> TO_READ
            PLAYING -> READING
            COMPLETED -> FINISHED
            WISHLIST -> WISHLIST
        }
    }

    fun label(type: MediaType, ownership: Ownership = Ownership.MINE): String = when (this) {
        TO_READ -> "To Read"
        READING -> "Reading"
        FINISHED -> "Finished"
        // "Owned" would be wrong for something that belongs to somebody else.
        OWNED -> if (ownership == Ownership.BORROWED) "Not started" else "Owned"
        PLAYING -> if (type == MediaType.CD) "Listening" else "Playing"
        COMPLETED -> "Completed"
        WISHLIST -> "Wishlist"
    }
}

enum class Ownership(val label: String) { MINE("Mine"), BORROWED("Borrowed") }

@Serializable
@Entity(tableName = "items")
data class Item(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val type: MediaType = MediaType.BOOK,
    val title: String = "",
    val creator: String = "",
    val year: Int? = null,
    val status: Status = Status.TO_READ,
    /** 0 = not rated, otherwise 0.5..5 in half steps. */
    val rating: Float = 0f,
    val coverUrl: String = "",
    val note: String = "",
    /** ISBN for books, barcode for CDs. */
    val isbn: String = "",
    @Serializable(LocalDateSerializer::class) val finishedOn: LocalDate? = null,
    val ownership: Ownership = Ownership.MINE,
    /** Only meaningful for MINE items. */
    val lentOut: Boolean = false,
    /** Who has it (lent out) or whose it is (borrowed). */
    val loanPerson: String = "",
    @Serializable(LocalDateSerializer::class) val loanDate: LocalDate? = null,
    /** Set once a borrowed item went back to its owner; this archives it. */
    @Serializable(LocalDateSerializer::class) val gaveBackOn: LocalDate? = null,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "") val series: String = "",
    /** Place in the series; 1.5 is a story between 1 and 2. */
    val volume: Float? = null,
) {
    val isLent get() = ownership == Ownership.MINE && lentOut
    val isBorrowed get() = ownership == Ownership.BORROWED && gaveBackOn == null
    val isArchived get() = ownership == Ownership.BORROWED && gaveBackOn != null

    /** Wishlist items are not owned yet, and borrowed items never are. */
    val isOwned get() = ownership == Ownership.MINE && status != Status.WISHLIST

    /** Trims text and removes contradictory combinations before the item is stored. */
    fun normalized(today: LocalDate = LocalDate.now()): Item {
        var status = status.forType(type)
        if (ownership == Ownership.BORROWED && status == Status.WISHLIST) status = type.statuses.first()
        val lent = ownership == Ownership.MINE && lentOut && status != Status.WISHLIST
        val onLoan = lent || ownership == Ownership.BORROWED
        return copy(
            title = title.trim(),
            creator = creator.trim(),
            coverUrl = coverUrl.trim(),
            note = note.trim(),
            isbn = isbn.trim(),
            series = series.trim(),
            volume = volume.takeIf { series.isNotBlank() },
            rating = rating.coerceIn(0f, 5f),
            status = status,
            finishedOn = finishedOn.takeIf { status == Status.FINISHED },
            lentOut = lent,
            loanPerson = if (onLoan) loanPerson.trim() else "",
            loanDate = if (onLoan) loanDate ?: today else null,
            gaveBackOn = gaveBackOn.takeIf { ownership == Ownership.BORROWED },
        )
    }
}

@Serializable
@Entity(tableName = "tags", indices = [Index("name", unique = true)])
data class Tag(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    /** ARGB */
    val color: Int,
)

@Entity(
    tableName = "item_tags",
    primaryKeys = ["itemId", "tagId"],
    foreignKeys = [
        ForeignKey(Item::class, ["id"], ["itemId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Tag::class, ["id"], ["tagId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("tagId")],
)
data class ItemTag(val itemId: String, val tagId: String)

/** A remembered name for the quick-select chips. */
@Serializable
@Entity(tableName = "people")
data class Person(
    @PrimaryKey @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    val lastUsed: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "goals")
data class Goal(@PrimaryKey val year: Int, val target: Int)

data class ItemWithTags(
    @Embedded val item: Item,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(ItemTag::class, parentColumn = "itemId", entityColumn = "tagId"),
    )
    val tags: List<Tag>,
)

val TagColors: List<Int> = listOf(
    0xFFE57373, 0xFFF06292, 0xFFBA68C8, 0xFF7986CB, 0xFF4FC3F7,
    0xFF4DB6AC, 0xFF81C784, 0xFFDCE775, 0xFFFFB74D, 0xFFA1887F,
).map { it.toInt() }

object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}
