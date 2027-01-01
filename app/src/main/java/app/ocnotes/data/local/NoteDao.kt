package app.ocnotes.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(notes: List<NoteEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: NoteEntity)

    @Query("SELECT * FROM note WHERE deleted = 0 ORDER BY favorite DESC, modified DESC")
    fun getAll(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM note WHERE deleted = 0 AND favorite = 1 ORDER BY modified DESC")
    fun getFavorites(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM note WHERE id = :id")
    fun getById(id: Long): Flow<NoteEntity?>

    @Query("SELECT * FROM note WHERE id = :id")
    suspend fun getByIdOnce(id: Long): NoteEntity?

    @Query("SELECT MAX(modified) FROM note WHERE deleted = 0")
    suspend fun getHighestModified(): Long?

    @Query("SELECT id FROM note WHERE deleted = 0")
    suspend fun getAllIdsOnce(): List<Long>

    // Outbound queue.
    @Query("SELECT * FROM note WHERE dirty = 1 AND deleted = 0")
    suspend fun getPendingUpdates(): List<NoteEntity>

    @Query("SELECT * FROM note WHERE deleted = 1")
    suspend fun getPendingDeletes(): List<NoteEntity>

    @Query("DELETE FROM note WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM note")
    suspend fun clear()

    // Changes the row as it is now, so a sync that ends at the same time cannot
    // be overwritten with an older copy of it. Returns the row that was stored.
    @Transaction
    suspend fun edit(id: Long, change: (NoteEntity) -> NoteEntity): NoteEntity? {
        val current = getByIdOnce(id) ?: return null
        return change(current).also { if (it != current) upsert(it) }
    }

    // Stores what the server sent, except where there is a local change that it
    // does not have yet.
    @Transaction
    suspend fun upsertFromServer(notes: List<NoteEntity>) {
        upsertAll(notes.filter { note -> getByIdOnce(note.id).let { it == null || !(it.dirty || it.deleted) } })
    }

    // Puts the local text of a note in its copy, and the version of the server
    // (null if the note is gone) in the original. Returns the copy.
    @Transaction
    suspend fun moveToCopy(sent: NoteEntity, copy: NoteEntity, server: NoteEntity?): NoteEntity {
        val row = getByIdOnce(sent.id)
        // Typed while the copy was being created.
        val stored = if (row == null || row.sameText(sent)) copy else copy.edited(
            title = if (row.title == sent.title) copy.title else row.title,
            content = row.content,
        )
        upsert(stored)
        if (server != null) upsert(server) else deleteByIds(listOf(sent.id))
        return stored
    }
}
