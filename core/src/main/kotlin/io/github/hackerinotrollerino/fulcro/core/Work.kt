package io.github.hackerinotrollerino.fulcro.core

/** Quello che è stato fatto, senza contare quello che va oltre il richiesto. */
val SetRecord.counted get() = minOf(done, target)

/** Com'è una sessione, in una parola. */
enum class Load(val label: String) { LEGGERA("Leggera"), MEDIA("Media"), DURA("Dura") }

/**
 * Quanto lavoro c'è in un allenamento: i minuti sotto sforzo, senza i recuperi, che pesano di più quanto più l'esercizio è duro.
 * Il battito non c'entra: dipende da troppe altre cose, e farlo salire non deve mai convenire.
 */
@JvmInline
value class Work(val points: Double) {
    /** Quanto vale, fino a 1: una sessione dura intera. Oltre non si guadagna altro, e anche poco è meglio di niente. */
    val share get() = (points / FULL).coerceIn(LEAST, 1.0)
    val load get() = if (share < 0.45) Load.LEGGERA else if (share < 0.8) Load.MEDIA else Load.DURA

    companion object {
        /** Circa 35 minuti in un giorno di forza. */
        private const val FULL = 30.0
        private const val LEAST = 0.25
        /** "Molto duro" vale quanto "duro": arrivare al limite non paga. */
        private const val TOP_RPE = 15.0
        /** Quanto aggiunge ogni punto di sforzo oltre il previsto. Corregge, non decide: una leggera sentita dura vale al massimo un terzo in più. */
        private const val FELT = 1 / 18.0

        internal val Effort.rpe get() = when (this) { Effort.LEGGERO -> 9.0; Effort.MODERATO -> 12.0; Effort.IMPEGNATIVO -> 14.0; Effort.INTENSO -> TOP_RPE }

        /** Quanto vale un minuto. Il leggero pesa poco: tanta mobilità non fa una sessione dura. */
        private val Effort.weight get() = when (this) { Effort.LEGGERO -> 0.4; Effort.MODERATO -> 3.0; Effort.IMPEGNATIVO -> 4.5; Effort.INTENSO -> 5.0 }

        /** Lo stesso peso, per uno sforzo che sta in mezzo a due livelli. */
        private fun weight(rpe: Double): Double {
            val steps = Effort.entries.map { it.rpe to it.weight }
            val (below, above) = steps.zipWithNext().firstOrNull { (_, b) -> rpe <= b.first } ?: return steps.last().second
            return below.second + (above.second - below.second) * ((rpe - below.first) / (above.first - below.first)).coerceIn(0.0, 1.0)
        }

        /** Minuti di sessione che ne valgono uno sotto sforzo: anche in corsa si rallenta, e in una sessione dura fra una serie e l'altra si riposa. */
        private const val PAUSES = 35 * 5.0 / FULL

        /** Un allenamento fatto con un'altra app: se ne sanno solo la durata e più o meno lo sforzo. Trentacinque minuti di corsa valgono una sessione dura. */
        fun of(minutes: Int, rpe: Int) = Work(minutes * weight(rpe.toDouble()) / PAUSES)

        private fun points(e: Exercise, amount: Int) = e.dose.seconds(amount) / 60.0 * e.effort.weight

        /** Quello che promette il programma. */
        fun of(plan: Plan.Session) = Work(plan.items.sumOf { it.sets * points(it.exercise, it.target) })

        /**
         * Quello che è stato fatto, mai oltre il richiesto. Con [felt] uno sforzo dichiarato più alto del previsto aggiunge valore;
         * uno più basso non ne toglie, così chi finisce il programma prende almeno quello che era stato promesso.
         */
        fun of(sets: List<SetRecord>, felt: Boolean = true) = Work(sets.sumOf { s ->
            val e = Catalog.find(s.exerciseId) ?: return@sumOf 0.0
            val extra = s.rpe?.takeIf { felt && !s.overLimit }?.let { it.toDouble().coerceAtMost(TOP_RPE) - e.effort.rpe } ?: 0.0
            points(e, s.counted) * (1 + extra.coerceAtLeast(0.0) * FELT)
        })
    }
}
