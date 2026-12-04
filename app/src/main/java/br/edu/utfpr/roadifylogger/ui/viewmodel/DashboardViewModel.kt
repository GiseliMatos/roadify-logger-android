package br.edu.utfpr.roadifylogger.ui.viewmodel

import androidx.camera.view.PreviewView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.edu.utfpr.roadifylogger.data.model.ConfiguracaoEntity
import br.edu.utfpr.roadifylogger.data.repository.AudioRepository
import br.edu.utfpr.roadifylogger.data.repository.CameraRepository
import br.edu.utfpr.roadifylogger.data.repository.LocationRepository
import br.edu.utfpr.roadifylogger.data.repository.RecordingRepository
import br.edu.utfpr.roadifylogger.data.repository.RecordingUiState
import br.edu.utfpr.roadifylogger.data.repository.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DashboardViewModel(
    private val recordingRepository: RecordingRepository,
    private val settingsRepository: SettingsRepository,
    private val locationRepository: LocationRepository,
    private val cameraRepository: CameraRepository,
    private val audioRepository: AudioRepository,
) : ViewModel() {

    val recordingState: StateFlow<RecordingUiState> = recordingRepository.state

    val configuration: StateFlow<ConfiguracaoEntity> = settingsRepository.configuration
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = settingsRepository.configuration.value
            )

    fun hasLocationPermission(): Boolean = locationRepository.hasLocationPermission()
    fun hasCameraPermission(): Boolean = cameraRepository.hasCameraPermission()
    fun hasMicrophonePermission(): Boolean = audioRepository.hasPermission()

    /** Call once ACCESS_FINE_LOCATION is granted so live GPS readings start without an app restart. */
    fun onLocationPermissionGranted() {
        recordingRepository.startGpsPreviewIfPermitted()
    }

    /** Call once CAMERA is granted so the live preview binds without an app restart. */
    fun onCameraPermissionGranted() {
        cameraRepository.onCameraPermissionGranted()
    }

    fun attachCameraPreview(
        previewView: PreviewView,
        enableVideo: Boolean,
        enablePhoto: Boolean,
    ) {
        cameraRepository.attachPreviewSurface(previewView, enableVideo, enablePhoto)
    }

    fun clearError() {
        recordingRepository.clearError()
    }

    fun requestGpsMarker(): Boolean = recordingRepository.requestGpsMarker()

    fun setVoiceCommandsEnabled(enabled: Boolean) =
        recordingRepository.setVoiceCommandsEnabled(enabled)

    fun takePhoto(onComplete: (Boolean) -> Unit): Boolean =
        recordingRepository.takePhoto(onComplete)

    fun toggleRecording() {
        viewModelScope.launch {
            if (recordingState.value.isRecording) recordingRepository.stop()
            else recordingRepository.start(configuration.value)
        }
    }
}
