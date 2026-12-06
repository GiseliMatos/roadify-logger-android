package br.edu.utfpr.roadifylogger.data.model

enum class SessionFileType {
    ACCELEROMETER,
    GYROSCOPE,
    MAGNETOMETER,
    BAROMETER,
    GPS,
    BATTERY_LEVEL,
    BATTERY_TEMPERATURE,
    CONFIGURATION,
    CSV,
}

data class SessionFileRenameItem(
    val originalName: String,
    val fileType: SessionFileType,
    val editableBaseName: String,
    val protectedSuffix: String,
    val protectedExtension: String,
)

data class SessionFileRenameRequest(
    val originalName: String,
    val newBaseName: String,
)
