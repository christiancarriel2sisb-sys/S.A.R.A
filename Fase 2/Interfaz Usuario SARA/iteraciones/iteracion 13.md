# Iteración 13: Módulo de Estimulación Cognitiva (5 Minijuegos) y Detección Longitudinal de Progreso / Deterioro

**Proyecto:** S.A.R.A - Sistema Asistente Robótico de Apoyo  
**Autor de la Petición:** Christian Carriel  
**Fecha:** Noviembre 2026 (Fase 2)  
**Estado:** COMPLETADO Y COMPILADO  

---

## 1. Implementación de los 5 Minijuegos Clínicos (`CognitiveContentBank.kt` & `CognitiveGameScreen.kt`)

Siguiendo las reglas y puntajes de `juegos_de_estimulaci_n_cognitiva_sara.md`:
1. **Trivia de Época (`SEMANTIC`):** Límite 20s, 3 opciones, 1 pista opcional (`+100` directo, `+60` con pista, bono `<7s`, tope 100).
2. **¿Quién Soy? (`DEDUCTIVE`):** Hasta 3 pistas progresivas cada 15s (`+100` en 1.ª, `+70` en 2.ª, `+40` en 3.ª).
3. **Verdadero o Falso (`PROCESSING`):** Rondas rápidas de 10s (`+100` si `<4s`, `+75` si `4-10s`).
4. **Completar la Canción (`VERBAL`):** 15s de evocación libre (`+100`) o apoyo con 2 opciones (`+50`).
5. **¿Qué Pasó Primero? (`TEMPORAL`):** 25s para ordenar cronológicamente 3 eventos (`+100` exacto, `+40` parcial).

- **Voz y Latencia Real:** Sara lee cada pregunta por Android TTS y el cronómetro de latencia (`avg_latency_ms`) inicia justo al terminar de hablar (`onAllSpeakingComplete`), aceptando respuestas por **voz** (`SpeechRecognizer`) o **toque**.

---

## 2. Persistencia SQLite Room v5 y Regla de Alerta Temprana (`CognitiveAnalyticsRepository.kt`)

- Se actualizaron `JuegoEntity` y `HistorialEstimulacionEntity` (`version = 5`) incorporando `domain_tag`, `normalized_score` ($0.0 - 100.0$), `avg_latency_ms`, `hints_used` y `timestamp`.
- **Análisis Longitudinal:**
  - **Línea Base:** Promedio de las primeras 3 sesiones en cada dominio.
  - **Promedio Móvil:** Promedio de las últimas 3 sesiones en ese dominio.
  - **Regla de Alerta Temprana:** Si el promedio móvil cae **$\ge 15\%$** respecto a la línea base, se activa `ALERTA_DETERIORO` en el log independiente `ESTIMULACION` (`AppLogger.kt`) y en el Panel de Administrador.

---

## 3. Integración Multirrol y Red Neuronal Jev

- **Red Neuronal Jev (`JevNeuralIntentClassifier.kt` & `SaraViewModel.kt`):** Se agregó la 6.ª clase `ESTIMULACION_COGNITIVA` para que el paciente pueda iniciar cualquier juego hablando directo con Sara a **0 tokens**.
- **Perfil Administrador (`AdminDashboardScreen.kt`):** Nueva pestaña **"Estimulación"** en la barra lateral con buscador de pacientes, semáforo por los 5 dominios y exportación de informe clínico en `.md`.
- **Perfil Desarrollador (`SaraScreen.kt` & `MainActivity.kt`):** Acceso directo al módulo mediante el ícono de control de juegos (`🎮`) y botón `"Simular Historial"` para testear la alerta del 15%.
