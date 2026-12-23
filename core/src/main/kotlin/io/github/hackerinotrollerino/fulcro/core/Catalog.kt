package io.github.hackerinotrollerino.fulcro.core

import io.github.hackerinotrollerino.fulcro.core.Area.*
import io.github.hackerinotrollerino.fulcro.core.Effort.*
import io.github.hackerinotrollerino.fulcro.core.Gear.*
import io.github.hackerinotrollerino.fulcro.core.Muscle.*
import io.github.hackerinotrollerino.fulcro.core.Muscle.SPALLE

/** L'id è anche il nome dell'animazione 3D. */
object Catalog {
    private const val ESPIRA_SFORZO = "Espira mentre fai lo sforzo, inspira mentre torni."
    private const val RESPIRO_LIBERO = "Respira regolare per tutto il tempo."
    private const val RITMO = "Segui il ritmo del movimento, senza trattenere il fiato."

    val all: List<Exercise> = listOf(
        Exercise(
            "piegamenti", "Flessioni", SPINTA, IMPEGNATIVO, setOf(PETTO), setOf(SPALLE, BRACCIA, ADDOME), setOf(TAPPETINO),
            Dose.Reps(5, 20, secondsPerRep = 3),
            listOf("Mani sotto le spalle, poco più larghe, punte dei piedi a terra.", "Corpo dritto dalla testa ai talloni, addome stretto.", "Scendi finché il petto sfiora terra, gomiti a 45 gradi.", "Spingi via il pavimento fino a braccia tese."),
            ESPIRA_SFORZO, listOf("Far cadere il bacino", "Allargare troppo i gomiti", "Scendere solo a metà"), easier = "piegamenti_ginocchia",
        ),
        Exercise(
            "piegamenti_stretti", "Flessioni strette", SPINTA, IMPEGNATIVO, setOf(BRACCIA), setOf(PETTO, SPALLE), setOf(TAPPETINO),
            Dose.Reps(5, 15, secondsPerRep = 3),
            listOf("Mani sotto il petto, più strette delle spalle.", "Scendi con i gomiti vicini al busto.", "Spingi fino a braccia tese."),
            ESPIRA_SFORZO, listOf("Gomiti che si aprono", "Bacino troppo alto"), easier = "piegamenti",
        ),
        Exercise(
            "dip_sedia", "Dip alla sedia", SPINTA, MODERATO, setOf(BRACCIA), setOf(SPALLE, PETTO), setOf(SEDIA),
            Dose.Reps(6, 15, secondsPerRep = 3),
            listOf("Mani sul bordo della sedia, sedere appena fuori, piedi avanti.", "Piega i gomiti e scendi vicino al bordo.", "Fermati a gomiti ad angolo retto e risali."),
            ESPIRA_SFORZO, listOf("Usare una sedia che scivola", "Scendere oltre l'angolo retto", "Alzare le spalle"), easier = "piegamenti_tavolo",
        ),
        Exercise(
            "piegamenti_ginocchia", "Flessioni sulle ginocchia", SPINTA, MODERATO, setOf(PETTO), setOf(SPALLE, BRACCIA, ADDOME), setOf(TAPPETINO),
            Dose.Reps(6, 15),
            listOf("Mani a terra poco più larghe delle spalle, ginocchia a terra.", "Scendi in un blocco solo.", "Spingi via il pavimento."),
            ESPIRA_SFORZO, listOf("Spingere il collo in avanti", "Trattenere il respiro"), easier = "piegamenti_tavolo", stepping = true,
        ),
        Exercise(
            "piegamenti_tavolo", "Flessioni al tavolo", SPINTA, MODERATO, setOf(PETTO), setOf(SPALLE, BRACCIA, ADDOME), setOf(TAVOLO),
            Dose.Reps(8, 15),
            listOf("Mani sul bordo di un tavolo pesante, appoggiato al muro.", "Corpo dritto dalla testa ai talloni.", "Scendi col petto verso il bordo e spingi."),
            ESPIRA_SFORZO, listOf("Usare un tavolo che si muove", "Far cadere il bacino"), easier = "piegamenti_muro", stepping = true,
        ),
        Exercise(
            "piegamenti_muro", "Flessioni al muro", SPINTA, LEGGERO, setOf(PETTO), setOf(SPALLE, BRACCIA), setOf(MURO),
            Dose.Reps(8, 15),
            listOf("Mani al muro all'altezza del petto, un passo indietro.", "Piega i gomiti avvicinando il petto al muro.", "Spingi e torna, corpo sempre dritto."),
            ESPIRA_SFORZO, listOf("Gomiti troppo larghi", "Bacino che resta indietro"), stepping = true,
        ),
        Exercise(
            "plank", "Plank", CORE, MODERATO, setOf(ADDOME), setOf(OBLIQUI, SPALLE), setOf(TAPPETINO),
            Dose.Seconds(20, 60),
            listOf("Avambracci a terra, gomiti sotto le spalle, punte dei piedi a terra.", "Corpo dritto dalla testa ai talloni.", "Stringi addome e glutei e tieni."),
            RESPIRO_LIBERO, listOf("Bacino che cade", "Sedere troppo in alto", "Trattenere il fiato"), easier = "plank_ginocchia",
        ),
        Exercise(
            "plank_laterale", "Plank laterale", CORE, IMPEGNATIVO, setOf(OBLIQUI), setOf(ADDOME, SPALLE), setOf(TAPPETINO),
            Dose.Seconds(15, 40, perSide = true),
            listOf("Su un fianco, gomito sotto la spalla, piedi uno sull'altro.", "Solleva il bacino finché il corpo è una linea dritta.", "Tieni senza ruotare in avanti."),
            RESPIRO_LIBERO, listOf("Bacino che scende", "Spalla che si chiude verso l'orecchio"), easier = "plank",
        ),
        Exercise(
            "crunch", "Crunch", CORE, MODERATO, setOf(ADDOME), setOf(OBLIQUI), setOf(TAPPETINO),
            Dose.Reps(10, 25, secondsPerRep = 3),
            listOf("Sulla schiena, ginocchia piegate, mani alle tempie.", "Solleva testa e spalle arrotolando il busto.", "Fermati quando le scapole si staccano e scendi piano."),
            ESPIRA_SFORZO, listOf("Tirare il collo con le mani", "Salire di slancio"), easier = "dead_bug",
        ),
        Exercise(
            "crunch_bicicletta", "Crunch bicicletta", CORE, IMPEGNATIVO, setOf(OBLIQUI, ADDOME), setOf(FLESSORI_ANCA), setOf(TAPPETINO),
            Dose.Reps(8, 20, perSide = true, secondsPerRep = 2),
            listOf("Sulla schiena, spalle sollevate, mani alle tempie.", "Porta un ginocchio al petto e ruota il busto verso di lui.", "Allunga l'altra gamba e alterna."),
            RESPIRO_LIBERO, listOf("Muovere solo i gomiti", "Staccare la zona lombare da terra"), easier = "crunch",
        ),
        Exercise(
            "sollevamento_gambe", "Sollevamento gambe", CORE, IMPEGNATIVO, setOf(ADDOME), setOf(FLESSORI_ANCA), setOf(TAPPETINO),
            Dose.Reps(6, 15, secondsPerRep = 5),
            listOf("Sulla schiena, gambe quasi tese, mani a terra lungo i fianchi.", "Solleva le gambe fino alla verticale.", "Scendi lento e fermati poco sopra il pavimento."),
            ESPIRA_SFORZO, listOf("Inarcare la zona lombare", "Lasciar cadere le gambe"), easier = "crunch",
        ),
        Exercise(
            "plank_ginocchia", "Plank sulle ginocchia", CORE, MODERATO, setOf(ADDOME), setOf(OBLIQUI, SPALLE), setOf(TAPPETINO),
            Dose.Seconds(15, 30),
            listOf("Avambracci e ginocchia a terra.", "Corpo dritto dalla testa alle ginocchia.", "Stringi addome e glutei e tieni."),
            RESPIRO_LIBERO, listOf("Trattenere il respiro", "Far cadere il bacino"),
            easier = "bird_dog", stepping = true,
        ),
        Exercise(
            "dead_bug", "Dead bug", CORE, LEGGERO, setOf(ADDOME), setOf(FLESSORI_ANCA), setOf(TAPPETINO),
            Dose.Reps(6, 12, perSide = true),
            listOf("Sulla schiena, braccia verso il soffitto, ginocchia sopra le anche.", "Allunga braccio e gamba opposti.", "Torna al centro e cambia lato."),
            ESPIRA_SFORZO, listOf("Staccare la zona lombare da terra", "Andare veloce"), stepping = true,
        ),
        Exercise(
            "bird_dog", "Bird dog", CORE, LEGGERO, setOf(LOMBARI), setOf(GLUTEI, SPALLE), setOf(TAPPETINO),
            Dose.Reps(5, 10, perSide = true, secondsPerRep = 5),
            listOf("A quattro zampe, schiena piatta.", "Allunga un braccio e la gamba opposta.", "Fermati un attimo in linea e torna."),
            ESPIRA_SFORZO, listOf("Ruotare il bacino", "Alzare la gamba oltre la schiena"), stepping = true,
        ),
        Exercise(
            "squat", "Squat", GAMBE, MODERATO, setOf(QUADRICIPITI, GLUTEI), setOf(FEMORALI, LOMBARI), emptySet(),
            Dose.Reps(10, 20),
            listOf("Piedi larghi come le spalle.", "Scendi portando indietro il bacino, petto aperto.", "Fermati dove la schiena resta dritta e risali."),
            ESPIRA_SFORZO, listOf("Alzare i talloni", "Ginocchia verso l'interno"), easier = "alzata_sedia",
        ),
        Exercise(
            "affondo_indietro", "Affondo indietro", GAMBE, IMPEGNATIVO, setOf(QUADRICIPITI, GLUTEI), setOf(FEMORALI), emptySet(),
            Dose.Reps(6, 12, perSide = true),
            listOf("In piedi, fai un passo indietro.", "Scendi con il busto dritto fino quasi a toccare terra col ginocchio.", "Spingi sul piede davanti e torna."),
            ESPIRA_SFORZO, listOf("Passo troppo corto", "Busto che cade in avanti"), easier = "squat",
        ),
        Exercise(
            "squat_salto", "Squat con salto", GAMBE, INTENSO, setOf(QUADRICIPITI, GLUTEI), setOf(POLPACCI, FEMORALI), emptySet(),
            Dose.Reps(6, 15, secondsPerRep = 3),
            listOf("Scendi in squat portando le braccia indietro.", "Salta verso l'alto slanciando le braccia.", "Atterra morbido sulle punte e torna subito in squat."),
            ESPIRA_SFORZO, listOf("Atterrare a gambe rigide", "Ginocchia che cedono verso l'interno"), easier = "affondo_indietro",
        ),
        Exercise(
            "sedia_muro", "Sedia al muro", GAMBE, MODERATO, setOf(QUADRICIPITI), setOf(GLUTEI), setOf(MURO),
            Dose.Seconds(20, 60),
            listOf("Schiena al muro, piedi un passo avanti.", "Scivola giù fino a cosce parallele a terra.", "Tieni con i talloni ben piantati."),
            RESPIRO_LIBERO, listOf("Ginocchia oltre le punte", "Spingere con le mani sulle cosce"), easier = "alzata_sedia",
        ),
        Exercise(
            "ponte", "Ponte per i glutei", GAMBE, LEGGERO, setOf(GLUTEI), setOf(FEMORALI, LOMBARI), setOf(TAPPETINO),
            Dose.Reps(10, 20),
            listOf("Sulla schiena, piedi a terra vicino ai glutei.", "Solleva il bacino spingendo sui talloni.", "Fermati con ginocchia, anche e spalle in linea e scendi piano."),
            ESPIRA_SFORZO, listOf("Inarcare la zona lombare", "Spingere sul collo"),
        ),
        Exercise(
            "cerniera_anca", "Cerniera d'anca", GAMBE, LEGGERO, setOf(FEMORALI, GLUTEI), setOf(LOMBARI), emptySet(),
            Dose.Reps(10, 15),
            listOf("In piedi, ginocchia morbide, mani sulle anche.", "Porta il bacino indietro inclinando il busto a schiena piatta.", "Torna su stringendo i glutei."),
            ESPIRA_SFORZO, listOf("Curvare la schiena", "Piegare troppo le ginocchia"),
        ),
        Exercise(
            "polpacci", "Sollevamento sui polpacci", GAMBE, LEGGERO, setOf(POLPACCI), gear = setOf(MURO),
            dose = Dose.Reps(10, 20, secondsPerRep = 3),
            steps = listOf("In piedi davanti al muro, mani appoggiate.", "Sali sulle punte.", "Scendi piano fino ad appoggiare i talloni."),
            breathing = ESPIRA_SFORZO, mistakes = listOf("Dondolare in avanti", "Scendere di colpo"),
        ),
        Exercise(
            "alzata_sedia", "Alzata dalla sedia", GAMBE, LEGGERO, setOf(QUADRICIPITI, GLUTEI), setOf(FEMORALI), setOf(SEDIA),
            Dose.Reps(8, 15),
            listOf("Siediti a metà sedia, piedi sotto le ginocchia.", "Inclina il busto e alzati.", "Torna a sederti lentamente."),
            ESPIRA_SFORZO, listOf("Lasciarsi cadere sulla sedia", "Ginocchia che cedono verso l'interno"), stepping = true,
        ),
        Exercise(
            "rematore_elastico", "Rematore con elastico", TRAZIONE, LEGGERO, setOf(DORSALI, DORSO_ALTO), setOf(BRACCIA), setOf(ELASTICO, TAPPETINO),
            Dose.Reps(10, 15),
            listOf("Seduto a terra, elastico attorno ai piedi, ginocchia morbide.", "Tira i gomiti indietro vicino al busto.", "Stringi le scapole e torna piano."),
            ESPIRA_SFORZO, listOf("Dondolare con la schiena", "Elastico rovinato o fissato male"),
        ),
        Exercise(
            "superman", "Superman", TRAZIONE, MODERATO, setOf(LOMBARI, DORSO_ALTO), setOf(GLUTEI, SPALLE), setOf(TAPPETINO),
            Dose.Reps(8, 15, secondsPerRep = 5),
            listOf("A pancia in giù, braccia tese avanti.", "Solleva insieme petto, braccia e gambe.", "Tieni un secondo e scendi piano."),
            ESPIRA_SFORZO, listOf("Piegare il collo all'indietro", "Salire di scatto"),
        ),
        Exercise(
            "burpee", "Burpee", FIATO, INTENSO, setOf(QUADRICIPITI, PETTO), setOf(SPALLE, ADDOME, GLUTEI), setOf(TAPPETINO),
            Dose.Reps(5, 12, secondsPerRep = 6),
            listOf("Dallo squat appoggia le mani a terra.", "Salta indietro in posizione di flessione e scendi col petto.", "Risali, riporta i piedi vicino alle mani.", "Salta in alto con le braccia sopra la testa."),
            RITMO, listOf("Schiena che si inarca nel salto indietro", "Atterrare a gambe rigide"), easier = "mountain_climber",
        ),
        Exercise(
            "mountain_climber", "Mountain climber", FIATO, IMPEGNATIVO, setOf(ADDOME, FLESSORI_ANCA), setOf(SPALLE, QUADRICIPITI), setOf(TAPPETINO),
            Dose.Seconds(20, 45),
            listOf("Posizione alta della flessione, mani sotto le spalle.", "Porta un ginocchio verso il petto.", "Cambia gamba di corsa tenendo il bacino basso."),
            RITMO, listOf("Bacino che sale", "Mani troppo avanti"), easier = "jumping_jack",
        ),
        Exercise(
            "jumping_jack", "Jumping jack", FIATO, MODERATO, setOf(POLPACCI, SPALLE), setOf(QUADRICIPITI, GLUTEI), emptySet(),
            Dose.Seconds(30, 60),
            listOf("In piedi, braccia lungo i fianchi.", "Salta aprendo le gambe e portando le braccia sopra la testa.", "Salta di nuovo per chiudere."),
            RITMO, listOf("Atterrare sui talloni", "Fermare le braccia a metà"), easier = "marcia",
        ),
        Exercise(
            "passo_laterale", "Passo laterale", FIATO, MODERATO, setOf(GLUTEI), setOf(QUADRICIPITI, POLPACCI), emptySet(),
            Dose.Seconds(30, 60),
            listOf("In piedi, ginocchia morbide.", "Fai un passo di lato e unisci l'altro piede.", "Alterna i lati, senza salti."),
            RESPIRO_LIBERO, listOf("Incrociare i piedi", "Curvarsi in avanti"), easier = "marcia",
        ),
        Exercise(
            "marcia", "Marcia sul posto", FIATO, LEGGERO, setOf(FLESSORI_ANCA), setOf(QUADRICIPITI, POLPACCI), emptySet(),
            Dose.Seconds(40, 60),
            listOf("In piedi, busto alto.", "Alza un ginocchio alla volta muovendo le braccia.", "Tieni un ritmo vivace."),
            RESPIRO_LIBERO, listOf("Battere i piedi", "Partire troppo veloce"), stepping = true,
        ),
        Exercise(
            "angeli_muro", "Angeli al muro", POSTURA, LEGGERO, setOf(DORSO_ALTO), setOf(SPALLE), setOf(MURO),
            Dose.Reps(6, 10, secondsPerRep = 6),
            listOf("Schiena e testa al muro, piedi un passo avanti.", "Braccia a W, gomiti piegati.", "Fai scorrere le braccia in alto fin dove resti comodo.", "Torna giù stringendo le scapole."),
            ESPIRA_SFORZO, listOf("Inarcare la zona lombare", "Forzare oltre il punto comodo"),
        ),
        Exercise(
            "apertura_elastico", "Aperture con elastico", POSTURA, LEGGERO, setOf(DORSO_ALTO), setOf(SPALLE), setOf(ELASTICO),
            Dose.Reps(8, 15),
            listOf("In piedi, elastico davanti al petto a braccia quasi tese.", "Apri le braccia stringendo le scapole.", "Torna piano, senza farti tirare."),
            ESPIRA_SFORZO, listOf("Alzare le spalle", "Usare un elastico troppo duro"),
        ),
        Exercise(
            "estensione_dorsale", "Estensione dorsale sulla sedia", POSTURA, LEGGERO, setOf(DORSO_ALTO), setOf(PETTO), setOf(SEDIA),
            Dose.Reps(6, 10, secondsPerRep = 6),
            listOf("Siediti con lo schienale a metà schiena.", "Sostieni la testa con le mani.", "Apriti all'indietro sopra lo schienale, poco alla volta.", "Torna dritto."),
            "Inspira mentre ti apri, espira mentre torni.", listOf("Piegare la zona lombare invece del dorso", "Tirare il collo con le mani"),
        ),
        Exercise(
            "mento_indietro", "Mento indietro", POSTURA, LEGGERO, setOf(COLLO), setOf(DORSO_ALTO), setOf(SEDIA),
            Dose.Reps(8, 12, secondsPerRep = 5),
            listOf("Siediti dritto, sguardo avanti.", "Porta il mento indietro, come per fare il doppio mento.", "Resta 2 secondi e rilascia."),
            RESPIRO_LIBERO, listOf("Abbassare la testa", "Spingere con forza"),
        ),
        Exercise(
            "apertura_petto", "Apertura del petto al muro", POSTURA, LEGGERO, setOf(PETTO), setOf(SPALLE), setOf(MURO),
            Dose.Seconds(20, 30, perSide = true),
            listOf("Avambraccio al muro, gomito all'altezza della spalla.", "Fai un piccolo passo avanti.", "Ruota piano il busto dalla parte opposta finché senti tirare dolcemente."),
            RESPIRO_LIBERO, listOf("Cercare il dolore", "Alzare la spalla verso l'orecchio"),
        ),
        Exercise(
            "gatto_mucca", "Gatto e mucca", MOBILITA, LEGGERO, setOf(LOMBARI, DORSO_ALTO), setOf(ADDOME), setOf(TAPPETINO),
            Dose.Reps(6, 10, secondsPerRep = 6),
            listOf("A quattro zampe, mani sotto le spalle.", "Arrotonda la schiena verso l'alto.", "Poi abbassa la pancia e apri il petto."),
            "Espira mentre arrotondi, inspira mentre apri.", listOf("Piegare i gomiti", "Muoversi di scatto"),
        ),
        Exercise(
            "libro_aperto", "Libro aperto", MOBILITA, LEGGERO, setOf(DORSO_ALTO), setOf(PETTO, OBLIQUI), setOf(TAPPETINO),
            Dose.Reps(5, 8, perSide = true, secondsPerRep = 6),
            listOf("Sdraiati su un fianco, ginocchia piegate, braccia tese davanti.", "Apri il braccio di sopra verso l'altro lato seguendolo con lo sguardo.", "Fermati dove resti comodo e richiudi."),
            "Espira mentre apri, inspira mentre chiudi.", listOf("Staccare le ginocchia tra loro", "Forzare la spalla a terra"),
        ),
        Exercise(
            "flessori_anca", "Allungamento dei flessori dell'anca", MOBILITA, LEGGERO, setOf(FLESSORI_ANCA), setOf(QUADRICIPITI), setOf(TAPPETINO),
            Dose.Seconds(20, 30, perSide = true),
            listOf("Un ginocchio a terra, l'altro piede avanti.", "Busto dritto, stringi il gluteo della gamba dietro.", "Sposta appena il bacino in avanti."),
            RESPIRO_LIBERO, listOf("Inarcare la schiena", "Ginocchio a terra senza appoggio morbido"),
        ),
        Exercise(
            "equilibrio", "Equilibrio su una gamba", EQUILIBRIO, LEGGERO, setOf(GLUTEI), setOf(POLPACCI), setOf(MURO),
            Dose.Seconds(15, 30, perSide = true),
            listOf("In piedi accanto al muro, una mano pronta ad appoggiarsi.", "Solleva un piede da terra.", "Resta alto, sguardo su un punto fermo."),
            RESPIRO_LIBERO, listOf("Bloccare il ginocchio", "Allontanarsi dal muro"),
        ),
        Exercise(
            "respirazione", "Respirazione diaframmatica", RESPIRO, LEGGERO, setOf(ADDOME), gear = setOf(TAPPETINO),
            dose = Dose.Reps(6, 10, secondsPerRep = 8),
            steps = listOf("Sdraiati sulla schiena con le ginocchia piegate.", "Metti una mano sul petto e una sulla pancia.", "Inspira dal naso gonfiando la pancia.", "Espira piano dalla bocca."),
            breathing = "Inspira per 3 secondi, espira per 5. Senza pause forzate.",
            mistakes = listOf("Alzare le spalle", "Gonfiare solo il petto"),
        ),
    )

    private val byId = all.associateBy { it.id }
    fun find(id: String): Exercise? = byId[id]
    fun get(id: String): Exercise = byId.getValue(id)
}
