package app.ocnotes.ui.trash

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ocnotes.data.remote.dto.NoteDto
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Trash screen: the notes deleted in the last 30 days, with restore and a
// permanent delete that asks first.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(viewModel: TrashViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var purgeTarget by remember { mutableStateOf<NoteDto?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Papelera") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading && state.items.isEmpty() ->
                    CircularProgressIndicator(Modifier.align(Alignment.Center))

                state.items.isEmpty() -> EmptyTrash(state.error)

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.error?.let { error ->
                        item {
                            Text(
                                error,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                            )
                        }
                    }
                    items(state.items, key = { it.id }) { note ->
                        TrashCard(
                            note = note,
                            busy = state.busyId == note.id,
                            onRestore = { viewModel.restore(note.id) },
                            onPurge = { purgeTarget = note },
                        )
                    }
                }
            }
        }
    }

    purgeTarget?.let { note ->
        AlertDialog(
            onDismissRequest = { purgeTarget = null },
            title = { Text("Borrar para siempre") },
            text = {
                Text("\"${note.title.orEmpty().ifBlank { "Sin título" }}\" se borrará definitivamente. Esta acción no se puede deshacer.")
            },
            confirmButton = {
                TextButton(onClick = {
                    purgeTarget = null
                    viewModel.purge(note.id)
                }) { Text("Borrar") }
            },
            dismissButton = {
                TextButton(onClick = { purgeTarget = null }) { Text("Cancelar") }
            },
        )
    }
}

@Composable
private fun EmptyTrash(error: String?) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (error != null) {
            Text(
                error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(12.dp))
        }
        Text("La papelera está vacía", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "Las notas borradas se guardan 30 días antes de desaparecer.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TrashCard(note: NoteDto, busy: Boolean, onRestore: () -> Unit, onPurge: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp)) {
            Text(
                note.title.orEmpty().ifBlank { "Sin título" },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = listOfNotNull(
                note.category.orEmpty().ifBlank { null },
                formatDeletedAt(note.deletedAt)?.let { "Borrada el $it" },
            ).joinToString(" · ")
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onRestore, enabled = !busy) { Text("Restaurar") }
                TextButton(onClick = onPurge, enabled = !busy) { Text("Borrar") }
            }
        }
    }
}

private fun formatDeletedAt(epochSeconds: Long?): String? {
    if (epochSeconds == null || epochSeconds <= 0) return null
    return SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault())
        .format(Date(epochSeconds * 1000L))
}
