package br.edu.utfpr.roadifylogger.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.StatFs
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ProcessLifecycleOwner
import java.io.File

private const val TAG = "CameraRepository"
private const val VIDEO_TARGET_BITRATE = 2_000_000 // ~900 MB/h before container overhead
private const val MIN_FREE_STORAGE_BYTES = 250L * 1024L * 1024L
private const val MIN_FREE_PHOTO_STORAGE_BYTES = 10L * 1024L * 1024L

/**
 * Wraps CameraX for the dashboard's live preview + video recording.
 *
 * Bound to [ProcessLifecycleOwner] rather than an Activity/Fragment lifecycle: the
 * repository is owned by the ViewModel layer (outliving individual Compose
 * recompositions/navigation), so it follows the app's foreground/background
 * lifecycle instead.
 */
class CameraRepository(private val context: Context) {

    private val appContext = context.applicationContext
    private var cameraProvider: ProcessCameraProvider? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var imageCapture: ImageCapture? = null
    private var activeRecording: Recording? = null
    private var activeRecordingId = 0L
    private var nextRecordingId = 0L
    private val intentionallyStoppedRecordings = mutableSetOf<Long>()
    private val recordingStopLock = Any()
    private val recordingLifecycleOwner = RecordingLifecycleOwner()
    private var boundUseCases: List<UseCase> = emptyList()
    private var backgroundSessionActive = false
    private var pendingPreviewView: PreviewView? = null
    private var pendingVideoEnabled = true
    private var pendingPhotoEnabled = true

    fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    fun isBackgroundSessionActive(): Boolean = backgroundSessionActive

    /** Call once CAMERA is granted so a preview requested earlier can bind immediately. */
    fun onCameraPermissionGranted() {
        pendingPreviewView?.let {
            attachPreviewSurface(it, pendingVideoEnabled, pendingPhotoEnabled)
        }
    }

