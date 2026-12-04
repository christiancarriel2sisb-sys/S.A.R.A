package com.sara.robot.core

import com.sara.robot.data.GeminiRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextUtilsTest {

    @Test
    fun stripMarkdown_removesAsterisksAndSpecialCharacters() {
        val input = "Hola **amigo**, este es un *ejemplo* con `código` y #título."
        val result = TextUtils.stripMarkdown(input)
        assertEquals("Hola amigo, este es un ejemplo con código y título.", result)
    }

    @Test
    fun splitSentences_dividesTextByPunctuation() {
        val input = "Hola Sara. ¿Cómo estás hoy? ¡Espero que muy bien!"
        val sentences = TextUtils.splitSentences(input)
        assertEquals(3, sentences.size)
        assertEquals("Hola Sara.", sentences[0])
        assertEquals("¿Cómo estás hoy?", sentences[1])
        assertEquals("¡Espero que muy bien!", sentences[2])
    }

    @Test
    fun saraPrompt_containsRequiredRules() {
        assertTrue(SaraPrompt.SYSTEM_PROMPT.contains("Sara"))
        assertTrue(SaraPrompt.SYSTEM_PROMPT.contains("médico especialista"))
        assertTrue(SaraPrompt.SYSTEM_PROMPT.contains("mover_robot"))
        assertTrue(SaraPrompt.SALUDO_INICIAL.isNotBlank())
    }

    @Test
    fun mensajeErrorGemini_distinguishesAuthAndNetworkFromVoiceMisunderstanding() {
        val authMsg = SaraPrompt.mensajeErrorGemini("Error HTTP 401 en stream GenAI: ACCESS_TOKEN_TYPE_UNSUPPORTED")
        val netMsg = SaraPrompt.mensajeErrorGemini("Unable to resolve host generativelanguage.googleapis.com")
        val quotaMsg = SaraPrompt.mensajeErrorGemini("Error HTTP 429 RESOURCE_EXHAUSTED")
        val genericMsg = SaraPrompt.mensajeErrorGemini("Unexpected JSON EOF")

        assertTrue(authMsg.contains("clave API"))
        assertTrue(netMsg.contains("internet"))
        assertTrue(quotaMsg.contains("límite"))
        assertEquals(SaraPrompt.MENSAJE_DISCULPA, genericMsg)
    }

    @Test
    fun geminiRepository_usesActiveModelAndRetriesOn404() {
        assertEquals("gemini-3.5-flash-lite", GeminiRepository.DEFAULT_MODEL)
        assertTrue(GeminiRepository.shouldFallbackModel(404))
        assertFalse(GeminiRepository.shouldFallbackModel(200))
        assertFalse(GeminiRepository.shouldFallbackModel(401))
    }
}

