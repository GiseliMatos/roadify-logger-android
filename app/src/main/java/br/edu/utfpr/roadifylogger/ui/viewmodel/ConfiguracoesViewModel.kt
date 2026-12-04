
package br.edu.utfpr.roadifylogger.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.edu.utfpr.roadifylogger.R
import br.edu.utfpr.roadifylogger.data.model.ConfiguracaoEntity
import br.edu.utfpr.roadifylogger.data.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ConfiguracoesViewModel(
    private val settingsRepository: SettingsRepository,
    private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConfiguracoesState())
    val uiState: StateFlow<ConfiguracoesState> = _uiState.asStateFlow()

    init {
        observarConfiguracoes()
    }

    private fun observarConfiguracoes() {
        viewModelScope.launch {
            settingsRepository.configuration.collect { config ->
                _uiState.update { state ->
                    state.copy(
                        id = config.id,
                        marcaSmartphone = config.marcaSmartphone,
                        modeloSmartphone = config.modeloSmartphone,
                        posicaoTelefone = config.posicaoTelefone,
                        marcaVeiculo = config.marcaVeiculo,
                        modeloVeiculo = config.modeloVeiculo,
                        quilometragemVeiculo =
                            if (config.quilometragemVeiculo == 0f) {
                                ""
                            } else {
                                config.quilometragemVeiculo.toString()
                            },
                        taxaGpsMs = config.taxaGpsMs,
                        taxaSensoresHz = config.taxaSensoresHz,
                        intervaloFotoSegundos = config.intervaloFotoSegundos.toString(),
                        dataCriacao = config.dataCriacao,
                        acelerometro = config.acelerometro,
                        giroscopio = config.giroscopio,
                        gps = config.gps,
                        camera = config.camera,
                        foto = config.foto,
                        fotoAutomaticaAtiva = config.fotoAutomaticaAtiva,
                        microfone = config.microfone,
                        temperaturaBateria = config.temperaturaBateria,
                        nivelBateria = config.nivelBateria,
                        barometro = config.barometro,
                        magnetometro = config.magnetometro,
                        protecaoMidiaAtiva = config.protecaoMidiaAtiva,
                        limiteTemperaturaMidiaC = config.limiteTemperaturaMidiaC.toString(),
                        limiteBateriaMidiaPercentual = config.limiteBateriaMidiaPercentual.toString(),
                    )
                }
            }
        }
    }

    fun onEvent(event: ConfiguracoesEvent) {
        when (event) {
            is ConfiguracoesEvent.MarcaSmartphoneChanged ->
                _uiState.update {
                    it.copy(marcaSmartphone = event.marca)
                }

            is ConfiguracoesEvent.ModeloSmartphoneChanged ->
                _uiState.update {
                    it.copy(modeloSmartphone = event.modelo)
                }

            is ConfiguracoesEvent.PosicaoTelefoneChanged ->
                _uiState.update {
                    it.copy(posicaoTelefone = event.posicao)
                }

            is ConfiguracoesEvent.MarcaVeiculoChanged ->
                _uiState.update {
                    it.copy(marcaVeiculo = event.marca)
                }

            is ConfiguracoesEvent.ModeloVeiculoChanged ->
                _uiState.update {
                    it.copy(modeloVeiculo = event.modelo)
                }

            is ConfiguracoesEvent.QuilometragemVeiculoChanged ->
                _uiState.update {
                    it.copy(
                        quilometragemVeiculo = event.quilometragem
                    )
                }

            is ConfiguracoesEvent.TaxaGpsChanged ->
                _uiState.update {
                    it.copy(taxaGpsMs = event.taxaGpsMs)
                }

            is ConfiguracoesEvent.TaxaSensoresChanged ->
                _uiState.update {
                    it.copy(taxaSensoresHz = event.taxaSensoresHz)
                }

            is ConfiguracoesEvent.DataCriacao ->
                _uiState.update {
                    it.copy(dataCriacao = event.dataCriacao)
                }

            is ConfiguracoesEvent.Acelerometro ->
                _uiState.update {
                    it.copy(acelerometro = event.acelerometro)
                }

            is ConfiguracoesEvent.Giroscopio ->
                _uiState.update {
                    it.copy(giroscopio = event.giroscopio)
                }

            is ConfiguracoesEvent.Gps ->
                _uiState.update {
                    it.copy(gps = event.gps)
                }

            is ConfiguracoesEvent.Camera ->
                _uiState.update {
                    it.copy(camera = event.camera)
                }

            is ConfiguracoesEvent.FotoAutomatica ->
                _uiState.update { it.copy(fotoAutomaticaAtiva = event.ativa) }

            is ConfiguracoesEvent.Foto ->
                _uiState.update { it.copy(foto = event.foto) }

            is ConfiguracoesEvent.IntervaloFotoChanged ->
                _uiState.update { it.copy(intervaloFotoSegundos = event.intervaloSegundos) }

            is ConfiguracoesEvent.Microfone ->
                _uiState.update {
                    it.copy(microfone = event.microfone)
                }

            is ConfiguracoesEvent.TemperaturaBateria ->
                _uiState.update {
                    it.copy(
                        temperaturaBateria = event.temperaturaBateria
                    )
                }

            is ConfiguracoesEvent.NivelBateria ->
                _uiState.update {
                    it.copy(nivelBateria = event.nivelBateria)
                }

            is ConfiguracoesEvent.Barometro ->
                _uiState.update {
                    it.copy(barometro = event.barometro)
                }

            is ConfiguracoesEvent.Magnetometro ->
                _uiState.update {
                    it.copy(magnetometro = event.magnetometro)
                }

            is ConfiguracoesEvent.ProtecaoMidiaAtiva ->
                _uiState.update { it.copy(protecaoMidiaAtiva = event.ativa) }

            is ConfiguracoesEvent.LimiteTemperaturaMidiaChanged ->
                _uiState.update { it.copy(limiteTemperaturaMidiaC = event.temperatura) }

            is ConfiguracoesEvent.LimiteBateriaMidiaChanged ->
                _uiState.update { it.copy(limiteBateriaMidiaPercentual = event.bateria) }

            is ConfiguracoesEvent.MensagemExibida ->
                _uiState.update {
                    it.copy(mensagemFeedback = null)
                }

            is ConfiguracoesEvent.Salvar -> {
                val state = _uiState.value

                _uiState.update {
                    it.copy(isLoading = true)
                }

                val config = ConfiguracaoEntity(
                    id = if (state.id == 0L) 1L else state.id,
                    marcaSmartphone = state.marcaSmartphone,
                    modeloSmartphone = state.modeloSmartphone,
                    posicaoTelefone = state.posicaoTelefone,
                    marcaVeiculo = state.marcaVeiculo,
                    modeloVeiculo = state.modeloVeiculo,
                    quilometragemVeiculo =
                        state.quilometragemVeiculo
                            .replace(",", ".")
                            .toFloatOrNull() ?: 0f,
                    taxaGpsMs = state.taxaGpsMs,
                    taxaSensoresHz = state.taxaSensoresHz,
                    dataCriacao = state.dataCriacao,
                    acelerometro = state.acelerometro,
                    giroscopio = state.giroscopio,
                    gps = state.gps,
                    camera = state.camera,
                    foto = state.foto,
                    intervaloFotoSegundos = state.intervaloFotoSegundos.toIntOrNull() ?: 30,
                    fotoAutomaticaAtiva = state.fotoAutomaticaAtiva,
                    microfone = state.microfone,
                    temperaturaBateria = state.temperaturaBateria,
                    nivelBateria = state.nivelBateria,
                    barometro = state.barometro,
                    magnetometro = state.magnetometro,
                    protecaoMidiaAtiva = state.protecaoMidiaAtiva,
                    limiteTemperaturaMidiaC = state.limiteTemperaturaMidiaC
                        .replace(",", ".").toFloatOrNull() ?: 45f,
                    limiteBateriaMidiaPercentual = state.limiteBateriaMidiaPercentual
                        .toIntOrNull() ?: 15,
                )

                viewModelScope.launch {
                    try {
                        settingsRepository.saveForRecording(config)

                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                mensagemFeedback = context.getString(
                                    R.string.settings_saved
                                )
                            )
                        }
                    } catch (e: Exception) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                mensagemFeedback = context.getString(
                                    R.string.settings_saved_error,
                                    e.localizedMessage ?: ""
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
