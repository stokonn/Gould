package com.opus.piano.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.opus.piano.update.AvailableUpdate
import com.opus.piano.update.UpdateChecker
import com.opus.piano.update.UpdateOutcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Loading : UpdateUiState
    data class UpToDate(val version: String) : UpdateUiState
    data class Available(val update: AvailableUpdate) : UpdateUiState
    data object Offline : UpdateUiState
    data object Error : UpdateUiState
}

class UpdateViewModel(app: Application) : AndroidViewModel(app) {
    private val installedVersion: String = app.packageManager.getPackageInfo(app.packageName, 0).versionName.orEmpty()
    private val checker = UpdateChecker(installedVersion)
    private val mutable = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = mutable

    /** Manual, on-demand check only: no periodic work, cache and no APK download/installation. */
    fun check() {
        if (mutable.value == UpdateUiState.Loading) return
        mutable.value = UpdateUiState.Loading
        viewModelScope.launch {
            mutable.value = when (val outcome = checker.check()) {
                is UpdateOutcome.UpToDate -> UpdateUiState.UpToDate(outcome.installedVersion)
                is UpdateOutcome.Available -> UpdateUiState.Available(outcome.update)
                UpdateOutcome.Offline -> UpdateUiState.Offline
                UpdateOutcome.InvalidInstalledVersion, UpdateOutcome.Error -> UpdateUiState.Error
            }
        }
    }
}
