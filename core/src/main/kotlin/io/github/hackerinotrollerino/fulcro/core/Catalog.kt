package io.github.hackerinotrollerino.fulcro.core

import io.github.hackerinotrollerino.fulcro.core.Area.*
import io.github.hackerinotrollerino.fulcro.core.Effort.*
import io.github.hackerinotrollerino.fulcro.core.Gear.*
import io.github.hackerinotrollerino.fulcro.core.Muscle.*
import io.github.hackerinotrollerino.fulcro.core.Muscle.SPALLE

/** L'id è anche il nome dell'animazione 3D. Nessun esercizio a pancia in giù, con salti o con pesi addosso. */
object Catalog {
    private const val ESPIRA_SFORZO = "Espira mentre fai lo sforzo, inspira mentre torni. Non trattenere mai il respiro."
    private const val RESPIRO_LIBERO = "Respira lento e regolare per tutto il tempo."

    val all: List<Exercise> = listOf(
        Exercise(
            "respirazione", "Respirazione diaframmatica", RESPIRO, LEGGERO, setOf(ADDOME), gear = setOf(TAPPETINO),
            dose = Dose.Reps(6, 10, secondsPerRep = 8),
            steps = listOf("Sdraiati sulla schiena con le ginocchia piegate.", "Metti una mano sul petto e una sulla pancia.", "Inspira dal naso gonfiando la pancia.", "Espira piano dalla bocca."),
            breathing = "Inspira per 3 secondi, espira per 5. Senza pause forzate.",
            mistakes = listOf("Alzare le spalle", "Gonfiare solo il petto"),
        ),
        Exercise(
            "mento_indietro", "Mento indietro", POSTURA, LEGGERO, setOf(COLLO), setOf(DORSO_ALTO), setOf(SEDIA),
            Dose.Reps(8, 12, secondsPerRep = 5),
            listOf("Siediti dritto, sguardo avanti.", "Porta il mento indietro, come per fare il doppio mento.", "Resta 2 secondi e rilascia."),
            RESPIRO_LIBERO, listOf("Abbassare la testa", "Spingere con forza"),
        ),
        Exercise(
            "angeli_muro", "Angeli al muro", POSTURA, LEGGERO, setOf(DORSO_ALTO), setOf(SPALLE), setOf(MURO),
            Dose.Reps(6, 10, secondsPerRep = 6),
            listOf("Schiena e testa al muro, piedi un passo avanti.", "Braccia a W, gomiti piegati.", "Fai scorrere le braccia in alto fin dove resti comodo.", "Torna giù stringendo le scapole."),
            ESPIRA_SFORZO, listOf("Inarcare la zona lombare", "Forzare oltre il punto in cui tira la pelle del petto"),
        ),
        Exercise(
            "estensione_dorsale", "Estensione dorsale sulla sedia", POSTURA, LEGGERO, setOf(DORSO_ALTO), setOf(PETTO), setOf(SEDIA),
            Dose.Reps(6, 10, secondsPerRep = 6),
            listOf("Siediti con lo schienale a metà schiena.", "Sostieni la testa con le mani.", "Apriti all'indietro sopra lo schienale, poco alla volta.", "Torna dritto."),
            "Inspira mentre ti apri, espira mentre torni.", listOf("Piegare la zona lombare invece del dorso", "Tirare il collo con le mani"),
        ),
        Exercise(
            "apertura_petto", "Apertura del petto al muro", POSTURA, LEGGERO, setOf(PETTO), setOf(SPALLE), setOf(MURO),
            Dose.Seconds(20, 30, perSide = true),
            listOf("Avambraccio al muro, gomito all'altezza della spalla.", "Fai un piccolo passo avanti.", "Ruota piano il busto dalla parte opposta finché senti tirare dolcemente."),
            RESPIRO_LIBERO, listOf("Cercare il dolore", "Alzare la spalla verso l'orecchio"),
        ),
        Exercise(
            "apertura_elastico", "Aperture con elastico", POSTURA, LEGGERO, setOf(DORSO_ALTO), setOf(SPALLE), setOf(ELASTICO),
            Dose.Reps(8, 15),
            listOf("In piedi, elastico davanti al petto a braccia quasi tese.", "Apri le braccia stringendo le scapole.", "Torna piano, senza farti tirare."),
            ESPIRA_SFORZO, listOf("Alzare le spalle", "Usare un elastico troppo duro"),
        ),
        Exercise(
            "libro_aperto", "Libro aperto", MOBILITA, LEGGERO, setOf(DORSO_ALTO), setOf(PETTO, OBLIQUI), setOf(TAPPETINO),
            Dose.Reps(5, 8, perSide = true, secondsPerRep = 6),
            listOf("Sdraiati su un fianco, ginocchia piegate, braccia tese davanti.", "Apri il braccio di sopra verso l'altro lato seguendolo con lo sguardo.", "Fermati dove resti comodo e richiudi."),
            "Espira mentre apri, inspira mentre chiudi.", listOf("Staccare le ginocchia tra loro", "Forzare la spalla a terra"),
        ),
        Exercise(
            "gatto_mucca", "Gatto e mucca", MOBILITA, LEGGERO, setOf(LOMBARI, DORSO_ALTO), setOf(ADDOME), setOf(TAPPETINO),
            Dose.Reps(6, 10, secondsPerRep = 6),
            listOf("A quattro zampe, mani sotto le spalle.", "Arrotonda la schiena verso l'alto.", "Poi abbassa la pancia e apri il petto."),
            "Espira mentre arrotondi, inspira mentre apri.", listOf("Piegare i gomiti", "Muoversi di scatto"),
        ),
        Exercise(
            "flessori_anca", "Allungamento dei flessori dell'anca", MOBILITA, LEGGERO, setOf(FLESSORI_ANCA), setOf(QUADRICIPITI), setOf(TAPPETINO),
            Dose.Seconds(20, 30, perSide = true),
            listOf("Un ginocchio a terra, l'altro piede avanti.", "Busto dritto, stringi il gluteo della gamba dietro.", "Sposta appena il bacino in avanti."),
            RESPIRO_LIBERO, listOf("Inarcare la schiena", "Ginocchio a terra senza appoggio morbido"),
        ),
        Exercise(
            "dead_bug", "Dead bug", CORE, LEGGERO, setOf(ADDOME), setOf(FLESSORI_ANCA), setOf(TAPPETINO),
            Dose.Reps(5, 10, perSide = true),
            listOf("Sulla schiena, braccia verso il soffitto, ginocchia sopra le anche.", "Allunga braccio e gamba opposti.", "Torna al centro e cambia lato."),
            ESPIRA_SFORZO, listOf("Staccare la zona lombare da terra", "Andare veloce"),
        ),
        Exercise(
            "bird_dog", "Bird dog", CORE, LEGGERO, setOf(LOMBARI), setOf(GLUTEI, SPALLE), setOf(TAPPETINO),
            Dose.Reps(5, 10, perSide = true, secondsPerRep = 5),
            listOf("A quattro zampe, schiena piatta.", "Allunga un braccio e la gamba opposta.", "Fermati un attimo in linea e torna."),
            ESPIRA_SFORZO, listOf("Ruotare il bacino", "Alzare la gamba oltre la schiena"),
        ),
        Exercise(
            "plank_ginocchia", "Plank sulle ginocchia", CORE, MODERATO, setOf(ADDOME), setOf(OBLIQUI, SPALLE), setOf(TAPPETINO),
            Dose.Seconds(10, 20),
            listOf("Avambracci e ginocchia a terra.", "Corpo dritto dalla testa alle ginocchia.", "Tieni parlando o contando ad alta voce."),
            "Conta ad alta voce: se non riesci a parlare, fermati.", listOf("Trattenere il respiro", "Far cadere il bacino"),
            easier = "bird_dog", static = true,
        ),
        Exercise(
            "ponte", "Ponte per i glutei", GAMBE, LEGGERO, setOf(GLUTEI), setOf(FEMORALI, LOMBARI), setOf(TAPPETINO),
            Dose.Reps(8, 15),
            listOf("Sulla schiena, piedi a terra vicino ai glutei.", "Solleva il bacino spingendo sui talloni.", "Fermati con ginocchia, anche e spalle in linea e scendi piano."),
            ESPIRA_SFORZO, listOf("Inarcare la zona lombare", "Spingere sul collo"),
        ),
        Exercise(
            "alzata_sedia", "Alzata dalla sedia", GAMBE, LEGGERO, setOf(QUADRICIPITI, GLUTEI), setOf(FEMORALI), setOf(SEDIA),
            Dose.Reps(6, 12),
            listOf("Siediti a metà sedia, piedi sotto le ginocchia.", "Inclina il busto e alzati.", "Torna a sederti lentamente."),
            ESPIRA_SFORZO, listOf("Lasciarsi cadere sulla sedia", "Ginocchia che cedono verso l'interno"),
        ),
        Exercise(
            "polpacci", "Sollevamento sui polpacci", GAMBE, LEGGERO, setOf(POLPACCI), gear = setOf(MURO),
            dose = Dose.Reps(8, 15, secondsPerRep = 3),
            steps = listOf("In piedi davanti al muro, mani appoggiate.", "Sali sulle punte.", "Scendi piano fino ad appoggiare i talloni."),
            breathing = ESPIRA_SFORZO, mistakes = listOf("Dondolare in avanti", "Scendere di colpo"),
        ),
        Exercise(
            "cerniera_anca", "Cerniera d'anca", GAMBE, LEGGERO, setOf(FEMORALI, GLUTEI), setOf(LOMBARI), emptySet(),
            Dose.Reps(8, 12),
            listOf("In piedi, ginocchia morbide, mani sulle anche.", "Porta il bacino indietro inclinando il busto a schiena piatta.", "Torna su stringendo i glutei."),
            ESPIRA_SFORZO, listOf("Curvare la schiena", "Piegare troppo le ginocchia"),
        ),
        Exercise(
            "squat", "Squat", GAMBE, MODERATO, setOf(QUADRICIPITI, GLUTEI), setOf(FEMORALI, LOMBARI), emptySet(),
            Dose.Reps(8, 12),
            listOf("Piedi larghi come le spalle.", "Scendi portando indietro il bacino, petto aperto.", "Fermati dove la schiena resta dritta e risali."),
            ESPIRA_SFORZO, listOf("Alzare i talloni", "Ginocchia verso l'interno"), easier = "alzata_sedia",
        ),
        Exercise(
            "affondo_indietro", "Affondo indietro", GAMBE, IMPEGNATIVO, setOf(QUADRICIPITI, GLUTEI), setOf(FEMORALI), emptySet(),
            Dose.Reps(6, 10, perSide = true),
            listOf("In piedi, fai un passo indietro.", "Scendi con il busto dritto fino quasi a toccare terra col ginocchio.", "Spingi sul piede davanti e torna."),
            ESPIRA_SFORZO, listOf("Passo troppo corto", "Busto che cade in avanti"), easier = "squat",
        ),
        Exercise(
            "piegamenti_muro", "Piegamenti al muro", SPINTA, LEGGERO, setOf(PETTO), setOf(SPALLE, BRACCIA), setOf(MURO),
            Dose.Reps(8, 15),
            listOf("Mani al muro all'altezza del petto, un passo indietro.", "Piega i gomiti avvicinando il petto al muro.", "Spingi e torna, corpo sempre dritto."),
            ESPIRA_SFORZO, listOf("Gomiti troppo larghi", "Bacino che resta indietro"),
        ),
        Exercise(
            "piegamenti_tavolo", "Piegamenti al tavolo", SPINTA, MODERATO, setOf(PETTO), setOf(SPALLE, BRACCIA, ADDOME), setOf(TAVOLO),
            Dose.Reps(6, 12),
            listOf("Mani sul bordo di un tavolo pesante, appoggiato al muro.", "Corpo dritto dalla testa ai talloni.", "Scendi col petto verso il bordo e spingi."),
            ESPIRA_SFORZO, listOf("Usare un tavolo che si muove", "Far cadere il bacino"), easier = "piegamenti_muro",
        ),
        Exercise(
            "piegamenti_ginocchia", "Piegamenti sulle ginocchia", SPINTA, IMPEGNATIVO, setOf(PETTO), setOf(SPALLE, BRACCIA, ADDOME), setOf(TAPPETINO),
            Dose.Reps(5, 12),
            listOf("Mani a terra poco più larghe delle spalle, ginocchia a terra.", "Scendi in un blocco solo.", "Spingi via il pavimento."),
            ESPIRA_SFORZO, listOf("Spingere il collo in avanti", "Trattenere il respiro"), easier = "piegamenti_tavolo",
        ),
        Exercise(
            "rematore_elastico", "Rematore con elastico", TRAZIONE, LEGGERO, setOf(DORSALI, DORSO_ALTO), setOf(BRACCIA), setOf(ELASTICO, TAPPETINO),
            Dose.Reps(8, 15),
            listOf("Seduto a terra, elastico attorno ai piedi, ginocchia morbide.", "Tira i gomiti indietro vicino al busto.", "Stringi le scapole e torna piano."),
            ESPIRA_SFORZO, listOf("Dondolare con la schiena", "Elastico rovinato o fissato male"),
        ),
        Exercise(
            "equilibrio", "Equilibrio su una gamba", EQUILIBRIO, LEGGERO, setOf(GLUTEI), setOf(POLPACCI), setOf(MURO),
            Dose.Seconds(15, 30, perSide = true),
            listOf("In piedi accanto al muro, una mano appoggiata.", "Solleva un piede da terra.", "Resta alto, sguardo su un punto fermo."),
            RESPIRO_LIBERO, listOf("Bloccare il ginocchio", "Allontanarsi dal muro"),
        ),
        Exercise(
            "marcia", "Marcia sul posto", FIATO, LEGGERO, setOf(FLESSORI_ANCA), setOf(QUADRICIPITI, POLPACCI), emptySet(),
            Dose.Seconds(40, 90),
            listOf("In piedi, busto alto.", "Alza un ginocchio alla volta muovendo le braccia.", "Tieni un ritmo che ti lascia parlare."),
            "Devi riuscire a dire una frase intera.", listOf("Battere i piedi", "Partire troppo veloce"),
        ),
        Exercise(
            "passo_laterale", "Passo laterale", FIATO, MODERATO, setOf(GLUTEI), setOf(QUADRICIPITI, POLPACCI), emptySet(),
            Dose.Seconds(40, 90),
            listOf("In piedi, ginocchia morbide.", "Fai un passo di lato e unisci l'altro piede.", "Alterna i lati, senza salti."),
            "Devi riuscire a parlare, anche con frasi brevi.", listOf("Incrociare i piedi", "Curvarsi in avanti"), easier = "marcia",
        ),
    )

    private val byId = all.associateBy { it.id }
    fun find(id: String): Exercise? = byId[id]
    fun get(id: String): Exercise = byId.getValue(id)
}
