package app.ocnotes.ui.trash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.ocnotes.data.remote.dto.NoteDto
import app.ocnotes.data.repo.AuthExpiredException
import app.ocnotes.data.repo.NotesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

class TrashViewModel(private val repository: NotesRepository) : ViewModel() {

    data class State(
        val loading: Boolean = true,
        val items: List<NoteDto> = emptyList(),
        val busyId: Long? = null,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching { repository.trash() }
                .onSuccess { notes -> _state.update { it.copy(loading = false, items = notes) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = message(e)) } }
        }
    }

    fun restore(id: Long) = act(id) { repository.restoreFromTrash(id) }

    fun purge(id: Long) = act(id) { repository.purgeFromTrash(id) }

    private fun act(id: Long, block: suspend () -> Unit) {
        if (_state.value.busyId != null) return
        viewModelScope.launch {
            _state.update { it.copy(busyId = id, error = null) }
            runCatching { block() }
                .onSuccess {
                    _state.update { s ->
                        s.copy(busyId = null, items = s.items.filterNot { it.id == id })
                    }
                }
                .onFailure { e -> _state.update { it.copy(busyId = null, error = message(e)) } }
        }
    }

    private fun message(e: Throwable): String = when (e) {
        is AuthExpiredException -> "La sesión ha caducado"
        is IOException -> "Sin conexión con el servidor"
        else -> e.message ?: "No se pudo completar la operación"
    }

    companion object {
        fun factory(repository: NotesRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    TrashViewModel(repository) as T
            }
    }
}
