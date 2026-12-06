package br.edu.utfpr.roadifylogger.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import br.edu.utfpr.roadifylogger.R
import br.edu.utfpr.roadifylogger.data.model.SessionFileRenameItem
import br.edu.utfpr.roadifylogger.data.model.SessionFileRenameRequest
import br.edu.utfpr.roadifylogger.data.model.SessionFileType

@Composable
fun RenameSessionDialog(
    files: List<SessionFileRenameItem>,
    isSaving: Boolean,
    error: String?,
    onDismissRequest: () -> Unit,
    onNameChanged: () -> Unit,
    onConfirm: (List<SessionFileRenameRequest>) -> Unit,
) {
    var names by remember(files) {
        mutableStateOf(files.associate { it.originalName to it.editableBaseName })
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismissRequest() },
        title = { Text(stringResource(R.string.rename_files_dialog_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    stringResource(R.string.rename_files_dialog_body),
                    style = MaterialTheme.typography.bodyMedium
                )
                files.forEach { file ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(12.dp)
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            stringResource(file.fileType.labelRes),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            file.originalName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = names[file.originalName].orEmpty(),
                                onValueChange = { newValue ->
                                    names = names + (file.originalName to newValue)
                                    onNameChanged()
                                },
                                label = { Text(stringResource(R.string.rename_dialog_label)) },
                                singleLine = true,
                                enabled = !isSaving,
                                modifier = Modifier.weight(1f)
                            )
                            if (file.protectedSuffix.isNotEmpty() ||
                                file.protectedExtension.isNotEmpty()
                            ) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = file.protectedSuffix,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = file.protectedExtension,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                if (error != null) {
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isSaving,
                onClick = {
                    onConfirm(
                        files.mapNotNull { file ->
                            val newBaseName = names[file.originalName].orEmpty()
                            if (newBaseName == file.editableBaseName) return@mapNotNull null
                            SessionFileRenameRequest(
                                originalName = file.originalName,
                                newBaseName = newBaseName
                            )
                        }
                    )
                }
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(stringResource(R.string.action_save))
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismissRequest) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

private val SessionFileType.labelRes: Int
    get() = when (this) {
        SessionFileType.ACCELEROMETER -> R.string.rename_file_type_accelerometer
        SessionFileType.GYROSCOPE -> R.string.rename_file_type_gyroscope
        SessionFileType.MAGNETOMETER -> R.string.rename_file_type_magnetometer
        SessionFileType.BAROMETER -> R.string.rename_file_type_barometer
        SessionFileType.GPS -> R.string.rename_file_type_gps
        SessionFileType.BATTERY_LEVEL -> R.string.rename_file_type_battery_level
        SessionFileType.BATTERY_TEMPERATURE -> R.string.rename_file_type_battery_temperature
        SessionFileType.CONFIGURATION -> R.string.rename_file_type_configuration
        SessionFileType.CSV -> R.string.rename_file_type_csv
    }
