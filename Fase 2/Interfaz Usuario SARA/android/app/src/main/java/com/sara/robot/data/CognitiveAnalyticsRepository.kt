package com.sara.robot.data

import android.content.Context
import com.sara.robot.cognitive.CognitiveGameType
import com.sara.robot.core.AppLogger
import com.sara.robot.data.local.database.SaraAppDatabase
import com.sara.robot.data.local.entity.HistorialEstimulacionEntity
import com.sara.robot.data.local.entity.JuegoEntity
import com.sara.robot.data.local.entity.PacienteEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class CognitiveTrendStatus(val label: String) {
    SIN_DATOS("Sin evaluaciones"),
    PROGRESO("Progreso Positivo"),
    ESTABLE("Rendimiento Estable"),
    ALERTA_DETERIORO("Alerta Temprana (Caída ≥ 15%)")
}

data class DomainCognitiveEvaluation(
    val gameType: CognitiveGameType,
    val totalSessions: Int,
    val baselineScore: Float,          // Promedio de las primeras 3 sesiones
    val movingAverageScore: Float,     // Promedio móvil de las últimas 3 sesiones
    val lastScore: Float,
    val dropPercentFromBaseline: Float,// % de caída respecto a la línea base
    val avgLatencyMs: Long,
    val totalHintsUsed: Int,
    val trendStatus: CognitiveTrendStatus,
    val sessionsHistory: List<HistorialEstimulacionEntity>
)

data class PatientCognitiveSummary(
    val pacienteId: Long,
    val domainEvaluations: List<DomainCognitiveEvaluation>,
    val overallScore: Float,
    val hasAnyDeteriorationAlert: Boolean,
    val totalSessionsCompleted: Int
)

/**
 * Repositorio de Estimulación Cognitiva y Análisis Longitudinal (SQLite Room v5).
 * Implementa las métricas y la Regla de Alerta Temprana definidas en
 * `juegos_de_estimulaci_n_cognitiva_sara.md`:
 * - Normalización de puntajes [0.0 - 100.0]
 * - Registro de latencia promedio (ms) y uso de pistas
 * - Detección de caída ≥ 15% del promedio móvil (últimas 3 sesiones) frente a la línea base (primeras 3 sesiones).
 */
class CognitiveAnalyticsRepository(private val context: Context) {

