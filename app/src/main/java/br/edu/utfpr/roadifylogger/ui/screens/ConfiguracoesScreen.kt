package br.edu.utfpr.roadifylogger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import br.edu.utfpr.roadifylogger.R
import br.edu.utfpr.roadifylogger.data.model.Posicao
import br.edu.utfpr.roadifylogger.ui.theme.RoadifyLoggerTheme
import br.edu.utfpr.roadifylogger.ui.viewmodel.ConfiguracoesEvent
import br.edu.utfpr.roadifylogger.ui.viewmodel.ConfiguracoesState
import br.edu.utfpr.roadifylogger.ui.viewmodel.ConfiguracoesViewModel
import kotlinx.coroutines.delay

enum class SettingsSection { SENSORS, MEDIA, SAMPLING }

// Wrapper com estado
@Composable
fun ConfiguracoesScreen(
    onLevelClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ConfiguracoesViewModel,
    initialSection: SettingsSection? = null,
    onInitialSectionHandled: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()

    ConfiguracoesScreen(
        state = uiState,
        onEvent = viewModel::onEvent,
        onLevelClick = onLevelClick,
        modifier = modifier,
        initialSection = initialSection,
        onInitialSectionHandled = onInitialSectionHandled,
    )
}

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class
)
@Composable
fun ConfiguracoesScreen(
    state: ConfiguracoesState,
    onEvent: (ConfiguracoesEvent) -> Unit,
    onLevelClick: () -> Unit,
    modifier: Modifier = Modifier,
    initialSection: SettingsSection? = null,
    onInitialSectionHandled: () -> Unit = {},
) {
    var dropdownExpanded by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollState = rememberScrollState()
    val sensorsRequester = remember { BringIntoViewRequester() }
    val mediaRequester = remember { BringIntoViewRequester() }
    val samplingRequester = remember { BringIntoViewRequester() }
    var sensorsExpanded by rememberSaveable { mutableStateOf(true) }
    var mediaExpanded by rememberSaveable { mutableStateOf(false) }
    var deviceExpanded by rememberSaveable { mutableStateOf(false) }
    var vehicleExpanded by rememberSaveable { mutableStateOf(false) }
    var samplingExpanded by rememberSaveable { mutableStateOf(false) }
    var appSettingsExpanded by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(initialSection, state.isLoading) {
        val section = initialSection ?: return@LaunchedEffect
        if (state.isLoading) return@LaunchedEffect

        when (section) {
            SettingsSection.SENSORS -> sensorsExpanded = true
            SettingsSection.MEDIA -> mediaExpanded = true
            SettingsSection.SAMPLING -> samplingExpanded = true
        }

        delay(100)

        when (section) {
            SettingsSection.SENSORS -> sensorsRequester
            SettingsSection.MEDIA -> mediaRequester
            SettingsSection.SAMPLING -> samplingRequester
        }.bringIntoView()

        onInitialSectionHandled()
    }

    val isQuilometragemError = remember(state.quilometragemVeiculo) {
        if (state.quilometragemVeiculo.isEmpty()) {
            false
        } else {
            state.quilometragemVeiculo
                .replace(",", ".")
                .toFloatOrNull() == null
        }
    }
    val mediaTemperatureLimit = state.limiteTemperaturaMidiaC
        .replace(",", ".").toFloatOrNull()
    val isMediaTemperatureLimitError = state.protecaoMidiaAtiva &&
            (mediaTemperatureLimit == null || mediaTemperatureLimit !in 30f..60f)
    val mediaBatteryLimit = state.limiteBateriaMidiaPercentual.toIntOrNull()
    val isMediaBatteryLimitError = state.protecaoMidiaAtiva &&
            (mediaBatteryLimit == null || mediaBatteryLimit !in 1..100)
    val photoInterval = state.intervaloFotoSegundos.toIntOrNull()
    val isPhotoIntervalError = state.foto &&
            (photoInterval == null || photoInterval !in 1..3600)

    LaunchedEffect(state.mensagemFeedback) {
        state.mensagemFeedback?.let { mensagem ->
            snackbarHostState.showSnackbar(mensagem)
            onEvent(ConfiguracoesEvent.MensagemExibida)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface
                )
            }
        },
        bottomBar = {
            Surface(shadowElevation = 8.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // SALVAR CONFIGURAÇÕES
                    Button(
                        onClick = {
                            onEvent(ConfiguracoesEvent.Salvar)
                        },
                        enabled = !state.isLoading && !isQuilometragemError &&
                                !isMediaTemperatureLimitError && !isMediaBatteryLimitError &&
                                !isPhotoIntervalError,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        if (state.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                text = stringResource(
                                    R.string.settings_save_configurations
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }

                    // CALIBRAÇÃO DE MONTAGEM
                    OutlinedButton(
                        onClick = onLevelClick,
                        enabled = !state.isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = CircleShape,
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme
                                .surfaceContainerHighest.copy(alpha = 0.25f),
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Text(
                            text = stringResource(
                                R.string.settings_calibrate_mount
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        },

        ) { paddingValues ->
        if (state.isLoading && state.marcaSmartphone.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(scrollState)
                    .padding(
                        start = 20.dp,
                        end = 20.dp,
                        top = 8.dp,
                        bottom = 0.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // SELEÇÃO DE SENSORES
                ExpandableConfigSection(
                    modifier = Modifier.bringIntoViewRequester(
                        sensorsRequester
                    ),
                    title = stringResource(
                        R.string.settings_sensor_selection_title
                    ),
                    subtitle = stringResource(
                        R.string.settings_sensor_selection_subtitle
                    ),
                    icon = Icons.Default.Settings,
                    expanded = sensorsExpanded,
                    onExpandedChange = {
                        sensorsExpanded = !sensorsExpanded
                    }
                ) {
                    Text(
                        text = stringResource(
                            R.string.settings_group_inertial
                        ).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp)
                    )

                    SensorToggleItem(
                        title = stringResource(
                            R.string.sensor_title_accelerometer
                        ),
                        description = stringResource(
                            R.string.settings_accelerometer_desc
                        ),
                        checked = state.acelerometro,
                        onCheckedChange = {
                            onEvent(ConfiguracoesEvent.Acelerometro(it))
                        }
                    )

                    SensorToggleItem(
                        title = stringResource(
                            R.string.sensor_title_gyroscope
                        ),
                        description = stringResource(
                            R.string.settings_gyroscope_desc
                        ),
                        checked = state.giroscopio,
                        onCheckedChange = {
                            onEvent(ConfiguracoesEvent.Giroscopio(it))
                        }
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp)
                    )

                    Text(
                        text = stringResource(
                            R.string.settings_group_position_pressure
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )

                    SensorToggleItem(
                        title = stringResource(R.string.sensor_title_gps),
                        description = stringResource(
                            R.string.settings_gps_desc
                        ),
                        checked = state.gps,
                        onCheckedChange = {
                            onEvent(ConfiguracoesEvent.Gps(it))
                        }
                    )

                    SensorToggleItem(
                        title = stringResource(
                            R.string.sensor_title_barometer
                        ),
                        description = stringResource(
                            R.string.settings_barometer_desc
                        ),
                        checked = state.barometro,
                        onCheckedChange = {
                            onEvent(ConfiguracoesEvent.Barometro(it))
                        }
                    )

                    SensorToggleItem(
                        title = stringResource(
                            R.string.sensor_title_magnetometer
                        ),
                        description = stringResource(
                            R.string.settings_magnetometer_desc
                        ),
                        checked = state.magnetometro,
                        onCheckedChange = {
                            onEvent(ConfiguracoesEvent.Magnetometro(it))
                        }
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp)
                    )

                    Text(
                        text = stringResource(
                            R.string.settings_group_system_diagnostics
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )

                    SensorToggleItem(
                        title = stringResource(
                            R.string.sensor_title_battery_temperature
                        ),
                        description = stringResource(
                            R.string.settings_battery_thermal_desc
                        ),
                        checked = state.temperaturaBateria,
                        onCheckedChange = {
                            onEvent(
                                ConfiguracoesEvent.TemperaturaBateria(it)
                            )
                        }
                    )

                    SensorToggleItem(
                        title = stringResource(
                            R.string.sensor_title_battery_level
                        ),
                        description = stringResource(
                            R.string.settings_battery_charge_desc
                        ),
                        checked = state.nivelBateria,
                        onCheckedChange = {
                            onEvent(ConfiguracoesEvent.NivelBateria(it))
                        }
                    )
                }

                // MÍDIA E CAPTURA
                ExpandableConfigSection(
                    modifier = Modifier.bringIntoViewRequester(
                        mediaRequester
                    ),
                    title = stringResource(
                        R.string.settings_media_title
                    ),
                    subtitle = stringResource(
                        R.string.settings_media_subtitle
                    ),
                    icon = Icons.Default.Videocam,
                    expanded = mediaExpanded,
                    onExpandedChange = {
                        mediaExpanded = !mediaExpanded
                    }
                ) {
                    SensorToggleItem(
                        title = stringResource(
                            R.string.settings_media_camera_title
                        ),
                        description = stringResource(
                            R.string.settings_media_camera_desc
                        ),
                        checked = state.camera,
                        onCheckedChange = {
                            onEvent(ConfiguracoesEvent.Camera(it))
                        }
                    )

                    SensorToggleItem(
                        title = stringResource(R.string.settings_media_photo_title),
                        description = stringResource(R.string.settings_media_photo_desc),
                        checked = state.foto,
                        onCheckedChange = {
                            onEvent(ConfiguracoesEvent.Foto(it))
                        }
                    )

                    if (state.foto) {
                        SensorToggleItem(
                            title = stringResource(R.string.settings_media_auto_photo_title),
                            description = stringResource(R.string.settings_media_auto_photo_desc),
                            checked = state.fotoAutomaticaAtiva,
                            onCheckedChange = { onEvent(ConfiguracoesEvent.FotoAutomatica(it)) },
                        )
                    }

                    if (state.foto && state.fotoAutomaticaAtiva) {
                        StyledFormField(
                            label = stringResource(R.string.settings_media_photo_interval),
                            value = state.intervaloFotoSegundos,
                            onValueChange = { input ->
                                onEvent(
                                    ConfiguracoesEvent.IntervaloFotoChanged(
                                        input.filter { it.isDigit() }
                                    )
                                )
                            },
                            keyboardType = KeyboardType.Number,
                            isError = isPhotoIntervalError,
                            errorMessage = stringResource(R.string.settings_media_photo_interval_error)
                        )
                    }

                    SensorToggleItem(
                        title = stringResource(
                            R.string.sensor_microphone_title
                        ),
                        description = stringResource(
                            R.string.settings_media_microphone_desc
                        ),
                        checked = state.microfone,
                        onCheckedChange = {
                            onEvent(ConfiguracoesEvent.Microfone(it))
                        }
                    )

                    HorizontalDivider()

                    SensorToggleItem(
                        title = stringResource(R.string.settings_media_protection_title),
                        description = stringResource(R.string.settings_media_protection_desc),
                        checked = state.protecaoMidiaAtiva,
                        onCheckedChange = {
                            onEvent(ConfiguracoesEvent.ProtecaoMidiaAtiva(it))
                        }
                    )

                    if (state.protecaoMidiaAtiva) {
                        StyledFormField(
                            label = stringResource(R.string.settings_media_temperature_limit),
                            value = state.limiteTemperaturaMidiaC,
                            onValueChange = {
                                onEvent(ConfiguracoesEvent.LimiteTemperaturaMidiaChanged(it))
                            },
                            keyboardType = KeyboardType.Decimal,
                            isError = isMediaTemperatureLimitError,
                            errorMessage = stringResource(R.string.settings_media_temperature_limit_error)
                        )

                        StyledFormField(
                            label = stringResource(R.string.settings_media_battery_limit),
                            value = state.limiteBateriaMidiaPercentual,
                            onValueChange = {
                                onEvent(ConfiguracoesEvent.LimiteBateriaMidiaChanged(it))
                            },
                            keyboardType = KeyboardType.Number,
                            isError = isMediaBatteryLimitError,
                            errorMessage = stringResource(R.string.settings_media_battery_limit_error)
                        )
                    }
                }

                // DISPOSITIVO
                ExpandableConfigSection(
                    title = stringResource(
                        R.string.settings_device_title
                    ),
                    subtitle = stringResource(
                        R.string.settings_device_subtitle
                    ),
                    icon = Icons.Default.Smartphone,
                    expanded = deviceExpanded,
                    onExpandedChange = {
                        deviceExpanded = !deviceExpanded
                    }
                ) {
                    StyledFormField(
                        label = stringResource(
                            R.string.settings_smartphone_brand
                        ),
                        value = state.marcaSmartphone,
                        onValueChange = {
                            onEvent(
                                ConfiguracoesEvent.MarcaSmartphoneChanged(it)
                            )
                        }
                    )

                    StyledFormField(
                        label = stringResource(
                            R.string.settings_smartphone_model
                        ),
                        value = state.modeloSmartphone,
                        onValueChange = {
                            onEvent(
                                ConfiguracoesEvent.ModeloSmartphoneChanged(it)
                            )
                        }
                    )

                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(
                                R.string.settings_phone_position
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        ExposedDropdownMenuBox(
                            expanded = dropdownExpanded,
                            onExpandedChange = {
                                dropdownExpanded = !dropdownExpanded
                            }
                        ) {
                            val currentPosicao = Posicao.entries.find {
                                it.name == state.posicaoTelefone ||
                                        it.descricao == state.posicaoTelefone
                            }

                            val labelText = when (currentPosicao) {
                                Posicao.RETRATO -> stringResource(
                                    R.string.settings_position_portrait
                                )

                                Posicao.PAISAGEM -> stringResource(
                                    R.string.settings_position_landscape
                                )

                                null -> if (
                                    state.posicaoTelefone.isNotEmpty()
                                ) {
                                    state.posicaoTelefone
                                } else {
                                    stringResource(
                                        R.string.settings_position_portrait
                                    )
                                }
                            }

                            TextField(
                                value = labelText,
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(
                                        expanded = dropdownExpanded
                                    )
                                },
                                modifier = Modifier
                                    .menuAnchor(
                                        MenuAnchorType.PrimaryNotEditable
                                    )
                                    .fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor =
                                        MaterialTheme.colorScheme
                                            .surfaceContainerHighest
                                            .copy(alpha = 0.3f),
                                    unfocusedContainerColor =
                                        MaterialTheme.colorScheme
                                            .surfaceContainerHighest
                                            .copy(alpha = 0.2f),
                                    focusedIndicatorColor =
                                        MaterialTheme.colorScheme.primary,
                                    unfocusedIndicatorColor =
                                        MaterialTheme.colorScheme.outline
                                            .copy(alpha = 0.3f)
                                )
                            )

                            ExposedDropdownMenu(
                                expanded = dropdownExpanded,
                                onDismissRequest = {
                                    dropdownExpanded = false
                                }
                            ) {
                                Posicao.entries.forEach { posicao ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(
                                                    if (
                                                        posicao == Posicao.RETRATO
                                                    ) {
                                                        R.string.settings_position_portrait
                                                    } else {
                                                        R.string.settings_position_landscape
                                                    }
                                                )
                                            )
                                        },
                                        onClick = {
                                            onEvent(
                                                ConfiguracoesEvent
                                                    .PosicaoTelefoneChanged(
                                                        posicao.name
                                                    )
                                            )
                                            dropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // VEÍCULO
                ExpandableConfigSection(
                    title = stringResource(R.string.summary_vehicle),
                    icon = Icons.Default.DirectionsCar,
                    expanded = vehicleExpanded,
                    onExpandedChange = {
                        vehicleExpanded = !vehicleExpanded
                    }
                ) {
                    StyledFormField(
                        label = stringResource(
                            R.string.settings_vehicle_brand
                        ),
                        value = state.marcaVeiculo,
                        onValueChange = {
                            onEvent(
                                ConfiguracoesEvent.MarcaVeiculoChanged(it)
                            )
                        }
                    )

                    StyledFormField(
                        label = stringResource(
                            R.string.settings_vehicle_model
                        ),
                        value = state.modeloVeiculo,
                        onValueChange = {
                            onEvent(
                                ConfiguracoesEvent.ModeloVeiculoChanged(it)
                            )
                        }
                    )

                    StyledFormField(
                        label = stringResource(
                            R.string.settings_vehicle_mileage
                        ),
                        value = state.quilometragemVeiculo,
                        onValueChange = { input ->
                            val filtered = input.filter {
                                it.isDigit() || it == '.' || it == ','
                            }
                            onEvent(
                                ConfiguracoesEvent
                                    .QuilometragemVeiculoChanged(filtered)
                            )
                        },
                        keyboardType = KeyboardType.Decimal,
                        isError = isQuilometragemError,
                        errorMessage = if (isQuilometragemError) {
                            stringResource(
                                R.string.settings_invalid_mileage
                            )
                        } else {
                            null
                        }
                    )
                }

                // AMOSTRAGEM
                ExpandableConfigSection(
                    modifier = Modifier.bringIntoViewRequester(
                        samplingRequester
                    ),
                    title = stringResource(
                        R.string.settings_sampling_title
                    ),
                    subtitle = stringResource(
                        R.string.settings_sampling_subtitle
                    ),
                    icon = Icons.Default.Speed,
                    expanded = samplingExpanded,
                    onExpandedChange = {
                        samplingExpanded = !samplingExpanded
                    }
                ) {
                    StyledFormField(
                        label = stringResource(
                            R.string.settings_gps_rate
                        ),
                        value = if (state.taxaGpsMs == 0) {
                            ""
                        } else {
                            state.taxaGpsMs.toString()
                        },
                        onValueChange = { input ->
                            val digitsOnly = input.filter { it.isDigit() }
                            if (digitsOnly.isEmpty()) {
                                onEvent(
                                    ConfiguracoesEvent.TaxaGpsChanged(0)
                                )
                            } else {
                                digitsOnly.toIntOrNull()?.let {
                                    onEvent(
                                        ConfiguracoesEvent.TaxaGpsChanged(it)
                                    )
                                }
                            }
                        },
                        keyboardType = KeyboardType.Number
                    )

                    StyledFormField(
                        label = stringResource(
                            R.string.settings_sensor_rate
                        ),
                        value = if (state.taxaSensoresHz == 0) {
                            ""
                        } else {
                            state.taxaSensoresHz.toString()
                        },
                        onValueChange = { input ->
                            val digitsOnly = input.filter { it.isDigit() }
                            if (digitsOnly.isEmpty()) {
                                onEvent(
                                    ConfiguracoesEvent.TaxaSensoresChanged(0)
                                )
                            } else {
                                digitsOnly.toIntOrNull()?.let {
                                    onEvent(
                                        ConfiguracoesEvent.TaxaSensoresChanged(
                                            it
                                        )
                                    )
                                }
                            }
                        },
                        keyboardType = KeyboardType.Number
                    )
                }

                ExpandableConfigSection(
                    title = stringResource(R.string.app_settings_title),
                    icon = Icons.Default.Smartphone,
                    expanded = appSettingsExpanded,
                    onExpandedChange = { appSettingsExpanded = !appSettingsExpanded },
                ) {
                    AppPreferencesSection()
                }
            }
        }
    }
}

@Composable
private fun StyledIconBadge(icon: ImageVector) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer.copy(
            alpha = 0.6f
        ),
        modifier = Modifier.size(40.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ExpandableConfigSection(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String? = null,
    icon: ImageVector,
    expanded: Boolean,
    onExpandedChange: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
                .copy(alpha = 0.3f)
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onExpandedChange)
                    .padding(
                        bottom = if (expanded) 4.dp else 0.dp
                    )
            ) {
                StyledIconBadge(icon = icon)
                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Icon(
                    imageVector = if (expanded) {
                        Icons.Default.ExpandLess
                    } else {
                        Icons.Default.ExpandMore
                    },
                    contentDescription = if (expanded) {
                        stringResource(R.string.settings_collapse_section)
                    } else {
                        stringResource(R.string.settings_expand_section)
                    },
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            if (expanded) content()
        }
    }
}

@Composable
private fun StyledFormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    isError: Boolean = false,
    errorMessage: String? = null
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isError) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )

        TextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            isError = isError,
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType
            ),
            shape = RoundedCornerShape(8.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme
                    .surfaceContainerHighest.copy(alpha = 0.3f),
                unfocusedContainerColor = MaterialTheme.colorScheme
                    .surfaceContainerHighest.copy(alpha = 0.2f),
                focusedIndicatorColor = MaterialTheme.colorScheme.primary,
                unfocusedIndicatorColor = MaterialTheme.colorScheme.outline
                    .copy(alpha = 0.3f),
                errorIndicatorColor = MaterialTheme.colorScheme.error,
                errorContainerColor = MaterialTheme.colorScheme
                    .errorContainer.copy(alpha = 0.1f)
            )
        )

        if (isError && errorMessage != null) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(
                    start = 4.dp,
                    top = 2.dp
                )
            )
        }
    }
}

@Composable
private fun SensorToggleItem(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.width(16.dp))

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Preview(showBackground = true, heightDp = 1990)
@Composable
private fun ConfiguracoesScreenPreview() {
    RoadifyLoggerTheme {
        ConfiguracoesScreen(
            state = ConfiguracoesState(),
            onEvent = {},
            onLevelClick = {}
        )
    }
}
