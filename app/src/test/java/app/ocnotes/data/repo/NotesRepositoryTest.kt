package app.ocnotes.data.repo

import app.ocnotes.data.remote.dto.NoteDto
import app.ocnotes.testutil.FakeNoteDao
import app.ocnotes.testutil.FakeNotesApi
import app.ocnotes.testutil.FakeSessionStore
import app.ocnotes.testutil.note
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.HttpException

class NotesRepositoryTest {

    private fun repo(
        sessionStore: FakeSessionStore = FakeSessionStore(),
        dao: FakeNoteDao = FakeNoteDao(),
        api: FakeNotesApi = FakeNotesApi(),
    ) = NotesRepository(
        sessionStore = sessionStore,
        noteDao = dao,
        apiFactory = { api },
    )

    @Test
    fun `login saves the session on success`() = runTest {
        val sessionStore = FakeSessionStore()
        val repo = repo(sessionStore = sessionStore)

        val result = repo.login("https://example.com", "alice", "token")

        assertEquals(NotesRepository.LoginResult.Success, result)
        assertEquals("alice", sessionStore.session.first()?.username)
    }

    @Test
    fun `login reports 401 without saving the session`() = runTest {
        val sessionStore = FakeSessionStore()
        val api = FakeNotesApi(settingsErrorCode = 401)
        val repo = repo(sessionStore = sessionStore, api = api)

        val result = repo.login("https://example.com", "alice", "bad")

        assertTrue(result is NotesRepository.LoginResult.Error)
        assertNull(sessionStore.session.first())
    }

    @Test
    fun `login clears local data when the account changes`() = runTest {
        val sessionStore = FakeSessionStore()
        val dao = FakeNoteDao().apply { notes.add(note(1)) }
        val repo = repo(sessionStore = sessionStore, dao = dao)

        repo.login("https://example.com", "alice", "token")

        assertTrue(dao.notes.isEmpty())
    }

    @Test
    fun `sync runs initial pull when the database is empty`() = runTest {
        val sessionStore = FakeSessionStore()
        sessionStore.save(app.ocnotes.data.session.Session("https://example.com", "alice", "token"))
        val dao = FakeNoteDao()
        val api = FakeNotesApi(notesResponse = listOf(NoteDto(1, etag = "e", readonly = false, modified = 5, title = "a", category = "", content = "a", favorite = false)))
        val repo = repo(sessionStore, dao, api)

        repo.sync()

        assertEquals(listOf<Long?>(null), api.notesCalls)
        assertEquals(1, dao.notes.size)
    }

    @Test
    fun `createNote posts and stores the returned note`() = runTest {
        val sessionStore = FakeSessionStore()
        sessionStore.save(app.ocnotes.data.session.Session("https://example.com", "alice", "token"))
        val dao = FakeNoteDao()
        val api = FakeNotesApi()
        val repo = repo(sessionStore, dao, api)

        repo.createNote("hello", "hello\nworld", "cat")

        assertEquals("hello", api.createCalls.first().title)
        assertEquals(1, dao.notes.size)
    }

    @Test
    fun `updateNote stores the edit and flags it dirty`() = runTest {
        val sessionStore = FakeSessionStore()
        sessionStore.save(app.ocnotes.data.session.Session("https://example.com", "alice", "token"))
        val dao = FakeNoteDao().apply { notes.add(note(1, content = "old")) }
        val repo = repo(sessionStore, dao)

        repo.updateNote(dao.notes.first(), "hello", "new body", "cat")

        val stored = dao.notes.first { it.id == 1L }
        assertEquals("new body", stored.content)
        assertEquals("cat", stored.category)
        assertTrue(stored.dirty)
    }

    @Test
    fun `setFavorite flags dirty and deleteNote leaves a tombstone`() = runTest {
        val sessionStore = FakeSessionStore()
        sessionStore.save(app.ocnotes.data.session.Session("https://example.com", "alice", "token"))
        val dao = FakeNoteDao().apply { notes.add(note(1)) }
        val repo = repo(sessionStore, dao)

        repo.setFavorite(1, true)
        assertTrue(dao.notes.first { it.id == 1L }.dirty)
        assertTrue(dao.notes.first { it.id == 1L }.favorite)

        repo.deleteNote(1)
        assertTrue(dao.notes.first { it.id == 1L }.deleted)
    }

