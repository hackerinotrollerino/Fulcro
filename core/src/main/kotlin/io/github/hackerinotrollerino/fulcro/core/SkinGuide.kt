package io.github.hackerinotrollerino.fulcro.core

/** Quanto è solida una prova: si dice sempre, così si sa su cosa contare. */
enum class Proof(val label: String) { SOLIDA("Prove solide"), DISCRETA("Prove discrete"), ESPERTI("Parere di esperti"), DEBOLE("Prove deboli") }

/** Cosa leggere sull'etichetta di un prodotto, e cosa lasciare sullo scaffale. */
class SkinLabel(val title: String, val seek: List<String>, val avoid: List<String>)

class SkinHabit(val title: String, val text: String, val proof: Proof)

class SkinMyth(val claim: String, val truth: String)

/** [title]: quando andare. [signs]: cosa si vede. */
class SkinAlarm(val title: String, val signs: List<String>)

class SkinSource(val name: String, val about: String, val url: String)

/** I testi della cura della pelle. Ogni riga viene dalle fonti in [sources]; dove le fonti non sono d'accordo si dice. */
object SkinGuide {
    fun labels(s: SkinSettings): List<SkinLabel> {
        val spots = SkinNeed.BRUFOLI in s.needs
        val dry = s.type == SkinType.SECCA || SkinNeed.SECCHEZZA in s.needs
        val gentle = dry || s.sensitive || s.cautions.any { it == SkinCaution.ALLERGIE || it == SkinCaution.DERMATITE }
        return listOfNotNull(
            SkinLabel("Detergente viso", listOfNotNull(
                "\"Syndet\", \"senza sapone\" o pH intorno a 5,5",
                "\"Senza profumo\": sull'etichetta non deve esserci Parfum".takeIf { gentle },
                "Il più economico che rispetta queste righe: resta sulla pelle pochi secondi",
            ), listOf("Saponetta e sapone di Marsiglia", "Granuli, microsfere e scrub", "Alcol fra i primi ingredienti", "\"Purificante\" e \"detox\": parole senza prove")),
            SkinLabel(if (s.type == SkinType.GRASSA && !dry) "Idratante leggero" else "Crema idratante", listOfNotNull(
                "Glicerina, ceramidi, acido ialuronico",
                "Urea al 5-10% se è molto secca; può pizzicare dove è irritata".takeIf { dry },
                if (dry) "Crema, non lozione: più è densa più trattiene l'acqua" else "Gel o lozione leggera",
                "\"Non comedogenico\": aiuta a scegliere, ma non è una garanzia".takeIf { spots },
                "\"Senza profumo\"".takeIf { gentle },
            ), listOfNotNull("Oli e burri densi sul viso".takeIf { spots }, "\"Naturale\" non vuol dire delicato: gli oli essenziali irritano come i profumi", "Il prezzo: non dice quanto funziona")),
            SkinLabel("Protezione solare", listOfNotNull(
                "SPF 30 o più; 50 o più se ti scotti facilmente o hai macchie",
                "La sigla UVA dentro un cerchio",
                "Resistente all'acqua, se ti alleni fuori",
                "Gel o fluido, se la pelle è lucida".takeIf { spots || s.type == SkinType.GRASSA || s.type == SkinType.MISTA },
                "Colorata, con ossidi di ferro: protegge le macchie anche dalla luce visibile".takeIf { SkinNeed.MACCHIE in s.needs },
            ), listOf("La crema da giorno con SPF al posto del solare: ne metti troppo poca", "Un flacone scaduto o rimasto al sole")),
            SkinLabel("Balsamo labbra", listOf("Vaselina, burro di karité, cera", "SPF 30 da marzo a ottobre e sulla neve"), listOf("Menta, cannella, agrumi", "Quello che pizzica: non sta curando, irrita")),
            SkinLabel("Shampoo", listOfNotNull(
                "Uno adatto a come sono i tuoi capelli: i solfati lavano bene i capelli grassi, sui secchi serve il balsamo",
                "Per la forfora: ketoconazolo al 2%, in farmacia senza ricetta".takeIf { s.dandruff },
            ), listOfNotNull("Zinco piritione: nei cosmetici europei è vietato dal 2022".takeIf { s.dandruff }, "Anticaduta alla caffeina o alla biotina: prove molto deboli")),
            when (s.shave) {
                Shave.LAMA, Shave.MACCHINETTA -> SkinLabel("Rasatura", listOf("Gel o schiuma per pelli sensibili", "Dopobarba in crema, senza alcol"), listOf("Dopobarba che brucia", "Lame vecchie"))
                Shave.BARBA -> SkinLabel("Barba", listOf("Lo stesso detergente delicato del viso", if (spots) "Un balsamo da barba non comedogenico" else "Un balsamo o poche gocce d'olio da barba"), listOfNotNull("Sapone e shampoo normale", "Olio da barba, se hai brufoli".takeIf { spots }))
                Shave.NIENTE -> null
            },
        )
    }

