package app.ocnotes

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.ocnotes.data.session.Session
import app.ocnotes.data.settings.AppSettings
import app.ocnotes.data.settings.NoteOpenMode
import app.ocnotes.data.settings.ThemeMode
import app.ocnotes.sync.SyncScheduler
import app.ocnotes.ui.RequestLocalNetworkPermission
import app.ocnotes.ui.editor.NoteEditorScreen
import app.ocnotes.ui.editor.NoteEditorViewModel
import app.ocnotes.ui.list.NotesCounts
import app.ocnotes.ui.list.NotesScreen
import app.ocnotes.ui.list.NotesViewModel
import app.ocnotes.ui.list.CategoryCount
import app.ocnotes.ui.trash.TrashScreen
import app.ocnotes.ui.trash.TrashViewModel
import app.ocnotes.ui.login.LoginScreen
import app.ocnotes.ui.login.LoginViewModel
import app.ocnotes.ui.settings.SettingsScreen
import app.ocnotes.ui.settings.SettingsViewModel
import app.ocnotes.ui.theme.NotesTheme
import app.ocnotes.update.InstallPermissionDialog
import app.ocnotes.update.UpdateDialog
import app.ocnotes.update.UpdateMessage
import app.ocnotes.update.UpdateViewModel

// Screen routing. -1 = list, 0 = new note, >0 = edit note by id.
private const val SCREEN_LIST = -1L
private const val SCREEN_NEW = 0L
private const val SCREEN_SETTINGS = -2L
private const val SCREEN_TRASH = -3L

// Screens ordered by depth, so the slide always goes the same way.
private fun screenRank(screen: Long): Int = when {
    screen == SCREEN_LIST -> 0
    screen == SCREEN_SETTINGS || screen == SCREEN_TRASH -> 1
    else -> 2
}

class MainActivity : ComponentActivity() {

    private val repository get() = (application as OcnotesApplication).container.repository
    private val settingsStore get() = (application as OcnotesApplication).container.settingsStore

