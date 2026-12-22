package io.github.hackerinotrollerino.fulcro.core

/** Le frasi della voce guida: quello che a terra, con lo schermo lontano, non si riesce a leggere. */
object Coach {
    private fun what(r: SessionRunner) = "${r.item.exercise.name}, ${r.item.exercise.dose.label(r.state.target, true)}"

    /** Alla partenza e a ogni cambio di fase. */
    fun phase(r: SessionRunner): String = when (r.state.phase) {
        Phase.PRONTO -> if (r.state.set == 1) "${what(r)}. Quando vuoi." else "Serie ${r.state.set} di ${r.item.sets}. Quando vuoi."
        Phase.SERIE -> if (r.item.exercise.dose is Dose.Seconds) "Mettiti in posizione." else "Via!"
        Phase.RECUPERO -> if (r.state.set == 1) "Recupero. Poi ${what(r)}." else "Recupero."
        Phase.FERMO -> "Fermati e siediti. Respira lento."
        Phase.FINE -> "Sessione finita. Ottimo lavoro."
    }

    /** Nelle serie a tempo, quando inizia un nuovo momento. */
    fun step(step: Step): String? = when (step) { Step.PREPARATI -> null; Step.TIENI -> "Via!"; Step.CAMBIA -> "Cambia lato." }
}
