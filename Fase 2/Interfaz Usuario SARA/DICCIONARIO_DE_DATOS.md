# Diccionario de Datos, Arquitectura de Carpetas y Módulos — S.A.R.A. (Android)

---

## 1. Diagrama de Carpetas y Descripción de Archivos

```text
S.A.R.A/Fase 2/Interfaz Usuario SARA/
├── .env.example                                  # Plantilla de variables de entorno (API Keys)
├── PROGRESO.md                                   # Registro general de avance del proyecto
├── README.md                                     # Documentación principal de la fase 2
├── Sprint 1.md                                   # Planificación del Sprint 1
├── DICCIONARIO_DE_DATOS.md                       # Este diccionario de datos y módulos
├── errores/                                      # Capturas y logs históricos de depuración
├── iteraciones/                                  # Documentación por iteración (iteracion 1..13, MER, manuales)
│   ├── iteracion 1.md .. iteracion 13.md
│   ├── juegos_de_estimulaci_n_cognitiva_sara.md  # Especificación clínica de los 5 minijuegos
│   ├── modulo de musica.md                       # Guía técnica del módulo de música
│   └── mer.png                                   # Diagrama Modelo Entidad-Relación
└── android/                                      # Proyecto nativo Android (Kotlin + Jetpack Compose)
    ├── build.gradle.kts                          # Configuración raíz de Gradle
    ├── settings.gradle.kts                       # Módulos del proyecto Gradle
    ├── .env                                      # Claves locales (GEMINI_API_KEY, GOOGLE_CLOUD_API_KEY)
    └── app/
        └── src/main/java/com/sara/robot/
            ├── MainActivity.kt                   # Punto de entrada, roles (4 perfiles) y navegación de pantallas
            ├── core/                             # Núcleo transversal de utilidades y logging
            │   ├── AppLogger.kt                  # Bus de logs categorizados por módulo (SaraModule)
            │   ├── SaraPrompt.kt                 # System Prompt y reglas de personalidad/herramientas de Gemini
            │   └── TextUtils.kt                  # Limpieza de Markdown para salida TTS
            ├── cognitive/                        # Banco de contenido clínico cognitivo
            │   └── CognitiveContentBank.kt       # Enum CognitiveGameType + preguntas offline de los 5 juegos
            ├── data/                             # Capa de datos (Repositorios y Room SQLite v5)
            │   ├── BiometriaRepository.kt        # Registro 1:1 con MobileFaceNet + perfiles en RAM
            │   ├── ChatRepository.kt             # Persistencia de chat privado Paciente <-> Familiar
            │   ├── CognitiveAnalyticsRepository.kt # Registro de sesiones, línea base vs móvil y alerta >=15%
            │   ├── GeminiRepository.kt           # Cliente REST/SSE Google GenAI (claves AQ./AIza + Function Calling)
            │   ├── RecordatorioRepository.kt     # Persistencia de recordatorios + sincronización diaria en RAM
            │   ├── SecurePreferences.kt          # Almacenamiento seguro de API Keys en SharedPreferences
            │   └── local/
            │       ├── database/
            │       │   └── SaraAppDatabase.kt    # Base de datos Room v5 (`sara_local_db`) con 7 tablas
            │       ├── dao/                      # Interfaces SQL (Data Access Objects)
            │       │   ├── BiometriaDao.kt
            │       │   ├── ChatDao.kt
            │       │   ├── ContactoEmergenciaDao.kt
            │       │   ├── HistorialEstimulacionDao.kt
            │       │   ├── JuegoDao.kt
            │       │   ├── PacienteDao.kt
            │       │   └── RecordatorioDao.kt
            │       └── entity/                   # Entidades / Tablas físicas SQLite
            │           ├── BiometriaEntity.kt
            │           ├── ChatEntity.kt
            │           ├── ContactoEmergenciaEntity.kt
            │           ├── HistorialEstimulacionEntity.kt
            │           ├── JuegoEntity.kt
            │           ├── PacienteEntity.kt
            │           └── RecordatorioEntity.kt
            ├── music/                            # Subsistema multimedia (YouTube + ExoPlayer)
            │   ├── AudioStreamResolver.kt        # Resolución de flujo de audio
            │   ├── MusicTrack.kt                 # Modelo de pista musical
            │   ├── ReproductorManager.kt         # Control de ExoPlayer (play, pause, stop, ducking)
            │   ├── YouTubeApiService.kt          # Interfaz Retrofit para YouTube Data API v3
            │   ├── YouTubeMusicRepository.kt     # Búsqueda de canciones en YouTube
            │   └── YouTubeSearchResponse.kt      # DTOs de respuesta JSON de YouTube
            ├── navigation/                       # Arquitectura Cognitiva y Robótica (Percepción -> Razón -> Actuador)
            │   ├── perception/
            │   │   ├── CameraManager.kt          # Gestión de cámara para navegación
            │   │   ├── SpatialProjector.kt       # Proyección espacial (ángulo y distancia Z)
            │   │   └── YoloDetector.kt           # Detección de obstáculos/objetos
            │   ├── reasoning/
            │   │   ├── JevDecisionEngine.kt      # Orquestador central (intenciones 0-tokens + cinemática)
            │   │   ├── JevNeuralIntentClassifier.kt # Red neuronal TF-IDF + Softmax On-Device (6 clases)
            │   │   ├── NavigationState.kt        # Estados de navegación autónoma
            │   │   └── SafetySupervisor.kt       # Reglas duras de parada de emergencia
            │   └── actuator/
            │       ├── MotorCommandFormatter.kt  # Formateo de comandos seriales (1..6)
            │       └── SerialDispatcher.kt       # Comunicación USB-OTG con Arduino + telemetría
            ├── reminders/                        # Subsistema de alarmas en RAM y Android AlarmManager
            │   ├── AlarmScheduler.kt             # Programación exacta en AlarmManager (Doze-safe)
            │   ├── ReminderBroadcastReceiver.kt  # Receptor de alarmas del sistema operativo
            │   └── ReminderMemoryBuffer.kt       # Buffer temporal en RAM (`ConcurrentHashMap` + `StateFlow`)
            ├── ui/                               # Pantallas Jetpack Compose y ViewModel
            │   ├── SaraViewModel.kt              # Cerebro de UI, voz, Jev, Gemini, chat, biometría y música
            │   ├── RoleSelectionScreen.kt        # Selector de 4 perfiles (Usuario, Admin, Familiar, Dev)
            │   ├── SaraScreen.kt                 # Rostro animado, conversación por voz y visión en 2do plano
            │   ├── AdminDashboardScreen.kt       # Panel médico/administrador (Pacientes, Familiares, Estimulación, etc.)
            │   ├── FamilyChatScreen.kt           # Chat privado de texto plano para el familiar
            │   ├── CognitiveGameScreen.kt        # Interfaz voz + táctil de los 5 minijuegos cognitivos
            │   ├── MusicScreen.kt                # Reproductor musical y búsqueda
            │   ├── ReminderScreen.kt             # Gestión de recordatorios y vista del buffer en RAM
            │   ├── UnifiedVisionScreen.kt        # Visión multirrostro + cuadro azul + navegación a personas
            │   ├── FaceDetectionScreen.kt        # Vista clásica de detección facial
            │   ├── NavigationScreen.kt           # Vista de navegación autónoma
            │   ├── JevNeuralStudioScreen.kt      # Laboratorio interactivo para probar/entrenar a Jev
            │   ├── LogPanelDialog.kt             # Consola de logs en tiempo real
            │   ├── DictadoScreen.kt / MainScreen.kt / SaraGeminiScreen.kt # Pantallas de Fase 1/pruebas
            │   └── face/
            │       ├── FaceAnimator.kt           # Animaciones faciales de Sara
            │       ├── FaceBoundingBoxOverlay.kt # Cuadro azul HUD sobre rostros
            │       └── FaceComponent.kt          # Dibujo vectorial del rostro de Sara
            ├── vision/                           # Motores de visión computacional
            │   ├── FaceAnalyzer.kt               # Analizador ML Kit básico
            │   ├── MobileFaceNetHelper.kt        # Extractor TFLite de embeddings faciales (192 floats)
            │   └── UnifiedVisionAnalyzer.kt      # ML Kit + MobileFaceNet + emparejamiento 1:1 en RAM
            └── voice/                            # Subsistema de voz nativo Android
                ├── TextToSpeechManager.kt        # Síntesis de voz (TTS) con cola de oraciones
                └── VoiceInputManager.kt          # Reconocimiento de voz (STT) + detector Barge-In
```

