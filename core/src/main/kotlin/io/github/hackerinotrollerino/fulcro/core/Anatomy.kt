package io.github.hackerinotrollerino.fulcro.core

import io.github.hackerinotrollerino.fulcro.core.Muscle.*
import io.github.hackerinotrollerino.fulcro.core.Muscle.PETTO

/**
 * I muscoli in superficie, uno per uno, come li mostra il robot. [group] è il distretto con cui li conta il resto dell'app;
 * manca per quelli che aiutano soltanto. [pieces] sono i pezzi della carrozzeria, con i nomi di tools/blender/plates.py.
 */
enum class Plate(val label: String, val group: Muscle?, vararg names: String) {
    STERNOCLEIDO("Flessori del collo", COLLO), TRAPEZIO_ALTO("Trapezio alto", COLLO),
    TRAPEZIO_BASSO("Trapezio medio e basso", DORSO_ALTO), INFRASPINATO("Cuffia dei rotatori", DORSO_ALTO),
    GRAN_DORSALE("Gran dorsale", DORSALI), ERETTORI("Erettori della colonna", LOMBARI),
    PETTO_ALTO("Petto alto", PETTO), PETTO_BASSO("Petto basso", PETTO), DENTATO("Dentato anteriore", null, "DENTATO_1", "DENTATO_2", "DENTATO_3"),
    RETTO_ALTO("Retto dell'addome, parte alta", ADDOME, "RETTO_1", "RETTO_2"), RETTO_BASSO("Retto dell'addome, parte bassa", ADDOME, "RETTO_3", "RETTO_4"),
    OBLIQUI_ADDOME("Obliqui", OBLIQUI, "OBLIQUO_ALTO", "OBLIQUO_BASSO"),
    ILEOPSOAS("Ileopsoas", FLESSORI_ANCA), TENSORE("Tensore della fascia lata", FLESSORI_ANCA),
    GRANDE_GLUTEO("Grande gluteo", GLUTEI), GLUTEO_MEDIO("Gluteo medio", GLUTEI),
    DELTOIDE_ANTERIORE("Deltoide anteriore", SPALLE), DELTOIDE_LATERALE("Deltoide laterale", SPALLE), DELTOIDE_POSTERIORE("Deltoide posteriore", SPALLE),
    BICIPITE("Bicipite", BRACCIA), BRACHIALE("Brachiale", BRACCIA), TRICIPITE("Tricipite", BRACCIA, "TRICIPITE_LATERALE", "TRICIPITE_LUNGO"),
    AVAMBRACCIO("Avambraccio", BRACCIA, "BRACHIORADIALE", "FLESSORI_AVAMBRACCIO", "ESTENSORI", "ULNARE"),
    RETTO_FEMORALE("Retto femorale", QUADRICIPITI), VASTI("Vasto laterale e mediale", QUADRICIPITI, "VASTO_LATERALE", "VASTO_MEDIALE"),
    ADDUTTORI("Adduttori", null), FEMORALI_COSCIA("Bicipite femorale e semitendinoso", FEMORALI, "BICIPITE_FEMORALE", "SEMITENDINOSO"),
    GEMELLI("Gemelli", POLPACCI, "GEMELLO_LATERALE", "GEMELLO_MEDIALE"), SOLEO("Soleo", POLPACCI),
    TIBIALE("Tibiale anteriore", null), PERONEI("Peronei", null);

    val pieces: List<String> = names.toList().ifEmpty { listOf(name) }
}

/** Cosa fa ogni muscolo in un esercizio: [works] fa il lavoro, [helps] collabora o stabilizza, [stretches] si allunga. */
class Focus(val works: Set<Plate>, val helps: Set<Plate> = emptySet(), val stretches: Set<Plate> = emptySet()) {
    val all get() = works + helps + stretches
}