    private val loginViewModel: LoginViewModel by viewModels {
        LoginViewModel.factory(repository)
    }
    private val notesViewModel: NotesViewModel by viewModels {
        NotesViewModel.factory(repository)
    }
    private val settingsViewModel: SettingsViewModel by viewModels {
        SettingsViewModel.factory(settingsStore)
    }
    private val updateViewModel: UpdateViewModel by viewModels {
        val container = (application as OcnotesApplication).container
        UpdateViewModel.factory(
            container.updateRepository,
            container.updateInstaller,
            BuildConfig.VERSION_NAME,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val launchNoteId = if (savedInstanceState == null) {
            intent?.getLongExtra("noteId", -1L) ?: -1L
        } else {
            -1L
        }
        setContent {
            RequestLocalNetworkPermission()
            val settings by settingsViewModel.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            val darkTheme = when (settings.theme) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            // Edge-to-edge (targetSdk 35+): the app background sits under the
            // system bars, so their icons must follow the effective theme.
            LaunchedEffect(darkTheme) {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
            LaunchedEffect(settings.preventScreenshots) {
                if (settings.preventScreenshots) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
            NotesTheme(darkTheme = darkTheme) {
                val session by repository.session.collectAsStateWithLifecycle(initialValue = null)
                // Replacing credentials keeps the local database, so it is a
                // separate screen reachable while a session is active.
                var updatingCredentials by rememberSaveable { mutableStateOf(false) }

                if (session == null) {
                    val state by loginViewModel.state.collectAsStateWithLifecycle()
                    LoginScreen(
                        state = state,
                        onServerUrlChange = loginViewModel::onServerUrlChange,
                        onUsernameChange = loginViewModel::onUsernameChange,
                        onTokenChange = loginViewModel::onTokenChange,
                        onLogin = loginViewModel::login,
                    )
                } else if (updatingCredentials) {
                    val state by loginViewModel.state.collectAsStateWithLifecycle()
                    val entryToken = remember { session?.token.orEmpty() }
                    LaunchedEffect(Unit) {
                        loginViewModel.startCredentialUpdate(
                            serverUrl = session?.serverUrl.orEmpty(),
                            username = session?.username.orEmpty(),
                        )
                    }
                    // The token reaching the session store is the proof that the
                    // swap worked; then the list comes back and the sync resumes.
                    LaunchedEffect(session?.token) {
                        val token = session?.token
                        if (token != null && token != entryToken) updatingCredentials = false
                    }
                    LoginScreen(
                        state = state,
                        onServerUrlChange = loginViewModel::onServerUrlChange,
                        onUsernameChange = loginViewModel::onUsernameChange,
                        onTokenChange = loginViewModel::onTokenChange,
                        onLogin = loginViewModel::login,
                        onCancel = { updatingCredentials = false },
                    )
                } else {
                    AppContent(
                        session = session,
                        initialNoteId = launchNoteId,
                        onReauthenticate = { updatingCredentials = true },
                    )
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun AppContent(
        session: Session?,
        initialNoteId: Long = -1L,
        onReauthenticate: () -> Unit = {},
    ) {
        val settings by settingsViewModel.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
        val categories by notesViewModel.categories.collectAsStateWithLifecycle()
        val counts by notesViewModel.counts.collectAsStateWithLifecycle()
        val categoryNames = categories.map { it.name }
        val updateState by updateViewModel.state.collectAsStateWithLifecycle()

        var screen by rememberSaveable { mutableStateOf(if (initialNoteId > 0) initialNoteId else SCREEN_LIST) }
        var editorKey by rememberSaveable { mutableStateOf(0L) }

        // The ViewModel is scoped to the Activity, so the constructor cannot trigger the
        // sync: after signing out and in again it would never run, and the list would stay
        // empty because signing out clears the local database.
        LaunchedEffect(session) {
            if (session != null) notesViewModel.sync()
        }

        BackHandler(enabled = screen != SCREEN_LIST) {
            screen = SCREEN_LIST
        }

        // Announce a newer release on start (at most once a day) and report what an
        // on-demand check found.
        LaunchedEffect(Unit) { updateViewModel.checkOnStart() }
        LaunchedEffect(updateState.message) {
            val message = updateState.message ?: return@LaunchedEffect
            val text = when (message) {
                UpdateMessage.UpToDate -> getString(R.string.update_up_to_date)
                is UpdateMessage.RateLimited -> getString(R.string.update_rate_limited)
                UpdateMessage.CheckFailed -> getString(R.string.update_check_failed)
                UpdateMessage.DownloadFailed -> getString(R.string.update_download_failed)
            }
            Toast.makeText(this@MainActivity, text, Toast.LENGTH_LONG).show()
            updateViewModel.messageShown()
        }

        val conflict by repository.conflict.collectAsStateWithLifecycle()
        LaunchedEffect(conflict) {
            val title = conflict?.copy?.title ?: return@LaunchedEffect
            Toast.makeText(this@MainActivity, getString(R.string.note_conflict, title), Toast.LENGTH_LONG).show()
            repository.conflictShown()
        }

        LaunchedEffect(settings.syncIntervalMinutes, settings.backgroundSync, settings.wifiOnly) {
            SyncScheduler.schedule(
                context = this@MainActivity,
                minutes = settings.syncIntervalMinutes.toLong(),
                enabled = settings.backgroundSync,
                wifiOnly = settings.wifiOnly,
            )
        }

        AnimatedContent(
            targetState = screen,
            transitionSpec = {
                val forward = screenRank(targetState) > screenRank(initialState)
                (slideInHorizontally(tween(300)) { w -> if (forward) w else -w }) togetherWith
                    (slideOutHorizontally(tween(300)) { w -> if (forward) -w else w })
            },
            label = "note-navigation",
        ) { target ->
            when {
                target == SCREEN_TRASH -> TrashScreen(
                    viewModel = viewModel { TrashViewModel(repository) },
                    onBack = { screen = SCREEN_LIST },
                )
                    target == SCREEN_SETTINGS -> SettingsScreen(
                    viewModel = settingsViewModel,
                    onBack = { screen = SCREEN_LIST },
                    onReauthenticate = onReauthenticate,
                    updateState = updateState,
                    onCheckUpdates = updateViewModel::checkNow,
                    onShowUpdate = updateViewModel::showAnnouncement,
                )
                    target == SCREEN_NEW -> NoteEditorScreen(
                        viewModel = viewModel(key = "editor-$editorKey") {
                            NoteEditorViewModel(repository, null, startInEdit = settings.directEditing)
                        },
                        categories = categoryNames,
                        monospace = settings.monospace,
                        fontSizeSp = settings.fontSizeSp,
                        styled = settings.noteOpenMode == NoteOpenMode.RICH,
                        keepScreenOn = settings.keepScreenOn,
                        onClose = { screen = SCREEN_LIST },
                    )
                    target > 0L -> NoteEditorScreen(
                        viewModel = viewModel(key = "editor-$editorKey") {
                            NoteEditorViewModel(repository, target, startInEdit = settings.directEditing)
                        },
                        categories = categoryNames,
                        monospace = settings.monospace,
                        fontSizeSp = settings.fontSizeSp,
                        styled = settings.noteOpenMode == NoteOpenMode.RICH,
                        keepScreenOn = settings.keepScreenOn,
                        onClose = { screen = SCREEN_LIST },
                    )
                    else -> {
                        val notes by notesViewModel.notes.collectAsStateWithLifecycle()
                        val scope by notesViewModel.scopeState.collectAsStateWithLifecycle()
                        val syncing by notesViewModel.syncing.collectAsStateWithLifecycle()
                        val syncError by notesViewModel.syncError.collectAsStateWithLifecycle()
                        val authExpired by notesViewModel.authExpired.collectAsStateWithLifecycle()
                        val logoutPendingCount by notesViewModel.logoutPendingCount.collectAsStateWithLifecycle()
                        val query by notesViewModel.query.collectAsStateWithLifecycle()
                        val session by repository.session.collectAsStateWithLifecycle(initialValue = null)
                        val userInitial = session?.username?.trim()?.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
                        NotesScreen(
                            notes = notes,
                            scope = scope,
                            counts = counts,
                            categories = categories,
                            syncing = syncing,
                            gridView = settings.gridView,
                            swipeActions = settings.swipeActions,
                            syncError = syncError,
                            authExpired = authExpired,
                            userInitial = userInitial,
                            query = query,
                            onQueryChange = notesViewModel::setQuery,
                            onSelectScope = notesViewModel::selectScope,
                            onToggleFavorite = notesViewModel::toggleFavorite,
                            onDeleteNote = notesViewModel::deleteNote,
                            onNoteClick = {
                                editorKey++
                                screen = it.id
                            },
                            onNewNote = {
                                editorKey++
                                screen = SCREEN_NEW
                            },
                            onSync = notesViewModel::sync,
                            onLogout = notesViewModel::requestLogout,
                            onCancelLogout = notesViewModel::cancelLogout,
                            onConfirmLogout = notesViewModel::confirmLogout,
                            logoutPendingCount = logoutPendingCount,
                            onReauthenticate = onReauthenticate,
                            onOpenSettings = { screen = SCREEN_SETTINGS },
                            onOpenTrash = { screen = SCREEN_TRASH },
                        )
                    }
                }
        }

        if (updateState.update != null && !updateState.announced) {
            UpdateDialog(
                state = updateState,
                onDownload = updateViewModel::download,
                onInstall = updateViewModel::install,
                onOpenRelease = { url ->
                    runCatching {
                        startActivity(
                            Intent(Intent.ACTION_VIEW, url.toUri())
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                },
                onLater = updateViewModel::dismissAnnouncement,
                onSkip = updateViewModel::skip,
                onCancelDownload = updateViewModel::cancelDownload,
            )
        }
        if (updateState.needsInstallPermission) {
            InstallPermissionDialog(
                onAllow = updateViewModel::openInstallSettings,
                onDismiss = updateViewModel::installPermissionHandled,
            )
        }
    }
}
