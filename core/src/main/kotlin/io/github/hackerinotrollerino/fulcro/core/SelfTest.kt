package io.github.hackerinotrollerino.fulcro.core

data class TestAnswer(val label: String, val score: Int)
data class TestStep(val area: Area, val exerciseId: String, val title: String, val how: String, val answers: List<TestAnswer>)

/** Autovalutazione iniziale. Nessuna prova al massimo: conta quanto è facile, non quanto si riesce a fare. */
object SelfTest {
    private fun ease(easy: String, middle: String, hard: String) = listOf(TestAnswer(easy, 90), TestAnswer(middle, 50), TestAnswer(hard, 15))

    val steps = listOf(
        TestStep(Area.POSTURA, "angeli_muro", "Testa al muro", "Piedi un passo avanti, sedere e schiena appoggiati al muro, sguardo dritto. La nuca tocca il muro?",
            ease("Sì, senza sforzo", "Solo spingendo", "No, resta staccata")),
        TestStep(Area.MOBILITA, "libro_aperto", "Apertura del busto", "Sdraiato su un fianco, apri il braccio verso l'altro lato. Fin dove arrivi senza forzare?",
            ease("Vicino a terra", "A metà", "Poco, tira subito")),
        TestStep(Area.TRAZIONE, "rematore_elastico", "Schiena a fine giornata", "Quanto spesso senti la parte alta della schiena stanca o curva?",
            ease("Quasi mai", "A volte", "Quasi ogni giorno")),
        TestStep(Area.CORE, "dead_bug", "Controllo del busto", "Fai 6 dead bug lenti. La zona lombare resta appoggiata a terra?",
            ease("Sempre", "Quasi sempre", "Si stacca o fa fastidio")),
        TestStep(Area.GAMBE, "alzata_sedia", "Alzarsi dalla sedia", "Alzati e siediti 5 volte a ritmo comodo, senza mani. Com'è andata?",
            ease("Facile", "Le gambe lavorano", "Faticoso o con le mani")),
        TestStep(Area.SPINTA, "piegamenti_muro", "Spinta al muro", "Fai 8 piegamenti al muro a ritmo comodo. Com'è andata?",
            ease("Facile", "Un po' duro", "Duro o non finiti")),
        TestStep(Area.EQUILIBRIO, "equilibrio", "Una gamba sola", "Vicino al muro, resta su una gamba. Quanto resisti tranquillo sul lato più debole?",
            ease("Più di 25 secondi", "Tra 10 e 25", "Meno di 10")),
        TestStep(Area.FIATO, "marcia", "Marcia e parola", "Marcia sul posto per 2 minuti a ritmo comodo. Riesci a parlare?",
            ease("Frasi intere", "Frasi brevi", "Solo poche parole")),
    )
}