---

## 2. Diccionario de Datos (Base de Datos SQLite Room v5 — `sara_local_db`)

| Tabla | Campo | Tipo | Clave / Restricción | Descripción |
| :--- | :--- | :--- | :--- | :--- |
| **`Paciente`** | `Id_paciente` | `Long` | `PK` (manual) | RUT o identificador numérico único del paciente |
| | `Nombre`, `ape_p`, `ape_m` | `String` | `NOT NULL` | Nombre y apellidos |
| | `Fech_nac`, `edad`, `genero` | `String` / `Int` | `NOT NULL` | Datos demográficos básicos |
| | `estado` | `Boolean` | Default `true` | Borrado lógico (`true` activo, `false` inactivo) |
| **`biometria_paciente`** | `id_biometria` | `Long` | `PK` autoincremental | Identificador del registro biométrico |
| | `id_paciente` | `Long` | `FK -> Paciente.Id_paciente` (`UNIQUE`, `CASCADE`) | Relación estricta 1:1 con el paciente |
| | `vector_biometrico` | `String` | `NOT NULL` | Vector de 192 floats MobileFaceNet en CSV |
| | `consentimiento_otorgado` | `Boolean` | Default `true` | Registro auditable de autorización |
| | `fecha_registro` | `Long` | Epoch ms | Marca temporal de captura |
| **`Contacto_emergencia`** | `id_contacto` | `Long` | `PK` autoincremental | ID del familiar / contacto |
| | `nombre`, `apellido`, `numero_tel` | `String` / `Long` | `NOT NULL` | Datos de contacto del familiar |
| | `Paciente_Id_paciente` | `Long` | `FK -> Paciente.Id_paciente` (`CASCADE`) | Paciente asociado |
| | `estado` | `Boolean` | Default `true` | Borrado lógico |
| **`chat`** | `id_chat` | `Long` | `PK` autoincremental | ID único del mensaje |
| | `emisor` | `String` | `"PACIENTE"` o `"FAMILIAR"` | Quién envió el mensaje |
| | `mensaje` | `String` | `TEXT` | Contenido del mensaje |
| | `fecha_hora` | `Long` | Epoch ms | Fecha/hora de envío |
| | `leido` | `Boolean` | Default `false` | Indica si Sara ya lo leyó al paciente |
| | `Paciente_Id_paciente` / `Contacto_emergencia_id_contacto` | `Long` | `FK` (`CASCADE`) | Participantes de la conversación |
| **`recordatorios`** | `id_recordatorio` | `Long` | `PK` autoincremental | ID único del recordatorio |
| | `descripcion` | `String` | `NOT NULL` | Motivo de la alerta clínica |
| | `fecha_recor` | `String` | `yyyy-MM-dd HH:mm:ss` | Fecha y hora programada |
| | `Paciente_Id_paciente` | `Long` | `FK -> Paciente.Id_paciente` (`CASCADE`) | Paciente dueño del recordatorio |
| **`juegos`** | `id_juego` | `Long` | `PK` (`1..5`) | ID fijo del minijuego cognitivo |
| | `nombre` | `String` | `NOT NULL` | Nombre del juego |
| | `domain_tag` | `String` | `SEMANTIC`, `DEDUCTIVE`, `PROCESSING`, `VERBAL`, `TEMPORAL` | Dominio cognitivo evaluado |
| | `descripcion` | `String` | `NOT NULL` | Reglas y objetivo clínico |
| **`historial_estimulacion`** | `id_historial` | `Long` | `PK` autoincremental | ID de la sesión jugada |
| | `fecha_rea` | `String` | `yyyy-MM-dd` | Fecha de realización |
| | `puntuacion` | `Int` | `0..100` | Puntaje entero |
| | `observaciones` | `String` | `TEXT` | Resumen legible de la sesión |
| | `Paciente_Id_paciente` / `juegos_id_juego2` | `Long` | `FK` (`CASCADE`) | Paciente y juego evaluado |
| | `domain_tag` | `String` | Dominio | Etiqueta del dominio cognitivo |
| | `normalized_score` | `Float` | `0.0..100.0` | Puntaje normalizado para analítica |
| | `avg_latency_ms` | `Long` | Milisegundos | Latencia media de respuesta |
| | `hints_used` | `Int` | Entero | Pistas solicitadas |
| | `timestamp` | `Long` | Epoch ms | Orden cronológico exacto |

