package com.sara.robot.data

import com.sara.robot.core.AppLogger
import com.sara.robot.core.SaraPrompt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * Cliente de Comunicación con Google GenAI SDK / Gemini Developer API (v1beta).
 * Actualizado para soportar tanto las nuevas Authorization Keys de Google AI Studio
 * con prefijo "AQ." (ej. AQ.Ab8RN6...) como claves estándar mediante autenticación
 * por cabecera oficial `x-goog-api-key`.
 */
class GeminiRepository(private var apiKey: String = "") {

    companion object {
        const val DEFAULT_MODEL = "gemini-3.5-flash-lite"
        const val FALLBACK_MODEL = "gemini-flash-latest"
        private const val BASE_ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models"
        private const val VERTEX_EXPRESS_ENDPOINT = "https://aiplatform.googleapis.com/v1/publishers/google/models"

        internal fun shouldFallbackModel(statusCode: Int): Boolean = statusCode == 404
    }

    var onFunctionCallListener: ((name: String, args: JSONObject?) -> Unit)? = null

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()

    fun updateApiKey(newApiKey: String) {
        this.apiKey = sanitizeApiKey(newApiKey)
        val prefix = if (this.apiKey.length >= 3) this.apiKey.take(3) else "***"
        AppLogger.info("Gemini", "API Key actualizada en repositorio (Formato detectado: '$prefix...')")
    }

    fun hasApiKey(): Boolean = sanitizeApiKey(apiKey).isNotBlank()

    /**
     * Limpia comillas o espacios accidentales de la clave (soporta formato nuevo 'AQ....' y clásico 'AIza...').
     */
    private fun sanitizeApiKey(raw: String): String {
        return raw.trim().removeSurrounding("\"").removeSurrounding("'").trim()
    }

    /**
     * Construye la petición HTTP inyectando la clave en la cabecera oficial `x-goog-api-key`
     * requerida por el nuevo estándar Google GenAI SDK para claves `AQ.` (sin exponerla en la URL).
     */
    private fun buildAuthenticatedRequest(url: String, payload: JSONObject): Request {
        val cleanKey = sanitizeApiKey(apiKey)
        val requestBody = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())

        val builder = Request.Builder()
            .url(url)
            .addHeader("Content-Type", "application/json")
            .addHeader("x-goog-api-key", cleanKey)

