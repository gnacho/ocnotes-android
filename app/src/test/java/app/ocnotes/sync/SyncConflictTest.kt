package app.ocnotes.sync

import app.ocnotes.data.remote.NotesApi
import app.ocnotes.data.remote.dto.CreateNoteRequest
import app.ocnotes.data.remote.dto.NoteDto
import app.ocnotes.data.remote.dto.UpdateNoteRequest
import app.ocnotes.data.repo.NotesRepository
import app.ocnotes.data.session.Session
import app.ocnotes.testutil.FakeNoteDao
import app.ocnotes.testutil.FakeNotesApi
import app.ocnotes.testutil.FakeSessionStore
import app.ocnotes.ui.editor.NoteEditorViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

// A server that stores notes and checks If-Match.
private class ServerApi : NotesApi by FakeNotesApi() {
    val stored = linkedMapOf<Long, NoteDto>()
    var clock = 1000L
    var rejects = emptyMap<Long, Int>()
    var duringUpdate: suspend () -> Unit = {}

    fun put(id: Long, content: String, modified: Long = ++clock, favorite: Boolean = false) {
        stored[id] = NoteDto(id, "v${++clock}", false, modified, "t$id", "", content, favorite)
    }

    fun texts() = stored.values.map { it.title to it.content }

    private fun fail(code: Int): Nothing = throw HttpException(Response.error<NoteDto>(code, "".toResponseBody(null)))

    private fun check(id: Long, etag: String): NoteDto {
        rejects[id]?.let { fail(it) }
        val note = stored[id] ?: fail(404)
        if (etag != "\"${note.etag}\"") fail(412)
        return note
    }

    override suspend fun notes(pruneBefore: Long?) =
        stored.values.map { if (pruneBefore != null && it.modified!! < pruneBefore) NoteDto(it.id) else it }

    override suspend fun note(id: Long): NoteDto = stored[id] ?: fail(404)

    override suspend fun createNote(body: CreateNoteRequest): NoteDto {
        val id = 100L + stored.size
        return NoteDto(id, "v${++clock}", false, clock, body.title, body.category, body.content, false)
            .also { stored[id] = it }
    }

    override suspend fun updateNote(id: Long, body: UpdateNoteRequest, etag: String): NoteDto {
        val note = check(id, etag)
        val updated = note.copy(
            etag = "v${++clock}",
            modified = clock,
            title = body.title ?: note.title,
            content = body.content ?: note.content,
            category = body.category ?: note.category,
            favorite = body.favorite ?: note.favorite,
        )
        stored[id] = updated
        duringUpdate.also { duringUpdate = {} }()
        return updated
    }

    override suspend fun deleteNote(id: Long, etag: String) {
        check(id, etag)
        stored.remove(id)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SyncConflictTest {
    private val dao = FakeNoteDao()
    private val api = ServerApi()
    private val repo = NotesRepository(FakeSessionStore(Session("https://example.com", "alice", "token")), dao) { api }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private suspend fun edit(id: Long, content: String) {
        val note = dao.getByIdOnce(id)!!
        repo.updateNote(note, note.title, content, note.category)
    }

    private fun local(id: Long) = dao.notes.first { it.id == id }

    @Test
    fun `leaving a note that was not edited keeps the newer version`() = runTest {
        api.put(1, "old")
        repo.sync()
        val editor = NoteEditorViewModel(repo, 1)
        api.put(1, "written on the web")
        repo.sync()

        editor.persist(close = true)

        assertTrue(editor.closed.value)
        assertEquals(listOf("t1" to "written on the web"), api.texts())
    }

    @Test
    fun `editing a note that changed while it was open keeps both versions`() = runTest {
        api.put(1, "old")
        repo.sync()
        val editor = NoteEditorViewModel(repo, 1)
        api.put(1, "written on the web")
        repo.sync()

        editor.onContentChange("written here")
        editor.persist()
        editor.onContentChange("written here, and more")
        editor.persist()

        val expected = listOf("t1" to "written on the web", "t1 (conflicted copy)" to "written here, and more")
        assertEquals(expected, api.texts())
        assertEquals("t1 (conflicted copy)", editor.title.value)
        assertEquals("t1 (conflicted copy)", repo.conflict.value?.copy?.title)
        assertEquals(expected, dao.notes.sortedBy { it.id }.map { it.title to it.content })
    }

    @Test
    fun `a conflict does not stop the rest of the sync`() = runTest {
        api.put(1, "a")
        api.put(2, "b")
        repo.sync()
        edit(1, "a here")
        edit(2, "b here")
        api.put(1, "a there")
        api.put(3, "new")

        repo.sync()

        assertEquals("b here", api.stored[2]!!.content)
        assertEquals("new", local(3).content)
        assertEquals(0, repo.pendingChangeCount())
        assertTrue(("t1 (conflicted copy)" to "a here") in api.texts())
        assertEquals("a there", api.stored[1]!!.content)
    }

    @Test
    fun `a note that the server rejects does not stop the others`() = runTest {
        api.put(1, "a")
        api.put(2, "b")
        repo.sync()
        edit(1, "a here")
        edit(2, "b here")
        api.put(3, "new")
        api.rejects = mapOf(1L to 413)

        val error = runCatching { repo.sync() }.exceptionOrNull()

        assertEquals(413, (error as HttpException).code())
        assertEquals("b here", api.stored[2]!!.content)
        assertEquals("new", local(3).content)
        assertTrue(local(1).dirty)
    }

    @Test
    fun `a change of favourite is not a conflict`() = runTest {
        api.put(1, "a")
        api.put(2, "b")
        repo.sync()
        edit(1, "a here")
        repo.setFavorite(2, true)
        api.put(1, "a", favorite = true)
        api.put(2, "b there")

        repo.sync()

        assertEquals(listOf("t1" to "a here", "t2" to "b there"), api.texts())
        assertTrue(api.stored[2]!!.favorite!!)
        assertNull(repo.conflict.value)
    }

    @Test
    fun `an edit made while the previous one is sent is kept`() = runTest {
        api.put(1, "v0")
        repo.sync()
        edit(1, "v1")
        api.duringUpdate = { edit(1, "v2") }

        repo.pushPending()
        assertEquals("v2", local(1).content)
        repo.sync()

        assertEquals(listOf("t1" to "v2"), api.texts())
    }

    @Test
    fun `an edited note that was deleted elsewhere is created again`() = runTest {
        api.put(1, "a")
        repo.sync()
        edit(1, "a here")
        api.stored.clear()

        repo.sync()

        assertEquals(listOf("t1" to "a here"), api.texts())
        assertEquals(listOf("a here"), dao.notes.map { it.content })
    }

    @Test
    fun `deleting a note that was rewritten elsewhere keeps it`() = runTest {
        api.put(1, "a")
        api.put(2, "b")
        repo.sync()
        repo.deleteNote(1)
        repo.deleteNote(2)
        api.put(1, "a there")
        api.put(2, "b", favorite = true)

        repo.sync()

        assertEquals(listOf("t1" to "a there"), api.texts())
        assertEquals(listOf("a there"), dao.notes.map { it.content })
    }

    @Test
    fun `a new note with an old date arrives`() = runTest {
        api.put(1, "a", modified = 500)
        repo.sync()
        api.put(2, "restored", modified = 100)

        repo.sync()

        assertEquals("restored", local(2).content)
    }
}