    @Test
    fun `sync turns a 401 into an expired session`() = runTest {
        val sessionStore = FakeSessionStore()
        sessionStore.save(app.ocnotes.data.session.Session("https://example.com", "alice", "token"))
        val repo = repo(sessionStore, FakeNoteDao(), FakeNotesApi(notesErrorCode = 401))

        try {
            repo.sync()
            fail("expected AuthExpiredException")
        } catch (e: AuthExpiredException) {
            assertEquals("Session expired", e.message)
        }
    }

    @Test
    fun `sync keeps other HTTP errors untouched`() = runTest {
        val sessionStore = FakeSessionStore()
        sessionStore.save(app.ocnotes.data.session.Session("https://example.com", "alice", "token"))
        val repo = repo(sessionStore, FakeNoteDao(), FakeNotesApi(notesErrorCode = 500))

        try {
            repo.sync()
            fail("expected HttpException")
        } catch (e: HttpException) {
            assertEquals(500, e.code())
        }
    }

    @Test
    fun `pendingChangeCount counts queued edits and deletes only`() = runTest {
        val dao = FakeNoteDao().apply {
            notes.add(note(1, dirty = true))
            notes.add(note(2, deleted = true))
            notes.add(note(3))
        }
        val repo = repo(FakeSessionStore(), dao, FakeNotesApi())

        assertEquals(2, repo.pendingChangeCount())
    }
    @Test
    fun `trash returns what the server keeps`() = runTest {
        val sessionStore = FakeSessionStore()
        sessionStore.save(app.ocnotes.data.session.Session("https://example.com", "alice", "token"))
        val api = FakeNotesApi().apply {
            trashResponse = listOf(
                NoteDto(id = 7, etag = "e7", modified = 1, title = "Old", deletedAt = 100),
                NoteDto(id = 9, etag = "e9", modified = 2, title = "Older", deletedAt = 50),
            )
        }
        val repo = repo(sessionStore = sessionStore, api = api)

        val items = repo.trash()

        assertEquals(listOf(7L, 9L), items.map { it.id })
        assertEquals(100L, items.first().deletedAt)
    }

    @Test
    fun `trash turns a 401 into an expired session`() = runTest {
        val sessionStore = FakeSessionStore()
        sessionStore.save(app.ocnotes.data.session.Session("https://example.com", "alice", "token"))
        val repo = repo(sessionStore = sessionStore, api = FakeNotesApi().apply { trashErrorCode = 401 })

        try {
            repo.trash()
            fail("expected AuthExpiredException")
        } catch (e: AuthExpiredException) {
            // The view model maps it to "La sesión ha caducado".
        }
    }

    @Test
    fun `restore brings the note back and stores it locally`() = runTest {
        val sessionStore = FakeSessionStore()
        sessionStore.save(app.ocnotes.data.session.Session("https://example.com", "alice", "token"))
        val dao = FakeNoteDao()
        val api = FakeNotesApi(
            createdNote = NoteDto(id = 7, etag = "e7", modified = 5, title = "Back", category = "", content = "c"),
        )
        val repo = repo(sessionStore, dao, api)

        repo.restoreFromTrash(7)

        assertEquals(listOf(7L), api.restoreCalls)
        assertEquals(listOf(7L), dao.notes.map { it.id })
        assertEquals("Back", dao.notes.single().title)
    }

    @Test
    fun `purge deletes the note on the server and leaves no local copy`() = runTest {
        val sessionStore = FakeSessionStore()
        sessionStore.save(app.ocnotes.data.session.Session("https://example.com", "alice", "token"))
        val dao = FakeNoteDao()
        val api = FakeNotesApi()
        val repo = repo(sessionStore, dao, api)

        repo.purgeFromTrash(7)

        assertEquals(listOf(7L), api.purgeCalls)
        assertTrue(dao.notes.isEmpty())
    }
}
