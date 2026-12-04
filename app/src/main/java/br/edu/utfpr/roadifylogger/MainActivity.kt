package br.edu.utfpr.roadifylogger

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.edu.utfpr.roadifylogger.data.AppContainer
import br.edu.utfpr.roadifylogger.data.model.RecordingSession
import br.edu.utfpr.roadifylogger.data.model.SensorKind
import br.edu.utfpr.roadifylogger.ui.components.BottomBar
import br.edu.utfpr.roadifylogger.ui.components.BottomBarItem
import br.edu.utfpr.roadifylogger.ui.screens.ConfiguracoesScreen
import br.edu.utfpr.roadifylogger.ui.screens.DashboardScreen
import br.edu.utfpr.roadifylogger.ui.screens.FilesScreen
import br.edu.utfpr.roadifylogger.ui.screens.LevelOptionsScreen
import br.edu.utfpr.roadifylogger.ui.screens.LevelScreen
import br.edu.utfpr.roadifylogger.ui.screens.SensorDetailScreen
import br.edu.utfpr.roadifylogger.ui.screens.SettingsSection
import br.edu.utfpr.roadifylogger.ui.screens.SummaryScreen
import br.edu.utfpr.roadifylogger.ui.theme.RoadifyLoggerTheme
import br.edu.utfpr.roadifylogger.ui.viewmodel.ConfiguracoesViewModel
import br.edu.utfpr.roadifylogger.ui.viewmodel.DashboardViewModel
import br.edu.utfpr.roadifylogger.ui.viewmodel.FilesViewModel
import br.edu.utfpr.roadifylogger.ui.viewmodel.SensorDetailViewModel
import br.edu.utfpr.roadifylogger.ui.viewmodel.SummaryViewModel
import java.io.File

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        org.osmdroid.config.Configuration.getInstance().load(
            applicationContext,
            getSharedPreferences("osmdroid_prefs", MODE_PRIVATE)
        )
        org.osmdroid.config.Configuration.getInstance().userAgentValue = packageName

        val container =
            (application as RoadifyLoggerApplication).container

        setContent {
            RoadifyLoggerTheme {
                RoadifyLoggerApp(
                    container = container
                )
            }
        }
    }
}

