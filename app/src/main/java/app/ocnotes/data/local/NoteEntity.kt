package app.ocnotes.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "note",
    indices = [
        Index("favorite"),
        Index("modified"),
    ],
)
data class NoteEntity(
    @PrimaryKey val id: Long,
    val etag: String,
    val readonly: Boolean,
    // Unix seconds, matching the Notes API (not milliseconds).
    val modified: Long,
    val title: String,
    val category: String,
    val content: String,
    val favorite: Boolean,
    // Outbound queue: true when the local edit differs from the server.
    val dirty: Boolean = false,
    // Tombstone: true when pending a server-side delete.
    val deleted: Boolean = false,
    // Title and content of the server version that a local edit started from.
    // Null without a local edit, or when it was made by an older version.
    val baseTitle: String? = null,
    val baseContent: String? = null,
) {
    fun edited(title: String = this.title, content: String = this.content): NoteEntity = copy(
        title = title,
        content = content,
        dirty = true,
        baseTitle = if (dirty) baseTitle else this.title,
        baseContent = if (dirty) baseContent else this.content,
    )

    fun sameText(other: NoteEntity): Boolean = title == other.title && content == other.content
}