    /** Dalla più utile alla meno utile. L'ordine è una sintesi: nessuno studio le ha messe a confronto fra loro. */
    fun habits(s: SkinSettings): List<SkinHabit> = listOfNotNull(
        SkinHabit("Protezione solare quando il sole è forte", "In uno studio di quattro anni e mezzo chi l'ha messa ogni giorno ha visto invecchiare la pelle il 24% in meno. Prima ancora: ombra, cappello, occhiali.", Proof.SOLIDA),
        SkinHabit("Non fumare", "Fra gemelli identici, chi ha fumato 5 anni in più dimostra più anni sul viso. Smettendo il colorito migliora in uno o tre mesi.", Proof.DISCRETA),
        SkinHabit("Lavaggi delicati, mai più di due al giorno", "Più uno dopo aver sudato molto. Solo le dita, niente strofinare. E non schiacciare: resta il segno.", Proof.ESPERTI),
        SkinHabit("Pochi prodotti, tutti i giorni", "Due o tre bastano. Con tanti è più facile irritarsi e più difficile essere costanti.", Proof.DISCRETA),
        SkinHabit("Un prodotto nuovo alla volta", "Provalo prima sul braccio, e dagli almeno 6-8 settimane prima di giudicarlo.", Proof.ESPERTI),
        SkinHabit("Dormire 7-9 ore", "Con poco sonno la pelle si ripara più lentamente. Se si veda anche sul viso, gli studi non sono d'accordo.", Proof.DEBOLE),
        SkinHabit("Meno zuccheri e farine bianche", "Vale per chi ha i brufoli: l'effetto è piccolo ma si misura. Il latte forse, le proteine del siero in uno studio no. Le linee guida NICE non consigliano diete.", Proof.DISCRETA).takeIf { SkinNeed.BRUFOLI in s.needs },
        SkinHabit("Una doccia dopo lo sport e una maglia asciutta", "È buona igiene e calma lo sfregamento. Che eviti i brufoli non è dimostrato.", Proof.ESPERTI),
        SkinHabit("Docce brevi e tiepide", "Da 5 a 10 minuti. L'acqua calda secca: in uno studio, 10 minuti a 41 gradi hanno indebolito la pelle delle mani.", Proof.DISCRETA),
        SkinHabit("Meno alcol", "Conta soprattutto per chi si arrossa: la rosacea è più frequente già con poco.", Proof.DISCRETA).takeIf { SkinNeed.SECCHEZZA in s.needs || SkinCaution.DERMATITE in s.cautions },
        SkinHabit("Bere abbastanza", "Fa bene, ma alla pelle cambia poco: un po' a chi beve meno del dovuto. A quello pensa Acqua, sempre qui in Cura.", Proof.DEBOLE),
    )

