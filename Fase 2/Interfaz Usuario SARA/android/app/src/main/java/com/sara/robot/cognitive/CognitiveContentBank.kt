package com.sara.robot.cognitive

/**
 * Los 5 minijuegos oficiales de Estimulación Cognitiva del Robot S.A.R.A.
 */
enum class CognitiveGameType(
    val gameId: Long,
    val title: String,
    val domainTag: String,
    val domainName: String,
    val timeLimitSec: Int,
    val description: String,
    val accentColorHex: Long
) {
    TRIVIA_EPOCA(
        gameId = 1L,
        title = "Trivia de Época",
        domainTag = "SEMANTIC",
        domainName = "Memoria Semántica y Retrógrada",
        timeLimitSec = 20,
        description = "Preguntas de cultura general y décadas pasadas (1950–1990) con 3 opciones y 1 pista opcional.",
        accentColorHex = 0xFF00F0FF
    ),
    QUIEN_SOY(
        gameId = 2L,
        title = "¿Quién Soy?",
        domainTag = "DEDUCTIVE",
        domainName = "Razonamiento Deductivo y Asociativo",
        timeLimitSec = 15,
        description = "Adivina el personaje, objeto o animal usando hasta 3 pistas progresivas.",
        accentColorHex = 0xFF8A7DFF
    ),
    VERDADERO_O_FALSO(
        gameId = 3L,
        title = "Verdadero o Falso",
        domainTag = "PROCESSING",
        domainName = "Velocidad de Procesamiento y Control Inhibitorio",
        timeLimitSec = 10,
        description = "Rondas rápidas de 10 segundos para evaluar comprensión verbal y freno de impulsos.",
        accentColorHex = 0xFF2ED573
    ),
    COMPLETAR_CANCION(
        gameId = 4L,
        title = "Completar la Canción",
        domainTag = "VERBAL",
        domainName = "Memoria Musical y Evocación Verbal",
        timeLimitSec = 15,
        description = "Completa frases de canciones tradicionales, boleros o folclore con apoyo de 2 opciones si hace falta.",
        accentColorHex = 0xFFFFD32A
    ),
    QUE_PASO_PRIMERO(
        gameId = 5L,
        title = "¿Qué Pasó Primero?",
        domainTag = "TEMPORAL",
        domainName = "Memoria Episódica y Orientación Temporal",
        timeLimitSec = 25,
        description = "Ordena cronológicamente 3 eventos cotidianos o hitos históricos en 25 segundos.",
        accentColorHex = 0xFFFF6B81
    );

    companion object {
        fun fromDomainTag(tag: String): CognitiveGameType? =
            entries.firstOrNull { it.domainTag.equals(tag, ignoreCase = true) }

        fun fromGameId(id: Long): CognitiveGameType? =
            entries.firstOrNull { it.gameId == id }
    }
}

data class TriviaItem(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val hint: String
)

data class QuienSoyItem(
    val clues: List<String>, // 3 pistas ordenadas de más abstracta a más evidente
    val answer: String,
    val acceptedAliases: List<String>,
    val quickOptions: List<String> // Opciones en pantalla táctil para accesibilidad
)

data class VerdaderoFalsoItem(
    val statement: String,
    val isTrue: Boolean
)

data class CompletarCancionItem(
    val songTitle: String,
    val promptLine: String,       // Verso recitado antes del remate
    val missingPhrase: String,    // Remate esperado en evocación libre
    val acceptedKeywords: List<String>,
    val helpOptions: List<String>, // 2 opciones si solicita ayuda
    val correctHelpIndex: Int
)

data class QuePasoPrimeroItem(
    val contextTitle: String,
    val stepsInCorrectOrder: List<String> // 3 pasos en orden cronológico real [0, 1, 2]
)

/**
 * Banco local de contenidos (0 tokens, 100% offline) diseñado para adultos mayores en Chile/Latinoamérica.
 */
object CognitiveContentBank {

