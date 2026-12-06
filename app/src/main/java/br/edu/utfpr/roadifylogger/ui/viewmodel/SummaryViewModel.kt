package br.edu.utfpr.roadifylogger.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.edu.utfpr.roadifylogger.R
import br.edu.utfpr.roadifylogger.data.model.ColetaSummary
import br.edu.utfpr.roadifylogger.data.model.SessionFileRenameItem
import br.edu.utfpr.roadifylogger.data.model.SessionFileRenameRequest
import br.edu.utfpr.roadifylogger.data.repository.SessionFileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SummaryUiState(
    val isLoading: Boolean = true,
    val summary: ColetaSummary? = null,
    val error: String? = null,
    val filesToRename: List<SessionFileRenameItem>? = null,
    val isPreparingRename: Boolean = false,
    val isRenamingFiles: Boolean = false,
    val renameError: String? = null,
)

class SummaryViewModel(
    private val context: Context,
    private val databaseId: Long,
    private val sessionFileRepository: SessionFileRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SummaryUiState())
    val uiState: StateFlow<SummaryUiState> = _uiState.asStateFlow()

    init {
        loadSummary()
    }

    fun loadSummary() {
        viewModelScope.launch {
            _uiState.value = SummaryUiState(isLoading = true)
            try {
                val summary = sessionFileRepository.getColetaSummaryFromDb(databaseId)
                _uiState.value = SummaryUiState(isLoading = false, summary = summary)
            } catch (e: Exception) {
                _uiState.value = SummaryUiState(
                    isLoading = false,
                    error = e.message ?: context.getString(R.string.error_summary_load_default)
                )
            }
        }
    }

    fun prepareRename() {
        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(
                    isPreparingRename = true,
                    renameError = null,
                )
                val files = sessionFileRepository.getSessionFilesForRename(databaseId)
                if (files.isEmpty()) {
                    throw IllegalStateException(context.getString(R.string.error_no_session_files))
                }
                _uiState.value = _uiState.value.copy(
                    filesToRename = files,
                    isPreparingRename = false,
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isPreparingRename = false,
                    error = e.localizedMessage ?: context.getString(R.string.error_rename_default),
                )
            }
        }
    }

    fun dismissRenameDialog() {
        _uiState.value = _uiState.value.copy(
            filesToRename = null,
            renameError = null,
        )
    }

    fun clearRenameError() {
        _uiState.value = _uiState.value.copy(renameError = null)
    }

    fun renameFiles(requests: List<SessionFileRenameRequest>) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isRenamingFiles = true,
                renameError = null,
            )
            try {
                sessionFileRepository.renameSessionFiles(databaseId, requests)
                val summary = sessionFileRepository.getColetaSummaryFromDb(databaseId)
                _uiState.value = SummaryUiState(isLoading = false, summary = summary)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isRenamingFiles = false,
                    renameError = e.localizedMessage ?: context.getString(R.string.error_rename_default),
                )
            }
        }
    }

    fun clearErrorMessage() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
