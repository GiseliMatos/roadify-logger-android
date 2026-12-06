package br.edu.utfpr.roadifylogger.data.repository

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.AtomicFile
import android.util.Log
import br.edu.utfpr.roadifylogger.R
import br.edu.utfpr.roadifylogger.data.model.BatteryStatus
import br.edu.utfpr.roadifylogger.data.model.ColetaEntity
import br.edu.utfpr.roadifylogger.data.model.ConfiguracaoEntity
import br.edu.utfpr.roadifylogger.data.model.GpsSample
import br.edu.utfpr.roadifylogger.data.model.MotionSample
import br.edu.utfpr.roadifylogger.data.model.PressureSample
import br.edu.utfpr.roadifylogger.data.model.SensorKind
import br.edu.utfpr.roadifylogger.data.model.enabledSensors
import br.edu.utfpr.roadifylogger.data.service.RecordingService
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.atan2
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "RecordingRepository"
private const val HISTORY_SIZE = 60

/** Intervalo de escrita dos buffers em disco (1 segundo). */
private const val FLUSH_INTERVAL_MS = 1000L
private const val DEFAULT_GPS_INTERVAL_MS = 1000L
private const val DEFAULT_SENSOR_RATE_HZ = 50
private const val SESSION_CONFIG_FILE_SUFFIX = "_config.json"

/** Cabeçalhos exigidos pelo Backend do Roadify */
private const val ACC_CSV_HEADER = "x;y;z;date\n"
private const val GYRO_CSV_HEADER = "x;y;z;date\n"
private const val MAG_CSV_HEADER = "x;y;z;date\n"
private const val BARO_CSV_HEADER = "pressure_hpa;altitude_m;date\n"
private const val GPS_CSV_HEADER = "lat;lon;marcacao;date;photos\n"
private const val BAT_LEVEL_CSV_HEADER = "level_percent;date\n"
private const val BAT_TEMP_CSV_HEADER = "temperature_c;date\n"

data class RecordingUiState(
    val isRecording: Boolean = false,
    val elapsedSeconds: Long = 0L,
    val routePoints: List<br.edu.utfpr.roadifylogger.data.model.RoutePoint> = emptyList(),
    val distanceMeters: Double = 0.0,
    val accel: MotionSample = MotionSample(),
    val gyro: MotionSample = MotionSample(),
    val magnetometer: MotionSample = MotionSample(),
    val compassDeg: Float = 0f,
    val pressure: PressureSample = PressureSample(),
    val pressureHistory: List<Float> = emptyList(),
    val gps: GpsSample? = null,
    val battery: BatteryStatus = BatteryStatus(),
    val accelHistory: List<MotionSample> = emptyList(),
    val gyroHistory: List<MotionSample> = emptyList(),
    val magnetometerHistory: List<MotionSample> = emptyList(),
    val activeSensors: Set<SensorKind> = emptySet(),
    val currentFileName: String? = null,
    val hasLocationFix: Boolean = false,
    val isRecordingAudio: Boolean = false,
    val isRecordingVideo: Boolean = false,
    val micAmplitude: Int = 0,
    val lastError: String? = null,
)

