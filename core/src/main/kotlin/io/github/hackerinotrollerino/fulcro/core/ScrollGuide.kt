package io.github.hackerinotrollerino.fulcro.core

class ScrollSource(val name: String, val about: String, val url: String)

/** Quello che c'è dietro l'area Instagram: gli studi e le app da cui vengono le idee. */
object ScrollGuide {
    val sources = listOf(
        ScrollSource("PNAS 2023", "280 persone per sei settimane con la pausa di one sec: il 36% delle aperture finisce in una rinuncia, e si prova ad aprire il 37% in meno. Non c'era un gruppo di confronto, e uno degli autori ha creato l'app.", "https://pmc.ncbi.nlm.nih.gov/articles/PMC9974409"),
        ScrollSource("CHI 2024", "1.039 persone, seguite più a lungo: si apre meno e con più intenzione. Se la pausa si toglie, l'effetto se ne va.", "https://doi.org/10.1145/3613904.3642370"),
        ScrollSource("Digital Addiction, 2022", "Esperimento con circa 2.000 persone: chi poteva darsi un limite ha usato i social 22 minuti al giorno in meno, per dodici settimane.", "https://www.nber.org/papers/w28936"),
    )

    val ideas = listOf(
        ScrollSource("one sec", "Il respiro prima di entrare, e la pausa che torna dopo qualche minuto.", "https://one-sec.app"),
        ScrollSource("ScreenZen", "Dire perché si entra, e qualcosa da fare al suo posto.", "https://www.screenzen.co"),
        ScrollSource("StayFree", "Il limite al giorno e quello per ogni volta che si entra.", "https://stayfreeapps.com"),
        ScrollSource("ActionDash", "Le ore in cui si usa di più, e il confronto fra settimane.", "https://www.androidauthority.com/action-launcher-actiondash-digital-wellbeing-1004062"),
        ScrollSource("Scrolless", "Contare il tempo che se ne va scorrendo.", "https://github.com/DuarteBarbosaDev/Scrolless"),
        ScrollSource("Opal", "Mettere insieme telefono, sonno e riposo.", "https://opalapp.com"),
    )
}
