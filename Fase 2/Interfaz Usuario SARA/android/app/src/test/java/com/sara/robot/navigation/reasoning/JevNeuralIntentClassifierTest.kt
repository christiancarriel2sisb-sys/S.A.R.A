package com.sara.robot.navigation.reasoning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JevNeuralIntentClassifierTest {

    @Test
    fun followPhrases_routeLocallyToMovimientoRostro() {
        val phrases = listOf(
            "Sara sígueme",
            "sígueme por favor",
            "ven a seguirme",
            "ven conmigo",
            "acompáñame",
            "avanza hacia mí",
            "retrocede un poco"
        )
        for (phrase in phrases) {
            val prediction = JevNeuralIntentClassifier.predict(phrase)
            assertEquals("Expected MOVIMIENTO_ROSTRO for '$phrase'", JevIntentModule.MOVIMIENTO_ROSTRO, prediction.winningModule)
            assertTrue("Expected local 0-token execution for '$phrase' (conf=${prediction.confidence})", prediction.shouldExecuteLocallyZeroTokens)
        }
    }

    @Test
    fun musicResume_doesNotStealMovement() {
        val prediction = JevNeuralIntentClassifier.predict("continua la musica")
        assertEquals(JevIntentModule.MUSICA_PAUSA_QUITAR, prediction.winningModule)
        assertTrue(prediction.shouldExecuteLocallyZeroTokens)
    }
}