object Anatomy {
    private val petto = setOf(Plate.PETTO_ALTO, Plate.PETTO_BASSO)
    private val addome = setOf(Plate.RETTO_ALTO, Plate.RETTO_BASSO)
    private val quadricipiti = setOf(Plate.RETTO_FEMORALE, Plate.VASTI)
    private val polpacci = setOf(Plate.GEMELLI, Plate.SOLEO)
    private val spinta = setOf(Plate.TRICIPITE, Plate.DELTOIDE_ANTERIORE, Plate.DENTATO)

    private val focus = mapOf(
        "piegamenti" to Focus(petto, spinta + addome),
        "piegamenti_stretti" to Focus(setOf(Plate.TRICIPITE), petto + Plate.DELTOIDE_ANTERIORE + Plate.DENTATO + addome),
        "dip_sedia" to Focus(setOf(Plate.TRICIPITE), setOf(Plate.DELTOIDE_ANTERIORE, Plate.PETTO_BASSO, Plate.TRAPEZIO_BASSO)),
        "piegamenti_ginocchia" to Focus(petto, spinta + addome),
        "piegamenti_tavolo" to Focus(petto, spinta + addome),
        "piegamenti_muro" to Focus(petto, spinta),
        "plank" to Focus(addome, setOf(Plate.OBLIQUI_ADDOME, Plate.DENTATO, Plate.DELTOIDE_ANTERIORE, Plate.GRANDE_GLUTEO, Plate.RETTO_FEMORALE)),
        "plank_laterale" to Focus(setOf(Plate.OBLIQUI_ADDOME), addome + setOf(Plate.GLUTEO_MEDIO, Plate.DELTOIDE_LATERALE, Plate.DENTATO, Plate.ERETTORI)),
        "crunch" to Focus(addome, setOf(Plate.OBLIQUI_ADDOME)),
        "crunch_bicicletta" to Focus(addome + Plate.OBLIQUI_ADDOME, setOf(Plate.ILEOPSOAS, Plate.TENSORE, Plate.RETTO_FEMORALE)),
        "sollevamento_gambe" to Focus(addome, setOf(Plate.ILEOPSOAS, Plate.TENSORE, Plate.RETTO_FEMORALE, Plate.OBLIQUI_ADDOME)),
        "plank_ginocchia" to Focus(addome, setOf(Plate.OBLIQUI_ADDOME, Plate.DENTATO, Plate.DELTOIDE_ANTERIORE, Plate.GRANDE_GLUTEO)),
        "dead_bug" to Focus(addome, setOf(Plate.OBLIQUI_ADDOME, Plate.ILEOPSOAS, Plate.RETTO_FEMORALE)),
        "bird_dog" to Focus(setOf(Plate.ERETTORI), setOf(Plate.GRANDE_GLUTEO, Plate.FEMORALI_COSCIA, Plate.DELTOIDE_POSTERIORE, Plate.TRAPEZIO_BASSO, Plate.RETTO_BASSO)),
        "squat" to Focus(quadricipiti + Plate.GRANDE_GLUTEO, setOf(Plate.ADDUTTORI, Plate.FEMORALI_COSCIA, Plate.ERETTORI, Plate.SOLEO)),
        "affondo_indietro" to Focus(quadricipiti + Plate.GRANDE_GLUTEO, setOf(Plate.GLUTEO_MEDIO, Plate.FEMORALI_COSCIA, Plate.ADDUTTORI, Plate.SOLEO)),
        "squat_salto" to Focus(quadricipiti + Plate.GRANDE_GLUTEO, polpacci + Plate.FEMORALI_COSCIA + Plate.ERETTORI),
        "sedia_muro" to Focus(quadricipiti, setOf(Plate.GRANDE_GLUTEO, Plate.ADDUTTORI)),
        "ponte" to Focus(setOf(Plate.GRANDE_GLUTEO), setOf(Plate.FEMORALI_COSCIA, Plate.ERETTORI, Plate.GLUTEO_MEDIO, Plate.ADDUTTORI)),
        "cerniera_anca" to Focus(setOf(Plate.FEMORALI_COSCIA, Plate.GRANDE_GLUTEO), setOf(Plate.ERETTORI, Plate.ADDUTTORI)),
        "polpacci" to Focus(polpacci, setOf(Plate.PERONEI)),
        "alzata_sedia" to Focus(quadricipiti + Plate.GRANDE_GLUTEO, setOf(Plate.FEMORALI_COSCIA, Plate.ERETTORI, Plate.TIBIALE)),
        "rematore_elastico" to Focus(setOf(Plate.GRAN_DORSALE, Plate.TRAPEZIO_BASSO), setOf(Plate.INFRASPINATO, Plate.DELTOIDE_POSTERIORE, Plate.BICIPITE, Plate.BRACHIALE, Plate.AVAMBRACCIO, Plate.ERETTORI)),
        "superman" to Focus(setOf(Plate.ERETTORI, Plate.TRAPEZIO_BASSO), setOf(Plate.GRANDE_GLUTEO, Plate.FEMORALI_COSCIA, Plate.DELTOIDE_POSTERIORE, Plate.INFRASPINATO)),
        "burpee" to Focus(quadricipiti + petto, spinta + addome + polpacci + Plate.GRANDE_GLUTEO),
        "mountain_climber" to Focus(addome + Plate.ILEOPSOAS + Plate.TENSORE, setOf(Plate.OBLIQUI_ADDOME, Plate.DELTOIDE_ANTERIORE, Plate.DENTATO, Plate.TRICIPITE, Plate.RETTO_FEMORALE)),
        "jumping_jack" to Focus(polpacci + Plate.DELTOIDE_LATERALE, setOf(Plate.GLUTEO_MEDIO, Plate.ADDUTTORI, Plate.VASTI, Plate.TRAPEZIO_ALTO)),
        "passo_laterale" to Focus(setOf(Plate.GLUTEO_MEDIO, Plate.GRANDE_GLUTEO), polpacci + setOf(Plate.TENSORE, Plate.ADDUTTORI, Plate.VASTI)),
        "marcia" to Focus(setOf(Plate.ILEOPSOAS, Plate.TENSORE), polpacci + quadricipiti + Plate.GLUTEO_MEDIO),
        "angeli_muro" to Focus(setOf(Plate.TRAPEZIO_BASSO, Plate.INFRASPINATO), setOf(Plate.DELTOIDE_LATERALE, Plate.DELTOIDE_POSTERIORE, Plate.DENTATO), petto),
        "apertura_elastico" to Focus(setOf(Plate.TRAPEZIO_BASSO, Plate.INFRASPINATO), setOf(Plate.DELTOIDE_POSTERIORE, Plate.DELTOIDE_LATERALE)),
        "estensione_dorsale" to Focus(setOf(Plate.TRAPEZIO_BASSO), setOf(Plate.ERETTORI), petto + Plate.RETTO_ALTO),
        "mento_indietro" to Focus(setOf(Plate.STERNOCLEIDO), setOf(Plate.TRAPEZIO_BASSO), setOf(Plate.TRAPEZIO_ALTO)),
        "apertura_petto" to Focus(emptySet(), setOf(Plate.TRAPEZIO_BASSO), petto + Plate.DELTOIDE_ANTERIORE + Plate.BICIPITE),
        "gatto_mucca" to Focus(setOf(Plate.ERETTORI, Plate.TRAPEZIO_BASSO), addome),
        "libro_aperto" to Focus(setOf(Plate.TRAPEZIO_BASSO), setOf(Plate.OBLIQUI_ADDOME), petto + Plate.DELTOIDE_ANTERIORE),
        "flessori_anca" to Focus(emptySet(), setOf(Plate.GRANDE_GLUTEO, Plate.RETTO_BASSO), setOf(Plate.ILEOPSOAS, Plate.TENSORE, Plate.RETTO_FEMORALE)),
        "equilibrio" to Focus(setOf(Plate.GLUTEO_MEDIO, Plate.GRANDE_GLUTEO), polpacci + Plate.PERONEI + Plate.TIBIALE),
        "respirazione" to Focus(addome, setOf(Plate.OBLIQUI_ADDOME, Plate.DENTATO)),
    )

    fun of(id: String): Focus = focus.getValue(id)
}