@Composable
fun RoadifyLoggerApp(
    container: AppContainer
) {
    var selectedItem by remember {
        mutableStateOf(BottomBarItem.SENSORES)
    }

    var showLevelScreen by rememberSaveable {
        mutableStateOf(false)
    }

    var showLevelOptionsScreen by rememberSaveable {
        mutableStateOf(false)
    }

    var selectedSensorDetail by remember {
        mutableStateOf<SensorKind?>(null)
    }

    var requestedSettingsSection by remember {
        mutableStateOf<SettingsSection?>(null)
    }

    // null = mostra a lista de arquivos; caso contrário mostra o resumo da coleta selecionada.
    var sessionForSummary by remember {
        mutableStateOf<RecordingSession?>(null)
    }

    val context = LocalContext.current.applicationContext

    BackHandler(
        enabled = showLevelOptionsScreen ||
            showLevelScreen ||
            selectedSensorDetail != null ||
            sessionForSummary != null ||
            selectedItem != BottomBarItem.SENSORES,
    ) {
        when {
            showLevelOptionsScreen -> showLevelOptionsScreen = false
            showLevelScreen -> showLevelScreen = false
            selectedSensorDetail != null -> selectedSensorDetail = null
            sessionForSummary != null -> sessionForSummary = null
            selectedItem != BottomBarItem.SENSORES -> {
                selectedItem = BottomBarItem.SENSORES
                requestedSettingsSection = null
            }
        }
    }

    Scaffold(
        bottomBar = {
            BottomBar(
                selectedItem = selectedItem,
                onItemSelected = { item ->
                    selectedItem = item
                    showLevelScreen = false
                    showLevelOptionsScreen = false
                    selectedSensorDetail = null
                    requestedSettingsSection = null
                    sessionForSummary = null
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier.padding(paddingValues)
        ) {
            when (selectedItem) {
                BottomBarItem.CONFIGURACOES -> {
                    when {
                        showLevelOptionsScreen -> {
                            LevelOptionsScreen(
                                onBackClick = {
                                    showLevelOptionsScreen = false
                                }
                            )
                        }

                        showLevelScreen -> {
                            LevelScreen(
                                onBackClick = {
                                    showLevelScreen = false
                                },
                                onOptionsClick = {
                                    showLevelOptionsScreen = true
                                }
                            )
                        }

                        else -> {
                            val configuracoesViewModel: ConfiguracoesViewModel = viewModel(
                                factory = viewModelFactory {
                                    initializer {
                                        ConfiguracoesViewModel(
                                            settingsRepository = container.settingsRepository,
                                            context = context
                                        )
                                    }
                                }
                            )

                            ConfiguracoesScreen(
                                viewModel = configuracoesViewModel,
                                initialSection = requestedSettingsSection,
                                onInitialSectionHandled = { requestedSettingsSection = null },
                                onLevelClick = {
                                    showLevelScreen = true
                                    showLevelOptionsScreen = false
                                }
                            )
                        }
                    }
                }

                BottomBarItem.SENSORES -> {
                    val kindBeingViewed =
                        selectedSensorDetail

                    if (kindBeingViewed == null) {
                        val dashboardViewModel:
                                DashboardViewModel = viewModel(
                            factory = viewModelFactory {
                                initializer {
                                    DashboardViewModel(
                                        recordingRepository =
                                            container.recordingRepository,
                                        settingsRepository =
                                            container.settingsRepository,
                                        locationRepository =
                                            container.locationRepository,
                                        cameraRepository =
                                            container.cameraRepository,
                                        audioRepository =
                                            container.audioRepository
                                    )
                                }
                            }
                        )

                        DashboardScreen(
                            viewModel = dashboardViewModel,
                            onOpenSensorDetail = { kind ->
                                selectedSensorDetail = kind
                            }
                        )
                    } else {
                        val sensorDetailViewModel:
                                SensorDetailViewModel = viewModel(
                            key = kindBeingViewed.name,
                            factory = viewModelFactory {
                                initializer {
                                    SensorDetailViewModel(
                                        kind = kindBeingViewed,
                                        motionSensorRepository =
                                            container.motionSensorRepository,
                                        recordingRepository =
                                            container.recordingRepository,
                                        settingsRepository =
                                            container.settingsRepository,
                                    )
                                }
                            }
                        )

                        SensorDetailScreen(
                            viewModel = sensorDetailViewModel,
                            onBack = {
                                selectedSensorDetail = null
                            },
                            onOpenSettings = { section ->
                                requestedSettingsSection = section
                                selectedSensorDetail = null
                                selectedItem = BottomBarItem.CONFIGURACOES
                            }
                        )
                    }
                }

                BottomBarItem.ARQUIVOS -> {
                    val sessionSendoVisualizada = sessionForSummary
                    if (sessionSendoVisualizada == null) {
                        val filesViewModel: FilesViewModel = viewModel(
                            factory = viewModelFactory {
                                initializer {
                                    FilesViewModel(sessionFileRepository = container.sessionFileRepository, context = context)
                                }
                            },
                        )
                        FilesScreen(
                            viewModel = filesViewModel,
                            onOpenSummary = { session ->
                                sessionForSummary = session
                            }
                        )
                    } else {
                        val summaryViewModel: SummaryViewModel = viewModel(
                            key = sessionSendoVisualizada.databaseId.toString(),
                            factory = viewModelFactory {
                                initializer {
                                    SummaryViewModel(
                                        context = context,
                                        databaseId = sessionSendoVisualizada.databaseId,
                                        sessionFileRepository = container.sessionFileRepository
                                    )
                                }
                            }
                        )
                        SummaryScreen(
                            viewModel = summaryViewModel,
                            onVoltarClick = {
                                sessionForSummary = null
                            }
                        )
                    }
                }
            }
        }
    }
}
