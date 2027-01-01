package app.ocnotes.data.repo

import app.ocnotes.data.local.NoteDao
import app.ocnotes.data.local.NoteEntity
import app.ocnotes.data.remote.NotesApi
import app.ocnotes.data.remote.dto.CreateNoteRequest
import app.ocnotes.data.remote.dto.NoteDto
import app.ocnotes.data.remote.dto.SettingsResponse
import app.ocnotes.data.remote.dto.UpdateNoteRequest
import app.ocnotes.data.session.Session
import app.ocnotes.data.session.SessionStore
import app.ocnotes.data.toEntity
import app.ocnotes.sync.Conflict
import app.ocnotes.sync.SyncEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException

// The Notes API derives the list title from the first line of the content. We
// mirror that on save so the server-side title stays meaningful.
fun deriveTitle(content: String): String {
    val first = content.lineSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() }
    return first ?: "New note"
}

// The stored credentials are expired or revoked. Callers turn this into a
// "sign in again" state instead of a generic sync error.
class AuthExpiredException : Exception("Session expired")

// Single concurrency boundary between UI (ViewModels) and data sources.
class NotesRepository(
    private val sessionStore: SessionStore,
    private val noteDao: NoteDao,
    private val copySuffix: () -> String = { "conflicted copy" },
    private val apiFactory: (Session) -> NotesApi,
) {
    // One at a time: two of them would send the same pending edit twice.
    private val syncLock = Mutex()

    private val _conflict = MutableStateFlow<Conflict?>(null)

    // The last conflict, until the UI has shown it.
    val conflict: StateFlow<Conflict?> = _conflict

    fun conflictShown() {
        _conflict.value = null
    }

    val session: Flow<Session?> = sessionStore.session

    sealed interface LoginResult {
        data object Success : LoginResult
        data class Error(val reason: LoginFailure) : LoginResult
    }

    sealed interface LoginFailure {
        data object InvalidCredentials : LoginFailure
        data class Server(val code: Int) : LoginFailure
        data class Other(val detail: String?) : LoginFailure
    }

    suspend fun login(serverUrl: String, username: String, token: String): LoginResult {
        val newSession = Session(serverUrl, username, token)
        return try {
            // GET /settings is the authenticated "ping" of the Notes API.
            apiFactory(newSession).settings()
            val previous = sessionStore.session.first()
            val changedAccount = previous == null ||
                previous.username != username || previous.serverUrl != serverUrl
            sessionStore.save(newSession)
            if (changedAccount) clearLocalData()
            LoginResult.Success
        } catch (e: HttpException) {
            val reason = if (e.code() == 401) LoginFailure.InvalidCredentials else LoginFailure.Server(e.code())
            LoginResult.Error(reason)
        } catch (e: Exception) {
            LoginResult.Error(LoginFailure.Other(e.message))
        }
    }

    suspend fun logout() {
        sessionStore.clear()
        clearLocalData()
    }

    suspend fun sync(): Unit = syncLock.withLock {
        val session = sessionStore.session.first() ?: return
        val engine = engine(session)
        try {
            // A note that the server rejects must not stop the download.
            val pushError = try {
                engine.pushPending()
                null
            } catch (e: HttpException) {
                if (e.code() == 401) throw e
                e
            }
            val hasNotes = noteDao.getHighestModified() != null
            if (hasNotes) engine.incrementalSync() else engine.initialSync()
            pushError?.let { throw it }
        } catch (e: HttpException) {
            throw e.authAware()
        }
    }

    // Pushes queued edits/deletes without pulling. Used after a save so the
    // server receives the change promptly; failures keep the local queue.
    // `onConflict` tells an open editor that its text has moved to a copy.
    suspend fun pushPending(onConflict: (Conflict) -> Unit = {}): Unit = syncLock.withLock {
        val session = sessionStore.session.first() ?: return
        try {
            engine(session, onConflict).pushPending()
        } catch (e: HttpException) {
            throw e.authAware()
        }
    }

    private fun engine(session: Session, onConflict: (Conflict) -> Unit = {}) =
        SyncEngine(apiFactory(session), noteDao, copySuffix()) {
            _conflict.value = it
            onConflict(it)
        }

    // Notes that exist only on this device (edited or deleted while offline).
    // A logout wipes the local database, so the UI asks before losing them.
    suspend fun pendingChangeCount(): Int =
        noteDao.getPendingUpdates().size + noteDao.getPendingDeletes().size

    fun observeNotes(): Flow<List<NoteEntity>> = noteDao.getAll()
    fun observeFavorites(): Flow<List<NoteEntity>> = noteDao.getFavorites()
    fun observeNote(id: Long): Flow<NoteEntity?> = noteDao.getById(id)

    suspend fun getNote(id: Long): NoteEntity? = noteDao.getByIdOnce(id)

    suspend fun createNote(title: String, content: String, category: String): NoteEntity {
        val api = currentApi()
            ?: throw IllegalStateException("Not logged in")
        val finalTitle = title.ifBlank { deriveTitle(content) }
        val created = api.createNote(CreateNoteRequest(finalTitle, content, category))
        val entity = created.toEntity()
        noteDao.upsert(entity)
        return entity
    }

    // Saves what the editor changed in [opened], the note as it was loaded there.
    // A sync may have stored a newer version since then. The text is then kept as
    // an edit of the version it was written on, so the next push sees the conflict.
    suspend fun updateNote(opened: NoteEntity, title: String, content: String, category: String): NoteEntity? {
        val newTitle = title.ifBlank { deriveTitle(content) }
        val textEdited = newTitle != opened.title || content != opened.content
        val stored = noteDao.edit(opened.id) { row ->
            val withCategory = if (category == opened.category) row else row.edited().copy(category = category)
            when {
                !textEdited -> withCategory
                row.sameText(opened) -> withCategory.edited(newTitle, content)
                else -> withCategory.edited(newTitle, content).copy(
                    etag = opened.etag,
                    baseTitle = opened.title,
                    baseContent = opened.content,
                )
            }
        }
        // Deleted elsewhere while it was open: what was written becomes a new note.
        return stored ?: if (textEdited) createNote(newTitle, content, category) else null
    }

    suspend fun setFavorite(id: Long, favorite: Boolean) {
        noteDao.edit(id) { it.edited().copy(favorite = favorite) }
    }

    suspend fun deleteNote(id: Long) {
        noteDao.edit(id) { it.copy(deleted = true) }
    }

    suspend fun trash(): List<NoteDto> {
        val api = currentApi() ?: throw IllegalStateException("Not logged in")
        return try {
            api.trash()
        } catch (e: HttpException) {
            throw e.authAware()
        }
    }

    // Restores the note on the server and stores it locally in the same step:
    // the next incremental pull only sends a stub for it, because its modified
    // time is older than the sync watermark.
    suspend fun restoreFromTrash(id: Long) {
        val api = currentApi() ?: throw IllegalStateException("Not logged in")
        try {
            api.restoreNote(id)
            noteDao.upsert(api.note(id).toEntity())
        } catch (e: HttpException) {
            throw e.authAware()
        }
    }

    suspend fun purgeFromTrash(id: Long) {
        val api = currentApi() ?: throw IllegalStateException("Not logged in")
        try {
            api.purgeNote(id)
        } catch (e: HttpException) {
            throw e.authAware()
        }
    }

    suspend fun getNotesSettings(): SettingsResponse? = currentApi()?.settings()
    suspend fun updateNotesSettings(settings: SettingsResponse): SettingsResponse? =
        currentApi()?.updateSettings(settings)

    private suspend fun currentApi(): NotesApi? {
        val session = sessionStore.session.first() ?: return null
        return apiFactory(session)
    }

    private suspend fun clearLocalData() {
        noteDao.clear()
    }

    private fun HttpException.authAware(): Throwable =
        if (code() == 401) AuthExpiredException() else this
}
