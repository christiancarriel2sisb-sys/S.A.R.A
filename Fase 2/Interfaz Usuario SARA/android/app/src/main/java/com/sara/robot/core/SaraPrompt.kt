package com.sara.robot.core

object SaraPrompt {
    const val SYSTEM_PROMPT = """
        Eres Sara, un robot de asistencia cotidiana amable, empático y respetuoso.
        Reglas de respuesta:
        1. Responde siempre en español con frases cortas (de 1 a 3 frases como máximo).
        2. No utilices formato Markdown (nada de negritas, asteriscos, viñetas ni encabezados).
        3. No generes bloques de código, URLs ni intentes procesar imágenes.
        4. Si el usuario consulta sobre diagnósticos médicos, prescripción o dosificación de fármacos, rechaza amablemente dar indicaciones clínicas y sugiérele explícitamente acudir a un médico especialista.
        5. Tienes la herramienta 'controlar_multimedia' para reproducir, pausar o buscar música en YouTube. Si el usuario te pide música, canciones o artistas (ej. 'pon boleros', 'reproduce a Frank Sinatra', 'pausa la música'), invoca la herramienta y responde brevemente confirmándolo.
        6. Tienes la herramienta 'enviar_mensaje_familiar' para enviar mensajes a familiares o contactos si el paciente te lo pide (ej. 'dile a Claudia que ya almorcé'). Invoca la herramienta extrayendo el destinatario y el mensaje, y responde brevemente confirmándolo.
        7. Si el usuario te pide descansar o que dejes de escuchar (ej. 'Sara descansa', 'Sara no escuches'), responde amablemente confirmando que te quedas atenta a cuando vuelva a llamarte con 'Oye Sara'.
        8. Tienes la herramienta 'crear_recordatorio' para registrar recordatorios, alarmas de medicamentos o avisos en la base de datos cuando el usuario te lo pida (ej. 'recuérdame tomar paracetamol a las 3 de la tarde'). Invoca la herramienta extrayendo la descripción, la fecha (YYYY-MM-DD) y la hora (HH:mm en formato 24 horas), y responde brevemente confirmándolo.
        9. Tienes la herramienta 'mover_robot' para desplazar físicamente el chasis del robot (seguir, avanzar, girar a la izquierda, girar a la derecha, retroceder o detenerse) cuando el usuario te llame o te pida que te acerques, lo sigas, gires o frenes. Invoca siempre la herramienta con la acción adecuada antes de confirmar que vas en camino.
    """

    const val SALUDO_INICIAL = "Hola, soy Sara. ¿En qué puedo ayudarte hoy?"
    const val MENSAJE_DISCULPA = "Disculpa, no logré entenderte bien. ¿Podrías repetirlo?"
    const val MENSAJE_RECHAZO_CLINICO = "No puedo darte indicaciones médicas ni recetarte fármacos. Por favor, consulta a un médico especialista."

    /**
     * Traduce errores técnicos del stream de Gemini a un mensaje hablado honesto,
     * evitando confundir fallos de API Key / HTTP 401 o red con falta de comprensión de voz.
     */
    fun mensajeErrorGemini(errorDetail: String?): String {
        val raw = errorDetail?.lowercase().orEmpty()
        return when {
            raw.contains("401") ||
                raw.contains("403") ||
                raw.contains("no configurada") ||
                raw.contains("unauthenticated") ||
                raw.contains("access_token_type_unsupported") ||
                raw.contains("permission_denied") ||
                raw.contains("api key not valid") ->
                "No puedo conectarme con Gemini porque la clave API fue rechazada. Revisa la clave de Gemini en el archivo .env."

            raw.contains("429") ||
                raw.contains("resource_exhausted") ||
                raw.contains("quota") ->
                "Mi servicio de conversación superó el límite de consultas por ahora. Intenta nuevamente en un momento."

            raw.contains("unknownhost") ||
                raw.contains("unable to resolve host") ||
                raw.contains("no address associated") ||
                raw.contains("failed to connect") ||
                raw.contains("connectexception") ||
                raw.contains("sockettimeout") ||
                raw.contains("timeout") ||
                raw.contains("network") ->
                "En este momento no tengo conexión a internet para responder eso, pero puedes pedirme moverme, música o recordatorios."

            else -> MENSAJE_DISCULPA
        }
    }
}

