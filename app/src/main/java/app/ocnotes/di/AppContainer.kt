package app.ocnotes.di

import android.content.Context
import androidx.room.Room
import app.ocnotes.R
import app.ocnotes.data.local.OcnotesDatabase
import app.ocnotes.data.remote.ApiClient
import app.ocnotes.data.remote.Credentials
import app.ocnotes.data.repo.NotesRepository
import app.ocnotes.data.session.DataStoreSessionStore
import app.ocnotes.data.session.SessionStore
import app.ocnotes.data.settings.DataStoreSettingsStore
import app.ocnotes.data.settings.SettingsStore
import app.ocnotes.update.ApkUpdateInstaller
import app.ocnotes.update.DataStoreUpdateStore
import app.ocnotes.update.GitHubReleases
import app.ocnotes.update.GitHubUpdateRepository
import app.ocnotes.update.UpdateInstaller
import app.ocnotes.update.UpdateRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

// Manual DI (no Hilt for the MVP): a single graph owned by the Application.
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val database: OcnotesDatabase = Room.databaseBuilder(
        appContext,
        OcnotesDatabase::class.java,
        "ocnotes.db",
    ).addMigrations(OcnotesDatabase.MIGRATION_1_2).build()

    private val dataStoreSessionStore = DataStoreSessionStore(appContext)
    val sessionStore: SessionStore = dataStoreSessionStore

    val settingsStore: SettingsStore = DataStoreSettingsStore(appContext)

    val repository: NotesRepository = NotesRepository(
        sessionStore = sessionStore,
        noteDao = database.noteDao(),
        copySuffix = { appContext.getString(R.string.conflicted_copy) },
        apiFactory = { session ->
            ApiClient.create(session.baseUrl) { Credentials(session.username, session.token) }
        },
    )

    // The updater talks to GitHub only: no credentials, no interceptors of the Notes API.
    private val updateHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    val updateInstaller: UpdateInstaller by lazy {
        ApkUpdateInstaller(appContext, updateHttpClient)
    }

    val updateRepository: UpdateRepository by lazy {
        GitHubUpdateRepository(
            fetchReleases = {
                withContext(Dispatchers.IO) {
                    GitHubReleases.fetch(updateHttpClient, UPDATE_OWNER, UPDATE_REPO)
                }
            },
            store = DataStoreUpdateStore(appContext),
        )
    }

    // Encrypts a token left in plain text by an older version.
    suspend fun migrateLegacyToken() {
        dataStoreSessionStore.migrateLegacyToken()
    }

    private companion object {
        /** The repository the app's releases are published from. */
        const val UPDATE_OWNER = "gnacho"
        const val UPDATE_REPO = "ocnotes-android"
    }
}
