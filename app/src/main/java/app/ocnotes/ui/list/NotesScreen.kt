package app.ocnotes.ui.list

import app.ocnotes.ui.text
import app.ocnotes.ui.UiError
import androidx.compose.ui.res.pluralStringResource
import app.ocnotes.R
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import app.ocnotes.data.local.NoteEntity
import app.ocnotes.ui.theme.FavoriteStar
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    notes: List<NoteEntity>,
    scope: NotesScope,
    counts: NotesCounts,
    categories: List<CategoryCount>,
    syncing: Boolean,
    gridView: Boolean = false,
    swipeActions: Boolean = true,
    syncError: UiError? = null,
    authExpired: Boolean = false,
    userInitial: String = "?",
    query: String,
    onQueryChange: (String) -> Unit,
    onSelectScope: (NotesScope) -> Unit,
    onToggleFavorite: (NoteEntity) -> Unit,
    onDeleteNote: (NoteEntity) -> Unit,
    onNoteClick: (NoteEntity) -> Unit,
    onNewNote: () -> Unit,
    onSync: () -> Unit,
    onLogout: () -> Unit,
    onCancelLogout: () -> Unit = {},
    onConfirmLogout: () -> Unit = {},
    logoutPendingCount: Int? = null,
    onReauthenticate: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenTrash: () -> Unit,
) {
    val entries = remember(notes) { buildNoteList(notes) }
    var drawerOpen by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = drawerOpen) { drawerOpen = false }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                NotesTopBar(
                    query = query,
                    onQueryChange = onQueryChange,
                    userInitial = userInitial,
                    onMenu = { drawerOpen = true },
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = onNewNote,
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.new_note))
                }
            },
        ) { padding ->
            PullToRefreshBox(
                isRefreshing = syncing,
                onRefresh = onSync,
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                when {
                    entries.isEmpty() -> Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (syncError != null) SyncBanner(syncError)
                        if (authExpired) AuthBanner(onReauthenticate)
                        Text(
                            text = if (query.isBlank()) stringResource(R.string.notes_empty) else stringResource(R.string.notes_no_results),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    gridView -> LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (syncError != null) {
                            item { SyncBanner(syncError) }
                        }
                        if (authExpired) {
                            item { AuthBanner(onReauthenticate) }
                        }
                        items(entries.filterIsInstance<NoteListEntry.Card>(), key = { it.note.id }) { entry ->
                            GridNoteCard(
                                note = entry.note,
                                onToggleFavorite = { onToggleFavorite(entry.note) },
                                onClick = { onNoteClick(entry.note) },
                            )
                        }
                    }
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (syncError != null) {
                            item { SyncBanner(syncError) }
                        }
                        if (authExpired) {
                            item { AuthBanner(onReauthenticate) }
                        }
                        items(entries, key = { keyOf(it) }) { entry ->
                            when (entry) {
                                is NoteListEntry.Header -> SectionHeader(entry.section.label())
                                is NoteListEntry.Card -> {
                                    if (swipeActions) {
                                        SwipeableNoteCard(
                                            note = entry.note,
                                            onToggleFavorite = { onToggleFavorite(entry.note) },
                                            onDelete = { onDeleteNote(entry.note) },
                                            onClick = { onNoteClick(entry.note) },
                                        )
                                    } else {
                                        NoteCard(
                                            note = entry.note,
                                            onToggleFavorite = { onToggleFavorite(entry.note) },
                                            onClick = { onNoteClick(entry.note) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = drawerOpen,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.32f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { drawerOpen = false },
            )
        }

        AnimatedVisibility(
            visible = drawerOpen,
            enter = slideInHorizontally(initialOffsetX = { -it }),
            exit = slideOutHorizontally(targetOffsetX = { -it }),
            modifier = Modifier.align(Alignment.TopStart),
        ) {
            ModalDrawerSheet(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(drawerWidth(LocalConfiguration.current.screenWidthDp)),
            ) {
                var showAbout by remember { mutableStateOf(false) }
                fun pick(s: NotesScope) {
                    onSelectScope(s)
                    drawerOpen = false
                }
                Column(Modifier.fillMaxSize().padding(vertical = 16.dp)) {
                    Text(
                        "ocnotes",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { drawerOpen = false }
                            .padding(horizontal = 16.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    DrawerItem(stringResource(R.string.notes_all), Icons.Outlined.Schedule, counts.total, scope == NotesScope.All) { pick(NotesScope.All) }
                    DrawerItem(stringResource(R.string.notes_favorites), Icons.Outlined.StarBorder, counts.favorites, scope == NotesScope.Favorites) { pick(NotesScope.Favorites) }
                    DrawerItem(stringResource(R.string.notes_uncategorized), Icons.Outlined.Folder, counts.uncategorized, scope == NotesScope.Uncategorized) { pick(NotesScope.Uncategorized) }
                    DrawerItem(stringResource(R.string.notes_trash), Icons.Outlined.Delete, null, false) {
                        drawerOpen = false
                        onOpenTrash()
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        categories.forEach { c ->
                            DrawerItem(
                                c.name,
                                Icons.Outlined.Folder,
                                c.count,
                                scope == NotesScope.Category(c.name),
                            ) { pick(NotesScope.Category(c.name)) }
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    DrawerItem(stringResource(R.string.notes_settings), Icons.Filled.Settings, null, false) {
                        drawerOpen = false
                        onOpenSettings()
                    }
                    DrawerItem(stringResource(R.string.notes_about), Icons.Outlined.Info, null, false) { showAbout = true }
                    TextButton(onClick = onLogout, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(stringResource(R.string.notes_logout))
                    }
                }
                if (showAbout) {
                    AlertDialog(
                        onDismissRequest = { showAbout = false },
                        title = { Text(stringResource(R.string.app_name)) },
                        text = { Text(stringResource(R.string.notes_about_text, app.ocnotes.BuildConfig.VERSION_NAME)) },
                        confirmButton = { TextButton(onClick = { showAbout = false }) { Text(stringResource(R.string.close)) } },
                    )
                }
            }
        }
        if (logoutPendingCount != null) {
            AlertDialog(
                onDismissRequest = onCancelLogout,
                title = { Text(stringResource(R.string.notes_unsynced_title)) },
                text = {
                    Text(
                        pluralStringResource(
                            R.plurals.notes_unsynced_message,
                            logoutPendingCount,
                            logoutPendingCount,
                        ),
                    )
                },
                dismissButton = { TextButton(onClick = onCancelLogout) { Text(stringResource(R.string.cancel)) } },
                confirmButton = { TextButton(onClick = onConfirmLogout) { Text(stringResource(R.string.notes_logout)) } },
            )
        }
    }
}

private fun keyOf(entry: NoteListEntry): Any = when (entry) {
    is NoteListEntry.Header -> "h:${entry.section}"
    is NoteListEntry.Card -> "n:${entry.note.id}"
}

@Composable
private fun SyncBanner(error: UiError) {
    Text(
        text = error.text(),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
    )
}

// Expired credentials look like a sync failure but have a fix, so this banner
// carries the action instead of a raw HTTP code.
@Composable
private fun AuthBanner(onReauthenticate: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.error_session_expired),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onReauthenticate) { Text(stringResource(R.string.sign_in)) }
    }
}

@Composable
private fun NotesTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    userInitial: String,
    onMenu: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onMenu) {
            Icon(Icons.Filled.Menu, contentDescription = stringResource(R.string.notes_menu))
        }
        TextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f),
            placeholder = {
                Text(stringResource(R.string.notes_search_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            singleLine = true,
            shape = RoundedCornerShape(26.dp),
            trailingIcon = {
                if (query.isEmpty()) {
                    Icon(Icons.Outlined.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.notes_clear_search))
                    }
                }
            },
            textStyle = MaterialTheme.typography.bodyLarge,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                cursorColor = MaterialTheme.colorScheme.primary,
                focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = userInitial,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun DateSection.label(): String = when (this) {
    DateSection.Today -> stringResource(R.string.section_today)
    DateSection.Yesterday -> stringResource(R.string.section_yesterday)
    DateSection.ThisWeek -> stringResource(R.string.section_this_week)
    DateSection.LastWeek -> stringResource(R.string.section_last_week)
    DateSection.ThisMonth -> stringResource(R.string.section_this_month)
    DateSection.LastMonth -> stringResource(R.string.section_last_month)
    is DateSection.Month -> stringResource(
        R.string.section_month_year,
        stringArrayResource(R.array.months_long)[month - 1],
        year,
    )
}

@Composable
private fun cardDateLabel(epochSeconds: Long): String {
    val d = cardDate(epochSeconds)
    return stringResource(R.string.card_date, d.dayOfMonth, stringArrayResource(R.array.months_short)[d.monthValue - 1])
}

@Composable
private fun SectionHeader(label: String) {
    Text(
        text = label,
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 2.dp),
    )
}

@Composable
private fun DrawerItem(
    label: String,
    icon: ImageVector,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    NavigationDrawerItem(
        icon = { Icon(icon, contentDescription = null) },
        label = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (count != null) {
                    Text(
                        text = count.toString(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        },
        selected = selected,
        onClick = onClick,
        modifier = Modifier.padding(horizontal = 12.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableNoteCard(
    note: NoteEntity,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit,
) {
    // Scoped to the note id so a recycled item never inherits another card's
    // offset, and confirmValueChange returns false so the card always springs
    // back after running the action. Without that it stayed pushed aside.
    key(note.id) {
        val state = rememberSwipeToDismissBoxState(
            confirmValueChange = { value ->
                when (value) {
                    SwipeToDismissBoxValue.StartToEnd -> onToggleFavorite()
                    SwipeToDismissBoxValue.EndToStart -> onDelete()
                    SwipeToDismissBoxValue.Settled -> Unit
                }
                false
            },
        )
        SwipeToDismissBox(
            state = state,
            backgroundContent = {
                val bg = if (state.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(14.dp))
                        .background(bg)
                        .padding(horizontal = 20.dp),
                    contentAlignment = if (state.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                        Alignment.CenterEnd
                    } else {
                        Alignment.CenterStart
                    },
                ) {
                    Text(
                        if (state.dismissDirection == SwipeToDismissBoxValue.EndToStart) stringResource(R.string.delete) else stringResource(R.string.favorite),
                    )
                }
            },
        ) {
            NoteCard(note = note, onToggleFavorite = onToggleFavorite, onClick = onClick)
        }
    }
}

@Composable
private fun NoteCard(
    note: NoteEntity,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit,
) {
    val newNote = stringResource(R.string.new_note)
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (note.favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = stringResource(R.string.favorite),
                    tint = if (note.favorite) FavoriteStar else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(2.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = note.title.ifBlank { newNote },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = cardDateLabel(note.modified),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val preview = plainPreview(note.content, note.title)
                if (preview.isNotEmpty() || note.category.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = preview,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (note.category.isNotBlank()) {
                            Spacer(Modifier.width(8.dp))
                            CategoryChip(note.category)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GridNoteCard(
    note: NoteEntity,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit,
) {
    val newNote = stringResource(R.string.new_note)
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = note.title.ifBlank { newNote },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onToggleFavorite, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = if (note.favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = stringResource(R.string.favorite),
                        tint = if (note.favorite) FavoriteStar else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            val preview = plainPreview(note.content, note.title)
            if (preview.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = cardDateLabel(note.modified),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (note.category.isNotBlank()) {
                    CategoryChip(note.category)
                }
            }
        }
    }
}

@Composable
private fun CategoryChip(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

// The drawer is half the screen on a phone, narrower on wide screens, and never
// wider than MAX_DRAWER_DP, like the official Nextcloud clients.
private const val MIN_DRAWER_DP = 240f
private const val MAX_DRAWER_DP = 320f

private fun drawerWidth(screenWidthDp: Int): Dp {
    val width = if (screenWidthDp > 0) screenWidthDp.toFloat() else 360f
    return (width * 0.5f).coerceIn(MIN_DRAWER_DP, MAX_DRAWER_DP).dp
}
