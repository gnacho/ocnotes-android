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
import app.ocnotes.sync.SyncEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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
    private val apiFactory: (Session) -> NotesApi,
) {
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

    suspend fun sync() {
        val session = sessionStore.session.first() ?: return
        val engine = SyncEngine(apiFactory(session), noteDao)
        try {
            engine.pushPending()
            val hasNotes = noteDao.getHighestModified() != null
            if (hasNotes) engine.incrementalSync() else engine.initialSync()
        } catch (e: HttpException) {
            throw e.authAware()
        }
    }

    // Pushes queued edits/deletes without pulling. Used after a save so the
    // server receives the change promptly; failures keep the local queue.
    suspend fun pushPending() {
        val session = sessionStore.session.first() ?: return
        try {
            SyncEngine(apiFactory(session), noteDao).pushPending()
        } catch (e: HttpException) {
            throw e.authAware()
        }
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

    suspend fun updateNote(id: Long, title: String, content: String, category: String) {
        val current = noteDao.getByIdOnce(id) ?: return
        noteDao.upsert(
            current.copy(
                title = title.ifBlank { deriveTitle(content) },
                content = content,
                category = category,
                dirty = true,
            )
        )
    }

    suspend fun setFavorite(id: Long, favorite: Boolean) {
        val current = noteDao.getByIdOnce(id) ?: return
        noteDao.upsert(current.copy(favorite = favorite, dirty = true))
    }

    suspend fun deleteNote(id: Long) {
        val current = noteDao.getByIdOnce(id) ?: return
        noteDao.upsert(current.copy(deleted = true))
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