---

## 3. Explicación Detallada por Módulo

### Módulo 1: Navegación Principal y Perfiles (`MainActivity` y `RoleSelectionScreen`)
- **Dirección del archivo donde está escrito:**
  - `android/app/src/main/java/com/sara/robot/MainActivity.kt`
  - `android/app/src/main/java/com/sara/robot/ui/RoleSelectionScreen.kt`
- **Código que lo compone:**
  ```kotlin
  enum class UserRole { PACIENTE, ADMINISTRADOR, FAMILIAR, DESARROLLADOR }
  enum class AppScreen { ROBOT_FACE, UNIFIED_VISION, VISION, NAVIGATION, REMINDERS, MUSIC, JEV_NEURAL_STUDIO, COGNITIVE_GAMES }
  ```
  Controlado en `MainActivity.kt` con `when (currentRole)` y `LaunchedEffect(currentRole, developerScreen, showPatientCognitiveGames)`.
- **Cómo funciona el código:**
  Separa la aplicación en 4 perfiles: **Usuario/Paciente** (solo rostro de Sara e interacción por voz, más juegos cognitivos cuando Jev los abre), **Administrador** (panel clínico completo), **Familiar** (chat de texto plano sin IA) y **Desarrollador** (acceso total a módulos y laboratorio Jev). Además vigila qué pantalla está activa para apagar el micrófono (`viewModel.stopListening()`) si el usuario sale de la vista de conversación.