        return builder.post(requestBody).build()
    }

    /**
     * Ejecuta la petición contra Generative Language API (AI Studio), reintentando con
     * [FALLBACK_MODEL] si devuelve 404 o con Vertex AI Express Mode si una clave 'AQ.' devuelve 401.
     */
    private fun executeWithEndpointFallback(actionPath: String, payload: JSONObject): okhttp3.Response {
        val cleanKey = sanitizeApiKey(apiKey)
        val primaryUrl = "$BASE_ENDPOINT/$DEFAULT_MODEL:$actionPath"
        val primaryResponse = client.newCall(buildAuthenticatedRequest(primaryUrl, payload)).execute()

        if (shouldFallbackModel(primaryResponse.code)) {
            primaryResponse.close()
            val fallbackModelUrl = "$BASE_ENDPOINT/$FALLBACK_MODEL:$actionPath"
            AppLogger.warn("Gemini", "Modelo $DEFAULT_MODEL devolvió 404; reintentando con $FALLBACK_MODEL...")
            return client.newCall(buildAuthenticatedRequest(fallbackModelUrl, payload)).execute()
        }

        if (primaryResponse.code == 401 && cleanKey.startsWith("AQ.", ignoreCase = true)) {
            primaryResponse.close()
            val vertexUrl = "$VERTEX_EXPRESS_ENDPOINT/$DEFAULT_MODEL:$actionPath"
            AppLogger.warn("Gemini", "HTTP 401 con clave AQ. en generativelanguage; reintentando en Vertex Express...")
            return client.newCall(buildAuthenticatedRequest(vertexUrl, payload)).execute()
        }

        return primaryResponse
    }

    private fun extractCandidateParts(json: JSONObject, sourceLabel: String): List<String> {
        val texts = mutableListOf<String>()
        val candidates = json.optJSONArray("candidates") ?: return texts
        if (candidates.length() == 0) return texts
        val content = candidates.getJSONObject(0).optJSONObject("content") ?: return texts
        val parts = content.optJSONArray("parts") ?: return texts

        for (p in 0 until parts.length()) {
            val part = parts.getJSONObject(p)
            val isThought = part.optBoolean("thought", false)
            val chunkText = part.optString("text", "")
            if (!isThought && chunkText.isNotEmpty()) {
                texts.add(chunkText)
            }
            val functionCall = part.optJSONObject("functionCall")
            if (functionCall != null) {
                val callName = functionCall.optString("name", "")
                val callArgs = functionCall.optJSONObject("args")
                AppLogger.info("Gemini", "FunctionCall detectado en $sourceLabel: $callName args=$callArgs")
                onFunctionCallListener?.invoke(callName, callArgs)
            }
        }
        return texts
    }

    private fun logAuthErrorHint(statusCode: Int, errBody: String) {
        if (statusCode == 401 || statusCode == 403) {
            AppLogger.error(
                "Gemini",
                "Autenticación rechazada (HTTP $statusCode). Verifica que GEMINI_API_KEY en android/.env o Ajustes sea una clave válida con 'Generative Language API' habilitada (Google AI Studio: AIza... o AQ. activa). Detalle: $errBody"
            )
        }
    }

    // Verificación de conexión con Gemini API
    suspend fun checkConnection(): Pair<Boolean, Long> = withContext(Dispatchers.IO) {
        val cleanKey = sanitizeApiKey(apiKey)
        if (cleanKey.isBlank()) {
            AppLogger.warn("Gemini", "No hay GEMINI_API_KEY configurada en .env ni en bóveda segura")
            return@withContext Pair(false, 0L)
        }

        val keyType = if (cleanKey.startsWith("AQ", ignoreCase = true)) "Auth Key (AQ.)" else "API Key"
        AppLogger.info("Gemini", "Verificando conexión con Google GenAI ($DEFAULT_MODEL) usando $keyType...")
        val start = System.currentTimeMillis()
        return@withContext try {
            val response = executePrompt("Hola")
            val latency = System.currentTimeMillis() - start
            AppLogger.success("Gemini", "Conexión con Gemini verificada OK ($keyType). Latencia: ${latency}ms")
            Pair(response.isNotBlank(), latency)
        } catch (e: Exception) {
            AppLogger.error("Gemini", "Fallo al verificar conexión con Gemini: ${e.message}")
            Pair(false, 0L)
        }
    }

    // Flujo con Streaming SSE continuo y cancelable en tiempo real (Barge-In)
    fun streamMessage(
        history: List<Pair<String, String>>,
        userMessage: String
    ): Flow<String> = flow {
        val cleanKey = sanitizeApiKey(apiKey)
        if (cleanKey.isBlank()) {
            val err = "API Key de Gemini no configurada. Ingresa tu nueva clave 'AQ...' en .env o en el panel."
            AppLogger.error("Gemini", err)
            throw IllegalStateException(err)
        }

        val payload = buildPayload(userMessage, history)

        AppLogger.info("Gemini", "Iniciando streaming SSE con Google GenAI ($DEFAULT_MODEL)...")

        val response = executeWithEndpointFallback("streamGenerateContent?alt=sse", payload)

        if (!response.isSuccessful) {
            val errBody = response.body?.string() ?: ""
            val code = response.code
            response.close()
            logAuthErrorHint(code, errBody)
            val err = "Error HTTP $code en stream GenAI: $errBody"
            AppLogger.error("Gemini", err)
            throw Exception(err)
        }

        val responseBody = response.body ?: throw Exception("Cuerpo de respuesta vacío")

        try {
            BufferedReader(InputStreamReader(responseBody.byteStream(), Charsets.UTF_8)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    currentCoroutineContext().ensureActive()

                    val currentLine = line?.trim() ?: continue
                    if (currentLine.startsWith("data:")) {
                        val jsonStr = currentLine.removePrefix("data:").trim()
                        if (jsonStr.isNotBlank()) {
                            val chunks = try {
                                extractCandidateParts(JSONObject(jsonStr), "stream")
                            } catch (_: Exception) {
                                // Fragmento parcial de metadatos SSE
                                emptyList()
                            }
                            for (chunkText in chunks) {
                                emit(chunkText)
                            }
                        }
                    }
                }
            }
        } finally {
            responseBody.close()
            response.close()
            AppLogger.info("Gemini", "Stream SSE cerrado")
        }
    }.flowOn(Dispatchers.IO)

    // Llamada tradicional bloqueante (Fallback)
    suspend fun sendMessage(history: List<Pair<String, String>>, userMessage: String): String = withContext(Dispatchers.IO) {
        AppLogger.info("Gemini", "Enviando mensaje a Gemini (bloqueante): \"$userMessage\"")
        return@withContext executePrompt(userMessage, history)
    }

    /**
     * Extractor estructurado JSON para el Módulo de Chat (Orquestado por Jev).
     * Envía un prompt estricto a Gemini solicitando una respuesta JSON con dos elementos:
     * { "destinatario": "...", "mensaje": "..." }
     */
    suspend fun extraerDestinatarioYMensajeChat(
        userText: String,
        contactosDisponibles: List<String> = emptyList()
    ): Pair<String, String>? = withContext(Dispatchers.IO) {
        val cleanKey = sanitizeApiKey(apiKey)
        if (cleanKey.isBlank()) {
            AppLogger.warn("Gemini", "No hay API Key para extraer JSON de chat con Gemini")
            return@withContext null
        }

        val contactosHint = if (contactosDisponibles.isNotEmpty()) {
            "Contactos registrados disponibles: ${contactosDisponibles.joinToString(", ")}. Si el nombre mencionado coincide o se parece a uno de la lista, usa ese nombre exacto."
        } else {
            ""
        }

        val promptExtractor = """
            Eres un extractor de datos para el módulo de mensajería del robot SARA.
            Analiza la siguiente frase del usuario y extrae únicamente DOS elementos en formato JSON estricto:
            1. "destinatario": el nombre de la persona o familiar a quien va dirigido el mensaje (solo el nombre, sin preposiciones como "a"). Si no se menciona, deja "".
            2. "mensaje": el contenido limpio del mensaje que se debe enviar. Si no se especifica mensaje, deja "".

            $contactosHint

            Responde ÚNICAMENTE con un objeto JSON válido con esta estructura exacta, sin texto adicional ni markdown:
            {"destinatario": "...", "mensaje": "..."}

            Frase del usuario: "$userText"
        """.trimIndent()

        val payload = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", promptExtractor)))
            }))
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("temperature", 0.1)
            })
        }

        return@withContext try {
            AppLogger.info("Gemini", "Solicitando extracción JSON {destinatario, mensaje} para chat...")
            executeWithEndpointFallback("generateContent", payload).use { response ->
                if (!response.isSuccessful) {
                    val errBody = response.body?.string() ?: ""
                    logAuthErrorHint(response.code, errBody)
                    AppLogger.error("Gemini", "Error HTTP ${response.code} extrayendo JSON de chat: $errBody")
                    return@withContext null
                }

                val body = response.body?.string() ?: return@withContext null
                val json = JSONObject(body)
                val rawText = json.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .optString("text", "")
                    .trim()

                val cleanJsonText = rawText
                    .removePrefix("```json")
                    .removePrefix("```")
                    .removeSuffix("```")
                    .trim()

                val parsedJson = JSONObject(cleanJsonText)
                val destinatario = parsedJson.optString("destinatario", "").trim()
                val mensaje = parsedJson.optString("mensaje", "").trim()

                AppLogger.success("Gemini", "JSON de chat recibido: {\"destinatario\": \"$destinatario\", \"mensaje\": \"$mensaje\"}")
                Pair(destinatario, mensaje)
            }
        } catch (e: Exception) {
            AppLogger.error("Gemini", "Error parseando JSON de chat desde Gemini: ${e.message}")
            null
        }
    }

    private fun buildPayload(message: String, history: List<Pair<String, String>>): JSONObject {
        val contentsArray = JSONArray()

        for ((role, text) in history) {
            val roleFormatted = if (role == "user") "user" else "model"
            contentsArray.put(JSONObject().apply {
                put("role", roleFormatted)
                put("parts", JSONArray().put(JSONObject().put("text", text)))
            })
        }

        contentsArray.put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().put(JSONObject().put("text", message)))
        })

        val toolsArray = JSONArray().apply {
            put(JSONObject().apply {
                put("functionDeclarations", JSONArray().apply {
                    put(JSONObject().apply {
                        put("name", "controlar_multimedia")
                        put("description", "Reproduce música, pausa o busca canciones según la petición del usuario.")
                        put("parameters", JSONObject().apply {
                            put("type", "OBJECT")
                            put("properties", JSONObject().apply {
                                put("accion", JSONObject().apply {
                                    put("type", "STRING")
                                    put("enum", JSONArray().put("reproducir").put("pausar").put("detener").put("reanudar"))
                                    put("description", "Acción a realizar sobre la música")
                                })
                                put("query", JSONObject().apply {
                                    put("type", "STRING")
                                    put("description", "Nombre de la canción, artista o género a buscar")
                                })
                            })
                            put("required", JSONArray().put("accion"))
                        })
                    })
                    put(JSONObject().apply {
                        put("name", "enviar_mensaje_familiar")
                        put("description", "Envía un mensaje privado a un familiar o contacto de emergencia cuando el paciente lo solicita.")
                        put("parameters", JSONObject().apply {
                            put("type", "OBJECT")
                            put("properties", JSONObject().apply {
                                put("destinatario", JSONObject().apply {
                                    put("type", "STRING")
                                    put("description", "Nombre del familiar o contacto (ej. Claudia, Pedro)")
                                })
                                put("mensaje", JSONObject().apply {
                                    put("type", "STRING")
                                    put("description", "Texto del mensaje a enviar")
                                })
                            })
                            put("required", JSONArray().put("destinatario").put("mensaje"))
                        })
                    })
                    put(JSONObject().apply {
                        put("name", "crear_recordatorio")
                        put("description", "Crea y almacena un recordatorio o alarma clínica en la base de datos cuando el usuario o paciente lo solicita.")
                        put("parameters", JSONObject().apply {
                            put("type", "OBJECT")
                            put("properties", JSONObject().apply {
                                put("descripcion", JSONObject().apply {
                                    put("type", "STRING")
                                    put("description", "Motivo o texto del recordatorio (ej. Tomar paracetamol, Control médico)")
                                })
                                put("fecha", JSONObject().apply {
                                    put("type", "STRING")
                                    put("description", "Fecha en formato YYYY-MM-DD (ej. 2026-11-26). Si es para hoy usar la fecha actual; si es para mañana, el día siguiente.")
                                })
                                put("hora", JSONObject().apply {
                                    put("type", "STRING")
                                    put("description", "Hora del recordatorio en formato 24 horas HH:mm (ej. 15:30, 09:00, 20:00)")
                                })
                            })
                            put("required", JSONArray().put("descripcion").put("hora"))
                        })
                    })
                    put(JSONObject().apply {
                        put("name", "mover_robot")
                        put("description", "Desplaza físicamente el robot hacia el usuario o en la dirección solicitada (seguir, avanzar, retroceder, girar o detener).")
                        put("parameters", JSONObject().apply {
                            put("type", "OBJECT")
                            put("properties", JSONObject().apply {
                                put("accion", JSONObject().apply {
                                    put("type", "STRING")
                                    put("enum", JSONArray().put("seguir").put("avanzar").put("izquierda").put("derecha").put("retroceder").put("detener").put("buscar"))
                                    put("description", "Acción motriz a ejecutar en el chasis Arduino")
                                })
                            })
                            put("required", JSONArray().put("accion"))
                        })
                    })
                })
            })
        }

        val currentDateTimeStr = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
        val systemPromptWithDate = "${SaraPrompt.SYSTEM_PROMPT}\n[Fecha y hora actual del sistema: $currentDateTimeStr]"

        return JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemPromptWithDate)))
            })
            put("contents", contentsArray)
            put("tools", toolsArray)
        }
    }

    /**
     * Cuando Jev detecta la intención CHAT_FAMILIAR, utiliza la API de Gemini para separar
     * con precisión el destinatario (para quién es el mensaje) y el contenido limpio del mensaje.
     */
    private fun executePrompt(message: String, history: List<Pair<String, String>> = emptyList()): String {
        val cleanKey = sanitizeApiKey(apiKey)
        if (cleanKey.isBlank()) {
            val err = "API Key de Gemini no configurada."
            AppLogger.error("Gemini", err)
            throw IllegalStateException(err)
        }

        val payload = buildPayload(message, history)

        executeWithEndpointFallback("generateContent", payload).use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string() ?: ""
                logAuthErrorHint(response.code, errBody)
                val err = "Error HTTP ${response.code} desde Google GenAI: $errBody"
                AppLogger.error("Gemini", err)
                throw Exception(err)
            }
            val body = response.body?.string() ?: ""
            val reply = extractCandidateParts(JSONObject(body), "respuesta").joinToString("")
            AppLogger.success("Gemini", "Respuesta recibida de Gemini: \"$reply\"")
            return reply
        }
    }
}