    private val db = SaraAppDatabase.getDatabase(context)
    private val juegoDao = db.juegoDao()
    private val historialDao = db.historialEstimulacionDao()
    private val pacienteDao = db.pacienteDao()

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val fullDateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private val fileTimeFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())

    companion object {
        const val DETERIORATION_DROP_THRESHOLD_PERCENT = 15.0f
    }

    /**
     * Siembra en la tabla `juegos` los 5 minijuegos oficiales de S.A.R.A.
     */
    suspend fun asegurarJuegosBase() = withContext(Dispatchers.IO) {
        for (game in CognitiveGameType.entries) {
            val existente = juegoDao.getJuegoById(game.gameId)
            if (existente == null) {
                juegoDao.insertJuego(
                    JuegoEntity(
                        id_juego = game.gameId,
                        nombre = game.title,
                        domain_tag = game.domainTag,
                        descripcion = game.description
                    )
                )
            }
        }
    }

    fun observeHistorialPaciente(pacienteId: Long): Flow<List<HistorialEstimulacionEntity>> {
        return historialDao.getHistorialByPaciente(pacienteId)
    }

    /**
     * Registra una sesión completada en SQLite y evalúa de inmediato la Regla de Alerta Temprana.
     */
    suspend fun registrarSesion(
        pacienteId: Long,
        gameType: CognitiveGameType,
        normalizedScore: Float,
        avgLatencyMs: Long,
        hintsUsed: Int,
        observacionesExtra: String = ""
    ): Result<DomainCognitiveEvaluation> = withContext(Dispatchers.IO) {
        try {
            asegurarJuegosBase()

            // Asegurar que exista el paciente referenciado en FK si no estaba aún
            if (pacienteDao.getPacienteByIdIncluyendoInactivos(pacienteId) == null) {
                pacienteDao.insertPaciente(
                    PacienteEntity(
                        Id_paciente = pacienteId,
                        Nombre = "Paciente",
                        ape_p = "S.A.R.A",
                        ape_m = "",
                        Fech_nac = "1950-01-01",
                        edad = 75,
                        genero = "N/A",
                        estado = true
                    )
                )
            }

            val clampedScore = normalizedScore.coerceIn(0f, 100f)
            val nowMs = System.currentTimeMillis()
            val obs = buildString {
                append("${gameType.title} (${gameType.domainTag}) | ")
                append("Score: ${"%.1f".format(clampedScore)}% | ")
                append("Latencia: ${avgLatencyMs}ms | ")
                append("Pistas: $hintsUsed")
                if (observacionesExtra.isNotBlank()) {
                    append(" | $observacionesExtra")
                }
            }

            val entity = HistorialEstimulacionEntity(
                fecha_rea = dateFormat.format(Date(nowMs)),
                puntuacion = clampedScore.toInt(),
                observaciones = obs.take(420),
                Paciente_Id_paciente = pacienteId,
                juegos_id_juego2 = gameType.gameId,
                domain_tag = gameType.domainTag,
                normalized_score = clampedScore,
                avg_latency_ms = avgLatencyMs,
                hints_used = hintsUsed,
                timestamp = nowMs
            )

            val insertedId = historialDao.insertHistorial(entity)
            AppLogger.success(
                "Estimulacion",
                "Sesión registrada (#$insertedId): Paciente=$pacienteId | Juego=${gameType.title} [${gameType.domainTag}] | Score=${"%.1f".format(clampedScore)}/100 | Latencia=${avgLatencyMs}ms | Pistas=$hintsUsed"
            )

            // Evaluar tendencia longitudinal tras guardar
            val eval = evaluarDominio(pacienteId, gameType)
            if (eval.trendStatus == CognitiveTrendStatus.ALERTA_DETERIORO) {
                AppLogger.warn(
                    "Estimulacion",
                    "⚠️ ALERTA TEMPRANA DE DETERIORO [${gameType.domainTag}]: Paciente=$pacienteId cayó ${"%.1f".format(eval.dropPercentFromBaseline)}% (Base: ${"%.1f".format(eval.baselineScore)} -> Móvil 3 últ: ${"%.1f".format(eval.movingAverageScore)})"
                )
            } else if (eval.trendStatus == CognitiveTrendStatus.PROGRESO) {
                AppLogger.success(
                    "Estimulacion",
                    "📈 PROGRESO COGNITIVO [${gameType.domainTag}]: Paciente=$pacienteId subió de ${"%.1f".format(eval.baselineScore)} a ${"%.1f".format(eval.movingAverageScore)}"
                )
            }

            Result.success(eval)
        } catch (e: Exception) {
            AppLogger.error("Estimulacion", "Error al guardar sesión cognitiva: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Evalúa los 5 dominios cognitivos completos para un paciente dado.
     */
    suspend fun analizarEvolucionPaciente(pacienteId: Long): PatientCognitiveSummary = withContext(Dispatchers.IO) {
        asegurarJuegosBase()
        val evaluations = CognitiveGameType.entries.map { game ->
            evaluarDominio(pacienteId, game)
        }

        val withData = evaluations.filter { it.totalSessions > 0 }
        val overall = if (withData.isNotEmpty()) {
            withData.map { it.movingAverageScore }.average().toFloat()
        } else 0f

        val hasAlert = evaluations.any { it.trendStatus == CognitiveTrendStatus.ALERTA_DETERIORO }
        val totalSessions = evaluations.sumOf { it.totalSessions }

        PatientCognitiveSummary(
            pacienteId = pacienteId,
            domainEvaluations = evaluations,
            overallScore = overall,
            hasAnyDeteriorationAlert = hasAlert,
            totalSessionsCompleted = totalSessions
        )
    }

    /**
     * Calcula Línea Base (primeras 3 sesiones) vs Promedio Móvil (últimas 3 sesiones)
     * para determinar Progreso, Estabilidad o Alerta Temprana de Deterioro (caída >= 15%).
     */
    suspend fun evaluarDominio(pacienteId: Long, gameType: CognitiveGameType): DomainCognitiveEvaluation =
        withContext(Dispatchers.IO) {
            val historyAsc = historialDao.getHistorialByPacienteAndDomainAsc(pacienteId, gameType.domainTag)
            if (historyAsc.isEmpty()) {
                return@withContext DomainCognitiveEvaluation(
                    gameType = gameType,
                    totalSessions = 0,
                    baselineScore = 0f,
                    movingAverageScore = 0f,
                    lastScore = 0f,
                    dropPercentFromBaseline = 0f,
                    avgLatencyMs = 0L,
                    totalHintsUsed = 0,
                    trendStatus = CognitiveTrendStatus.SIN_DATOS,
                    sessionsHistory = emptyList()
                )
            }

            // Línea Base: promedio de las primeras 3 sesiones (o las disponibles si hay < 3)
            val baselineSlice = historyAsc.take(3)
            val baselineScore = baselineSlice.map { it.normalized_score }.average().toFloat()

            // Promedio Móvil: promedio de las últimas 3 sesiones
            val movingSlice = historyAsc.takeLast(3)
            val movingAverageScore = movingSlice.map { it.normalized_score }.average().toFloat()

            val lastScore = historyAsc.last().normalized_score
            val avgLatency = historyAsc.map { it.avg_latency_ms }.average().toLong()
            val totalHints = historyAsc.sumOf { it.hints_used }

            val dropPercent = if (baselineScore > 0f) {
                ((baselineScore - movingAverageScore) / baselineScore) * 100f
            } else 0f

            val status = when {
                historyAsc.size >= 4 && dropPercent >= DETERIORATION_DROP_THRESHOLD_PERCENT ->
                    CognitiveTrendStatus.ALERTA_DETERIORO
                historyAsc.size >= 2 && (movingAverageScore - baselineScore) >= 5.0f ->
                    CognitiveTrendStatus.PROGRESO
                else ->
                    CognitiveTrendStatus.ESTABLE
            }

            DomainCognitiveEvaluation(
                gameType = gameType,
                totalSessions = historyAsc.size,
                baselineScore = baselineScore,
                movingAverageScore = movingAverageScore,
                lastScore = lastScore,
                dropPercentFromBaseline = dropPercent,
                avgLatencyMs = avgLatency,
                totalHintsUsed = totalHints,
                trendStatus = status,
                sessionsHistory = historyAsc
            )
        }

    /**
     * Inyecta sesiones históricas simuladas para testear en vivo las curvas de progreso o alerta >= 15%.
     */
    suspend fun inyectarSesionesSimuladas(
        pacienteId: Long,
        gameType: CognitiveGameType,
        simularDeterioro: Boolean
    ) = withContext(Dispatchers.IO) {
        asegurarJuegosBase()
        val now = System.currentTimeMillis()
        val scores = if (simularDeterioro) {
            // Primeras 3 altas (~90) y últimas 3 con caída marcada (~62) -> caída ~31% (>15% umbral)
            listOf(92f, 88f, 90f, 70f, 62f, 56f)
        } else {
            // Progreso sostenido: sube de ~68 a ~93
            listOf(65f, 70f, 72f, 82f, 90f, 95f)
        }
        val latencies = if (simularDeterioro) {
            listOf(3200L, 3400L, 3500L, 6200L, 7800L, 9100L)
        } else {
            listOf(6800L, 6100L, 5400L, 4200L, 3600L, 2900L)
        }

        for (i in scores.indices) {
            val ts = now - ((scores.size - i) * 86_400_000L) // 1 sesión por día hacia atrás
            historialDao.insertHistorial(
                HistorialEstimulacionEntity(
                    fecha_rea = dateFormat.format(Date(ts)),
                    puntuacion = scores[i].toInt(),
                    observaciones = "Simulación clínica (${if (simularDeterioro) "Deterioro" else "Progreso"}) día ${i + 1}",
                    Paciente_Id_paciente = pacienteId,
                    juegos_id_juego2 = gameType.gameId,
                    domain_tag = gameType.domainTag,
                    normalized_score = scores[i],
                    avg_latency_ms = latencies[i],
                    hints_used = if (simularDeterioro && i >= 3) 2 else 0,
                    timestamp = ts
                )
            )
        }
        AppLogger.info(
            "Estimulacion",
            "Inyectadas 6 sesiones simuladas (${if (simularDeterioro) "DETERIORO ≥15%" else "PROGRESO"}) en [${gameType.domainTag}] para Paciente=$pacienteId"
        )
    }

    /**
     * Genera un informe clínico longitudinal en formato Markdown (.md) para el Administrador.
     */
    fun generarInformeCognitivoMarkdown(
        paciente: PacienteEntity,
        summary: PatientCognitiveSummary
    ): Pair<File, String> {
        val now = Date()
        val md = buildString {
            appendLine("# 🧠 Informe Clínico de Estimulación Cognitiva — S.A.R.A")
            appendLine()
            appendLine("- **Paciente:** ${paciente.Nombre} ${paciente.ape_p} ${paciente.ape_m} (RUT/ID: `${paciente.Id_paciente}`)")
            appendLine("- **Edad:** ${paciente.edad} años | **Género:** ${paciente.genero}")
            appendLine("- **Fecha del Reporte:** ${fullDateFormat.format(now)}")
            appendLine("- **Índice Cognitivo Global Actual:** `${"%.1f".format(summary.overallScore)} / 100.0`")
            appendLine("- **Estado de Alerta Temprana (Umbral ≥ 15%):** ${if (summary.hasAnyDeteriorationAlert) "🔴 **ALERTA DE DETERIORO DETECTADA**" else "🟢 **SIN ALERTAS DE DETERIORO**"}")
            appendLine()
            appendLine("---")
            appendLine()
            appendLine("## Evolución por Dominio Cognitivo")
            appendLine()
            appendLine("| Dominio (`domain_tag`) | Juego | Sesiones | Línea Base (3 prim.) | Promedio Móvil (3 últ.) | Variación | Latencia Prom. | Estado Clínico |")
            appendLine("| :--- | :--- | :---: | :---: | :---: | :---: | :---: | :--- |")
            for (ev in summary.domainEvaluations) {
                val varSign = if (ev.dropPercentFromBaseline > 0f) "-${"%.1f".format(ev.dropPercentFromBaseline)}%" else "+${"%.1f".format(-ev.dropPercentFromBaseline)}%"
                appendLine(
                    "| `${ev.gameType.domainTag}` | ${ev.gameType.title} | ${ev.totalSessions} | ${"%.1f".format(ev.baselineScore)} | ${"%.1f".format(ev.movingAverageScore)} | $varSign | ${ev.avgLatencyMs} ms | **${ev.trendStatus.label}** |"
                )
            }
            appendLine()
            appendLine("---")
            appendLine("*Generado por `CognitiveAnalyticsRepository` siguiendo la Regla de Alerta Temprana de S.A.R.A.*")
        }

        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "reportes_cognitivos").apply {
            if (!exists()) mkdirs()
        }
        val file = File(dir, "informe_cognitivo_${paciente.Id_paciente}_${fileTimeFormat.format(now)}.md")
        file.writeText(md, Charsets.UTF_8)
        return Pair(file, md)
    }
}
