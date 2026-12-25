package app.ocnotes.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ocnotes.R
import app.ocnotes.data.settings.FontSizeOption
import app.ocnotes.data.settings.NoteOpenMode
import app.ocnotes.data.settings.ThemeMode
import app.ocnotes.update.UpdateUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onReauthenticate: () -> Unit,
    updateState: UpdateUiState,
    onCheckUpdates: () -> Unit,
    onShowUpdate: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.notes_settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            SectionHeader(stringResource(R.string.settings_section_sync))
            SwitchRow(Icons.Outlined.Wifi, stringResource(R.string.settings_wifi_only), null, settings.wifiOnly) {
                viewModel.setWifiOnly(it)
            }
            SwitchRow(Icons.Outlined.Autorenew, stringResource(R.string.settings_background_sync), null, settings.backgroundSync) {
                viewModel.setBackgroundSync(it)
            }

            HorizontalDivider()
            SectionHeader(stringResource(R.string.settings_section_appearance))
            ValueRow(
                Icons.Outlined.DarkMode,
                stringResource(R.string.settings_theme),
                when (settings.theme) {
                    ThemeMode.SYSTEM -> stringResource(R.string.settings_theme_system)
                    ThemeMode.LIGHT -> stringResource(R.string.settings_theme_light)
                    ThemeMode.DARK -> stringResource(R.string.settings_theme_dark)
                },
            ) { dialog = "theme" }
            ValueRow(
                Icons.Outlined.Edit,
                stringResource(R.string.settings_open_mode),
                if (settings.noteOpenMode == NoteOpenMode.PLAIN) stringResource(R.string.settings_open_mode_plain) else stringResource(R.string.settings_open_mode_rich),
            ) { dialog = "openmode" }
            SwitchRow(
                Icons.Outlined.TextFields,
                stringResource(R.string.settings_direct_editing),
                stringResource(R.string.settings_direct_editing_hint),
                settings.directEditing,
            ) { viewModel.setDirectEditing(it) }
            SwitchRow(Icons.Outlined.TextFields, stringResource(R.string.settings_monospace), null, settings.monospace) {
                viewModel.setMonospace(it)
            }
            ValueRow(
                Icons.Outlined.FormatSize,
                stringResource(R.string.settings_font_size),
                when (settings.fontSize) {
                    FontSizeOption.SMALL -> stringResource(R.string.settings_font_small)
                    FontSizeOption.MEDIUM -> stringResource(R.string.settings_font_medium)
                    FontSizeOption.LARGE -> stringResource(R.string.settings_font_large)
                },
            ) { dialog = "fontsize" }
            SwitchRow(Icons.Outlined.LightMode, stringResource(R.string.settings_keep_screen_on), stringResource(R.string.settings_keep_screen_on_hint), settings.keepScreenOn) {
                viewModel.setKeepScreenOn(it)
            }
            SwitchRow(
                Icons.Outlined.GridView,
                stringResource(R.string.settings_grid_view),
                null,
                settings.gridView,
            ) { viewModel.setGridView(it) }
            SwitchRow(
                Icons.Outlined.Swipe,
                stringResource(R.string.settings_swipe_actions),
                stringResource(R.string.settings_swipe_actions_hint),
                settings.swipeActions,
            ) { viewModel.setSwipeActions(it) }

            HorizontalDivider()
            SectionHeader(stringResource(R.string.settings_section_security))
            SwitchRow(Icons.Outlined.Block, stringResource(R.string.settings_prevent_screenshots), null, settings.preventScreenshots) {
                viewModel.setPreventScreenshots(it)
            }

            HorizontalDivider()
            SectionHeader(stringResource(R.string.settings_section_account))
            ValueRow(
                Icons.Outlined.Key,
                stringResource(R.string.settings_update_token),
                stringResource(R.string.settings_update_token_hint),
            ) { onReauthenticate() }
            UpdateRow(
                state = updateState,
                onCheck = onCheckUpdates,
                onShowUpdate = onShowUpdate,
            )
            Spacer(Modifier.padding(bottom = 16.dp))
        }
    }

    when (dialog) {
        "theme" -> OptionDialog(
            title = stringResource(R.string.settings_theme),
            options = listOf(
                ThemeMode.SYSTEM to stringResource(R.string.settings_theme_system),
                ThemeMode.LIGHT to stringResource(R.string.settings_theme_light),
                ThemeMode.DARK to stringResource(R.string.settings_theme_dark),
            ),
            selected = settings.theme,
            onDismiss = { dialog = null },
            onPick = { viewModel.setTheme(it); dialog = null },
        )
        "openmode" -> OptionDialog(
            title = stringResource(R.string.settings_open_mode_dialog),
            options = listOf(
                NoteOpenMode.PLAIN to stringResource(R.string.settings_open_mode_plain),
                NoteOpenMode.RICH to stringResource(R.string.settings_open_mode_rich),
            ),
            selected = settings.noteOpenMode,
            onDismiss = { dialog = null },
            onPick = { viewModel.setNoteOpenMode(it); dialog = null },
        )
        "fontsize" -> OptionDialog(
            title = stringResource(R.string.settings_font_size),
            options = listOf(
                FontSizeOption.SMALL to stringResource(R.string.settings_font_small),
                FontSizeOption.MEDIUM to stringResource(R.string.settings_font_medium),
                FontSizeOption.LARGE to stringResource(R.string.settings_font_large),
            ),
            selected = settings.fontSize,
            onDismiss = { dialog = null },
            onPick = { viewModel.setFontSize(it); dialog = null },
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
    )
}

@Composable
private fun SwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                uncheckedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )
    }
}

@Composable
private fun ValueRow(icon: ImageVector, title: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * "Check for updates": asks GitHub when nothing is known, and reopens the announcement when a
 * newer release was already found.
 */
@Composable
private fun UpdateRow(state: UpdateUiState, onCheck: () -> Unit, onShowUpdate: () -> Unit) {
    val release = state.update?.latest
    val subtitle = when {
        state.checking -> stringResource(R.string.update_checking)
        state.ready != null -> stringResource(R.string.update_ready, state.ready)
        release != null -> stringResource(R.string.update_available_row, release.version)
        else -> null
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !state.checking) {
                if (release != null) onShowUpdate() else onCheck()
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Icon(
            Icons.Outlined.FileDownload,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.update_check), style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun <T> OptionDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onDismiss: () -> Unit,
    onPick: (T) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    TextButton(onClick = { onPick(value) }, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                label,
                                modifier = Modifier.weight(1f),
                                color = if (value == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                            if (value == selected) Text("✓", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
