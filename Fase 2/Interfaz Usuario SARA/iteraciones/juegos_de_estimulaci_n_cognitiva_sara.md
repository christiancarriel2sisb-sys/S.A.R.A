# Módulo de Estimulación Cognitiva — Robot Sara

Este documento define las reglas, mecánicas, criterios de evaluación y métricas de almacenamiento para los 5 minijuegos diseñados para evaluar y monitorear la evolución cognitiva en adultos mayores.

---

## 1. Trivia de Época
* **Dominio Cognitivo:** Memoria Semántica y Retrógrada (`SEMANTIC`).
* **Objetivo:** Evaluar la preservación de recuerdos consolidados a largo plazo y la capacidad de recuperación de información cultural e histórica.

### Reglas
1. Sara formula una pregunta de cultura general, hitos históricos o vida cotidiana de décadas pasadas (1950–1990) con **3 opciones de respuesta** (por voz o pantalla táctil).
2. El paciente dispone de un límite de **20 segundos** por pregunta.
3. El paciente puede solicitar **1 pista contextual** si no recuerda la respuesta.

### Sistema de Puntuación (Base 100 por ítem)
| Resultado | Puntaje |
| :--- | :---: |
| Acierto directo (sin pista) | **+100 pts** |
| Acierto con pista | **+60 pts** |
| Bono por velocidad ($< 7\text{ segundos}$) | **+10 pts** *(tope máximo de 100 pts por sesión)* |
| Error o tiempo agotado | **0 pts** |

* **Indicador clínico:** Una caída sostenida en la precisión de recuerdos históricos consolidados o un aumento progresivo en la latencia de evocación sugiere deterioro en la memoria semántica.

---

## 2. ¿Quién Soy?
* **Dominio Cognitivo:** Razonamiento Deductivo y Memoria Asociativa (`DEDUCTIVE`).
* **Objetivo:** Medir la capacidad de abstracción, integración de atributos y deducción lógica a partir de información parcial.

### Reglas
1. Sara entrega hasta **3 pistas progresivas** (ordenadas desde lo más abstracto hasta lo más evidente) sobre un personaje histórico, objeto doméstico o animal.
2. El paciente puede intentar responder después de escuchar cada pista.
3. Se otorga un límite de **15 segundos** tras cada pista entregada.

### Sistema de Puntuación (Base 100 por ítem)
| Resultado | Puntaje |
| :--- | :---: |
| Acierto en la **1.ª pista** | **+100 pts** |
| Acierto en la **2.ª pista** | **+70 pts** |
| Acierto en la **3.ª pista** | **+40 pts** |
| Error tras la 3.ª pista o tiempo agotado | **0 pts** |

* **Indicador clínico:** La necesidad recurrente de llegar a la tercera pista evidencia pérdida en la capacidad de abstracción y asociación semántica.

---

## 3. Verdadero o Falso
* **Dominio Cognitivo:** Velocidad de Procesamiento, Atención Sostenida y Control Inhibitorio (`PROCESSING`).
* **Objetivo:** Evaluar la rapidez de comprensión verbal y la capacidad de frenar respuestas impulsivas ante enunciados engañosos.

### Reglas
1. Sara enuncia afirmaciones cortas de lógica cotidiana o conocimiento básico (ej. *"El hielo se derrite con el frío"*).
2. Rondas rápidas de **10 segundos** por enunciado.
3. El paciente debe responder únicamente **"Verdadero"** o **"Falso"**.

### Sistema de Puntuación (Base 100 por ítem)
| Resultado | Puntaje |
| :--- | :---: |
| Acierto en $< 4\text{ segundos}$ | **+100 pts** |
| Acierto entre $4\text{ s}$ y $10\text{ s}$ | **+75 pts** |
| Error (respuesta impulsiva) o tiempo agotado | **0 pts** |

