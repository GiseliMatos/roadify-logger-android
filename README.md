
# Roadify Logger (Android)

Aplicativo Android desenvolvido em Kotlin com Jetpack Compose para coleta, monitoramento e exportação de dados multimodais de telemetria veicular e condições de vias — combinando sensores de movimento, geolocalização GPS, gravação de vídeo e captura de áudio em segundo plano.

---

## 📋 Visão Geral

O **Roadify Logger** (`br.edu.utfpr.roadifylogger`) foi projetado para registrar trajetos e variáveis físicas do veículo/dispositivo em tempo real, permitindo o mapeamento e análise da qualidade das vias ou comportamento dinâmico durante a condução.

### Principais Funcionalidades

* **Coleta Multimodal Sincronizada:** Registro simultâneo de sensores inerciais (acelerômetro, giroscópio, magnetômetro), GPS, áudio e vídeo.
* **Serviço em Segundo Plano (`RecordingService`):** Continuidade da gravação e coleta de dados mesmo com a tela bloqueada ou o aplicativo minimizado.
* **Nível de Bolha e Calibração (`BubbleLevel`):** Ferramenta visual para nivelamento e calibração de orientação do dispositivo no veículo antes do início da coleta.
* **Dashboard e Modo Direção (`DriveDashboardScreen`):** Visualização em tempo real de velocidade (com filtro GPS), trajeto no mapa (OpenStreetMap) e gráficos de sensores.
* **Comandos de Voz (`VoiceCommandRecognizer`):** Controle mãos-livres para iniciar, pausar ou marcar eventos durante a condução.
* **Gestão e Exportação de Sessões (`SessionFileRepository`):** Armazenamento local estruturado, resumo pós-coleta (`SummaryScreen`), renomeação e gerenciamento de arquivos gravados.
* **Internacionalização (i18n):** Suporte nativo para Português, Inglês (`values-en`) e Espanhol (`values-es`).

---

## 🏗️ Arquitetura e Estrutura do Projeto

O projeto segue o padrão arquitetural **MVVM (Model-View-ViewModel)** com injeção de dependências manual centralizada (`AppContainer`) e persistência local via **Room Database**.

```text
app/src/main/java/br/edu/utfpr/roadifylogger/
├── data/
│   ├── dao/            # Interfaces de acesso ao banco (DataAccessColeta, DataAccessConfiguracoes)
│   ├── database/       # Configuração e instância do banco Room (DatabaseInstance)
│   ├── local/          # Fontes de dados locais (ConfiguracoesLocalDataSource)
│   ├── model/          # Entidades e modelos de domínio (Coleta, RoutePoint, LevelState, etc.)
│   ├── repository/     # Repositórios de hardware e dados (Camera, Audio, Location, MotionSensor, Recording)
│   ├── sensor/         # Leitura e tratamento de orientação (OrientationSensor)
│   └── service/        # Foreground Service para gravação contínua (RecordingService)
├── ui/
│   ├── components/     # Componentes reutilizáveis (OsmMapView, BubbleLevel, SensorCharts, VoiceCommandRecognizer)
│   ├── screens/        # Telas em Jetpack Compose (Dashboard, DriveDashboard, Level, Files, Summary, Configuracoes)
│   ├── theme/          # Definições de cores, tipografia (Inter) e tema Material 3
│   └── viewmodel/      # ViewModels, States e Events para gerenciamento de estado da UI
├── MainActivity.kt
└── RoadifyLoggerApplication.kt
```

---

## 🛠️ Tecnologias Utilizadas

* **Linguagem:** Kotlin
* **Interface:** Jetpack Compose & Material Design 3
* **Persistência:** Room Database & SharedPreferences / DataStore
* **Câmera e Mídia:** CameraX (`CameraRepository`) & MediaRecorder (`AudioRepository`)
* **Localização e Mapas:** Android Location Services & OpenStreetMap (`OsmMapView`)
* **Sensores:** Android Sensor Framework (`SensorManager`)
* **Build System:** Gradle (Kotlin DSL com `libs.versions.toml`)

---

## 🚀 Como Executar o Projeto

### Pré-requisitos

* **Android Studio** (versão Ladybug ou superior recomendada)
* **JDK 17** ou superior
* Dispositivo físico Android (recomendado para testes reais de GPS, câmera e sensores inerciais)

### Passos para Instalação

1. Clone ou extraia o repositório:
```bash
git clone <url-do-repositorio>
cd roadify-logger-android-main

```


2. Abra o projeto no **Android Studio** e aguarde a sincronização do Gradle.
3. Conecte um dispositivo Android com a **Depuração USB** ativada.
4. Execute a aplicação através do botão **Run** (`Shift + F10`) ou via terminal:
```bash
./gradlew installDebug

```



### Permissões Necessárias

Ao iniciar pela primeira vez, o aplicativo solicitará permissões essenciais para o funcionamento da coleta:

* **Localização Precisa (`ACCESS_FINE_LOCATION`):** Rastreamento de rota e cálculo de velocidade.
* **Câmera (`CAMERA`):** Captura de vídeo da via durante o trajeto.
* **Microfone (`RECORD_AUDIO`):** Gravação de áudio ambiente e reconhecimento de comandos de voz.
* **Notificações / Segundo Plano (`FOREGROUND_SERVICE`):** Manutenção da coleta ativa em background.

---

## 🧪 Testes

O projeto conta com estrutura de testes unitários e instrumentados:

* **Testes Unitários** (`app/src/test/`): Incluem validação de filtros de telemetria, como `GpsSpeedFilterTest.kt`.
```bash
./gradlew test

```


* **Testes Instrumentados** (`app/src/androidTest/`):
```bash
./gradlew connectedAndroidTest

```



---

## 📄 Licença e Créditos

Desenvolvido no âmbito acadêmico da **Universidade Tecnológica Federal do Paraná (UTFPR)** (`br.edu.utfpr.roadifylogger`).

