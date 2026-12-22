package io.github.hackerinotrollerino.fulcro.core

/** [from] sono i secondi da cui vale la risposta, nelle prove col cronometro. */
data class TestAnswer(val label: String, val score: Int, val from: Int? = null)
data class TestStep(val area: Area, val exerciseId: String, val title: String, val how: String, val answers: List<TestAnswer>, val timed: Boolean = false) {
    /** La risposta che corrisponde al tempo misurato. */
    fun suggested(seconds: Int): TestAnswer? = answers.firstOrNull { it.from != null && seconds >= it.from }
}

/** Punto di partenza: decide da quale variante cominciare in ogni area. Ci si ferma quando la forma peggiora, non allo stremo. */
object SelfTest {
    private fun ease(easy: String, middle: String, hard: String) = listOf(TestAnswer(easy, 90), TestAnswer(middle, 50), TestAnswer(hard, 15))
    private fun seconds(low: Int, high: Int) =
        listOf(TestAnswer("$high secondi o più", 90, high), TestAnswer("Tra $low e ${high - 1}", 50, low), TestAnswer("Meno di $low", 15, 0))

    val steps = listOf(
        TestStep(Area.SPINTA, "piegamenti", "Flessioni", "Quante flessioni complete riesci a fare, corpo dritto e petto vicino a terra?",
            ease("10 o più", "Qualcuna, o sulle ginocchia", "Ancora nessuna")),
        TestStep(Area.CORE, "plank", "Plank", "Quanto tieni il plank prima che il bacino ceda?",
            seconds(15, 40), timed = true),
        TestStep(Area.GAMBE, "squat", "Squat", "Quanti squat fai di fila a ritmo regolare, talloni a terra?",
            ease("20 o più", "Tra 10 e 19", "Meno di 10")),
        TestStep(Area.TRAZIONE, "superman", "Superman", "Quanto resti con petto e gambe sollevati?",
            seconds(10, 30), timed = true),
        TestStep(Area.FIATO, "jumping_jack", "Jumping jack", "Fai un minuto di jumping jack. Com'è il fiato alla fine?",
            ease("Parlo quasi normale", "Solo frasi brevi", "Mi sono fermato prima"), timed = true),
        TestStep(Area.POSTURA, "angeli_muro", "Testa al muro", "Piedi un passo avanti, sedere e schiena appoggiati al muro, sguardo dritto. La nuca tocca il muro?",
            ease("Sì, senza sforzo", "Solo spingendo", "No, resta staccata")),
        TestStep(Area.MOBILITA, "libro_aperto", "Apertura del busto", "Sdraiato su un fianco, apri il braccio verso l'altro lato. Fin dove arrivi senza forzare?",
            ease("Vicino a terra", "A metà", "Poco, tira subito")),
        TestStep(Area.EQUILIBRIO, "equilibrio", "Una gamba sola", "Quanto resisti su una gamba, sul lato più debole?",
            seconds(10, 25), timed = true),
    )
}
