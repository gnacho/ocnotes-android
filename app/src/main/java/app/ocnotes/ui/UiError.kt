package app.ocnotes.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.ocnotes.R

// Errors shown to the user. View models keep them typed so the text follows the app
// language; `detail` is the raw exception message, appended when there is one.
sealed interface UiError {
    data object SessionExpired : UiError
    data object Offline : UiError
    data object InvalidCredentials : UiError
    data class ServerError(val code: Int) : UiError
    data class LoginFailed(val detail: String?) : UiError
    data class SyncFailed(val detail: String?) : UiError
    data class SaveFailed(val detail: String?) : UiError
    data class DeleteFailed(val detail: String?) : UiError
    data class ActionFailed(val detail: String?) : UiError
}

@Composable
fun UiError.text(): String = when (this) {
    UiError.SessionExpired -> stringResource(R.string.error_session_expired)
    UiError.Offline -> stringResource(R.string.error_offline)
    UiError.InvalidCredentials -> stringResource(R.string.error_invalid_credentials)
    is UiError.ServerError -> stringResource(R.string.error_server, code)
    is UiError.LoginFailed -> withDetail(stringResource(R.string.error_login_failed), detail)
    is UiError.SyncFailed -> withDetail(stringResource(R.string.error_sync_failed), detail)
    is UiError.SaveFailed -> withDetail(stringResource(R.string.error_save_failed), detail)
    is UiError.DeleteFailed -> withDetail(stringResource(R.string.error_delete_failed), detail)
    is UiError.ActionFailed -> withDetail(stringResource(R.string.error_action_failed), detail)
}

@Composable
private fun withDetail(base: String, detail: String?): String =
    if (detail.isNullOrBlank()) base else stringResource(R.string.error_with_detail, base, detail)