    val myths = listOf(
        SkinMyth("Lo scrub toglie brufoli e punti neri", "I dermatologi lo sconsigliano: irrita e può peggiorarli. I punti neri non sono sporco. Vale anche per granuli naturali e microsfere."),
        SkinMyth("La crema va messa entro 3 minuti", "L'unico studio diretto su persone sane non ha trovato differenze fra subito e dopo mezz'ora."),
        SkinMyth("Se pizzica, sta funzionando", "È irritazione. Fa eccezione solo un po' di secchezza nelle prime settimane di un trattamento."),
        SkinMyth("Acqua fredda e tonico chiudono i pori", "Quanto si vedono dipende da sebo ed elasticità della pelle: il freddo non cambia nessuno dei due."),
        SkinMyth("Il sole asciuga i brufoli", "Li peggiora, e scurisce i segni che lasciano."),
        SkinMyth("Il dentifricio sui brufoli", "Non contiene niente che li curi, e può irritare."),
        SkinMyth("Servono 10 passaggi", "I dermatologi ne consigliano di solito due o tre."),
        SkinMyth("Il contorno occhi è diverso", "Negli studi una crema normale ha fatto almeno altrettanto."),
        SkinMyth("Il retinolo va iniziato a vent'anni", "Attenua i danni del sole che già si vedono. Che li prevenga non lo ha dimostrato nessuno: la protezione solare sì."),
        SkinMyth("La luce del telefono rovina la pelle", "La dose è troppo piccola per fare danni."),
        SkinMyth("Il collagene da bere", "Negli studi non pagati da chi lo vende l'effetto sparisce."),
        SkinMyth("La federa di seta", "Nell'unico studio registrato il cotone è andato meglio."),
        SkinMyth("Lavare spesso i capelli li rovina", "Non con uno shampoo adatto e il balsamo. E perderne fra 50 e 100 al giorno è normale."),
    )

    val alarms = listOf(
        SkinAlarm("Chiama subito il 112", listOf(
            "Labbra, lingua o gola che si gonfiano, o fatica a respirare",
            "Sfogo con bolle o pelle che si stacca, o piaghe in bocca e negli occhi, soprattutto dopo un farmaco nuovo",
            "Pelle calda e gonfia che si allarga, con confusione, respiro veloce o macchie viola",
        )),
        SkinAlarm("Dal medico oggi", listOf(
            "Zona rossa, calda e dolente che si allarga",
            "Occhio rosso o dolente, o vista annebbiata, insieme ai rossori del viso",
            "Brufoli gravi comparsi con febbre o dolori alle ossa",
            "Foruncolo sul viso, o eczema che peggiora in fretta e fa croste",
        )),
        SkinAlarm("Prenota dal dermatologo", listOf(
            "Un neo nuovo, che cambia, sanguina, prude o è diverso da tutti gli altri; una riga scura sotto un'unghia",
            "Una ferita, crosta o macchia che dopo 4 settimane non è guarita",
            "Brufoli profondi e dolorosi, o che lasciano cicatrici",
            "Nessun miglioramento dopo 12 settimane di trattamento, o 4 di shampoo antiforfora",
            "Capelli che cadono a chiazze o si diradano in fretta",
            "La pelle ti pesa sull'umore o ti fa evitare le persone: è un buon motivo, anche se i brufoli sono pochi",
        )),
        SkinAlarm("Forse non sono brufoli", listOf(
            "Vampate e rossore al centro del viso, bruciore con l'acqua, nessun punto nero: può essere rosacea",
            "Puntini fitti intorno alla bocca, spesso dopo una crema al cortisone: può essere dermatite periorale",
            "Squame unte ai lati del naso, fra le sopracciglia o nella barba: può essere dermatite seborroica",
            "Puntini tutti uguali che prudono su petto e schiena: può essere un lievito, e si cura in un altro modo",
        )),
    )