---

### Módulo 2: Orquestador Neuronal Jev (`JevDecisionEngine` y `JevNeuralIntentClassifier`)
- **Dirección del archivo donde está escrito:**
  - `android/app/src/main/java/com/sara/robot/navigation/reasoning/JevNeuralIntentClassifier.kt`
  - `android/app/src/main/java/com/sara/robot/navigation/reasoning/JevDecisionEngine.kt`
- **Código que lo compone:**
  Red neuronal lineal multicapa ligera entrenada en dispositivo con **TF-IDF + lematización en español (stemming) + bigramas + Softmax** sobre 6 clases (`RECORDATORIO`, `MUSICA`, `CHAT_FAMILIAR`, `MOVIMIENTO_ROSTRO`, `ESTIMULACION_COGNITIVA`, `CONVERSACION_LIBRE`).
- **Cómo funciona el código:**
  Cada vez que el usuario habla, `JevDecisionEngine.orchestrateSystemIntent(userText)` clasifica la intención localmente en microsegundos y con **0 tokens** de API. Si la clase ganadora corresponde a un módulo local y supera el umbral de confianza, `SaraViewModel` ejecuta ese módulo directamente; solo si es `CONVERSACION_LIBRE` o hay baja certeza, deriva la frase a Gemini Cloud.

---

### Módulo 3: Conversación IA y Síntesis/Escucha de Voz (`SaraViewModel`, `GeminiRepository`, `TextToSpeechManager`, `VoiceInputManager`)
- **Dirección del archivo donde está escrito:**
  - `android/app/src/main/java/com/sara/robot/ui/SaraViewModel.kt`
  - `android/app/src/main/java/com/sara/robot/data/GeminiRepository.kt`
  - `android/app/src/main/java/com/sara/robot/voice/TextToSpeechManager.kt`
  - `android/app/src/main/java/com/sara/robot/voice/VoiceInputManager.kt`
- **Código que lo compone:**
  - `GeminiRepository`: Peticiones `OkHttp` con cabecera `x-goog-api-key` (compatible con claves `AQ.` y `AIza`) a `gemini-2.5-flash:streamGenerateContent?alt=sse` y declaración de herramientas (`controlar_multimedia`, `enviar_mensaje_familiar`, `crear_recordatorio`).
  - `TextToSpeechManager`: Cola `QUEUE_ADD` por oración y `UtteranceProgressListener` (`onDone`, `onStop`, `onError`).
  - `VoiceInputManager`: `SpeechRecognizer` en `MainThread` con detección de interrupción (*Barge-In*).
- **Cómo funciona el código:**
  El usuario presiona el botón `"Toca para hablar"` en `SaraScreen`, `VoiceInputManager` transcribe la voz a texto y la pasa a `processUserMessage()`. Si Jev deriva a Gemini, `streamMessage()` recibe la respuesta por streaming SSE, la divide por signos de puntuación y la envía oración por oración a `TextToSpeechManager`. Al terminar la última oración, `onAllSpeakingComplete` devuelve el botón a reposo (`IDLE` — `"Toca para hablar"`) sin reactivar el micrófono solo (salvo durante el consentimiento biométrico por voz).

---

