package com.lumora.wallpapers.ui.common

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lumora.wallpapers.AppContainer
import com.lumora.wallpapers.PhoneWall
import com.lumora.wallpapers.R
import com.lumora.wallpapers.data.model.AppError
import com.lumora.wallpapers.data.model.AppException
import com.lumora.wallpapers.data.model.toAppError

/** Builds a ViewModel factory with access to the app container and SavedStateHandle. */
inline fun <reified VM : ViewModel> lumoraViewModelFactory(
    crossinline create: (AppContainer, SavedStateHandle) -> VM,
): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val app = this[APPLICATION_KEY] as PhoneWall
        create(app.container, createSavedStateHandle())
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val error: AppError) : UiState<Nothing>
}

fun <T> Result<T>.toUiState(): UiState<T> = fold(
    onSuccess = { UiState.Success(it) },
    onFailure = { UiState.Error(it.asAppError()) },
)

fun Throwable.asAppError(): AppError = (this as? AppException)?.error ?: toAppError()

@StringRes
fun AppError.messageRes(): Int = when (this) {
    AppError.NETWORK -> R.string.error_network
    AppError.RATE_LIMITED -> R.string.error_rate_limited
    AppError.UNAUTHORIZED -> R.string.error_unauthorized
    AppError.UNKNOWN -> R.string.error_generic
}