    /** Binds preview, video recording, and still-image capture to [previewView]. */
    fun attachPreviewSurface(
        previewView: PreviewView,
        enableVideo: Boolean,
        enablePhoto: Boolean,
    ) {
        pendingPreviewView = previewView
        pendingVideoEnabled = enableVideo
        pendingPhotoEnabled = enablePhoto
        if (!hasCameraPermission()) return

        val providerFuture = ProcessCameraProvider.getInstance(appContext)
        providerFuture.addListener(
            {
                try {
                    val provider = providerFuture.get()
                    cameraProvider = provider

                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }

                    val capture = if (enableVideo) {
                        val qualitySelector = QualitySelector.from(
                            Quality.HD,
                            FallbackStrategy.lowerQualityOrHigherThan(Quality.HD),
                        )
                        val recorder = Recorder.Builder()
                            .setQualitySelector(qualitySelector)
                            .setTargetVideoEncodingBitRate(VIDEO_TARGET_BITRATE)
                            .build()
                        VideoCapture.withOutput(recorder)
                    } else null
                    val stillCapture = if (enablePhoto) ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build() else null

                    provider.unbindAll()
                    imageCapture = null
                    videoCapture = null
                    try {
                        val useCases = buildList<UseCase> {
                            add(preview)
                            capture?.let(::add)
                            stillCapture?.let(::add)
                        }
                        boundUseCases = useCases
                        provider.bindToLifecycle(
                            activeLifecycleOwner(),
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            *useCases.toTypedArray(),
                        )
                        imageCapture = stillCapture
                    } catch (e: Exception) {
                        if (capture == null || stillCapture == null) throw e
                        Log.w(TAG, "Captura simultânea de foto e vídeo indisponível; mantendo prévia e vídeo", e)
                        provider.unbindAll()
                        boundUseCases = listOf(preview, capture)
                        provider.bindToLifecycle(
                            activeLifecycleOwner(),
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            capture,
                        )
                        imageCapture = null
                    }
                    videoCapture = capture
                } catch (e: Exception) {
                    Log.e(TAG, "Falha ao vincular a câmera", e)
                }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    /** Keeps CameraX use cases alive under the camera foreground service when the UI backgrounds. */
    fun beginBackgroundSession(): Boolean {
        if (backgroundSessionActive) return true
        val provider = cameraProvider ?: return false
        if (boundUseCases.isEmpty()) return false

        return try {
            recordingLifecycleOwner.start()
            provider.unbindAll()
            provider.bindToLifecycle(
                recordingLifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                *boundUseCases.toTypedArray(),
            )
            backgroundSessionActive = true
            true
        } catch (exception: Exception) {
            Log.e(TAG, "Falha ao manter a câmera ativa em segundo plano", exception)
            recordingLifecycleOwner.stop()
            runCatching {
                provider.unbindAll()
                provider.bindToLifecycle(
                    ProcessLifecycleOwner.get(),
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    *boundUseCases.toTypedArray(),
                )
            }
            false
        }
    }

    fun endBackgroundSession() {
        if (!backgroundSessionActive) return
        backgroundSessionActive = false
        recordingLifecycleOwner.stop()
        val provider = cameraProvider ?: return
        if (boundUseCases.isEmpty()) return
        runCatching {
            provider.unbindAll()
            provider.bindToLifecycle(
                ProcessLifecycleOwner.get(),
                CameraSelector.DEFAULT_BACK_CAMERA,
                *boundUseCases.toTypedArray(),
            )
        }.onFailure { exception ->
            Log.w(TAG, "Falha ao restaurar a câmera ao ciclo de vida da tela", exception)
        }
    }

    private fun activeLifecycleOwner(): LifecycleOwner =
        if (backgroundSessionActive) recordingLifecycleOwner else ProcessLifecycleOwner.get()

    /** Starts recording video to [outputFile]. Returns false if the camera isn't ready or permission is missing. */
    fun startRecording(
        outputFile: File,
        onUnexpectedStop: (errorCode: Int?) -> Unit = {},
    ): Boolean {
        val capture = videoCapture ?: return false
        if (!hasCameraPermission()) return false
        if (activeRecording != null) return true

        return try {
            outputFile.parentFile?.mkdirs()
            if (!hasEnoughFreeStorage(outputFile)) {
                Log.e(TAG, "Espaço livre insuficiente para iniciar a gravação de vídeo")
                return false
            }
            val outputOptions = FileOutputOptions.Builder(outputFile).build()
            val recordingId = ++nextRecordingId
            activeRecording = capture.output
                .prepareRecording(appContext, outputOptions)
                .start(ContextCompat.getMainExecutor(appContext)) { event ->
                    if (event is VideoRecordEvent.Finalize) {
                        val wasExpectedStop = synchronized(recordingStopLock) {
                            intentionallyStoppedRecordings.remove(recordingId)
                        }
                        if (activeRecordingId == recordingId) {
                            activeRecording = null
                            activeRecordingId = 0L
                        }
                        if (!wasExpectedStop) {
                            if (event.hasError()) {
                                Log.e(TAG, "Erro ao finalizar a gravação de vídeo: ${event.error}")
                            }
                            onUnexpectedStop(event.error.takeIf { event.hasError() })
                        }
                    }
                }
            activeRecordingId = recordingId
            true
        } catch (e: Exception) {
            Log.e(TAG, "Falha ao iniciar a gravação de vídeo", e)
            false
        }
    }

    fun stopRecording() {
        activeRecording?.let { recording ->
            if (activeRecordingId != 0L) {
                synchronized(recordingStopLock) { intentionallyStoppedRecordings += activeRecordingId }
            }
            recording.stop()
        }
        activeRecording = null
        activeRecordingId = 0L
    }

    /** Saves a still image while the camera is bound. Returns false if capture cannot be started. */
    fun takePhoto(outputFile: File, onComplete: (Boolean) -> Unit): Boolean {
        val capture = imageCapture ?: return false
        if (!hasCameraPermission()) return false

        return try {
            outputFile.parentFile?.mkdirs()
            if (!hasEnoughFreeStorage(outputFile, MIN_FREE_PHOTO_STORAGE_BYTES)) return false
            val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()
            capture.takePicture(
                outputOptions,
                ContextCompat.getMainExecutor(appContext),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                        onComplete(true)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        Log.e(TAG, "Falha ao salvar foto", exception)
                        outputFile.delete()
                        onComplete(false)
                    }
                },
            )
            true
        } catch (e: Exception) {
            Log.e(TAG, "Falha ao iniciar captura de foto", e)
            outputFile.delete()
            false
        }
    }

    private fun hasEnoughFreeStorage(
        outputFile: File,
        minimumBytes: Long = MIN_FREE_STORAGE_BYTES,
    ): Boolean {
        val directory = outputFile.parentFile ?: return false
        return runCatching {
            StatFs(directory.absolutePath).availableBytes >= minimumBytes
        }.getOrDefault(false)
    }

    private class RecordingLifecycleOwner : LifecycleOwner {
        private val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle
            get() = registry

        fun start() {
            if (registry.currentState == Lifecycle.State.INITIALIZED) {
                registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            }
            if (registry.currentState == Lifecycle.State.CREATED) {
                registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            }
        }

        fun stop() {
            if (registry.currentState == Lifecycle.State.STARTED) {
                registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            }
        }
    }
}