* **Indicador clínico:** El incremento de errores en respuestas muy rápidas indica fallas en el control inhibitorio, mientras que el aumento general del tiempo de respuesta refleja enlentecimiento cognitivo.

---

## 4. Completar la Canción
* **Dominio Cognitivo:** Memoria Musical y Evocación Verbal (`VERBAL`).
* **Objetivo:** Estimular el acceso al léxico automático mediante el apoyo melódico y rítmico de canciones significativas de su generación.

### Reglas
1. Sara reproduce o recita un fragmento de una canción tradicional, bolero o folclore conocido, deteniéndose justo antes del remate de la frase.
2. El paciente tiene **15 segundos** para decir la palabra o frase faltante de forma libre.
3. Si no logra evocarla, Sara ofrece **2 opciones** para facilitar el reconocimiento.

### Sistema de Puntuación (Base 100 por ítem)
| Resultado | Puntaje |
| :--- | :---: |
| Evocación libre correcta | **+100 pts** |
| Acierto con opciones de ayuda | **+50 pts** |
| Error o tiempo agotado | **0 pts** |

* **Indicador clínico:** La dificultad para completar frases musicales altamente automatizadas es un marcador temprano de anomia o deterioro en la fluidez verbal.

---

## 5. ¿Qué Pasó Primero?
* **Dominio Cognitivo:** Memoria Episódica y Orientación Temporal (`TEMPORAL`).
* **Objetivo:** Evaluar la noción secuencial, la planificación lógica y la ubicación temporal de eventos cotidianos o históricos.

### Reglas
1. Sara presenta **2 o 3 eventos** en desorden (pueden ser hitos históricos conocidos o pasos de una rutina diaria, ej. *"Hervir el agua"*, *"Servir el té"*, *"Comprar las bolsas de té"*).
2. El paciente dispone de **25 segundos** para ordenar la secuencia cronológicamente.

### Sistema de Puntuación (Base 100 por ítem)
| Resultado | Puntaje |
| :--- | :---: |
| Secuencia 100% ordenada correctamente | **+100 pts** |
| Orden parcial (al menos 1 posición correcta en secuencias de 3 ítems) | **+40 pts** |
| Orden completamente invertido / incorrecto | **0 pts** |

* **Indicador clínico:** Errores frecuentes en secuencias cotidianas simples alertan sobre desorientación temporal y pérdida de memoria episódica/ejecutiva.

---

## Modelo de Registro y Análisis Longitudinal (SQLite / Room)

Para comparar el rendimiento entre distintos juegos y detectar evolución o deterioro sin sesgos, cada sesión debe normalizarse en una escala de **0.0 a 100.0** y registrarse con los siguientes atributos en la base de datos:

| Campo | Tipo SQLite | Descripción y Uso Clínico |
| :--- | :--- | :--- |
| `patient_id` | `INTEGER` | Identificador único del adulto mayor evaluado. |
| `domain_tag` | `TEXT` | Etiqueta del dominio (`SEMANTIC`, `DEDUCTIVE`, `PROCESSING`, `VERBAL`, `TEMPORAL`). |
| `normalized_score` | `REAL` | Promedio normalizado de la sesión ($0.0 - 100.0$) para graficar curvas de tendencia. |
| `avg_latency_ms` | `INTEGER` | Tiempo promedio de respuesta en milisegundos; detecta enlentecimiento antes de que caiga la precisión. |
| `hints_used` | `INTEGER` | Total de pistas o ayudas utilizadas; mide el nivel de compensación cognitiva requerido. |
| `timestamp` | `INTEGER` | Fecha y hora de la evaluación (Unix epoch) para análisis cronológico. |

### Regla de Alerta Temprana
Se establece un umbral de alerta clínica cuando el **promedio móvil de las últimas 3 sesiones** en un dominio específico cae un **$\ge 15\%$** respecto a la **línea base** del paciente (calculada con el promedio de sus primeras 3 sesiones en ese mismo juego).