package io.github.hackerinotrollerino.fulcro.core

import io.github.hackerinotrollerino.fulcro.core.Plate.*

/** Cosa fanno, in un esercizio, i muscoli che lavorano allo stesso modo. */
class Role(val plates: Set<Plate>, val text: String) {
    val label get() = Anatomy.label(plates)
}

/** [what]: un'articolazione o un muscolo profondo. [text]: cosa fa. */
class Detail(val what: String, val text: String)

/**
 * Perché si fa un esercizio e come lavora il corpo. [feel]: dove si deve sentire. [roles]: tutti i muscoli accesi sul robot,
 * dal più importante. [deep]: un muscolo che conta ma da fuori non si vede.
 */
class Guide(val purpose: String, val feel: String, val joints: List<Detail>, val roles: List<Role>, val deep: Detail? = null)

object Guides {
    private val petto = setOf(PETTO_ALTO, PETTO_BASSO)
    private val addome = setOf(RETTO_ALTO, RETTO_BASSO)
    private val quadricipite = setOf(RETTO_FEMORALE, VASTI)
    private val polpaccio = setOf(GEMELLI, SOLEO)
    private val flessori = setOf(ILEOPSOAS, TENSORE)

    private infix fun Set<Plate>.fa(text: String) = Role(this, text)
    private infix fun Plate.fa(text: String) = Role(setOf(this), text)
    private infix fun String.fa(text: String) = Detail(this, text)