class RecordingRepository(
    context: Context,
    private val database: br.edu.utfpr.roadifylogger.data.database.DatabaseInstance.AppDatabase,
    private val settingsRepository: SettingsRepository,
    private val motionSensorRepository: MotionSensorRepository,
    private val locationRepository: LocationRepository,
    private val batteryRepository: BatteryRepository,
    private val audioRepository: AudioRepository,
    private val cameraRepository: CameraRepository,
) {
    private val appContext = context.applicationContext
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow(RecordingUiState())
    val state: StateFlow<RecordingUiState> = _state.asStateFlow()

    // Buffers independentes em memória para cada ficheiro CSV
    private val accBuffer = StringBuilder()
    private val gyroBuffer = StringBuilder()
    private val magBuffer = StringBuilder()
    private val baroBuffer = StringBuilder()
    private val gpsBuffer = StringBuilder()
    private val pendingGpsMarker = AtomicBoolean(false)
    private val pendingGpsPhotoNames = ArrayDeque<String>()
    private val pendingGpsPhotoLock = Any()
    private val batLevelBuffer = StringBuilder()
    private val batTempBuffer = StringBuilder()

    private var accFile: File? = null
    private var gyroFile: File? = null
    private var magFile: File? = null
    private var baroFile: File? = null
    private var gpsFile: File? = null
    private var batLevelFile: File? = null
    private var batTempFile: File? = null
    private var sessionStartMs = 0L
    private var currentSessionDirectory: File? = null
    private var currentSessionConfigFile: File? = null
    private var recordingServiceStarted = false
    private var voiceCommandsEnabled = false
    private var audioCaptureSuppressedForVoice = false
    private var coletaId: Long? = null

    private var gpsJob: Job? = null
    private var flushJob: Job? = null
    private var elapsedJob: Job? = null
    private var micAmplitudeJob: Job? = null
    private var photoIntervalJob: Job? = null
    private var livePreviewStarted = false
    private var mediaProtectionEnabled = true
    private var mediaTemperatureLimitC = 45f
    private var mediaBatteryLimitPercent = 15
    private var gpsSamplingIntervalMs = DEFAULT_GPS_INTERVAL_MS
    private var sensorSamplingIntervalMs = 1000L / DEFAULT_SENSOR_RATE_HZ
    private val lastRecordedSensorTimestamps = mutableMapOf<SensorKind, Long>()

    init {
        startLivePreview()
    }

    private fun startLivePreview() {
        if (livePreviewStarted) return
        livePreviewStarted = true

        motionSensorRepository.observe(motionSensorRepository.accelerometer())
            .onEach { sample ->
                _state.update {
                    it.copy(accel = sample, accelHistory = (it.accelHistory + sample).takeLast(HISTORY_SIZE))
                }
                if (shouldRecordSensor(SensorKind.ACCELEROMETER, sample.timestampMs)) {
                    appendAccRow(sample)
                }
            }
            .launchIn(repoScope)

        motionSensorRepository.observe(motionSensorRepository.gyroscope())
            .onEach { sample ->
                _state.update {
                    it.copy(gyro = sample, gyroHistory = (it.gyroHistory + sample).takeLast(HISTORY_SIZE))
                }
                if (shouldRecordSensor(SensorKind.GYROSCOPE, sample.timestampMs)) {
                    appendGyroRow(sample)
                }
            }
            .launchIn(repoScope)

        motionSensorRepository.observe(motionSensorRepository.magnetometer())
            .onEach { sample ->
                _state.update {
                    it.copy(
                        magnetometer = sample,
                        magnetometerHistory = (it.magnetometerHistory + sample).takeLast(HISTORY_SIZE),
                        compassDeg = computeCompassHeading(sample),
                    )
                }
                if (shouldRecordSensor(SensorKind.MAGNETOMETER, sample.timestampMs)) {
                    appendMagRow(sample)
                }
            }
            .launchIn(repoScope)

        motionSensorRepository.observePressure(motionSensorRepository.barometer())
            .onEach { sample ->
                _state.update {
                    it.copy(
                        pressure = sample,
                        pressureHistory = (it.pressureHistory + sample.hectopascals).takeLast(HISTORY_SIZE),
                    )
                }
                if (shouldRecordSensor(SensorKind.BAROMETER, sample.timestampMs)) {
                    appendBaroRow(sample)
                }
            }
            .launchIn(repoScope)

        batteryRepository.observe()
            .onEach { battery ->
                if (
                    _state.value.isRecording &&
                    isMediaProtectionLimitReached(battery)
                ) {
                    stopProtectedMedia(battery)
                } else {
                    _state.update { it.copy(battery = battery) }
                }

                if (_state.value.isRecording) {
                    if (SensorKind.BATTERY_LEVEL in _state.value.activeSensors) {
                        appendBatLevelRow(battery)
                    }
                    if (SensorKind.BATTERY_TEMPERATURE in _state.value.activeSensors) {
                        appendBatTempRow(battery)
                    }
                }
            }
            .launchIn(repoScope)

        startGpsPreviewIfPermitted()
    }

    fun startGpsPreviewIfPermitted() {
        if (gpsJob?.isActive == true || !locationRepository.hasLocationPermission()) return
        gpsJob = locationRepository.observe(gpsSamplingIntervalMs)
            .retryWhen { error, attempt ->
                Log.w(TAG, "Retrying location subscription", error)
                delay(((attempt + 1).coerceAtMost(5)) * 2000L)
                locationRepository.hasLocationPermission()
            }
            .catch { error -> Log.e(TAG, "Location subscription stopped", error) }
            .onEach { fix ->
                _state.update {
                    val wasInitialGpsNull = it.gps == null && it.isRecording
                    val tracking = it.isRecording && SensorKind.GPS in it.activeSensors
                    val previous = it.routePoints.lastOrNull()
                    val distance = FloatArray(1)
                    if (tracking && previous != null && fix.speedMps > 0f &&
                        (it.gps?.speedMps ?: 0f) > 0f) {
                        android.location.Location.distanceBetween(previous.latitude, previous.longitude,
                            fix.latitude, fix.longitude, distance)
                    }
                    val updated = it.copy(gps = fix, hasLocationFix = true,
                        routePoints = if (tracking) it.routePoints + br.edu.utfpr.roadifylogger.data.model.RoutePoint(fix.latitude, fix.longitude) else it.routePoints,
                        distanceMeters = it.distanceMeters + if (tracking) distance[0] else 0f)

                    if (wasInitialGpsNull && coletaId != null) {
                        repoScope.launch(Dispatchers.IO) {
                            try {
                                val coleta = databaseColetaDao().buscarPorId(coletaId!!)
                                if (coleta != null && coleta.latitudeInicio == null) {
                                    databaseColetaDao().atualizar(
                                        coleta.copy(latitudeInicio = fix.latitude, longitudeInicio = fix.longitude)
                                    )
                                }
                            } catch (e: Exception) {
                                Log.e(TAG, "Erro ao atualizar GPS inicial", e)
                            }
                        }
                    }
                    updated
                }

                if (_state.value.isRecording && SensorKind.GPS in _state.value.activeSensors) {
                    val hasPendingMarker = pendingGpsMarker.getAndSet(false)
                    val photoNames = consumePendingGpsPhotoNames()
                    appendGpsRow(fix, marked = hasPendingMarker, photoNames = photoNames)
                }
            }
            .launchIn(repoScope)
    }

    suspend fun start(config: ConfiguracaoEntity) {
        if (_state.value.isRecording) return

        pendingGpsMarker.set(false)
        synchronized(pendingGpsPhotoLock) { pendingGpsPhotoNames.clear() }
        currentSessionDirectory = null
        currentSessionConfigFile = null
        audioCaptureSuppressedForVoice = false

        mediaProtectionEnabled = config.protecaoMidiaAtiva
        mediaTemperatureLimitC = config.limiteTemperaturaMidiaC.coerceIn(30f, 60f)
        mediaBatteryLimitPercent = config.limiteBateriaMidiaPercentual.coerceIn(1, 100)
        sensorSamplingIntervalMs = sensorIntervalFromRate(config.taxaSensoresHz)
        synchronized(lastRecordedSensorTimestamps) {
            lastRecordedSensorTimestamps.clear()
        }

        sessionStartMs = System.currentTimeMillis()
        val folderName = fileTimestampFormatter.format(Date(sessionStartMs))
        val sessionsRoot = File(appContext.getExternalFilesDir(null), "sessions")
        val dir = File(sessionsRoot, folderName)
        val dirCreated = dir.mkdirs()
        if (!dirCreated && !dir.exists()) {
            Log.e(TAG, "Não foi possível criar o diretório da coleta: ${dir.absolutePath}")
            _state.update { it.copy(lastError = appContext.getString(R.string.error_recording_create_folder)) }
            return
        }
        currentSessionDirectory = dir

        val initialGps = _state.value.gps
        val csvBaseName = sessionFileNameFormatter.format(Date(sessionStartMs))
        val collectionName = collectionDisplayNameFormatter.format(Date(sessionStartMs))
        val configFile = File(dir, "$csvBaseName$SESSION_CONFIG_FILE_SUFFIX")
        currentSessionConfigFile = configFile
        val configCreated = withContext(Dispatchers.IO) {
            writeConfigurationSnapshot(configFile, config, collectionName)
        }
        if (!configCreated) {
            _state.update {
                it.copy(lastError = appContext.getString(R.string.error_config_file_write))
            }
            dir.deleteRecursively()
            currentSessionDirectory = null
            currentSessionConfigFile = null
            return
        }
        val enabled = config.enabledSensors
        val hasMediaEnabled = SensorKind.MICROPHONE in enabled ||
            SensorKind.CAMERA in enabled ||
            SensorKind.PHOTO in enabled
        val mediaProtectionReached = hasMediaEnabled &&
            isMediaProtectionLimitReached(_state.value.battery)
        if (SensorKind.GPS in enabled) {
            updateGpsSamplingInterval(config.taxaGpsMs)
        }

        // Arquivo principal (mantido sempre como referência da coleta)
        val accCsv = File(dir, "${csvBaseName}_acc.csv")
        accFile = accCsv
        synchronized(accBuffer) { accBuffer.setLength(0) }
        if (!writeHeader(accCsv, ACC_CSV_HEADER)) {
            _state.update { it.copy(lastError = appContext.getString(R.string.error_recording_create_files)) }
            return
        }

        gyroFile = initOptionalCsv(dir, "${csvBaseName}_gyro.csv", GYRO_CSV_HEADER, gyroBuffer, SensorKind.GYROSCOPE in enabled)
        if (SensorKind.GYROSCOPE in enabled && gyroFile == null) return

        magFile = initOptionalCsv(dir, "${csvBaseName}_mag.csv", MAG_CSV_HEADER, magBuffer, SensorKind.MAGNETOMETER in enabled)
        if (SensorKind.MAGNETOMETER in enabled && magFile == null) return

        baroFile = initOptionalCsv(dir, "${csvBaseName}_baro.csv", BARO_CSV_HEADER, baroBuffer, SensorKind.BAROMETER in enabled)
        if (SensorKind.BAROMETER in enabled && baroFile == null) return

        gpsFile = initOptionalCsv(dir, "${csvBaseName}_gps.csv", GPS_CSV_HEADER, gpsBuffer, SensorKind.GPS in enabled)
        if (SensorKind.GPS in enabled && gpsFile == null) return

        batLevelFile = initOptionalCsv(dir, "${csvBaseName}_bat_level.csv", BAT_LEVEL_CSV_HEADER, batLevelBuffer, SensorKind.BATTERY_LEVEL in enabled)?.also {
            appendBatLevelRow(_state.value.battery.copy(timestampMs = sessionStartMs))
        }
        if (SensorKind.BATTERY_LEVEL in enabled && batLevelFile == null) return

        batTempFile = initOptionalCsv(dir, "${csvBaseName}_bat_temp.csv", BAT_TEMP_CSV_HEADER, batTempBuffer, SensorKind.BATTERY_TEMPERATURE in enabled)?.also {
            appendBatTempRow(_state.value.battery.copy(timestampMs = sessionStartMs))
        }
        if (SensorKind.BATTERY_TEMPERATURE in enabled && batTempFile == null) return

        val isGpsEnabled = SensorKind.GPS in enabled && locationRepository.hasLocationPermission()
        val hasMicrophonePermission = audioRepository.hasPermission()
        val isMicrophoneServiceNeeded = hasMicrophonePermission &&
            (voiceCommandsEnabled || SensorKind.MICROPHONE in enabled)
        val cameraCaptureRequested = SensorKind.CAMERA in enabled || SensorKind.PHOTO in enabled
        val cameraCanStartForeground = ProcessLifecycleOwner.get().lifecycle.currentState
            .isAtLeast(Lifecycle.State.STARTED)
        val isCameraServiceNeeded = !mediaProtectionReached && cameraCanStartForeground &&
            cameraCaptureRequested &&
            cameraRepository.hasCameraPermission()
        updateRecordingService(
            locationActive = isGpsEnabled,
            microphoneActive = isMicrophoneServiceNeeded,
            cameraActive = isCameraServiceNeeded,
            recordingActive = true,
        )

        coletaId = try {
            val configuracaoId = settingsRepository.saveForRecording(config)
            databaseColetaDao().inserir(
                ColetaEntity(
                    configuracaoId = configuracaoId,
                    dataHoraInicio = sessionStartMs,
                    latitudeInicio = initialGps?.latitude,
                    longitudeInicio = initialGps?.longitude,
                    nomeArquivoColeta = accCsv.name,
                    caminhoPastaGravacao = dir.absolutePath,
                ),
            )
        } catch (e: Exception) {
            Log.e(TAG, "Não foi possível registrar a coleta no banco", e)
            _state.update { it.copy(lastError = appContext.getString(R.string.error_recording_database_start)) }
            null
        }

        _state.update {
            it.copy(
                isRecording = true,
                elapsedSeconds = 0L,
                routePoints = emptyList(),
                distanceMeters = 0.0,
                activeSensors = enabled,
                currentFileName = accCsv.name,
                isRecordingAudio = false,
                isRecordingVideo = false,
                micAmplitude = 0,
                lastError = null,
            )
        }


        if (SensorKind.GPS in enabled) {
            initialGps?.let { fix ->
                val idadeLeituraMs =
                    System.currentTimeMillis() - fix.timestampMs

                if (idadeLeituraMs in 0L..30_000L) {
                    appendGpsRow(fix)
                }
            }
        }

        if (mediaProtectionReached) {
            _state.update {
                it.copy(lastError = appContext.getString(R.string.error_media_protection_start))
            }
        }

        if (!mediaProtectionReached && cameraCaptureRequested &&
            cameraRepository.hasCameraPermission() && !cameraCanStartForeground
        ) {
            _state.update {
                it.copy(lastError = appContext.getString(R.string.error_camera_background_unavailable))
            }
        }

        if (isCameraServiceNeeded) {
            val cameraBackgroundReady = withContext(Dispatchers.Main.immediate) {
                cameraRepository.beginBackgroundSession()
            }
            if (!cameraBackgroundReady) {
                _state.update {
                    it.copy(lastError = appContext.getString(R.string.error_camera_background_unavailable))
                }
                updateRecordingService(
                    locationActive = isGpsEnabled,
                    microphoneActive = isMicrophoneServiceNeeded,
                    cameraActive = false,
                    recordingActive = true,
                )
            }
        }

        if (SensorKind.MICROPHONE in enabled && !mediaProtectionReached && voiceCommandsEnabled) {
            audioCaptureSuppressedForVoice = true
            _state.update { it.copy(lastError = appContext.getString(R.string.error_audio_sensor_voice_priority)) }
        } else if (SensorKind.MICROPHONE in enabled && !mediaProtectionReached) {
            val audioStarted = audioRepository.start(File(dir, "audio.m4a"))
            _state.update { it.copy(isRecordingAudio = audioStarted) }
            if (!audioStarted) {
                _state.update { it.copy(lastError = appContext.getString(R.string.error_recording_audio)) }
            } else {
                micAmplitudeJob = repoScope.launch {
                    while (isActive) {
                        delay(200)
                        _state.update { it.copy(micAmplitude = audioRepository.currentAmplitude()) }
                    }
                }
            }
        }

        if (SensorKind.CAMERA in enabled && !mediaProtectionReached) {
            val videoStarted = cameraRepository.startRecording(File(dir, "video.mp4")) { errorCode ->
                Log.e(TAG, "Gravação de vídeo encerrada inesperadamente. Código CameraX: $errorCode")
                if (currentSessionDirectory == dir && _state.value.isRecording) {
                    _state.update {
                        it.copy(
                            isRecordingVideo = false,
                            lastError = appContext.getString(R.string.error_recording_video_interrupted),
                        )
                    }
                }
            }
            _state.update { it.copy(isRecordingVideo = videoStarted) }
            if (!videoStarted) {
                _state.update { it.copy(lastError = appContext.getString(R.string.error_recording_video)) }
            }
        }

        if (SensorKind.PHOTO in enabled && config.fotoAutomaticaAtiva && !mediaProtectionReached) {
            if (!cameraRepository.hasCameraPermission()) {
                _state.update { it.copy(lastError = appContext.getString(R.string.error_recording_photo)) }
            }
            val intervalMs = config.intervaloFotoSegundos.coerceIn(1, 3600) * 1000L
            val photoFailureReported = AtomicBoolean(false)
            val reportPhotoFailure = {
                if (photoFailureReported.compareAndSet(false, true)) {
                    _state.update {
                        it.copy(lastError = appContext.getString(R.string.error_recording_photo))
                    }
                }
            }
            photoIntervalJob = repoScope.launch {
                while (isActive) {
                    delay(intervalMs)
                    if (!_state.value.isRecording) break
                    val started = withContext(Dispatchers.Main.immediate) {
                        takePhoto(
                            onComplete = { succeeded -> if (!succeeded) reportPhotoFailure() },
                            reportFailure = false,
                        )
                    }
                    if (!started) reportPhotoFailure()
                }
            }
        }

        elapsedJob = repoScope.launch {
            while (isActive) {
                delay(1000)
                _state.update { it.copy(elapsedSeconds = (System.currentTimeMillis() - sessionStartMs) / 1000) }
            }
        }

        flushJob = repoScope.launch {
            while (isActive) {
                delay(FLUSH_INTERVAL_MS)
                flushBuffersToDisk()
            }
        }
    }

    private fun initOptionalCsv(
        dir: File,
        fileName: String,
        header: String,
        buffer: StringBuilder,
        isEnabled: Boolean,
    ): File? {
        synchronized(buffer) { buffer.setLength(0) }
        if (!isEnabled) return null
        val file = File(dir, fileName)
        if (!writeHeader(file, header)) {
            _state.update { it.copy(lastError = appContext.getString(R.string.error_recording_create_files)) }
            return null
        }
        return file
    }

    suspend fun stop() {
        if (!_state.value.isRecording) return

        flushJob?.cancel()
        flushJob = null
        elapsedJob?.cancel()
        elapsedJob = null
        micAmplitudeJob?.cancel()
        micAmplitudeJob = null
        photoIntervalJob?.cancel()
        photoIntervalJob = null

        audioRepository.stop()
        withContext(Dispatchers.Main.immediate) {
            cameraRepository.stopRecording()
            cameraRepository.endBackgroundSession()
        }

        val isGpsEnabled = SensorKind.GPS in _state.value.activeSensors && locationRepository.hasLocationPermission()
        val keepVoiceService = voiceCommandsEnabled && audioRepository.hasPermission()
        updateRecordingService(
            locationActive = false,
            microphoneActive = keepVoiceService,
            cameraActive = false,
            recordingActive = false,
        )

        val remainingPhotoNames = consumePendingGpsPhotoNames()
        val lastGpsFix = _state.value.gps
        if (remainingPhotoNames.isNotEmpty() && isGpsEnabled && lastGpsFix != null) {
            val hasPendingMarker = pendingGpsMarker.getAndSet(false)
            appendGpsRow(lastGpsFix, marked = hasPendingMarker, photoNames = remainingPhotoNames)
        }

        _state.update { it.copy(isRecording = false, isRecordingAudio = false, isRecordingVideo = false, micAmplitude = 0) }
        val finalDistanceMeters = _state.value.distanceMeters
        pendingGpsMarker.set(false)

        withContext(Dispatchers.IO) {
            flushBuffersToDisk()

            val configFile = currentSessionConfigFile?.takeIf { it.isFile }
                ?: currentSessionDirectory
                    ?.listFiles()
                    ?.firstOrNull { it.name.endsWith(SESSION_CONFIG_FILE_SUFFIX, ignoreCase = true) }
            if (configFile == null || !writeFinalDistance(configFile, finalDistanceMeters)) {
                Log.e(TAG, "Não foi possível gravar a distância final em ${configFile?.absolutePath}")
                _state.update {
                    it.copy(lastError = appContext.getString(R.string.error_config_file_write))
                }
            }

            coletaId?.let { id ->
                try {
                    databaseColetaDao().finalizarColeta(
                        coletaId = id,
                        dataHoraFim = System.currentTimeMillis(),
                        latitudeFim = _state.value.gps?.latitude,
                        longitudeFim = _state.value.gps?.longitude,
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Não foi possível finalizar a coleta no banco", e)
                    _state.update { it.copy(lastError = appContext.getString(R.string.error_recording_database_end)) }
                }
            }
        }
        coletaId = null
        currentSessionDirectory = null
        currentSessionConfigFile = null
    }

    fun clearError() {
        _state.update { it.copy(lastError = null) }
    }

    fun setVoiceCommandsEnabled(enabled: Boolean) {
        voiceCommandsEnabled = enabled && audioRepository.hasPermission()
        val current = _state.value
        if (voiceCommandsEnabled && current.isRecordingAudio) {
            audioRepository.stop()
            micAmplitudeJob?.cancel()
            micAmplitudeJob = null
            audioCaptureSuppressedForVoice = true
            _state.update {
                it.copy(
                    isRecordingAudio = false,
                    micAmplitude = 0,
                    lastError = appContext.getString(R.string.error_audio_sensor_voice_priority),
                )
            }
        }
        val locationActive = current.isRecording &&
            SensorKind.GPS in current.activeSensors && locationRepository.hasLocationPermission()
        val microphoneActive = audioRepository.hasPermission() && (
            voiceCommandsEnabled ||
                (current.isRecording && SensorKind.MICROPHONE in current.activeSensors &&
                    !audioCaptureSuppressedForVoice)
            )
        updateRecordingService(
            locationActive = locationActive,
            microphoneActive = microphoneActive,
            cameraActive = current.isRecording && cameraRepository.isBackgroundSessionActive(),
            recordingActive = current.isRecording,
        )
    }

    private fun updateRecordingService(
        locationActive: Boolean,
        microphoneActive: Boolean,
        cameraActive: Boolean,
        recordingActive: Boolean,
    ) {
        if (!locationActive && !microphoneActive && !cameraActive) {
            if (!recordingServiceStarted) return
            val stopIntent = Intent(appContext, RecordingService::class.java).apply {
                action = RecordingService.ACTION_STOP
            }
            try {
                appContext.startService(stopIntent)
            } catch (e: Exception) {
                Log.e(TAG, "Erro ao parar Foreground Service", e)
            }
            recordingServiceStarted = false
            return
        }

        val serviceIntent = Intent(appContext, RecordingService::class.java).apply {
            action = RecordingService.ACTION_START
            putExtra(RecordingService.EXTRA_LOCATION_ACTIVE, locationActive)
            putExtra(RecordingService.EXTRA_MICROPHONE_ACTIVE, microphoneActive)
            putExtra(RecordingService.EXTRA_CAMERA_ACTIVE, cameraActive)
            putExtra(RecordingService.EXTRA_RECORDING_ACTIVE, recordingActive)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !recordingServiceStarted) {
                appContext.startForegroundService(serviceIntent)
            } else {
                appContext.startService(serviceIntent)
            }
            recordingServiceStarted = true
        } catch (e: Exception) {
            recordingServiceStarted = false
            Log.e(TAG, "Erro ao atualizar Foreground Service", e)
        }
    }

    private fun isMediaProtectionLimitReached(battery: BatteryStatus): Boolean {
        if (!mediaProtectionEnabled || battery.timestampMs == 0L) return false
        return battery.temperatureCelsius >= mediaTemperatureLimitC ||
            battery.levelPercent <= mediaBatteryLimitPercent
    }

    private fun updateGpsSamplingInterval(configuredIntervalMs: Int) {
        val newIntervalMs = configuredIntervalMs
            .takeIf { it > 0 }
            ?.toLong()
            ?.coerceAtLeast(100L)
            ?: DEFAULT_GPS_INTERVAL_MS
        if (gpsSamplingIntervalMs == newIntervalMs) return

        gpsSamplingIntervalMs = newIntervalMs
        gpsJob?.cancel()
        gpsJob = null
        startGpsPreviewIfPermitted()
    }

    private fun sensorIntervalFromRate(rateHz: Int): Long {
        val safeRateHz = rateHz.takeIf { it > 0 } ?: DEFAULT_SENSOR_RATE_HZ
        return (1000L / safeRateHz).coerceAtLeast(1L)
    }

    private fun shouldRecordSensor(kind: SensorKind, timestampMs: Long): Boolean {
        if (!_state.value.isRecording || kind !in _state.value.activeSensors) return false
        synchronized(lastRecordedSensorTimestamps) {
            val lastTimestamp = lastRecordedSensorTimestamps[kind]
            if (lastTimestamp != null && timestampMs - lastTimestamp < sensorSamplingIntervalMs) {
                return false
            }
            lastRecordedSensorTimestamps[kind] = timestampMs
            return true
        }
    }

    private fun stopProtectedMedia(battery: BatteryStatus) {
        val mediaWasRecording = _state.value.isRecordingAudio ||
            _state.value.isRecordingVideo ||
            photoIntervalJob?.isActive == true
        photoIntervalJob?.cancel()
        photoIntervalJob = null
        if (_state.value.isRecordingAudio) {
            audioRepository.stop()
            micAmplitudeJob?.cancel()
            micAmplitudeJob = null
        }
        val shouldStopVideo = _state.value.isRecordingVideo
        val activeSensors = _state.value.activeSensors
        val locationActive = SensorKind.GPS in activeSensors && locationRepository.hasLocationPermission()
        val microphoneActive = voiceCommandsEnabled && audioRepository.hasPermission()
        repoScope.launch(Dispatchers.Main.immediate) {
            if (shouldStopVideo) cameraRepository.stopRecording()
            cameraRepository.endBackgroundSession()
            updateRecordingService(
                locationActive = locationActive,
                microphoneActive = microphoneActive,
                cameraActive = false,
                recordingActive = true,
            )
        }
        _state.update {
            it.copy(
                battery = battery,
                isRecordingAudio = false,
                isRecordingVideo = false,
                micAmplitude = 0,
                lastError = if (mediaWasRecording) {
                    appContext.getString(R.string.error_media_protection)
                } else {
                    it.lastError
                },
            )
        }
    }

    /** Adiciona uma linha de Aceleração ao buffer (x;y;z;date) */
    private fun appendAccRow(sample: MotionSample) {
        val dateStr = csvDateFormatter.format(Date(sample.timestampMs))
        val row = "${sample.x};${sample.y};${sample.z};$dateStr\n"
        synchronized(accBuffer) { accBuffer.append(row) }
    }

    /** Adiciona uma linha de Giroscópio ao buffer (x;y;z;date) */
    private fun appendGyroRow(sample: MotionSample) {
        val dateStr = csvDateFormatter.format(Date(sample.timestampMs))
        val row = "${sample.x};${sample.y};${sample.z};$dateStr\n"
        synchronized(gyroBuffer) { gyroBuffer.append(row) }
    }

    /** Adiciona uma linha de Magnetómetro ao buffer (x;y;z;date) */
    private fun appendMagRow(sample: MotionSample) {
        val dateStr = csvDateFormatter.format(Date(sample.timestampMs))
        val row = "${sample.x};${sample.y};${sample.z};$dateStr\n"
        synchronized(magBuffer) { magBuffer.append(row) }
    }

    /** Adiciona uma linha de Barômetro ao buffer (pressure_hpa;altitude_m;date) */
    private fun appendBaroRow(sample: PressureSample) {
        val dateStr = csvDateFormatter.format(Date(sample.timestampMs))
        val row = "${sample.hectopascals};${sample.altitudeMeters};$dateStr\n"
        synchronized(baroBuffer) { baroBuffer.append(row) }
    }

    /** Agenda uma marcação para a próxima amostra GPS válida da coleta ativa. */
    fun requestGpsMarker(): Boolean {
        val current = _state.value
        if (
            !current.isRecording ||
            SensorKind.GPS !in current.activeSensors ||
            gpsFile == null ||
            !locationRepository.hasLocationPermission()
        ) {
            _state.update {
                it.copy(lastError = appContext.getString(R.string.error_marker_gps_unavailable))
            }
            return false
        }

        pendingGpsMarker.set(true)
        return true
    }

    /** Captures a still image in the active session folder without stopping other sensors. */
    fun takePhoto(
        onComplete: (Boolean) -> Unit,
        reportFailure: Boolean = true,
    ): Boolean {
        val current = _state.value
        val sessionDirectory = currentSessionDirectory
        if (
            !current.isRecording ||
            SensorKind.PHOTO !in current.activeSensors ||
            sessionDirectory == null ||
            !cameraRepository.hasCameraPermission()
        ) {
            if (reportFailure) {
                _state.update { it.copy(lastError = appContext.getString(R.string.error_recording_photo)) }
            }
            return false
        }
        if (isMediaProtectionLimitReached(current.battery)) {
            if (reportFailure) {
                _state.update { it.copy(lastError = appContext.getString(R.string.error_media_protection)) }
            }
            return false
        }

        val capturedAtMs = System.currentTimeMillis()
        val photoTimestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date(capturedAtMs))
        val photoFile = File(sessionDirectory, "photo_$photoTimestamp.jpg")
        val started = cameraRepository.takePhoto(photoFile) { succeeded ->
            if (!succeeded && reportFailure) {
                _state.update { it.copy(lastError = appContext.getString(R.string.error_recording_photo)) }
            }
            if (succeeded && _state.value.isRecording &&
                SensorKind.GPS in _state.value.activeSensors && gpsFile != null
            ) {
                synchronized(pendingGpsPhotoLock) { pendingGpsPhotoNames.addLast(photoFile.name) }
            }
            onComplete(succeeded)
        }
        if (!started && reportFailure) {
            _state.update { it.copy(lastError = appContext.getString(R.string.error_recording_photo)) }
        }
        return started
    }

    private fun consumePendingGpsPhotoNames(): List<String> = synchronized(pendingGpsPhotoLock) {
        val names = mutableListOf<String>()
        while (pendingGpsPhotoNames.isNotEmpty()) names += pendingGpsPhotoNames.removeFirst()
        names
    }

    /** Adiciona uma linha de GPS ao buffer (lat;lon;marcacao;date;photos). */
    private fun appendGpsRow(
        fix: GpsSample,
        marked: Boolean = false,
        photoNames: List<String> = emptyList(),
    ) {
        val dateStr = csvDateFormatter.format(Date(fix.timestampMs))
        val marker = if (marked) "1" else ""
        val photos = photoNames.joinToString(separator = ",")
        val row = "${fix.latitude};${fix.longitude};$marker;$dateStr;$photos\n"
        synchronized(gpsBuffer) { gpsBuffer.append(row) }
    }

    /** Adiciona uma linha de Nível da Bateria ao buffer (level_percent;date) */
    private fun appendBatLevelRow(battery: BatteryStatus) {
        val dateStr = csvDateFormatter.format(Date(battery.timestampMs))
        val row = "${battery.levelPercent};$dateStr\n"
        synchronized(batLevelBuffer) { batLevelBuffer.append(row) }
    }

    /** Adiciona uma linha de Temperatura da Bateria ao buffer (temperature_c;date) */
    private fun appendBatTempRow(battery: BatteryStatus) {
        val dateStr = csvDateFormatter.format(Date(battery.timestampMs))
        val row = "${battery.temperatureCelsius};$dateStr\n"
        synchronized(batTempBuffer) { batTempBuffer.append(row) }
    }

    private fun writeHeader(file: File, header: String): Boolean {
        return try {
            file.parentFile?.mkdirs()
            FileOutputStream(file, false).use { it.write(header.toByteArray()) }
            true
        } catch (e: IOException) {
            Log.e(TAG, "Erro ao criar o arquivo (${file.absolutePath})", e)
            false
        }
    }

    private fun writeConfigurationSnapshot(
        file: File,
        config: ConfiguracaoEntity,
        collectionName: String,
    ): Boolean = runCatching {
        val json = JSONObject()
            .put("schema_version", 1)
            .put("collection_name", collectionName)
            .put("started_at_epoch_ms", sessionStartMs)
            .put(
                "active_sensors",
                JSONObject()
                    .put("accelerometer", config.acelerometro)
                    .put("gyroscope", config.giroscopio)
                    .put("gps", config.gps)
                    .put("magnetometer", config.magnetometro)
                    .put("barometer", config.barometro)
                    .put("camera", config.camera)
                    .put("photo", config.foto)
                    .put("microphone", config.microfone)
                    .put("battery_level", config.nivelBateria)
                    .put("battery_temperature", config.temperaturaBateria)
            )
            .put(
                "sampling",
                JSONObject()
                    .put("gps_interval_ms", config.taxaGpsMs)
                    .put("sensor_rate_hz", config.taxaSensoresHz)
            )
            .put(
                "device",
                JSONObject()
                    .put("phone_brand", config.marcaSmartphone)
                    .put("phone_model", config.modeloSmartphone)
                    .put("phone_position", config.posicaoTelefone)
            )
            .put(
                "vehicle",
                JSONObject()
                    .put("brand", config.marcaVeiculo)
                    .put("model", config.modeloVeiculo)
                    .put("mileage", config.quilometragemVeiculo.toDouble())
            )
            .put(
                "media_protection",
                JSONObject()
                    .put("enabled", config.protecaoMidiaAtiva)
                    .put("temperature_limit_c", config.limiteTemperaturaMidiaC.toDouble())
                    .put("battery_limit_percent", config.limiteBateriaMidiaPercentual)
            )
            .put(
                "photo_capture",
                JSONObject()
                    .put("automatic_enabled", config.fotoAutomaticaAtiva)
                    .put("interval_seconds", config.intervaloFotoSegundos)
            )

        writeJsonAtomically(file, json)
        true
    }.onFailure { error ->
        Log.e(TAG, "Não foi possível salvar o arquivo de configurações (${file.absolutePath})", error)
    }.getOrDefault(false)

    private fun writeFinalDistance(file: File, distanceMeters: Double): Boolean = runCatching {
        if (!file.isFile) error("Arquivo de configurações não encontrado")
        val json = JSONObject(file.readText(Charsets.UTF_8))
            .put("distance_traveled_meters", distanceMeters)
        writeJsonAtomically(file, json)
        true
    }.onFailure { error ->
        Log.e(TAG, "Não foi possível atualizar a distância final (${file.absolutePath})", error)
    }.getOrDefault(false)

    private fun writeJsonAtomically(file: File, json: JSONObject) {
        val atomicFile = AtomicFile(file)
        val stream = atomicFile.startWrite()
        try {
            stream.write(json.toString(2).toByteArray(Charsets.UTF_8))
            atomicFile.finishWrite(stream)
        } catch (error: Exception) {
            atomicFile.failWrite(stream)
            throw error
        }
    }

    /** Escreve os dados acumulados nos respetivos ficheiros em disco */
    private fun flushBuffersToDisk() {
        flushSingleBuffer(accFile, accBuffer)
        flushSingleBuffer(gyroFile, gyroBuffer)
        flushSingleBuffer(magFile, magBuffer)
        flushSingleBuffer(baroFile, baroBuffer)
        flushSingleBuffer(gpsFile, gpsBuffer)
        flushSingleBuffer(batLevelFile, batLevelBuffer)
        flushSingleBuffer(batTempFile, batTempBuffer)
    }

    private fun flushSingleBuffer(file: File?, buffer: StringBuilder) {
        if (file == null) return
        val dataToWrite: String
        synchronized(buffer) {
            if (buffer.isEmpty()) return
            dataToWrite = buffer.toString()
            buffer.setLength(0)
        }
        try {
            FileOutputStream(file, true).use { it.write(dataToWrite.toByteArray()) }
        } catch (e: IOException) {
            Log.e(TAG, "Erro ao gravar dados no arquivo (${file.absolutePath})", e)
            _state.update { it.copy(lastError = appContext.getString(R.string.error_recording_save_file, e.localizedMessage ?: "")) }
            synchronized(buffer) { buffer.insert(0, dataToWrite) }
        }
    }

    private fun databaseColetaDao() = database.coletaDao()

    companion object {
        private val fileTimestampFormatter = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US)
        private val sessionFileNameFormatter = SimpleDateFormat("'Coleta' dd-MM-yyyy HH-mm", Locale.US)
        private val collectionDisplayNameFormatter = SimpleDateFormat("'Coleta' dd/MM/yyyy HH:mm", Locale.US)
        private val csvDateFormatter = SimpleDateFormat("dd-MM-yyyy HH:mm:ss:SSS", Locale.US)
    }
}

private fun computeCompassHeading(sample: MotionSample): Float {
    var degrees = Math.toDegrees(atan2(sample.y.toDouble(), sample.x.toDouble())).toFloat()
    if (degrees < 0f) degrees += 360f
    return degrees
}
