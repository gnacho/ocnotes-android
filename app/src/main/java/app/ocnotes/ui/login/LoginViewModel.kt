package app.ocnotes.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.ocnotes.data.repo.NotesRepository
import app.ocnotes.data.repo.NotesRepository.LoginFailure
import app.ocnotes.data.repo.NotesRepository.LoginResult
import app.ocnotes.ui.UiError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val serverUrl: String = "",
    val username: String = "",
    val token: String = "",
    val loading: Boolean = false,
    val error: UiError? = null,
    val loggedIn: Boolean = false,
    // True when the screen is only replacing the credentials of the current
    // session; the local database is preserved.
    val updatingCredentials: Boolean = false,
)

class LoginViewModel(private val repository: NotesRepository) : ViewModel() {
    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state

    fun onServerUrlChange(value: String) = _state.update { it.copy(serverUrl = value) }
    fun onUsernameChange(value: String) = _state.update { it.copy(username = value) }
    fun onTokenChange(value: String) = _state.update { it.copy(token = value) }

    // Same account, new credentials: NotesRepository.login() keeps the local
    // database when server and username do not change.
    fun startCredentialUpdate(serverUrl: String, username: String) {
        _state.value = LoginUiState(
            serverUrl = serverUrl,
            username = username,
            updatingCredentials = true,
        )
    }

    fun login() {
        val s = _state.value
        if (s.loading) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            when (val result = repository.login(s.serverUrl.trim(), s.username.trim(), s.token.trim())) {
                LoginResult.Success -> _state.update { it.copy(loading = false, loggedIn = true) }
                is LoginResult.Error -> _state.update { it.copy(loading = false, error = result.reason.toUiError()) }
            }
        }
    }

    private fun LoginFailure.toUiError(): UiError = when (this) {
        LoginFailure.InvalidCredentials -> UiError.InvalidCredentials
        is LoginFailure.Server -> UiError.ServerError(code)
        is LoginFailure.Other -> UiError.LoginFailed(detail)
    }

    companion object {
        fun factory(repository: NotesRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    LoginViewModel(repository) as T
            }
    }
}