    private val guides = mapOf(
        "piegamenti" to Guide(
            "Costruisce la forza per spingere: alzarti da terra, spostare un mobile, reggere il tuo peso sulle braccia. Insegna anche a tenere fermo il tronco mentre le braccia lavorano.",
            "Al centro del petto e dietro le braccia, soprattutto quando risali.",
            listOf(
                "Spalla" fa "In discesa il braccio va indietro, in salita torna davanti al petto: è il movimento che allena il pettorale.",
                "Gomito" fa "Si piega poco oltre i 90 gradi, poi si distende del tutto.",
                "Scapole" fa "Si avvicinano mentre scendi e si allargano mentre spingi via il pavimento.",
            ),
            listOf(
                petto fa "Porta le braccia in avanti e solleva il busto. In discesa frena il peso.",
                TRICIPITE fa "Distende i gomiti: chiude l'ultima parte della salita.",
                DELTOIDE_ANTERIORE fa "Spinge il braccio in avanti insieme al petto.",
                DENTATO fa "Tiene le scapole aderenti alle costole, così la spalla spinge da una base ferma.",
                addome fa "Impedisce al bacino di cadere: il corpo resta un pezzo solo.",
            ),
        ),
        "piegamenti_stretti" to Guide(
            "È la flessione che allena di più le braccia: con le mani vicine il lavoro passa dal petto al tricipite.",
            "Dietro le braccia, dal gomito alla spalla.",
            listOf(
                "Gomito" fa "Fa più strada che nella flessione normale: si piega ben oltre i 90 gradi, vicino al busto.",
                "Spalla" fa "Il braccio scorre lungo il fianco, senza aprirsi di lato.",
                "Polso" fa "Regge il peso piegato all'indietro: tieni le dita aperte per distribuirlo.",
            ),
            listOf(
                TRICIPITE fa "Distende i gomiti e solleva buona parte del peso.",
                petto fa "Aiuta a riportare le braccia in avanti.",
                DELTOIDE_ANTERIORE fa "Spinge insieme al petto, soprattutto nel punto più basso.",
                DENTATO fa "Tiene ferme le scapole mentre spingi.",
                addome fa "Tiene il corpo dritto dalla testa ai talloni.",
            ),
        ),
        "dip_sedia" to Guide(
            "Rinforza la parte dietro del braccio, quella che usi per spingerti su da una poltrona o per uscire da una piscina.",
            "Dietro le braccia, vicino al gomito.",
            listOf(
                "Gomito" fa "Si piega fino a 90 gradi e si distende: tutto il movimento nasce qui.",
                "Spalla" fa "Il braccio va dietro al busto. Oltre i 90 gradi di gomito la spalla si carica troppo: per questo ci si ferma lì.",
                "Scapole" fa "Restano basse, lontane dalle orecchie.",
            ),
            listOf(
                TRICIPITE fa "Distende i gomiti e ti riporta su. In discesa frena.",
                PETTO_BASSO fa "Riporta le braccia da dietro verso i fianchi.",
                DELTOIDE_ANTERIORE fa "Tiene stabile la spalla quando il braccio è dietro al busto.",
                TRAPEZIO_BASSO fa "Tiene giù le scapole, così non affondi tra le spalle.",
            ),
        ),
        "piegamenti_ginocchia" to Guide(
            "Lo stesso movimento della flessione con circa un quarto di peso in meno: serve a imparare la forma giusta e ad arrivare a quella completa.",
            "Al centro del petto e dietro le braccia.",
            listOf(
                "Spalla" fa "Il braccio va indietro in discesa e torna davanti al petto in salita, a 45 gradi dal busto.",
                "Gomito" fa "Si piega poco oltre i 90 gradi, poi si distende del tutto.",
                "Anca" fa "Resta distesa: spalle, bacino e ginocchia stanno su una linea.",
            ),
            listOf(
                petto fa "Porta le braccia in avanti e solleva il busto.",
                TRICIPITE fa "Distende i gomiti nell'ultima parte della salita.",
                DELTOIDE_ANTERIORE fa "Spinge il braccio in avanti insieme al petto.",
                DENTATO fa "Tiene le scapole aderenti alle costole.",
                addome fa "Tiene in linea il tratto dalle spalle alle ginocchia.",
            ),
        ),
        "piegamenti_tavolo" to Guide(
            "Con il busto inclinato una parte del peso resta sui piedi: alleni la spinta con una fatica media, prima di passare a terra.",
            "Nella parte bassa del petto e dietro le braccia.",
            listOf(
                "Spalla" fa "Il braccio va indietro mentre il petto scende verso il bordo, poi torna avanti.",
                "Gomito" fa "Si piega poco oltre i 90 gradi, a metà tra largo e stretto.",
                "Caviglia" fa "Fa da perno: tutto il corpo ruota intorno ai piedi.",
            ),
            listOf(
                petto fa "Allontana il busto dal tavolo. Con questa inclinazione lavora un po' di più la parte bassa.",
                TRICIPITE fa "Distende i gomiti.",
                DELTOIDE_ANTERIORE fa "Spinge il braccio in avanti insieme al petto.",
                DENTATO fa "Tiene le scapole aderenti alle costole.",
                addome fa "Tiene il corpo dritto mentre sei inclinato.",
            ),
        ),
        "piegamenti_muro" to Guide(
            "Il primo passo per le flessioni: insegna a muovere insieme spalle, gomiti e scapole con pochissimo carico. Va bene anche come riscaldamento.",
            "Un lavoro leggero su petto e braccia.",
            listOf(
                "Spalla" fa "Il braccio va indietro mentre ti avvicini al muro e torna avanti mentre spingi.",
                "Gomito" fa "Si piega e si distende senza bloccarsi.",
                "Scapole" fa "Si avvicinano e si allontanano, scorrendo sulle costole.",
            ),
            listOf(
                petto fa "Allontana il busto dal muro.",
                TRICIPITE fa "Distende i gomiti.",
                DELTOIDE_ANTERIORE fa "Porta il braccio in avanti insieme al petto.",
                DENTATO fa "Tiene le scapole aderenti alle costole.",
            ),
        ),
        "plank" to Guide(
            "Allena il tronco a restare fermo sotto carico. È quello che protegge la schiena quando sollevi, porti o spingi qualcosa.",
            "Davanti, su tutto l'addome. Se lo senti nella zona lombare, il bacino è sceso.",
            listOf(
                "Colonna" fa "Non si muove: il lavoro sta proprio nell'impedirle di inarcarsi.",
                "Spalla" fa "Sta sopra il gomito e regge buona parte del peso.",
                "Anca" fa "Distesa, in linea con spalle e caviglie.",
            ),
            listOf(
                addome fa "Tira le costole verso il bacino e impedisce alla schiena di inarcarsi.",
                OBLIQUI_ADDOME fa "Evitano che il tronco ruoti o si inclini di lato.",
                DENTATO fa "Spinge via il pavimento e tiene ferme le scapole.",
                DELTOIDE_ANTERIORE fa "Tiene le spalle sopra i gomiti.",
                GRANDE_GLUTEO fa "Stringe e tiene il bacino in linea.",
                RETTO_FEMORALE fa "Tiene distese le ginocchia.",
            ),
            "Trasverso dell'addome" fa "Stringe la vita come una cintura: è il primo sostegno della colonna.",
        ),
        "plank_laterale" to Guide(
            "Rinforza i fianchi, che tengono dritta la colonna quando porti un peso da una parte sola, per esempio la borsa della spesa.",
            "Sul fianco rivolto a terra, tra le costole e il bacino.",
            listOf(
                "Colonna" fa "Resta dritta mentre la gravità cerca di piegarla di lato.",
                "Anca" fa "Il lato in basso tiene sollevato il bacino.",
                "Spalla" fa "Sta proprio sopra il gomito e regge il peso senza affondare.",
            ),
            listOf(
                OBLIQUI_ADDOME fa "Quelli del lato in basso tengono sollevato il bacino.",
                GLUTEO_MEDIO fa "Tiene il fianco lontano da terra, dal lato dell'anca.",
                addome fa "Impedisce al busto di inarcarsi.",
                ERETTORI fa "Lavorano dietro mentre gli obliqui lavorano davanti: la colonna resta dritta.",
                DELTOIDE_LATERALE fa "Regge il busto sopra il gomito.",
                DENTATO fa "Tiene la scapola appoggiata alle costole.",
            ),
            "Quadrato dei lombi" fa "Collega il bacino alle ultime costole: regge di lato la zona lombare.",
        ),
        "crunch" to Guide(
            "Allena l'addome a piegare il busto in avanti, senza caricare la zona lombare come farebbe alzarsi del tutto.",
            "Nella parte alta dell'addome, sotto le costole.",
            listOf(
                "Colonna dorsale" fa "Si arrotola in avanti di circa 30 gradi, una vertebra dopo l'altra.",
                "Zona lombare" fa "Resta appoggiata a terra per tutto il tempo.",
                "Collo" fa "Segue il busto. Tra mento e petto resta lo spazio di un pugno.",
            ),
            listOf(
                addome fa "Avvicina le costole al bacino: solleva le spalle, poi frena la discesa.",
                OBLIQUI_ADDOME fa "Aiutano a chiudere le costole verso il centro.",
            ),
        ),
        "crunch_bicicletta" to Guide(
            "Unisce piegamento e rotazione del busto: allena insieme addome e obliqui, quelli che usi per girarti e per lanciare.",
            "Sui fianchi e sull'addome, a ogni rotazione.",
            listOf(
                "Colonna dorsale" fa "Ruota di circa 25 gradi verso il ginocchio che sale. Gira il busto, non i gomiti.",
                "Anca" fa "Una si piega oltre i 90 gradi, l'altra si allunga: poi si scambiano.",
                "Zona lombare" fa "Resta a terra mentre le gambe si muovono.",
            ),
            listOf(
                addome fa "Tiene le spalle sollevate da terra per tutto il tempo.",
                OBLIQUI_ADDOME fa "Girano il busto: quello esterno di un lato lavora con quello interno dell'altro.",
                flessori fa "Portano un ginocchio verso il petto e tengono sollevata la gamba tesa.",
                RETTO_FEMORALE fa "Aiuta a piegare l'anca e distende il ginocchio dell'altra gamba.",
            ),
        ),
        "sollevamento_gambe" to Guide(
            "Allena l'addome a tenere fermo il bacino mentre le gambe, che sono pesanti, si muovono. Rinforza anche i muscoli che sollevano la coscia.",
            "Nella parte bassa dell'addome e davanti alle anche.",
            listOf(
                "Anca" fa "Si piega da quasi distesa fino a 90 gradi, poi si riapre lentamente.",
                "Zona lombare" fa "Resta a terra: se si stacca, ferma le gambe più in alto.",
                "Ginocchio" fa "Appena morbido, non cambia angolo.",
            ),
            listOf(
                addome fa "Tiene fermo il bacino e la schiena a terra: più le gambe scendono, più lavora.",
                flessori fa "Sollevano le gambe e ne frenano la discesa.",
                RETTO_FEMORALE fa "Aiuta a sollevarle e tiene le ginocchia quasi distese.",
                OBLIQUI_ADDOME fa "Evitano che il bacino ruoti da un lato.",
            ),
        ),
        "plank_ginocchia" to Guide(
            "Il plank con una leva più corta: impari a tenere attivi insieme addome e glutei prima di passare a quello completo.",
            "Davanti, su tutto l'addome.",
            listOf(
                "Colonna" fa "Resta ferma e dritta, senza inarcarsi.",
                "Spalla" fa "Sta sopra il gomito.",
                "Anca" fa "Distesa: spalle, bacino e ginocchia in linea.",
            ),
            listOf(
                addome fa "Impedisce alla schiena di inarcarsi.",
                OBLIQUI_ADDOME fa "Evitano che il tronco ruoti.",
                DENTATO fa "Spinge via il pavimento e tiene ferme le scapole.",
                DELTOIDE_ANTERIORE fa "Tiene le spalle sopra i gomiti.",
                GRANDE_GLUTEO fa "Stringe e tiene il bacino in linea.",
            ),
            "Trasverso dell'addome" fa "Stringe la vita come una cintura e sostiene la colonna.",
        ),
        "dead_bug" to Guide(
            "Insegna a muovere braccia e gambe senza che la schiena si muova. È una base per camminare, correre e sollevare bene.",
            "In profondità nell'addome, come se stringessi una cintura.",
            listOf(
                "Zona lombare" fa "Resta appoggiata a terra: è la regola di tutto l'esercizio.",
                "Anca" fa "Una si distende fin quasi a terra, l'altra resta a 90 gradi.",
                "Spalla" fa "Il braccio opposto scende oltre la testa.",
            ),
            listOf(
                addome fa "Tiene basse le costole e la schiena a terra mentre braccio e gamba si allontanano.",
                OBLIQUI_ADDOME fa "Contrastano la rotazione, perché si muovono un braccio e la gamba opposta.",
                ILEOPSOAS fa "Regge la gamba sospesa e la riporta indietro.",
                RETTO_FEMORALE fa "Distende il ginocchio della gamba che si allunga.",
            ),
            "Trasverso dell'addome" fa "Si attiva per primo e tiene ferma la colonna.",
        ),
        "bird_dog" to Guide(
            "Rinforza i muscoli lungo la colonna e insegna a tenere fermo il bacino mentre braccio e gamba si allungano. Aiuta equilibrio e postura.",
            "Lungo la schiena e nel gluteo della gamba tesa.",
            listOf(
                "Colonna" fa "Resta piatta come un tavolo, senza inarcarsi né ruotare.",
                "Anca" fa "Si distende finché la gamba è in linea con la schiena, non oltre.",
                "Spalla" fa "Il braccio sale accanto all'orecchio.",
            ),
            listOf(
                ERETTORI fa "Tengono piatta la schiena mentre il peso si sposta su due appoggi.",
                GRANDE_GLUTEO fa "Solleva la gamba e la tiene in linea.",
                FEMORALI_COSCIA fa "Aiutano il gluteo a distendere l'anca.",
                DELTOIDE_POSTERIORE fa "Tiene alto il braccio teso.",
                TRAPEZIO_BASSO fa "Tiene bassa e ferma la scapola sotto il braccio che si alza.",
                RETTO_BASSO fa "Evita che la pancia cada e la zona lombare si inarchi.",
            ),
            "Multifido" fa "Piccoli fasci tra una vertebra e l'altra: stabilizzano la colonna punto per punto.",
        ),
        "squat" to Guide(
            "Il movimento più utile per le gambe: sederti, alzarti, fare le scale, sollevare da terra. Fa lavorare insieme i muscoli più grandi del corpo.",
            "Davanti alle cosce e nei glutei, soprattutto quando risali.",
            listOf(
                "Ginocchio" fa "Si piega finché la coscia è parallela a terra e segue la direzione delle punte dei piedi.",
                "Anca" fa "Si piega insieme al ginocchio: il bacino va indietro come per sederti.",
                "Caviglia" fa "Si piega di circa 30 gradi con il tallone sempre a terra.",
            ),
            listOf(
                quadricipite fa "Distende le ginocchia in salita e frena il peso in discesa.",
                GRANDE_GLUTEO fa "Distende le anche e ti riporta in piedi.",
                ADDUTTORI fa "Aiutano a distendere l'anca nel punto più basso e guidano le ginocchia.",
                FEMORALI_COSCIA fa "Tengono stabili ginocchio e bacino.",
                ERETTORI fa "Tengono la schiena dritta mentre il busto si inclina.",
                SOLEO fa "Controlla la caviglia e l'equilibrio sul piede.",
            ),
        ),
        "affondo_indietro" to Guide(
            "Allena una gamba alla volta: corregge le differenze tra destra e sinistra e rinforza l'equilibrio, come quando sali un gradino alto.",
            "Davanti alla coscia e nel gluteo della gamba davanti.",
            listOf(
                "Ginocchio davanti" fa "Si piega a 90 gradi e resta sopra il piede.",
                "Ginocchio dietro" fa "Scende a 90 gradi fino a sfiorare terra.",
                "Anca" fa "Quella davanti si piega, quella dietro si allunga.",
            ),
            listOf(
                quadricipite fa "Distende il ginocchio della gamba davanti e ti riporta su.",
                GRANDE_GLUTEO fa "Distende l'anca davanti: più il passo è lungo, più lavora.",
                GLUTEO_MEDIO fa "Tiene il bacino orizzontale quando il peso è su una gamba.",
                FEMORALI_COSCIA fa "Aiutano il gluteo e stabilizzano il ginocchio.",
                ADDUTTORI fa "Tengono la coscia in linea.",
                SOLEO fa "Controlla la caviglia del piede davanti.",
            ),
        ),
        "squat_salto" to Guide(
            "Trasforma la forza delle gambe in velocità. Allena scatto, coordinazione e fiato, e abitua le gambe ad ammortizzare.",
            "Davanti alle cosce, nei glutei e nei polpacci. Il battito sale in fretta.",
            listOf(
                "Ginocchio" fa "Si piega finché la coscia è quasi parallela a terra, poi si distende di colpo. All'arrivo torna subito a piegarsi.",
                "Anca" fa "Si piega e si apre veloce: dà la maggior parte della spinta.",
                "Caviglia" fa "Chiude il salto spingendo sulla punta e apre l'atterraggio.",
            ),
            listOf(
                quadricipite fa "Distende le ginocchia nel salto e assorbe l'atterraggio.",
                GRANDE_GLUTEO fa "Apre le anche con forza e ti stacca da terra.",
                polpaccio fa "Dà l'ultima spinta e ammortizza il primo contatto con il suolo.",
                FEMORALI_COSCIA fa "Aiutano la spinta dell'anca e proteggono il ginocchio all'arrivo.",
                ERETTORI fa "Tengono la schiena dritta mentre il busto si inclina.",
            ),
        ),
        "sedia_muro" to Guide(
            "Costruisce la resistenza delle cosce senza muovere il ginocchio: le gambe reggono più a lungo su scale, discese e camminate.",
            "Davanti alle cosce: comincia piano e poi brucia.",
            listOf(
                "Ginocchio" fa "Fermo a 90 gradi, sopra la caviglia: qui il quadricipite fa molta fatica.",
                "Anca" fa "Ferma a 90 gradi, con le cosce parallele a terra.",
                "Colonna" fa "Appoggiata al muro, che la sostiene.",
            ),
            listOf(
                quadricipite fa "Tiene il ginocchio a 90 gradi e regge il peso, senza mai riposare.",
                GRANDE_GLUTEO fa "Aiuta a tenere ferma l'anca e non ti lascia scivolare.",
                ADDUTTORI fa "Tengono le ginocchia larghe quanto le anche.",
            ),
        ),
        "ponte" to Guide(
            "Risveglia i glutei, che stando seduti lavorano poco. Glutei forti tolgono fatica alla zona lombare e rendono il passo più sicuro.",
            "Nei glutei. Se lo senti dietro le cosce, avvicina i piedi.",
            listOf(
                "Anca" fa "Si apre finché ginocchia, bacino e spalle sono in linea.",
                "Ginocchio" fa "Resta piegato, con la gamba verticale: così i femorali aiutano ma non comandano.",
                "Zona lombare" fa "Si stacca da terra insieme al bacino, senza inarcarsi.",
            ),
            listOf(
                GRANDE_GLUTEO fa "Distende le anche e solleva il bacino. In alto stringe più che può.",
                FEMORALI_COSCIA fa "Aiutano a sollevare il bacino.",
                ERETTORI fa "Tengono la schiena in linea con le cosce.",
                GLUTEO_MEDIO fa "Tiene pari il bacino e larghe le ginocchia.",
                ADDUTTORI fa "Tengono parallele le cosce.",
            ),
        ),
        "cerniera_anca" to Guide(
            "Insegna a piegarti dalle anche e non dalla schiena: il modo giusto di raccogliere qualcosa da terra. Protegge la colonna ogni giorno.",
            "Dietro le cosce: tirano in discesa e spingono in salita.",
            listOf(
                "Anca" fa "Fa tutto lei: il bacino va indietro e il busto si inclina di circa 70 gradi.",
                "Ginocchio" fa "Appena piegato, con la gamba verticale.",
                "Colonna" fa "Dritta dalla testa al bacino, come un bastone.",
            ),
            listOf(
                FEMORALI_COSCIA fa "Si allungano in discesa reggendo il peso, poi tirano il bacino in avanti.",
                GRANDE_GLUTEO fa "Distende le anche e ti riporta in piedi.",
                ERETTORI fa "Tengono la schiena piatta contro la gravità.",
                ADDUTTORI fa "Aiutano a distendere l'anca.",
            ),
        ),
        "polpacci" to Guide(
            "Rinforza la spinta del passo e la caviglia. A ogni contrazione il polpaccio spinge anche il sangue verso l'alto e aiuta la circolazione.",
            "Dietro la gamba, sotto il ginocchio, quando sei in punta.",
            listOf(
                "Caviglia" fa "Si distende di circa 35 gradi in salita e torna ad angolo retto in discesa.",
                "Dita del piede" fa "Si piegano all'indietro: il peso va verso alluce e secondo dito.",
                "Ginocchio" fa "Resta disteso, così lavorano anche i gemelli.",
            ),
            listOf(
                GEMELLI fa "Tirano su il tallone. Partono sopra il ginocchio, quindi lavorano di più a gamba tesa.",
                SOLEO fa "Spinge insieme ai gemelli e frena la discesa. È il più resistente alla fatica.",
                PERONEI fa "Evitano che la caviglia si pieghi verso l'esterno.",
            ),
        ),
        "alzata_sedia" to Guide(
            "Allena un gesto che fai decine di volte al giorno. Alzarsi bene, senza usare le mani, è uno dei segni più chiari di gambe in forma.",
            "Davanti alle cosce e nei glutei, appena ti stacchi dalla sedia.",
            listOf(
                "Ginocchio" fa "Parte piegato a poco più di 90 gradi e si distende, in linea con il piede.",
                "Anca" fa "Il busto si inclina in avanti per portare il peso sui piedi, poi l'anca si apre.",
                "Caviglia" fa "Si piega un poco all'inizio, con il tallone a terra.",
            ),
            listOf(
                quadricipite fa "Distende le ginocchia e ti solleva. Quando ti siedi frena la discesa.",
                GRANDE_GLUTEO fa "Distende le anche e ti raddrizza.",
                FEMORALI_COSCIA fa "Aiutano il gluteo a raddrizzare il busto.",
                ERETTORI fa "Tengono la schiena dritta mentre ti inclini.",
                TIBIALE fa "Porta la gamba in avanti sul piede: è l'inizio dell'alzata.",
            ),
        ),
        "rematore_elastico" to Guide(
            "Bilancia tutto ciò che fai spingendo o stando curvo davanti a uno schermo: riporta indietro le spalle e rinforza la schiena.",
            "Tra le scapole e sotto le ascelle, quando i gomiti sono indietro.",
            listOf(
                "Spalla" fa "Il braccio passa da teso davanti a dietro il busto, vicino al fianco.",
                "Gomito" fa "Si piega a poco più di 90 gradi: segue la spalla, non comanda lui.",
                "Scapole" fa "Si avvicinano tra loro alla fine della tirata.",
            ),
            listOf(
                GRAN_DORSALE fa "Tira il braccio indietro, lungo il fianco.",
                TRAPEZIO_BASSO fa "Avvicina le scapole e le tiene basse.",
                DELTOIDE_POSTERIORE fa "Porta il gomito dietro al busto.",
                INFRASPINATO fa "Tiene centrata la spalla nella sua sede mentre tiri.",
                setOf(BICIPITE, BRACHIALE) fa "Piegano il gomito.",
                AVAMBRACCIO fa "Stringe l'elastico e tiene dritto il polso.",
                ERETTORI fa "Tengono il busto dritto contro il tiro dell'elastico.",
            ),
        ),
        "superman" to Guide(
            "Rinforza tutta la parte dietro del corpo, dalle spalle alle cosce: i muscoli che ti tengono dritto contro la gravità.",
            "Lungo la colonna, tra le scapole e nei glutei.",
            listOf(
                "Colonna" fa "Si estende di pochi gradi. Conta allungarsi, non salire in alto.",
                "Spalla" fa "Le braccia restano tese accanto alle orecchie.",
                "Anca" fa "Si distende e stacca le cosce da terra.",
            ),
            listOf(
                ERETTORI fa "Sollevano il petto da terra e lo tengono su.",
                TRAPEZIO_BASSO fa "Tira le scapole indietro e in basso mentre le braccia si alzano.",
                GRANDE_GLUTEO fa "Solleva le cosce.",
                FEMORALI_COSCIA fa "Aiutano a sollevare le gambe tese.",
                DELTOIDE_POSTERIORE fa "Tiene alte le braccia.",
                INFRASPINATO fa "Tiene stabile la spalla con il braccio in alto.",
            ),
        ),
        "burpee" to Guide(
            "Mette insieme squat, flessione e salto: in poco tempo allena gambe, petto e fiato. È tra gli esercizi che consumano di più.",
            "Ovunque: cosce e petto lavorano, il respiro accelera.",
            listOf(
                "Anca e ginocchio" fa "Si piegano a fondo per portare le mani a terra, poi si aprono di colpo nel salto.",
                "Spalla e gomito" fa "Scendono e spingono come in una flessione.",
                "Colonna" fa "Resta ferma quando i piedi saltano indietro: è il momento da curare di più.",
            ),
            listOf(
                quadricipite fa "Ti alza dallo squat, ti fa saltare e ammortizza l'arrivo.",
                petto fa "Solleva il busto da terra nella flessione.",
                TRICIPITE fa "Distende i gomiti nella flessione.",
                DELTOIDE_ANTERIORE fa "Regge le spalle a terra e slancia le braccia nel salto.",
                DENTATO fa "Tiene ferme le scapole quando il peso arriva sulle mani.",
                addome fa "Ferma il bacino nel salto indietro e riporta avanti le gambe.",
                GRANDE_GLUTEO fa "Apre le anche nel salto.",
                polpaccio fa "Dà l'ultima spinta e assorbe l'atterraggio.",
            ),
        ),
        "mountain_climber" to Guide(
            "Una corsa in posizione di flessione: alza il battito mentre addome e spalle tengono fermo il corpo.",
            "Sull'addome e davanti alle anche. Dopo qualche secondo anche nel fiato.",
            listOf(
                "Anca" fa "Si piega oltre i 100 gradi per portare il ginocchio sotto il petto, poi si distende.",
                "Spalla" fa "Resta sopra il polso e regge il peso.",
                "Colonna" fa "Ferma, mentre le gambe si scambiano veloci.",
            ),
            listOf(
                addome fa "Tiene basso il bacino e avvicina il ginocchio al petto.",
                flessori fa "Tirano la coscia in avanti a ogni passo.",
                OBLIQUI_ADDOME fa "Evitano che il bacino dondoli da un lato all'altro.",
                DELTOIDE_ANTERIORE fa "Tiene le spalle sopra le mani.",
                DENTATO fa "Spinge via il pavimento e tiene ferme le scapole.",
                TRICIPITE fa "Tiene distesi i gomiti.",
                RETTO_FEMORALE fa "Aiuta a portare avanti la coscia e distende la gamba dietro.",
            ),
        ),
        "jumping_jack" to Guide(
            "Alza il battito in pochi secondi e scalda spalle, anche e caviglie. Allena anche la coordinazione tra braccia e gambe.",
            "Nei polpacci, nelle spalle e nel respiro.",
            listOf(
                "Spalla" fa "Il braccio sale di lato fin sopra la testa, quasi 180 gradi.",
                "Anca" fa "Le gambe si aprono e si chiudono a ogni salto.",
                "Caviglia" fa "Lavora come una molla: atterri sull'avampiede, con le ginocchia morbide.",
            ),
            listOf(
                polpaccio fa "Ti stacca da terra e ammortizza ogni atterraggio.",
                DELTOIDE_LATERALE fa "Solleva le braccia di lato.",
                TRAPEZIO_ALTO fa "Ruota le scapole per far salire le braccia sopra la testa.",
                GLUTEO_MEDIO fa "Apre le gambe.",
                ADDUTTORI fa "Richiudono le gambe.",
                VASTI fa "Frenano le ginocchia nell'atterraggio.",
            ),
        ),
        "passo_laterale" to Guide(
            "Ci muoviamo quasi sempre in avanti: andare di lato rinforza i fianchi, che tengono stabili bacino e ginocchia. È fiato senza salti.",
            "Sul lato dei glutei, all'altezza della tasca dei pantaloni.",
            listOf(
                "Anca" fa "Si apre a ogni passo, poi si richiude in modo controllato.",
                "Ginocchio" fa "Resta morbido, piegato di circa 30 gradi.",
                "Caviglia" fa "Stabilizza il piede quando riceve il peso di lato.",
            ),
            listOf(
                GLUTEO_MEDIO fa "Apre la gamba e tiene il bacino orizzontale sull'altra.",
                GRANDE_GLUTEO fa "Spinge il corpo di lato e sostiene l'anca piegata.",
                TENSORE fa "Aiuta il gluteo medio ad aprire la gamba.",
                ADDUTTORI fa "Richiudono la gamba.",
                VASTI fa "Reggono le ginocchia piegate.",
                polpaccio fa "Spinge il piede e controlla l'appoggio.",
            ),
        ),
        "marcia" to Guide(
            "Fa salire il battito con dolcezza e muove le anche in tutta la loro ampiezza. Riattiva la circolazione dopo che sei stato seduto a lungo.",
            "Davanti alle anche, e un po' di calore in tutto il corpo.",
            listOf(
                "Anca" fa "Si piega fino a 90 gradi, con la coscia parallela a terra.",
                "Ginocchio" fa "Si piega insieme all'anca, mentre l'altro resta disteso.",
                "Spalla" fa "Il braccio opposto oscilla in avanti e bilancia il passo.",
            ),
            listOf(
                flessori + RETTO_FEMORALE fa "Sollevano la coscia a ogni passo: l'ileopsoas in profondità, il retto femorale davanti.",
                VASTI fa "Tengono dritto il ginocchio della gamba a terra.",
                GLUTEO_MEDIO fa "Tiene il bacino orizzontale quando sei su una gamba.",
                polpaccio fa "Spinge via il pavimento e ammortizza l'appoggio.",
            ),
        ),
        "angeli_muro" to Guide(
            "Riporta indietro spalle e testa e allena le scapole a scorrere bene. È uno degli esercizi più utili contro le spalle curve.",
            "Tra le scapole e dietro le spalle. Davanti, una leggera apertura del petto.",
            listOf(
                "Spalla" fa "Ruotata all'esterno, sale di lato da 90 a circa 150 gradi.",
                "Scapole" fa "Ruotano verso l'alto con le braccia, poi scendono e si stringono.",
                "Colonna dorsale" fa "Si raddrizza contro il muro, senza che la zona lombare si inarchi.",
            ),
            listOf(
                TRAPEZIO_BASSO fa "Guida le scapole in alto e poi le tira in basso e indietro.",
                INFRASPINATO fa "Tiene gli avambracci ruotati indietro, vicini al muro.",
                DELTOIDE_LATERALE fa "Solleva le braccia di lato.",
                DELTOIDE_POSTERIORE fa "Tiene i gomiti vicini al muro.",
                DENTATO fa "Fa ruotare la scapola quando il braccio sale.",
                petto fa "Si allunga perché le braccia restano indietro: è ciò che riapre le spalle.",
            ),
        ),
        "apertura_elastico" to Guide(
            "Rinforza la parte dietro delle spalle, che quasi ogni gesto della giornata trascura. Tiene le spalle aperte e stabili.",
            "Tra le scapole e dietro le spalle.",
            listOf(
                "Spalla" fa "Le braccia si aprono da davanti fino di lato, all'altezza delle spalle.",
                "Scapole" fa "Si avvicinano alla fine dell'apertura.",
                "Gomito" fa "Quasi disteso, non cambia angolo.",
            ),
            listOf(
                TRAPEZIO_BASSO fa "Avvicina le scapole e le tiene lontane dalle orecchie.",
                DELTOIDE_POSTERIORE fa "Apre le braccia contro l'elastico.",
                INFRASPINATO fa "Ruota il braccio all'esterno e tiene centrata la spalla.",
                DELTOIDE_LATERALE fa "Tiene le braccia all'altezza delle spalle.",
            ),
        ),
        "estensione_dorsale" to Guide(
            "Ridà movimento alla parte alta della schiena, che a stare curvi si irrigidisce. Una schiena che si apre rende più libero anche il respiro.",
            "Una distensione al centro della schiena e davanti, sulle costole.",
            listOf(
                "Colonna dorsale" fa "Si estende di 10 o 20 gradi sopra lo schienale, che fa da perno.",
                "Zona lombare" fa "Resta ferma: il movimento è tutto più in alto.",
                "Costole" fa "Si aprono in avanti mentre inspiri.",
            ),
            listOf(
                TRAPEZIO_BASSO fa "Porta indietro le scapole e accompagna l'apertura.",
                ERETTORI fa "Raddrizzano il dorso e controllano il movimento.",
                petto fa "Si allunga con i gomiti aperti.",
                RETTO_ALTO fa "Si allunga tra costole e bacino.",
            ),
        ),
        "mento_indietro" to Guide(
            "Corregge la testa in avanti, tipica di chi guarda a lungo telefono e computer. Riporta il peso della testa sopra le spalle e scarica il collo.",
            "Un allungamento alla base della nuca e un lavoro leggero sotto il mento.",
            listOf(
                "Collo, parte alta" fa "Si piega appena in avanti: la nuca si allunga.",
                "Collo, parte bassa" fa "Si raddrizza mentre la testa scivola indietro.",
                "Testa" fa "Scorre indietro senza inclinarsi: lo sguardo resta orizzontale.",
            ),
            listOf(
                STERNOCLEIDO fa "Riportano indietro la testa, in linea con le spalle.",
                TRAPEZIO_BASSO fa "Tiene ferme le scapole e dà una base al collo.",
                TRAPEZIO_ALTO fa "Si allunga dietro la nuca, dove si accumula la tensione.",
            ),
            "Flessori profondi del collo" fa "Stanno davanti alle vertebre: il lavoro più importante è il loro, tengono la testa al suo posto.",
        ),
        "apertura_petto" to Guide(
            "Allunga il petto e la parte davanti della spalla, che si accorciano quando si sta curvi. Le spalle tornano indietro senza sforzo.",
            "Davanti, tra petto e spalla. Deve tirare dolcemente, mai pizzicare.",
            listOf(
                "Spalla" fa "Il braccio resta fermo a 90 gradi sul muro mentre il busto ruota: così si apre davanti.",
                "Gomito" fa "Piegato a 90 gradi, all'altezza della spalla.",
                "Colonna" fa "Ruota appena dalla parte opposta, senza inarcarsi.",
            ),
            listOf(
                petto fa "Si allunga dallo sterno al braccio.",
                DELTOIDE_ANTERIORE fa "Si allunga davanti alla spalla.",
                BICIPITE fa "Si allunga in alto, dove si attacca alla spalla.",
                TRAPEZIO_BASSO fa "Tiene la scapola bassa e indietro.",
            ),
        ),
        "gatto_mucca" to Guide(
            "Muove la colonna una vertebra alla volta, nelle due direzioni. Scioglie la schiena rigida del mattino o dopo ore da seduto.",
            "Un movimento morbido lungo tutta la schiena.",
            listOf(
                "Colonna" fa "Si arrotonda verso l'alto e poi si inarca, dal bacino al collo.",
                "Bacino" fa "Dà il via: ruota prima indietro, poi in avanti.",
                "Scapole" fa "Si allargano nel gatto e si avvicinano nella mucca.",
            ),
            listOf(
                ERETTORI fa "Inarcano la schiena nella mucca e si allungano nel gatto.",
                TRAPEZIO_BASSO fa "Avvicina le scapole quando il petto si apre.",
                addome fa "Arrotonda la schiena nel gatto, tirando il bacino verso le costole.",
            ),
        ),
        "libro_aperto" to Guide(
            "Migliora la rotazione della parte alta della schiena. Se lì gira bene, collo e zona lombare non devono compensare.",
            "Davanti al petto e in mezzo alla schiena, dal lato che si apre.",
            listOf(
                "Colonna dorsale" fa "Ruota di circa 45 gradi seguendo il braccio.",
                "Spalla" fa "Il braccio si apre ad arco verso il lato opposto.",
                "Anca" fa "Ferma, piegata a 90 gradi: tiene bloccata la zona lombare.",
            ),
            listOf(
                TRAPEZIO_BASSO fa "Porta indietro la scapola e guida l'apertura.",
                OBLIQUI_ADDOME fa "Girano il busto e ne controllano il ritorno.",
                petto fa "Si allunga quando il braccio arriva dietro.",
                DELTOIDE_ANTERIORE fa "Si allunga davanti alla spalla.",
            ),
        ),
        "flessori_anca" to Guide(
            "Allunga i muscoli davanti all'anca, che stando seduti restano corti e tirano la zona lombare. Aiuta a stare in piedi più dritto.",
            "Davanti all'anca della gamba dietro, in alto sulla coscia.",
            listOf(
                "Anca dietro" fa "Si apre oltre la linea del busto di circa 20 gradi. Basta poco.",
                "Bacino" fa "Ruota appena all'indietro stringendo il gluteo: è ciò che fa partire l'allungamento.",
                "Ginocchio davanti" fa "Piegato poco oltre i 90 gradi, sopra il piede.",
            ),
            listOf(
                ILEOPSOAS fa "Si allunga dalla colonna alla coscia: è lui l'obiettivo.",
                RETTO_FEMORALE fa "Si allunga davanti alla coscia, perché anche il ginocchio è piegato.",
                TENSORE fa "Si allunga sul lato dell'anca.",
                GRANDE_GLUTEO fa "Stringe e apre l'anca: così i muscoli opposti si lasciano andare meglio.",
                RETTO_BASSO fa "Tiene dritto il bacino, così la zona lombare non si inarca.",
            ),
        ),
        "equilibrio" to Guide(
            "Allena caviglie, fianchi e senso della posizione. Un buon equilibrio previene distorsioni e cadute, e si migliora a ogni età.",
            "Sul lato del gluteo e intorno alla caviglia, con piccoli aggiustamenti continui.",
            listOf(
                "Caviglia" fa "Corregge l'equilibrio con piccoli movimenti in ogni direzione.",
                "Anca" fa "Tiene il bacino orizzontale, senza che scenda dal lato sollevato.",
                "Ginocchio" fa "Quasi disteso, mai bloccato.",
            ),
            listOf(
                GLUTEO_MEDIO fa "Impedisce al bacino di cadere dal lato della gamba sollevata.",
                GRANDE_GLUTEO fa "Tiene distesa e stabile l'anca d'appoggio.",
                polpaccio fa "Regola quanto il corpo pende in avanti.",
                PERONEI fa "Evitano che la caviglia si pieghi verso l'esterno.",
                TIBIALE fa "Riporta avanti il peso quando vai indietro.",
            ),
            "Muscoli del piede" fa "Tengono su l'arco e fanno presa sul suolo.",
        ),
        "respirazione" to Guide(
            "Insegna a respirare con la pancia: più aria con meno sforzo. Un respiro lento calma il battito e aiuta a recuperare tra un allenamento e l'altro.",
            "La mano sulla pancia sale e scende, quella sul petto resta quasi ferma.",
            listOf(
                "Costole" fa "Le più basse si allargano di lato mentre inspiri.",
                "Pancia" fa "Si solleva quando il diaframma scende e si abbassa quando espiri.",
                "Spalle e collo" fa "Restano rilassati: per respirare a riposo non servono.",
            ),
            listOf(
                addome fa "Si lascia andare mentre inspiri e accompagna fuori l'aria mentre espiri.",
                OBLIQUI_ADDOME fa "Chiudono le costole alla fine dell'espirazione.",
                DENTATO fa "Aiuta le costole ad aprirsi.",
            ),
            "Diaframma" fa "La cupola sotto i polmoni. Scendendo fa entrare l'aria: il lavoro vero è il suo.",
        ),
    )

    fun of(id: String): Guide = guides.getValue(id)
}