    /** Come si fa quello che non è di tutti i giorni. */
    fun how(extra: SkinExtra, s: SkinSettings): List<String> = when (extra) {
        SkinExtra.SHAMPOO -> listOfNotNull(
            "Lo shampoo va sulla cute, con i polpastrelli. Alle lunghezze basta la schiuma che scende.",
            if (s.hair == Hair.SECCHI) "Il balsamo su tutta la lunghezza." else "Il balsamo solo sulle punte.",
            "Tampona con l'asciugamano, senza strofinare. Phon a 15 cm e sempre in movimento.",
            "Dopo l'allenamento non è obbligatorio: fallo se la cute è unta, prude o fa brufoli.",
            "Quanto spesso lavarli dipende da quanto si ungono: nessuno studio serio dice che lavarli spesso li rovini.",
        )
        SkinExtra.FORFORA -> listOf(
            "Ketoconazolo al 2%, in farmacia senza ricetta, sopra i 15 anni.",
            "Massaggialo sulla cute e aspetta 5 minuti prima di sciacquare: è il tempo a farlo funzionare.",
            "Due volte a settimana per 4 settimane, poi una ogni una o due settimane. Negli altri lavaggi usa il tuo solito shampoo.",
            "Se dopo 4 settimane non è migliorata, senti il medico. In gravidanza chiedi prima.",
            "Non c'entra con la pulizia. Stanchezza, stress e freddo secco la fanno tornare.",
        )
        SkinExtra.RASATURA, SkinExtra.LAMA -> listOfNotNull(
            "Dopo la doccia, o con un panno tiepido: il pelo bagnato si taglia meglio.",
            "Gel o schiuma, e lasciali agire uno o due minuti.",
            "Nel verso del pelo, senza tirare la pelle, e mai più di due passate nello stesso punto.",
            "Passa intorno ai brufoli, non sopra.".takeIf { SkinNeed.BRUFOLI in s.needs },
            "Alla fine acqua fresca e crema. Niente dopobarba con alcol.",
            "Se hai peli incarniti, lascia un millimetro di barba e raditi ogni 2-3 giorni.",
            "Lama nuova ogni 5-7 rasature. Falla asciugare fuori dalla doccia.".takeIf { s.shave == Shave.LAMA },
        )
        SkinExtra.NEI -> listOf(
            "Dopo la doccia, con buona luce e uno specchio grande: davanti, dietro, fianchi, braccia alzate.",
            "Poi palmi, unghie, piante dei piedi e fra le dita. Per schiena e cuoio capelluto fatti aiutare.",
            "Impara come sono i tuoi nei: conta quello che cambia, o che è diverso da tutti gli altri.",
            "Se qualcosa non ti convince prenota dal dermatologo. Fulcro non può dirti se un neo è a posto.",
            "Molti esperti consigliano una volta al mese, ma le prove che serva non sono definitive. L'AIRC suggerisce una visita ogni uno o due anni.",
        )
    }

    /** Dopo una sessione. */
    fun sweat(evening: Boolean) = "Acqua tiepida sul viso e una maglia asciutta. Per ora tampona, senza strofinare." + if (evening) " Se ti lavi adesso, vale come lavaggio della sera." else ""

    val sources = listOf(
        SkinSource("American Academy of Dermatology", "Lavaggio, creme, sole, rasatura, prova sul braccio", "https://www.aad.org/public/everyday-care"),
        SkinSource("NICE NG198", "Linea guida inglese sull'acne, aggiornata nel 2026", "https://www.nice.org.uk/guidance/ng198/chapter/Recommendations"),
        SkinSource("AAD 2024", "Linea guida americana sull'acne", "https://pubmed.ncbi.nlm.nih.gov/38300170/"),
        SkinSource("Cochrane 2020", "Perossido di benzoile e acido azelaico a confronto", "https://pubmed.ncbi.nlm.nih.gov/32356369/"),
        SkinSource("Organizzazione Mondiale della Sanità", "Indice UV: da 3 in su ci si protegge", "https://www.who.int/news-room/fact-sheets/detail/ultraviolet-radiation"),
        SkinSource("Annals of Internal Medicine 2013", "Lo studio sulla protezione solare ogni giorno", "https://pubmed.ncbi.nlm.nih.gov/23732711/"),
        SkinSource("TEMIS/KNMI", "Dati UV sull'Italia, elaborati per mese", "https://www.temis.nl/uvradiation/UVarchive/stations_uv.php"),
        SkinSource("AIFA", "Foglietti illustrativi e cosa si compra senza ricetta", "https://medicinali.aifa.gov.it"),
        SkinSource("British Journal of Dermatology 1995", "Ketoconazolo: due volte a settimana, poi mantenimento", "https://pubmed.ncbi.nlm.nih.gov/7718463/"),
        SkinSource("NHS", "Forfora, peli incarniti, segnali da non ignorare", "https://www.nhs.uk/conditions/"),
        SkinSource("AIRC", "Nei e controllo della pelle", "https://www.airc.it/cancro/informazioni-tumori/guida-ai-tumori/tumore-della-pelle"),
        SkinSource("Healthcare 2024", "Quanto ci vuole perché diventi un'abitudine: circa due mesi", "https://pubmed.ncbi.nlm.nih.gov/39685110/"),
    )
}