    val triviaItems = listOf(
        TriviaItem(
            question = "¿En qué año el hombre llegó por primera vez a la Luna en la misión Apolo 11?",
            options = listOf("1969", "1958", "1975"),
            correctIndex = 0,
            hint = "Ocurrió al final de la década de 1960, con Neil Armstrong."
        ),
        TriviaItem(
            question = "¿En qué país se jugó el Mundial de Fútbol de 1962?",
            options = listOf("Argentina", "Chile", "Brasil"),
            correctIndex = 1,
            hint = "Se recuerda por el famoso lema 'Porque no tenemos nada, queremos hacerlo todo'."
        ),
        TriviaItem(
            question = "¿Cuál de estas cantautoras chilenas compuso 'Gracias a la vida'?",
            options = listOf("Gabriela Mistral", "Violeta Parra", "Palmenia Pizarro"),
            correctIndex = 1,
            hint = "También era famosa por sus arpilleras y la carpa de La Reina."
        ),
        TriviaItem(
            question = "¿Qué objeto se usaba en los años 70 y 80 para escuchar música en cinta magnética?",
            options = listOf("Cassette", "Disquete", "USB"),
            correctIndex = 0,
            hint = "A veces había que rebobinarlo con un lápiz pasta."
        ),
        TriviaItem(
            question = "¿Qué poeta chileno ganó el Premio Nobel de Literatura en 1971?",
            options = listOf("Nicanor Parra", "Pablo Neruda", "Vicente Huidobro"),
            correctIndex = 1,
            hint = "Escribió 'Veinte poemas de amor y una canción desesperada'."
        ),
        TriviaItem(
            question = "¿De qué color eran antiguamente las cabinas de teléfonos públicos más comunes?",
            options = listOf("Verdes o azules de Entel/CTC", "Moradas", "Naranjas fluorescentes"),
            correctIndex = 0,
            hint = "Funcionaban con fichas o monedas en las esquinas de las calles."
        ),
        TriviaItem(
            question = "¿Qué famoso programa chileno de televisión animaba Don Francisco los sábados?",
            options = listOf("Sábados Gigantes", "El Festival de la Una", "Jappening con Ja"),
            correctIndex = 0,
            hint = "Duraba muchas horas y tenía el famoso 'Chacal de la Trompeta'."
        )
    )

    val quienSoyItems = listOf(
        QuienSoyItem(
            clues = listOf(
                "Soy un invento cotidiano que ha acompañado a las familias en la mesa desde hace siglos.",
                "Me llenan con agua caliente y hojas secas para dar calor en la tarde.",
                "Tengo un asa para no quemarte y un pico por donde sirvo la bebida en las tazas."
            ),
            answer = "Tetera",
            acceptedAliases = listOf("tetera", "hervidor", "la tetera"),
            quickOptions = listOf("Tetera", "Sartén", "Refrigerador", "Radio")
        ),
        QuienSoyItem(
            clues = listOf(
                "Fui una mujer chilena reconocida en todo el mundo por mi amor a la enseñanza.",
                "Nací en el Valle del Elqui y escribí muchos poemas para niños.",
                "En 1945 recibí el Premio Nobel de Literatura y salgo en el billete de 5 mil pesos."
            ),
            answer = "Gabriela Mistral",
            acceptedAliases = listOf("gabriela mistral", "gabriela", "mistral"),
            quickOptions = listOf("Gabriela Mistral", "Violeta Parra", "Isabel Allende", "Marta Brunet")
        ),
        QuienSoyItem(
            clues = listOf(
                "Soy un animal doméstico conocido por mi lealtad hacia las personas.",
                "Tengo muy buen olfato y me encanta salir a caminar contigo.",
                "Muevo la cola cuando estás feliz y ladro para avisar si alguien llega."
            ),
            answer = "Perro",
            acceptedAliases = listOf("perro", "el perro", "perrito", "can"),
            quickOptions = listOf("Perro", "Gato", "Canario", "Caballo")
        ),
        QuienSoyItem(
            clues = listOf(
                "Soy un aparato que reúne a la familia en el living después de almorzar.",
                "Antes solo funcionaba con botones o perillas y una antena sobre el techo.",
                "Transmito noticias, teleseries y partidos de fútbol en blanco y negro o a color."
            ),
            answer = "Televisor",
            acceptedAliases = listOf("televisor", "tele", "television", "tv", "la tele"),
            quickOptions = listOf("Televisor", "Lavadora", "Teléfono", "Máquina de coser")
        ),
        QuienSoyItem(
            clues = listOf(
                "Soy una herramienta pequeña que casi siempre se guarda en un bolsillo o cartera.",
                "Estoy hecha de metal y tengo pequeños dientes en un borde.",
                "Sin mí no puedes abrir la puerta de entrada de tu casa."
            ),
            answer = "Llave",
            acceptedAliases = listOf("llave", "la llave", "llaves"),
            quickOptions = listOf("Llave", "Cuchara", "Peineta", "Moneda")
        )
    )

