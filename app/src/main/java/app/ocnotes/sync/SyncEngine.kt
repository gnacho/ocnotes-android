package app.ocnotes.sync

import app.ocnotes.data.local.NoteDao
import app.ocnotes.data.local.NoteEntity
import app.ocnotes.data.remote.NotesApi
import app.ocnotes.data.remote.dto.CreateNoteRequest
import app.ocnotes.data.remote.dto.UpdateNoteRequest
import app.ocnotes.data.toEntity
import retrofit2.HttpException

// A note that changed here and on the server: the local text is now in [copy].
data class Conflict(val noteId: Long, val copy: NoteEntity)

// Orchestrates the Notes API v1.4 sync protocol against the local DAO.
// Pure Kotlin: testable in the JVM with fakes.
class SyncEngine(
    private val api: NotesApi,
    private val noteDao: NoteDao,
    private val copySuffix: String = "conflicted copy",
    private val onConflict: (Conflict) -> Unit = {},
) {
    suspend fun initialSync() {
        val notes = api.notes()
        noteDao.upsertFromServer(notes.map { it.toEntity() })
    }

    suspend fun incrementalSync() {
        val watermark = noteDao.getHighestModified() ?: 0L
        // pruneBefore returns full notes for `modified >= watermark` and `{id}`
        // stubs for older ones. The response always contains every server id,
        // so ids missing locally are notes deleted server-side.
        val response = api.notes(pruneBefore = watermark)
        val full = response.filter { it.modified != null }.map { it.toEntity() }
        noteDao.upsertFromServer(full)

        // A note can be new here and still have an old date, for example when it
        // was restored from the trash on another device.
        for (stub in response.filter { it.modified == null }) {
            if (noteDao.getByIdOnce(stub.id) != null) continue
            serverNote(stub.id)?.let { noteDao.upsertFromServer(listOf(it)) }
        }

        val serverIds = response.map { it.id }.toSet()
        val pending = noteDao.getPendingUpdates().map { it.id }.toSet()
        val staleIds = noteDao.getAllIdsOnce().filter { it !in serverIds && it !in pending }
        if (staleIds.isNotEmpty()) noteDao.deleteByIds(staleIds)
    }

    // Drains pending deletes and local edits to the server. Dirty flags are
    // cleared only after a successful server ack (or a 404 on delete). A note
    // that the server rejects stays pending and does not stop the others, the
    // error is thrown at the end.
    suspend fun pushPending() {
        var failure: HttpException? = null
        suspend fun each(notes: List<NoteEntity>, push: suspend (NoteEntity) -> Unit) {
            for (note in notes) {
                try {
                    push(note)
                } catch (e: HttpException) {
                    if (e.code() == 401) throw e
                    failure = failure ?: e
                }
            }
        }
        each(noteDao.getPendingDeletes(), ::pushDelete)
        each(noteDao.getPendingUpdates(), ::pushUpdate)
        failure?.let { throw it }
    }

    private suspend fun pushDelete(note: NoteEntity) {
        try {
            api.deleteNote(note.id, quoteEtag(note.etag))
        } catch (e: HttpException) {
            if (e.code() != 404 && e.code() != 412) throw e
            val current = if (e.code() == 412) serverNote(note.id) else null // a 404 is already gone
            if (current != null) {
                val sameText = current.content == (note.baseContent ?: note.content)
                if (!sameText) {
                    // Rewritten elsewhere since it was deleted here: keep it.
                    noteDao.upsert(current)
                    return
                }
                api.deleteNote(note.id, quoteEtag(current.etag))
            }
        }
        noteDao.deleteByIds(listOf(note.id))
    }

    private suspend fun pushUpdate(note: NoteEntity) {
        var etag = note.etag
        var sendText = note.baseTitle != note.title || note.baseContent != note.content
        for (attempt in 1..MAX_ATTEMPTS) {
            try {
                val updated = api.updateNote(
                    note.id,
                    UpdateNoteRequest(
                        title = note.title.takeIf { sendText },
                        content = note.content.takeIf { sendText },
                        category = note.category,
                        favorite = note.favorite,
                    ),
                    quoteEtag(etag),
                )
                acknowledge(note, updated.toEntity())
                return
            } catch (e: HttpException) {
                if (e.code() == 404 && sendText) return keepBoth(note, null)
                if (e.code() == 404) return noteDao.deleteByIds(listOf(note.id))
                if (e.code() != 412 || attempt == MAX_ATTEMPTS) throw e
            }
            val current = serverNote(note.id)
            val changedThere = current == null || current.title != note.baseTitle || current.content != note.baseContent
            if (sendText && changedThere && current?.sameText(note) != true) return keepBoth(note, current)
            if (current == null) return noteDao.deleteByIds(listOf(note.id))
            // Nothing to lose: the text is the same, or only one side changed it.
            sendText = sendText && !current.sameText(note)
            etag = current.etag
        }
    }

    private suspend fun keepBoth(note: NoteEntity, current: NoteEntity?) {
        val title = if (current == null) note.title else "${note.title} ($copySuffix)"
        val created = api.createNote(CreateNoteRequest(title, note.content, note.category)).toEntity()
        val copy = noteDao.moveToCopy(sent = note, copy = created, server = current)
        onConflict(Conflict(note.id, copy))
    }

    // The note may have been edited again while the request was in flight. That
    // edit stays pending, now on top of the version the server just stored.
    private suspend fun acknowledge(sent: NoteEntity, server: NoteEntity) {
        noteDao.edit(sent.id) { row ->
            if (row == sent) return@edit server
            row.copy(
                etag = server.etag,
                modified = server.modified,
                title = if (row.title == sent.title) server.title else row.title,
                content = if (row.content == sent.content) server.content else row.content,
                baseTitle = server.title,
                baseContent = server.content,
            )
        }
    }

    private suspend fun serverNote(id: Long): NoteEntity? = try {
        api.note(id).toEntity()
    } catch (e: HttpException) {
        if (e.code() != 404) throw e
        null
    }

    companion object {
        private const val MAX_ATTEMPTS = 3

        // The API expects a quoted If-Match etag; the backend strips quotes, so
        // sending them is safe everywhere and required by upstream Nextcloud.
        fun quoteEtag(etag: String): String =
            if (etag.startsWith("\"")) etag else "\"$etag\""
    }
}