### Módulo 4: Reconocimiento Facial Biométrico y Consentimiento por Voz (`UnifiedVisionAnalyzer`, `MobileFaceNetHelper`, `BiometriaRepository`, `SaraScreen`, `UnifiedVisionScreen`)
- **Dirección del archivo donde está escrito:**
  - `android/app/src/main/java/com/sara/robot/vision/UnifiedVisionAnalyzer.kt`
  - `android/app/src/main/java/com/sara/robot/vision/MobileFaceNetHelper.kt`
  - `android/app/src/main/java/com/sara/robot/data/BiometriaRepository.kt`
  - `android/app/src/main/java/com/sara/robot/ui/SaraScreen.kt`
  - `android/app/src/main/java/com/sara/robot/ui/UnifiedVisionScreen.kt`
- **Código que lo compone:**
  `UnifiedVisionAnalyzer` combina ML Kit Face Detection (`trackingId`) con el modelo TensorFlow Lite `MobileFaceNet` (embeddings de 192 dimensiones normalizados L2) y emparejamiento 1 a 1 contra los perfiles cargados en RAM desde `BiometriaRepository`.
- **Cómo funciona el código:**
  En `SaraScreen` (modo conversación) la cámara frontal corre en segundo plano **sin dibujar el cuadro azul** (el cuadro azul solo aparece en la vista de desarrollo `UnifiedVisionScreen` / `FaceDetectionScreen`). Cuando detecta un rostro desconocido (`unregisteredFaces`) estable por `1.2s`, `SaraScreen` dispara `viewModel.solicitarConsentimientoBiometrico()`: Sara pregunta por voz si autoriza escanear su rostro, abre el micrófono esperando `"sí"` o `"no"`, y si acepta pide su nombre por voz y guarda su vector de 192 floats en `biometria_paciente` sin borrar a los usuarios ya registrados.

---

### Módulo 5: Chat Familiar Privado (`ChatEntity`, `ChatDao`, `ChatRepository`, `FamilyChatScreen`)
- **Dirección del archivo donde está escrito:**
  - `android/app/src/main/java/com/sara/robot/data/local/entity/ChatEntity.kt`
  - `android/app/src/main/java/com/sara/robot/data/local/dao/ChatDao.kt`
  - `android/app/src/main/java/com/sara/robot/data/ChatRepository.kt`
  - `android/app/src/main/java/com/sara/robot/ui/FamilyChatScreen.kt`
- **Código que lo compone:**
  `ChatRepository.enviarMensajeDesdePaciente()` (invocado desde `SaraViewModel.ejecutarComandoChat()` usando extracción JSON `{destinatario, mensaje}` con Gemini + fallback local) y `enviarMensajeDesdeFamiliar()` (invocado desde `FamilyChatScreen`), más `iniciarObservadorMensajesEntrantes()`.
- **Cómo funciona el código:**
  Cuando el paciente dicta *"Dile a Claudia que ya almorcé"*, Gemini/Jev extrae destinatario y texto, busca al contacto en SQLite y guarda la fila en la tabla `chat` con `emisor = "PACIENTE"`. Cuando el familiar responde desde `FamilyChatScreen` (interfaz 100% texto, sin IA), guarda la fila con `emisor = "FAMILIAR"` y `leido = false`; cuando el paciente está activo, Sara detecta el `Flow` de mensajes no leídos, los lee en voz alta por TTS y los marca como `leido = true`.

---

### Módulo 6: Recordatorios Clínicos y Buffer en RAM (`RecordatorioRepository`, `ReminderMemoryBuffer`, `AlarmScheduler`, `ReminderBroadcastReceiver`, `ReminderScreen`)
- **Dirección del archivo donde está escrito:**
  - `android/app/src/main/java/com/sara/robot/data/RecordatorioRepository.kt`
  - `android/app/src/main/java/com/sara/robot/reminders/ReminderMemoryBuffer.kt`
  - `android/app/src/main/java/com/sara/robot/reminders/AlarmScheduler.kt`
  - `android/app/src/main/java/com/sara/robot/reminders/ReminderBroadcastReceiver.kt`
  - `android/app/src/main/java/com/sara/robot/ui/ReminderScreen.kt`
- **Código que lo compone:**
  `crearYGuardarRecordatorio()` inserta en Room (`recordatorios`), `sincronizarRecordatoriosDelDia()` carga en `ReminderMemoryBuffer` (`ConcurrentHashMap` + `StateFlow`) las alertas de la fecha actual y `AlarmScheduler` las registra con `setExactAndAllowWhileIdle(...)`.
- **Cómo funciona el código:**
  Todo recordatorio creado por voz o desde `ReminderScreen` se guarda primero en SQLite. Si corresponde al día de hoy y está en el futuro, pasa al buffer temporal en RAM y se programa en el `AlarmManager` nativo de Android; cuando llega la hora, `ReminderBroadcastReceiver` marca el estado `DISPARADA` y dispara la notificación/voz de Sara.