    val verdaderoFalsoItems = listOf(
        VerdaderoFalsoItem("El hielo se derrite cuando hace mucho frío.", false),
        VerdaderoFalsoItem("El sol sale por las mañanas y se oculta al atardecer.", true),
        VerdaderoFalsoItem("Un año tiene exactamente 12 meses.", true),
        VerdaderoFalsoItem("Los peces necesitan caminar sobre la tierra para respirar.", false),
        VerdaderoFalsoItem("El agua hierve cuando alcanza una temperatura muy alta.", true),
        VerdaderoFalsoItem("El mes de diciembre viene justo antes que noviembre.", false),
        VerdaderoFalsoItem("Las naranjas y los limones son frutas cítricas.", true),
        VerdaderoFalsoItem("El invierno en Chile suele ser más caluroso que el verano.", false),
        VerdaderoFalsoItem("Necesitamos dormir y descansar para recuperar energía.", true),
        VerdaderoFalsoItem("Un reloj sirve para medir la temperatura del cuerpo.", false)
    )

    val completarCancionItems = listOf(
        CompletarCancionItem(
            songTitle = "Gracias a la vida (Violeta Parra)",
            promptLine = "Gracias a la vida que me ha dado tanto, me dio dos luceros que cuando los...",
            missingPhrase = "abro",
            acceptedKeywords = listOf("abro", "abro perfecto"),
            helpOptions = listOf("abro", "cierro"),
            correctHelpIndex = 0
        ),
        CompletarCancionItem(
            songTitle = "Cielito Lindo",
            promptLine = "Canta y no llores, porque cantando se alegran, cielito lindo, los...",
            missingPhrase = "corazones",
            acceptedKeywords = listOf("corazones", "corazon"),
            helpOptions = listOf("corazones", "caminos"),
            correctHelpIndex = 0
        ),
        CompletarCancionItem(
            songTitle = "Si vas para Chile",
            promptLine = "Y verás cómo quieren en Chile al amigo cuando es...",
            missingPhrase = "forastero",
            acceptedKeywords = listOf("forastero", "extrangero", "extranjero"),
            helpOptions = listOf("forastero", "marinero"),
            correctHelpIndex = 0
        ),
        CompletarCancionItem(
            songTitle = "Bésame Mucho",
            promptLine = "Bésame, bésame mucho, como si fuera esta noche la última...",
            missingPhrase = "vez",
            acceptedKeywords = listOf("vez", "ultima vez"),
            helpOptions = listOf("vez", "luz"),
            correctHelpIndex = 0
        ),
        CompletarCancionItem(
            songTitle = "El Rey",
            promptLine = "Con dinero y sin dinero, yo hago siempre lo que quiero, y mi palabra es la...",
            missingPhrase = "ley",
            acceptedKeywords = listOf("ley", "la ley"),
            helpOptions = listOf("ley", "voz"),
            correctHelpIndex = 0
        )
    )

    val quePasoPrimeroItems = listOf(
        QuePasoPrimeroItem(
            contextTitle = "Preparar una taza de té",
            stepsInCorrectOrder = listOf(
                "Hervir el agua en la tetera",
                "Poner la bolsita de té y servir el agua caliente",
                "Revolver y beber el té tibio"
            )
        ),
        QuePasoPrimeroItem(
            contextTitle = "Rutina de la mañana",
            stepsInCorrectOrder = listOf(
                "Despertar y levantarse de la cama",
                "Lavarse la cara y tomar desayuno",
                "Tomar el medicamento de la mañana"
            )
        ),
        QuePasoPrimeroItem(
            contextTitle = "Ir de compras al almacén",
            stepsInCorrectOrder = listOf(
                "Hacer la lista y tomar la bolsa de compras",
                "Elegir el pan y la fruta en el almacén",
                "Pagar en la caja y regresar a casa"
            )
        ),
        QuePasoPrimeroItem(
            contextTitle = "Lavar la loza del almuerzo",
            stepsInCorrectOrder = listOf(
                "Retirar los restos de comida de los platos",
                "Enjabonar con esponja y lavar los platos",
                "Enjuagar con agua limpia y secar"
            )
        ),
        QuePasoPrimeroItem(
            contextTitle = "Plantar una flor en el jardín",
            stepsInCorrectOrder = listOf(
                "Hacer un hoyo en la tierra del macetero",
                "Colocar la semilla o plantita y cubrir con tierra",
                "Regar suavemente con agua"
            )
        )
    )
}
