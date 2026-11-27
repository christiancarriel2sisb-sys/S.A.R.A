package com.sara.robot.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sara.robot.cognitive.*
import com.sara.robot.core.AppLogger
import com.sara.robot.data.CognitiveAnalyticsRepository
import com.sara.robot.data.CognitiveTrendStatus
import com.sara.robot.data.DomainCognitiveEvaluation
import com.sara.robot.data.local.database.SaraAppDatabase
import com.sara.robot.data.local.entity.PacienteEntity
import com.sara.robot.voice.TextToSpeechManager
import com.sara.robot.voice.VoiceInputManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val ROUNDS_PER_SESSION = 3

/**
 * Módulo Interactivo de Estimulación Cognitiva — Robot S.A.R.A.
 * Implementa los 5 minijuegos clínicos con voz (TTS + STT), cronómetro de latencia en ms,
 * registro en SQLite y evaluación longitudinal automática (Progreso vs Alerta >= 15%).
 */
@Composable
fun CognitiveGameScreen(
    onBackToHome: () -> Unit,
    initialGameType: CognitiveGameType? = null,
    isDeveloperMode: Boolean = false
) {
    val context = LocalContext.current
    val db = remember { SaraAppDatabase.getDatabase(context) }
    val analyticsRepo = remember { CognitiveAnalyticsRepository(context) }
    val coroutineScope = rememberCoroutineScope()

    val activePatients by db.pacienteDao().getAllPacientes().collectAsState(initial = emptyList())
    var selectedPatient by remember { mutableStateOf<PacienteEntity?>(null) }

    LaunchedEffect(activePatients) {
        if (selectedPatient == null && activePatients.isNotEmpty()) {
            selectedPatient = activePatients.first()
        }
    }

    var activeGame by remember { mutableStateOf(initialGameType) }
    var lastEvaluation by remember { mutableStateOf<DomainCognitiveEvaluation?>(null) }
    var lastSessionRawMetrics by remember { mutableStateOf<Triple<Float, Long, Int>?>(null) }

    var isTimerRunning by remember { mutableStateOf(false) }
    var isVoiceListening by remember { mutableStateOf(false) }
    var latestSpokenAnswer by remember { mutableStateOf<String?>(null) }
    var voiceManager by remember { mutableStateOf<VoiceInputManager?>(null) }

    val ttsManager = remember {
        TextToSpeechManager(context) {
            // Al terminar de leer la pregunta, iniciamos el cronómetro de latencia real y escuchamos por voz
            if (activeGame != null && lastEvaluation == null) {
                isTimerRunning = true
                isVoiceListening = true
                voiceManager?.startListening()
            }
        }
    }

    DisposableEffect(Unit) {
        voiceManager = VoiceInputManager(
            context = context,
            onResultText = { text ->
                isVoiceListening = false
                latestSpokenAnswer = text
                AppLogger.info("Estimulacion", "Respuesta por voz del paciente: \"$text\"")
            },
            onErrorCountExceeded = {
                isVoiceListening = false
            }
        )
        onDispose {
            voiceManager?.stopListening()
            ttsManager.shutdown()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070712))
            .padding(14.dp)
    ) {
        when {
            // 1. PANTALLA DE RESUMEN DE SESIÓN COMPLETADA
            lastEvaluation != null && lastSessionRawMetrics != null -> {
                val eval = lastEvaluation!!
                val (score, avgLat, hints) = lastSessionRawMetrics!!
                SessionSummaryView(
                    gameType = eval.gameType,
                    sessionScore = score,
                    avgLatencyMs = avgLat,
                    hintsUsed = hints,
                    evaluation = eval,
                    onPlayAgain = {
                        lastEvaluation = null
                        lastSessionRawMetrics = null
                        activeGame = eval.gameType
                    },
                    onBackToMenu = {
                        lastEvaluation = null
                        lastSessionRawMetrics = null
                        activeGame = null
                    }
                )
            }

            // 2. PANTALLA DE JUEGO ACTIVO
            activeGame != null -> {
                val game = activeGame!!
                val patientId = selectedPatient?.Id_paciente ?: 1L
                ActiveGamePlayView(
                    gameType = game,
                    ttsManager = ttsManager,
                    isTimerRunning = isTimerRunning,
                    onPauseTimerAndSpeech = {
                        isTimerRunning = false
                        isVoiceListening = false
                        voiceManager?.stopListening()
                        ttsManager.stop()
                    },
                    onStartQuestionSpeech = { textToSpeak ->
                        isTimerRunning = false
                        isVoiceListening = false
                        latestSpokenAnswer = null
                        ttsManager.speak(textToSpeak)
                    },
                    latestSpokenAnswer = latestSpokenAnswer,
                    onConsumeSpokenAnswer = { latestSpokenAnswer = null },
                    isVoiceListening = isVoiceListening,
                    onToggleMic = {
                        if (isVoiceListening) {
                            voiceManager?.stopListening()
                            isVoiceListening = false
                        } else {
                            isVoiceListening = true
                            voiceManager?.startListening()
                        }
                    },
                    onSessionFinished = { finalScore, avgLatencyMs, totalHints ->
                        isTimerRunning = false
                        isVoiceListening = false
                        voiceManager?.stopListening()
                        ttsManager.stop()

                        coroutineScope.launch {
                            val res = analyticsRepo.registrarSesion(
                                pacienteId = patientId,
                                gameType = game,
                                normalizedScore = finalScore,
                                avgLatencyMs = avgLatencyMs,
                                hintsUsed = totalHints
                            )
                            res.onSuccess { eval ->
                                lastSessionRawMetrics = Triple(finalScore, avgLatencyMs, totalHints)
                                lastEvaluation = eval
                                ttsManager.speak("¡Excelente trabajo! Terminamos ${game.title} con ${finalScore.toInt()} puntos.")
                            }.onFailure { err ->
                                Toast.makeText(context, "Error guardando sesión: ${err.message}", Toast.LENGTH_SHORT).show()
                                activeGame = null
                            }
                        }
                    },
                    onExitGame = {
                        isTimerRunning = false
                        isVoiceListening = false
                        voiceManager?.stopListening()
                        ttsManager.stop()
                        activeGame = null
                    }
                )
            }

            // 3. MENÚ DE SELECCIÓN DE LOS 5 JUEGOS COGNITIVOS
            else -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Cabecera
                    Surface(
                        color = Color(0xFF101022),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0x4400F0FF))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                IconButton(
                                    onClick = onBackToHome,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x22FFFFFF))
                                ) {
                                    Icon(Icons.Default.ArrowBack, contentDescription = "Volver", tint = Color.White)
                                }
                                Column {
                                    Text(
                                        text = "ESTIMULACIÓN COGNITIVA • S.A.R.A",
                                        color = Color(0xFF00F0FF),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = "5 Actividades Clínicas • Medición de Precisión, Latencia y Alerta Temprana (≥ 15%)",
                                        color = Color.LightGray,
                                        fontSize = 10.5.sp
                                    )
                                }
                            }

                            // Selector de paciente activo
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                Text("Paciente:", color = Color.Gray, fontSize = 11.sp)
                                if (activePatients.isEmpty()) {
                                    Surface(
                                        color = Color(0x22FFA502),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "Paciente Base (ID: 1)",
                                            color = Color(0xFFFFA502),
                                            fontSize = 11.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                } else {
                                    for (pac in activePatients) {
                                        val isSel = (selectedPatient?.Id_paciente == pac.Id_paciente)
                                        Surface(
                                            color = if (isSel) Color(0xFF00F0FF) else Color(0xFF1A1A30),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.clickable { selectedPatient = pac }
                                        ) {
                                            Text(
                                                text = "${pac.Nombre} ${pac.ape_p}",
                                                color = if (isSel) Color.Black else Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }

                                if (isDeveloperMode) {
                                    OutlinedButton(
                                        onClick = {
                                            val pacId = selectedPatient?.Id_paciente ?: 1L
                                            coroutineScope.launch {
                                                analyticsRepo.inyectarSesionesSimuladas(pacId, CognitiveGameType.TRIVIA_EPOCA, simularDeterioro = true)
                                                analyticsRepo.inyectarSesionesSimuladas(pacId, CognitiveGameType.VERDADERO_O_FALSO, simularDeterioro = false)
                                                Toast.makeText(context, "Simulación inyectada: Deterioro en Trivia y Progreso en V/F", Toast.LENGTH_LONG).show()
                                            }
                                        },
                                        border = BorderStroke(1.dp, Color(0xFFFFA502)),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Text("Simular Historial", color = Color(0xFFFFA502), fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }

                    // Grilla con los 5 minijuegos
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(CognitiveGameType.entries.toList()) { game ->
                            val accent = Color(game.accentColorHex)
                            Surface(
                                onClick = {
                                    lastEvaluation = null
                                    lastSessionRawMetrics = null
                                    activeGame = game
                                },
                                color = Color(0xFF0E0E1F),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.5.dp, accent.copy(alpha = 0.65f)),
                                modifier = Modifier.height(175.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                color = accent.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = game.domainTag,
                                                    color = accent,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = FontFamily.Monospace,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(
                                                text = "⏱ ${game.timeLimitSec}s",
                                                color = Color.LightGray,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                        Text(
                                            text = game.title,
                                            color = Color.White,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = game.domainName,
                                            color = accent,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = game.description,
                                            color = Color.LightGray,
                                            fontSize = 10.5.sp,
                                            lineHeight = 14.sp
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            lastEvaluation = null
                                            lastSessionRawMetrics = null
                                            activeGame = game
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(vertical = 0.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(32.dp)
                                    ) {
                                        Text("Jugar Ahora", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveGamePlayView(
    gameType: CognitiveGameType,
    ttsManager: TextToSpeechManager,
    isTimerRunning: Boolean,
    onPauseTimerAndSpeech: () -> Unit,
    onStartQuestionSpeech: (String) -> Unit,
    latestSpokenAnswer: String?,
    onConsumeSpokenAnswer: () -> Unit,
    isVoiceListening: Boolean,
    onToggleMic: () -> Unit,
    onSessionFinished: (finalScore: Float, avgLatencyMs: Long, totalHints: Int) -> Unit,
    onExitGame: () -> Unit
) {
    val accent = Color(gameType.accentColorHex)

    // Barajar preguntas de la sesión actual
    val triviaDeck = remember(gameType) { CognitiveContentBank.triviaItems.shuffled().take(ROUNDS_PER_SESSION) }
    val quienSoyDeck = remember(gameType) { CognitiveContentBank.quienSoyItems.shuffled().take(ROUNDS_PER_SESSION) }
    val vfDeck = remember(gameType) { CognitiveContentBank.verdaderoFalsoItems.shuffled().take(ROUNDS_PER_SESSION) }
    val cancionDeck = remember(gameType) { CognitiveContentBank.completarCancionItems.shuffled().take(ROUNDS_PER_SESSION) }
    val ordenDeck = remember(gameType) { CognitiveContentBank.quePasoPrimeroItems.shuffled().take(ROUNDS_PER_SESSION) }

    var roundIndex by remember { mutableStateOf(0) }
    var totalScore by remember { mutableStateOf(0f) }
    var totalLatencyMs by remember { mutableStateOf(0L) }
    var totalHints by remember { mutableStateOf(0) }

    var secondsLeft by remember { mutableStateOf(gameType.timeLimitSec) }
    var roundStartEpochMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    // Estados específicos por juego
    var triviaHintShown by remember { mutableStateOf(false) }
    var quienSoyClueStage by remember { mutableStateOf(1) } // 1, 2 o 3
    var cancionShowHelpOptions by remember { mutableStateOf(false) }
    var cancionTextAnswer by remember { mutableStateOf("") }

    val currentOrdenItem = ordenDeck.getOrNull(roundIndex)
    var shuffledSteps by remember(roundIndex, gameType) {
        mutableStateOf(
            currentOrdenItem?.stepsInCorrectOrder?.shuffled() ?: emptyList()
        )
    }
    var chosenOrder by remember(roundIndex, gameType) { mutableStateOf<List<String>>(emptyList()) }

    val coroutineScope = rememberCoroutineScope()

    fun avanzarSiguienteRonda(pointsEarned: Float, latencyMs: Long, feedback: String) {
        onPauseTimerAndSpeech()
        totalScore += pointsEarned
        totalLatencyMs += latencyMs
        feedbackMessage = "$feedback (+${pointsEarned.toInt()} pts)"
        ttsManager.speak(feedback)

        coroutineScope.launch {
            delay(1800)
            feedbackMessage = null
            if (roundIndex + 1 >= ROUNDS_PER_SESSION) {
                val avgScore = (totalScore / ROUNDS_PER_SESSION).coerceIn(0f, 100f)
                val avgLat = totalLatencyMs / ROUNDS_PER_SESSION
                onSessionFinished(avgScore, avgLat, totalHints)
            } else {
                roundIndex++
            }
        }
    }

    // Inicializar cada ronda y hacer que Sara lea la consigna
    LaunchedEffect(roundIndex, gameType) {
        secondsLeft = gameType.timeLimitSec
        triviaHintShown = false
        quienSoyClueStage = 1
        cancionShowHelpOptions = false
        cancionTextAnswer = ""
        feedbackMessage = null

        val speechPrompt = when (gameType) {
            CognitiveGameType.TRIVIA_EPOCA -> {
                val item = triviaDeck[roundIndex]
                "${item.question} Las opciones son: ${item.options.joinToString(", ")}"
            }
            CognitiveGameType.QUIEN_SOY -> {
                val item = quienSoyDeck[roundIndex]
                "Pista uno: ${item.clues[0]}"
            }
            CognitiveGameType.VERDADERO_O_FALSO -> {
                val item = vfDeck[roundIndex]
                "Verdadero o falso: ${item.statement}"
            }
            CognitiveGameType.COMPLETAR_CANCION -> {
                val item = cancionDeck[roundIndex]
                "Completa la canción ${item.songTitle}: ${item.promptLine}"
            }
            CognitiveGameType.QUE_PASO_PRIMERO -> {
                val item = ordenDeck[roundIndex]
                "¿Qué pasó primero en ${item.contextTitle}? Ordena los pasos en pantalla."
            }
        }
        onStartQuestionSpeech(speechPrompt)
    }

    // Cuando el timer arranca (justo tras terminar de hablar Sara), fijamos el epoch de inicio para medir latencia real
    LaunchedEffect(isTimerRunning) {
        if (isTimerRunning) {
            roundStartEpochMs = System.currentTimeMillis()
            while (secondsLeft > 0 && isTimerRunning && feedbackMessage == null) {
                delay(1000)
                secondsLeft--
            }
            if (secondsLeft <= 0 && feedbackMessage == null) {
                val elapsed = System.currentTimeMillis() - roundStartEpochMs
                if (gameType == CognitiveGameType.QUIEN_SOY && quienSoyClueStage < 3) {
                    quienSoyClueStage++
                    totalHints++
                    secondsLeft = gameType.timeLimitSec
                    val clueText = quienSoyDeck[roundIndex].clues[quienSoyClueStage - 1]
                    onStartQuestionSpeech("Pista $quienSoyClueStage: $clueText")
                } else {
                    avanzarSiguienteRonda(0f, elapsed, "Se acabó el tiempo.")
                }
            }
        }
    }

    // Procesar respuesta por voz del paciente
    LaunchedEffect(latestSpokenAnswer) {
        val spoken = latestSpokenAnswer?.lowercase()?.trim() ?: return@LaunchedEffect
        if (feedbackMessage != null) return@LaunchedEffect
        onConsumeSpokenAnswer()

        val elapsed = (System.currentTimeMillis() - roundStartEpochMs).coerceAtLeast(300L)

        when (gameType) {
            CognitiveGameType.VERDADERO_O_FALSO -> {
                val userSaidTrue = spoken.contains("verdad") || spoken.contains("cierto") || spoken.contains("sí") || spoken.contains("si")
                val userSaidFalse = spoken.contains("fals") || spoken.contains("mentira") || spoken.contains("no")
                if (userSaidTrue || userSaidFalse) {
                    val correct = vfDeck[roundIndex].isTrue
                    val won = (userSaidTrue && correct) || (userSaidFalse && !correct)
                    val pts = if (won) (if (elapsed < 4000L) 100f else 75f) else 0f
                    avanzarSiguienteRonda(pts, elapsed, if (won) "¡Correcto!" else "No era correcto.")
                }
            }
            CognitiveGameType.TRIVIA_EPOCA -> {
                val item = triviaDeck[roundIndex]
                val matchedIdx = item.options.indexOfFirst { opt ->
                    spoken.contains(opt.lowercase()) || opt.lowercase().contains(spoken)
                }
                if (matchedIdx != -1) {
                    val won = (matchedIdx == item.correctIndex)
                    val pts = if (!won) 0f else {
                        val base = if (triviaHintShown) 60f else 100f
                        val bonus = if (!triviaHintShown && elapsed < 7000L) 10f else 0f
                        (base + bonus).coerceAtMost(100f)
                    }
                    avanzarSiguienteRonda(pts, elapsed, if (won) "¡Muy bien!" else "La respuesta era ${item.options[item.correctIndex]}.")
                }
            }
            CognitiveGameType.QUIEN_SOY -> {
                val item = quienSoyDeck[roundIndex]
                val won = item.acceptedAliases.any { spoken.contains(it) }
                if (won) {
                    val pts = when (quienSoyClueStage) {
                        1 -> 100f
                        2 -> 70f
                        else -> 40f
                    }
                    avanzarSiguienteRonda(pts, elapsed, "¡Excelente! Era ${item.answer}.")
                }
            }
            CognitiveGameType.COMPLETAR_CANCION -> {
                val item = cancionDeck[roundIndex]
                val won = item.acceptedKeywords.any { spoken.contains(it) }
                if (won) {
                    val pts = if (cancionShowHelpOptions) 50f else 100f
                    avanzarSiguienteRonda(pts, elapsed, "¡Bravísimo! La palabra era ${item.missingPhrase}.")
                }
            }
            CognitiveGameType.QUE_PASO_PRIMERO -> {
                // Ordenamiento se maneja principalmente táctil por claridad secuencial
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Barra superior del juego
        Surface(
            color = Color(0xFF101022),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onExitGame,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("Salir", color = Color.LightGray, fontSize = 11.sp)
                    }
                    Text(
                        text = "${gameType.title} • Ronda ${roundIndex + 1}/$ROUNDS_PER_SESSION",
                        color = accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconButton(
                        onClick = onToggleMic,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (isVoiceListening) Color(0xFF2ED573) else Color(0x22FFFFFF))
                    ) {
                        Icon(
                            Icons.Default.Mic,
                            contentDescription = "Voz",
                            tint = if (isVoiceListening) Color.Black else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Surface(
                        color = if (secondsLeft <= 5) Color(0x33FF4757) else Color(0x22FFFFFF),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "⏱ ${secondsLeft}s",
                            color = if (secondsLeft <= 5) Color(0xFFFF4757) else Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Cuerpo Central de la Ronda
        Surface(
            color = Color(0xFF0E0E1F),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color(0x33FFFFFF)),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)
            ) {
                if (feedbackMessage != null) {
                    Surface(
                        color = Color(0x2200FFCC),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, Color(0xFF00FFCC))
                    ) {
                        Text(
                            text = feedbackMessage!!,
                            color = Color(0xFF00FFCC),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                        )
                    }
                } else {
                    when (gameType) {
                        // 1. TRIVIA DE ÉPOCA
                        CognitiveGameType.TRIVIA_EPOCA -> {
                            val item = triviaDeck[roundIndex]
                            Text(
                                text = item.question,
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )

                            if (triviaHintShown) {
                                Surface(
                                    color = Color(0x22FFD32A),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0xFFFFD32A))
                                ) {
                                    Text(
                                        text = "💡 Pista: ${item.hint}",
                                        color = Color(0xFFFFD32A),
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        triviaHintShown = true
                                        totalHints++
                                        ttsManager.speak("Pista: ${item.hint}")
                                    },
                                    border = BorderStroke(1.dp, Color(0xFFFFD32A))
                                ) {
                                    Text("💡 Pedir 1 Pista (-40 pts)", color = Color(0xFFFFD32A), fontSize = 11.sp)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                item.options.forEachIndexed { idx, opt ->
                                    Button(
                                        onClick = {
                                            val elapsed = (System.currentTimeMillis() - roundStartEpochMs).coerceAtLeast(300L)
                                            val won = (idx == item.correctIndex)
                                            val pts = if (!won) 0f else {
                                                val base = if (triviaHintShown) 60f else 100f
                                                val bonus = if (!triviaHintShown && elapsed < 7000L) 10f else 0f
                                                (base + bonus).coerceAtMost(100f)
                                            }
                                            avanzarSiguienteRonda(
                                                pts,
                                                elapsed,
                                                if (won) "¡Correcto! Era ${item.options[item.correctIndex]}." else "Incorrecto, era ${item.options[item.correctIndex]}."
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A1A36)),
                                        border = BorderStroke(1.5.dp, accent),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(54.dp)
                                    ) {
                                        Text(opt, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center)
                                    }
                                }
                            }
                        }

                        // 2. ¿QUIÉN SOY?
                        CognitiveGameType.QUIEN_SOY -> {
                            val item = quienSoyDeck[roundIndex]
                            Text(
                                text = "Adivina quién o qué soy usando las pistas progresivas:",
                                color = Color.LightGray,
                                fontSize = 12.sp
                            )

                            for (cIdx in 0 until quienSoyClueStage) {
                                Surface(
                                    color = Color(0xFF161630),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Pista ${cIdx + 1}: ${item.clues[cIdx]}",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            if (quienSoyClueStage < 3) {
                                OutlinedButton(
                                    onClick = {
                                        quienSoyClueStage++
                                        totalHints++
                                        secondsLeft = gameType.timeLimitSec
                                        onStartQuestionSpeech("Pista $quienSoyClueStage: ${item.clues[quienSoyClueStage - 1]}")
                                    },
                                    border = BorderStroke(1.dp, Color(0xFFFFD32A))
                                ) {
                                    Text("Pedir Siguiente Pista (${quienSoyClueStage}/3)", color = Color(0xFFFFD32A), fontSize = 11.sp)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for (opt in item.quickOptions) {
                                    Button(
                                        onClick = {
                                            val elapsed = (System.currentTimeMillis() - roundStartEpochMs).coerceAtLeast(300L)
                                            val won = opt.equals(item.answer, ignoreCase = true)
                                            val pts = if (!won) 0f else when (quienSoyClueStage) {
                                                1 -> 100f
                                                2 -> 70f
                                                else -> 40f
                                            }
                                            avanzarSiguienteRonda(pts, elapsed, if (won) "¡Exacto! Era ${item.answer}." else "La respuesta era ${item.answer}.")
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A1A36)),
                                        border = BorderStroke(1.dp, accent),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(46.dp)
                                    ) {
                                        Text(opt, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        // 3. VERDADERO O FALSO
                        CognitiveGameType.VERDADERO_O_FALSO -> {
                            val item = vfDeck[roundIndex]
                            Text(
                                text = "\"${item.statement}\"",
                                color = Color.White,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(0.75f),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val elapsed = (System.currentTimeMillis() - roundStartEpochMs).coerceAtLeast(300L)
                                        val won = item.isTrue
                                        val pts = if (won) (if (elapsed < 4000L) 100f else 75f) else 0f
                                        avanzarSiguienteRonda(pts, elapsed, if (won) "¡Correcto!" else "Era Falso.")
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2ED573)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(58.dp)
                                ) {
                                    Text("✔ VERDADERO", color = Color.Black, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                }

                                Button(
                                    onClick = {
                                        val elapsed = (System.currentTimeMillis() - roundStartEpochMs).coerceAtLeast(300L)
                                        val won = !item.isTrue
                                        val pts = if (won) (if (elapsed < 4000L) 100f else 75f) else 0f
                                        avanzarSiguienteRonda(pts, elapsed, if (won) "¡Correcto!" else "Era Verdadero.")
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF4757)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(58.dp)
                                ) {
                                    Text("✖ FALSO", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                }
                            }
                        }

                        // 4. COMPLETAR LA CANCIÓN
                        CognitiveGameType.COMPLETAR_CANCION -> {
                            val item = cancionDeck[roundIndex]
                            Text(
                                text = "🎵 ${item.songTitle}",
                                color = accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "\"${item.promptLine} _____\"",
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )

                            if (!cancionShowHelpOptions) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(0.8f),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = cancionTextAnswer,
                                        onValueChange = { cancionTextAnswer = it },
                                        label = { Text("Di o escribe la palabra que falta...", fontSize = 11.sp) },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        onClick = {
                                            val elapsed = (System.currentTimeMillis() - roundStartEpochMs).coerceAtLeast(300L)
                                            val clean = cancionTextAnswer.lowercase().trim()
                                            val won = item.acceptedKeywords.any { clean.contains(it) }
                                            avanzarSiguienteRonda(
                                                if (won) 100f else 0f,
                                                elapsed,
                                                if (won) "¡Excelente memoria musical!" else "La palabra era '${item.missingPhrase}'."
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2ED573)),
                                        modifier = Modifier.height(50.dp)
                                    ) {
                                        Text("Responder", color = Color.Black, fontWeight = FontWeight.Bold)
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        cancionShowHelpOptions = true
                                        totalHints++
                                        ttsManager.speak("Las opciones son: ${item.helpOptions.joinToString(" o ")}")
                                    },
                                    border = BorderStroke(1.dp, accent)
                                ) {
                                    Text("No la recuerdo • Mostrar 2 opciones (50 pts)", color = accent, fontSize = 11.sp)
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(0.65f),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    item.helpOptions.forEachIndexed { idx, opt ->
                                        Button(
                                            onClick = {
                                                val elapsed = (System.currentTimeMillis() - roundStartEpochMs).coerceAtLeast(300L)
                                                val won = (idx == item.correctHelpIndex)
                                                avanzarSiguienteRonda(
                                                    if (won) 50f else 0f,
                                                    elapsed,
                                                    if (won) "¡Muy bien, era '$opt'!" else "Era '${item.missingPhrase}'."
                                                )
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A1A36)),
                                            border = BorderStroke(1.5.dp, accent),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(50.dp)
                                        ) {
                                            Text(opt.uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        }
                                    }
                                }
                            }
                        }

                        // 5. ¿QUÉ PASÓ PRIMERO?
                        CognitiveGameType.QUE_PASO_PRIMERO -> {
                            val item = ordenDeck[roundIndex]
                            Text(
                                text = "Toca los pasos en el orden cronológico correcto (${item.contextTitle}):",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )

                            Column(
                                modifier = Modifier.fillMaxWidth(0.85f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for (step in shuffledSteps) {
                                    val orderPos = chosenOrder.indexOf(step)
                                    val isChosen = orderPos != -1
                                    Surface(
                                        color = if (isChosen) accent.copy(alpha = 0.22f) else Color(0xFF161630),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, if (isChosen) accent else Color(0x44FFFFFF)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (!isChosen) {
                                                    val updated = chosenOrder + step
                                                    chosenOrder = updated
                                                    if (updated.size == item.stepsInCorrectOrder.size) {
                                                        val elapsed = (System.currentTimeMillis() - roundStartEpochMs).coerceAtLeast(300L)
                                                        var correctCount = 0
                                                        for (i in updated.indices) {
                                                            if (updated[i] == item.stepsInCorrectOrder[i]) correctCount++
                                                        }
                                                        val pts = when {
                                                            correctCount == item.stepsInCorrectOrder.size -> 100f
                                                            correctCount >= 1 -> 40f
                                                            else -> 0f
                                                        }
                                                        val msg = if (pts == 100f) "¡Secuencia perfecta!" else if (pts == 40f) "¡Casi! Orden parcial correcto." else "El orden era distinto."
                                                        avanzarSiguienteRonda(pts, elapsed, msg)
                                                    }
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(step, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                            if (isChosen) {
                                                Surface(color = accent, shape = CircleShape) {
                                                    Text(
                                                        text = "${orderPos + 1}°",
                                                        color = Color.Black,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = 11.sp,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (chosenOrder.isNotEmpty()) {
                                OutlinedButton(onClick = { chosenOrder = emptyList() }) {
                                    Text("Reiniciar orden", color = Color.LightGray, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionSummaryView(
    gameType: CognitiveGameType,
    sessionScore: Float,
    avgLatencyMs: Long,
    hintsUsed: Int,
    evaluation: DomainCognitiveEvaluation,
    onPlayAgain: () -> Unit,
    onBackToMenu: () -> Unit
) {
    val statusColor = when (evaluation.trendStatus) {
        CognitiveTrendStatus.PROGRESO -> Color(0xFF2ED573)
        CognitiveTrendStatus.ESTABLE -> Color(0xFF00F0FF)
        CognitiveTrendStatus.ALERTA_DETERIORO -> Color(0xFFFF4757)
        CognitiveTrendStatus.SIN_DATOS -> Color.Gray
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Surface(
            color = Color(0xFF101022),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, statusColor),
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "SESIÓN COMPLETADA • ${gameType.title.uppercase()}",
                    color = Color(gameType.accentColorHex),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace
                )

                Text(
                    text = "${sessionScore.toInt()} / 100 pts",
                    color = Color.White,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("⏱ Latencia prom: ${avgLatencyMs} ms", color = Color.LightGray, fontSize = 12.sp)
                    Text("💡 Pistas usadas: $hintsUsed", color = Color.LightGray, fontSize = 12.sp)
                }

                Surface(
                    color = statusColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, statusColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "ANÁLISIS LONGITUDINAL [${gameType.domainTag}]: ${evaluation.trendStatus.label}",
                            color = statusColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Sesiones: ${evaluation.totalSessions} | Línea Base (3 prim.): ${"%.1f".format(evaluation.baselineScore)} | Prom. Móvil (3 últ.): ${"%.1f".format(evaluation.movingAverageScore)}",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onBackToMenu,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Menú de Juegos", color = Color.White)
                    }
                    Button(
                        onClick = onPlayAgain,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2ED573)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Jugar Otra Vez", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