---

### Módulo 7: Música Multimedia (`YouTubeMusicRepository`, `ReproductorManager`, `MusicScreen`)
- **Dirección del archivo donde está escrito:**
  - `android/app/src/main/java/com/sara/robot/music/YouTubeMusicRepository.kt`
  - `android/app/src/main/java/com/sara/robot/music/ReproductorManager.kt`
  - `android/app/src/main/java/com/sara/robot/ui/MusicScreen.kt`
- **Código que lo compone:**
  Cliente Retrofit `YouTubeApiService` contra YouTube Data API v3, gestor Media3 `ExoPlayer` (`ReproductorManager`) con `reproducirPista()`, `pausar()`, `reanudar()`, `detener()` y `atenuarParaVoz()` (Audio Ducking).
- **Cómo funciona el código:**
  Al pedir música por voz o en `MusicScreen`, `YouTubeMusicRepository` busca la canción real en YouTube y `ReproductorManager` reproduce el audio/video manteniendo el estado reactivo (`MusicPlayerState`). El comando de voz `"quita la música"` / `"apaga la música"` / `"detén"` o el botón Stop llaman a `detener()`, que detiene ExoPlayer y limpia título, artista y progreso del reproductor.

---

### Módulo 8: Estimulación Cognitiva y Analítica Clínica (`CognitiveContentBank`, `CognitiveAnalyticsRepository`, `CognitiveGameScreen`, `AdminDashboardScreen`)
- **Dirección del archivo donde está escrito:**
  - `android/app/src/main/java/com/sara/robot/cognitive/CognitiveContentBank.kt`
  - `android/app/src/main/java/com/sara/robot/data/CognitiveAnalyticsRepository.kt`
  - `android/app/src/main/java/com/sara/robot/ui/CognitiveGameScreen.kt`
  - `android/app/src/main/java/com/sara/robot/ui/AdminDashboardScreen.kt` (`AdminEstimulacionSection`)
- **Código que lo compone:**
  5 minijuegos clínicos (`TRIVIA_EPOCA`, `QUIEN_SOY`, `VERDADERO_O_FALSO`, `COMPLETAR_CANCION`, `QUE_PASO_PRIMERO`), métricas por sesión (`normalized_score`, `avg_latency_ms`, `hints_used`) y función `evaluarDominio()` con umbral `DETERIORATION_DROP_THRESHOLD_PERCENT = 15.0f`.
- **Cómo funciona el código:**
  Al iniciar la app, `SaraViewModel` siembra los 5 juegos en la tabla `juegos`. El paciente juega por voz o botones grandes en `CognitiveGameScreen` (el cronómetro de latencia arranca cuando TTS termina de leer cada pregunta) y al finalizar guarda la sesión en `historial_estimulacion`. En el panel médico (`AdminDashboardScreen -> Estimulación`), `CognitiveAnalyticsRepository` compara el promedio móvil de las últimas 3 sesiones contra la línea base (primeras 3 sesiones) por dominio y emite `ALERTA_DETERIORO` si detecta una caída $\ge 15\%$, permitiendo generar un informe clínico en `.md`.

---

### Módulo 9: Navegación Física y Control de Hardware (`SerialDispatcher`, `MotorCommandFormatter`, `SafetySupervisor`)
- **Dirección del archivo donde está escrito:**
  - `android/app/src/main/java/com/sara/robot/navigation/actuator/SerialDispatcher.kt`
  - `android/app/src/main/java/com/sara/robot/navigation/actuator/MotorCommandFormatter.kt`
  - `android/app/src/main/java/com/sara/robot/navigation/reasoning/SafetySupervisor.kt`
- **Código que lo compone:**
  Controlador serial USB-OTG (`usb-serial-for-android`) que envía comandos de movimiento (`1..6\n`) a Arduino, monitorea batería (alerta al 30%, bloqueo $\le 10\%$) y verifica distancia mínima de seguridad en `SafetySupervisor`.
- **Cómo funciona el código:**
  Cuando `JevDecisionEngine` o un comando de movimiento indica avanzar, girar o detenerse, `SafetySupervisor` valida primero que no haya obstáculos críticos al frente y `SerialDispatcher` despacha la trama al microcontrolador por USB-OTG manteniendo actualizada la telemetría de hardware para el panel de administrador.
