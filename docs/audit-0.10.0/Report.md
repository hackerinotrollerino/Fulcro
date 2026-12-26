# Fulcro 0.10.0: audit completo

26 dicembre 2026 · ramo `schermo`, commit `db47693` · telefono, orologio e logica condivisa

## In breve

### Voto: 76 / 100

Fulcro è un'app personale costruita con una cura che si vede di rado: gli allenamenti sono sempre sensati, i testi sono gentili, i dati restano sul telefono. Perde punti per difetti precisi, non per mancanza di cura, e i più importanti si correggono in poche righe.

| Passo | Voto |
|---|---|
| Oggi | **76** |
| Con le prime sei correzioni: una ventina di righe, già provate | **84,5** |
| Con acqua, sessione e orologio sistemati | **90,5** |
| Con tutte le altre issue chiuse | **95** |
| Con le idee delle sezioni 5, 6, 7 e 8 | verso **100** |

**Da sistemare per prime**
1. **Sull'orologio da 41 mm «Non sto bene» sparisce e «chiama il 112» perde il numero** ([#22](https://github.com/hackerinotrollerino/Fulcro/issues/22)).
2. **Un sintomo lieve segnato oggi riscrive il passato**: 8 giorni di fila diventano 94 ([#6](https://github.com/hackerinotrollerino/Fulcro/issues/6)).
3. **Chi sblocca una variante troppo dura resta bloccato lì** ([#7](https://github.com/hackerinotrollerino/Fulcro/issues/7)).
4. **Con TalkBack non si riesce a fermare una serie** ([#29](https://github.com/hackerinotrollerino/Fulcro/issues/29)).

**Per farla entrare nella vita di tutti i giorni**
1. **«Adesso»**: una sola cosa da fare in cima a Oggi, scelta dall'app (6.1).
2. **«Sono in pausa»**: oggi due settimane di vacanza portano la Salute da 100 a 22 (6.2).
3. **«Due minuti»**: pause brevi alla scrivania, senza cambiarsi (6.4).

Le issue aperte sono 28, dalla [#6](https://github.com/hackerinotrollerino/Fulcro/issues/6) alla [#33](https://github.com/hackerinotrollerino/Fulcro/issues/33). Il codice non è stato toccato.

## 1. Il voto, punto per punto

Ogni area ha un massimo che dice quanto pesa nell'uso reale. Si parte dal massimo e si toglie solo per un motivo scritto.

| Area | Voto | Che cosa lo merita | Dove si perdono punti |
|---|---|---|---|
| **Allenamento** | **10,5** / 15 | Sessioni sempre sicure e della durata giusta, adattate a sonno, fatica e sintomi. Il robot 3D insegna il gesto | −2 chi sblocca una variante troppo dura resta bloccato lì ([#7](https://github.com/hackerinotrollerino/Fulcro/issues/7)) · −1 dal terzo mese quasi metà degli esercizi di forza non cresce più (7.1) · −0,5 la faccina corretta non si corregge davvero ([#9](https://github.com/hackerinotrollerino/Fulcro/issues/9)) · −0,5 un doppio tocco salta recupero e voto ([#21](https://github.com/hackerinotrollerino/Fulcro/issues/21)) · −0,5 nel test iniziale lo schermo si spegne a metà cronometro ([#31](https://github.com/hackerinotrollerino/Fulcro/issues/31)) |
| **Sicurezza della persona** | **7,5** / 10 | Limite del battito, sintomi, controindicazioni, blocco finché non è chiarito: un'attenzione rara | −1,5 sull'orologio da 41 mm sparisce «Non sto bene» e si taglia il 112 ([#22](https://github.com/hackerinotrollerino/Fulcro/issues/22)) · −0,5 l'allarme può suonare a vuoto ([#23](https://github.com/hackerinotrollerino/Fulcro/issues/23)) · −0,5 il battito può non ripartire ([#24](https://github.com/hackerinotrollerino/Fulcro/issues/24)) |
| **Salute, costanza, promemoria** | **6** / 10 | Un numero solo che spiega sé stesso, promemoria garbati che si diradano | −2 un sintomo lieve riscrive il passato: da 8 a 94 giorni di fila ([#6](https://github.com/hackerinotrollerino/Fulcro/issues/6)) · −1 due settimane di vacanza costano 78 punti su 100 (6.2) · −0,5 la pausa vale come allenamento ([#8](https://github.com/hackerinotrollerino/Fulcro/issues/8)) · −0,5 corsa e bici non contano ([#18](https://github.com/hackerinotrollerino/Fulcro/issues/18)) |
| **Acqua** | **4** / 7 | Obiettivo ragionato e spiegato, un tocco per segnare, tetto all'ora | −1,5 a chi non risponde arrivano fino a 14 avvisi al giorno, tutti i giorni ([#12](https://github.com/hackerinotrollerino/Fulcro/issues/12)) · −0,5 «Segna da solo» può inventare o raddoppiare bicchieri ([#10](https://github.com/hackerinotrollerino/Fulcro/issues/10), [#11](https://github.com/hackerinotrollerino/Fulcro/issues/11)) · −0,5 promette avvisi che non può mandare ([#13](https://github.com/hackerinotrollerino/Fulcro/issues/13)) · −0,5 avviso doppio dopo la ricarica dell'orologio ([#26](https://github.com/hackerinotrollerino/Fulcro/issues/26)) |
| **Pelle** | **4,5** / 5 | Prudente, graduale, con le prove dichiarate | −0,5 il suo avviso può aprire la pagina dell'acqua ([#14](https://github.com/hackerinotrollerino/Fulcro/issues/14)) |
| **Instagram** | **5** / 5 | La pausa ferma senza giudicare, i conti tornano, le alternative sono concrete | Nessuno. Solo una frase fuori orario in piena notte ([#33](https://github.com/hackerinotrollerino/Fulcro/issues/33)) |
| **Uso di ogni giorno (UX)** | **7** / 10 | Quasi tutto a uno o due tocchi, scelte già fatte, nessuna registrazione | −1 «Inizia» fuori vista in Oggi ([#15](https://github.com/hackerinotrollerino/Fulcro/issues/15)) · −0,5 invito al test non rimandabile ([#16](https://github.com/hackerinotrollerino/Fulcro/issues/16)) · −0,5 solo dieci sessioni, nessuna cancellabile ([#17](https://github.com/hackerinotrollerino/Fulcro/issues/17)) · −0,5 attrezzi dati per scontati ([#20](https://github.com/hackerinotrollerino/Fulcro/issues/20)) · −0,5 fuori dall'app c'è solo l'acqua (6.5) |
| **Aspetto e testi (UI)** | **9,5** / 10 | Carattere proprio, tema chiaro e scuro curati, testi brevi e gentili | −0,5 il grafico della Salute fa sembrare un crollo un calo di pochi punti ([#19](https://github.com/hackerinotrollerino/Fulcro/issues/19)) |
| **Accessibilità** | **4,5** / 7 | Testi sempre ben contrastati, tasti grandi, tema scuro completo, sessione leggibile anche con il testo al 200% | −1,5 con TalkBack non si riesce a fermare una serie ([#29](https://github.com/hackerinotrollerino/Fulcro/issues/29)) · −0,5 con lo schermo ingrandito il tempo si taglia ([#27](https://github.com/hackerinotrollerino/Fulcro/issues/27)) · −0,5 grafici con numeri falsi e colonne poco visibili ([#28](https://github.com/hackerinotrollerino/Fulcro/issues/28)) |
| **Orologio** | **5,5** / 7 | Acqua autonoma, riquadro e quadrante che si leggono a colpo d'occhio, allarme deciso al polso | −0,5 permessi sovrapposti al primo avvio ([#25](https://github.com/hackerinotrollerino/Fulcro/issues/25)) · −0,5 nelle serie a tempo domina il battito e non il tempo (sezione 5) · −0,5 un tocco sbagliato su «Ho bevuto» si toglie solo dal telefono (sezione 5) |
| **Affidabilità e prestazioni** | **5** / 6 | Riprende una sessione interrotta anche se il telefono la chiude, recupera i file rovinati, resta veloce dopo anni | −0,5 due intoppi rari: «Collega» che non risponde dopo due rifiuti ([#30](https://github.com/hackerinotrollerino/Fulcro/issues/30)), giorno che non cambia a mezzanotte ([#32](https://github.com/hackerinotrollerino/Fulcro/issues/32)) · −0,5 la copia dei dati c'è, ma nessuno la propone (7.3) |
| **Privacy e sicurezza informatica** | **4** / 4 | Nessun server, aggiornamenti firmati e controllati, azioni interne non raggiungibili da altre app | Nessuno |
| **Codice, test, rilascio** | **3** / 4 | Logica separata e ben provata (185 test), codice asciutto, rilascio con controlli automatici | −0,5 orologio e interfaccia senza test (sezione 8) · −0,5 `main` fermo alla 0.6.1 (sezione 8) |
| **Totale** | **76 / 100** | | |

**Come leggere il voto.** Un difetto pesa per quello che provoca, non per quanto è lungo da correggere: la issue #6 è una riga sola ma toglie due punti, perché falsa per sempre i numeri che tengono viva la motivazione. Instagram e privacy hanno il massimo perché, cercando con impegno, non ho trovato niente che cambi l'uso. Le minuzie raccolte nella [#33](https://github.com/hackerinotrollerino/Fulcro/issues/33) non tolgono punti.

### Tre giorni fa era 75: che cosa è cambiato

C'è già un'analisi della versione 0.6.1 (non è nel repository), con voto 75. Ho controllato che fine hanno fatto quei punti:

| | 0.6.1 | 0.10.0 |
|---|---|---|
| Difetti segnalati allora | 24 | **0**: tutti corretti |
| Suggerimenti d'uso | 8 | **tutti realizzati**: cambiare un esercizio, riprendere la sessione, ritmo a voce, copia automatica… |
| Test automatici | 69 | **205**, più i controlli a ogni push |
| Peso dell'app | 46,5 MB | **24 MB** |
| Robot 3D in pausa | 95% di un core | **25%** |
| Robot 3D con l'app in secondo piano | 95% | **2%** |

È un lavoro notevole per 25 commit. Il voto resta vicino per due motivi:
- **L'app fa molto di più.** Acqua, pelle, Instagram e l'orologio che avvisa da solo sono nuovi, e diversi difetti di oggi stanno lì.
- **Le prove sono più dure.** TalkBack usato con gesti veri, tre misure di orologio, mille persone simulate: allora non c'erano.

Con le aree e i pesi di quell'analisi, la 0.10.0 starebbe intorno a **80**.

## 2. Come ho lavorato

| Che cosa | Come |
|---|---|
| Codice | Letto tutto: `core`, `app`, `wear`, `updates`, script di Blender, CI e rilascio. Circa 13.700 righe di Kotlin più 2.100 di test |
| Controlli automatici | 205 test su 205 passati; lint senza errori su telefono, orologio e aggiornamenti; compilazioni di prova riuscite |
| Prove dal vivo | Due emulatori Android 16 (1080×2400) e uno Wear OS (API 36), con quattro mesi di dati finti, battito finto e un finto Instagram |
| Simulazioni | La logica vera dell'app fatta girare per mesi: 1.000 persone casuali, sei abitudini settimanali per sei mesi, quattro settimane di avvisi ignorati, vacanze da 2 a 14 giorni |
| Verifica delle correzioni | Le correzioni più importanti provate in una copia usa e getta. Il repository non è stato toccato |

Due agenti (Opus 5.6) hanno lavorato in parallelo sull'orologio e su accessibilità e casi limite. I loro risultati li ho ricontrollati prima di aprire le issue.

**La regola che mi sono dato:** una issue solo per quello che ho riprodotto, dal vivo o facendo girare la logica dell'app. Dove un pezzo è solo letto nel codice, la issue lo dice. I sospetti che non hanno retto sono elencati in fondo.

«Backend» qui vuol dire la logica in `core`, il salvataggio dei dati, i servizi in secondo piano, il collegamento con l'orologio e gli aggiornamenti: un server non c'è, ed è un pregio.

## 3. Che cosa funziona molto bene

Sono fatti controllati, non complimenti.

**L'allenamento**
- Il generatore di sessioni regge a tutto. Ho simulato 1.000 persone a caso per 90 giorni (attrezzi, tempi, stanchezza, sintomi, voti tutti casuali): **89.193 sessioni e 989.284 serie, nessun errore**. Mai un esercizio oltre lo sforzo consentito, mai un attrezzo che manca, mai tre giorni di forza di fila, mai più lungo del tempo scelto.
- Il tempo scelto viene rispettato davvero: chiedendo 25 minuti le sessioni durano fra 22 e 25, chiedendone 10 fra 8 e 10.
- Il robot 3D mostra ogni movimento, si gira con un dito e accende i muscoli al lavoro. È la cosa più riconoscibile dell'app, e insegna meglio di un testo.
- La schermata di sessione si legge da lontano: un numero enorme, un solo tasto principale, voce e vibrazione per chi non guarda. Girando il telefono si riorganizza: robot a sinistra, comandi a destra.
- La voce abbassa la musica solo mentre parla, non la interrompe.
- Se Android chiude l'app a metà serie, alla riapertura propone di riprendere da lì, e il tempo di assenza non conta come allenamento.

**La sicurezza**
- Un sintomo serio blocca gli allenamenti finché non viene chiarito, con parole semplici e il 112 in evidenza.
- Le domande sulla pelle chiedono prima le controindicazioni (isotretinoina, gravidanza, cortisone), e il trattamento parte piano.
- L'allarme del battito lo decide l'orologio: funziona anche senza telefono, passa il «Non disturbare» e non scatta per un solo valore strano.
- Sull'acqua c'è un tetto di un litro all'ora, e gli avvisi si fermano se segnali gambe gonfie.

**La cura dei dettagli**
- L'app si accorge da sola quando la pausa di Instagram ha perso il permesso e lo scrive in prima pagina.
- L'orologio tiene il conto dell'acqua da solo, anche lontano dal telefono. Dopo un riavvio la sveglia torna al suo posto senza aprire l'app.
- Il pulsante spento dice perché è spento («Manca la prima risposta»).
- La stessa corsa registrata da due app, o anche dall'orologio, viene contata una volta sola minuto per minuto.
- I promemoria di allenamento e pelle si diradano se li ignori. (L'acqua no: è la issue [#12](https://github.com/hackerinotrollerino/Fulcro/issues/12).)
- Il README dichiara fonti e limiti di ogni numero, e distingue gli studi dalle scelte dell'app.

**Privacy e solidità**
- Nessun server, nessun account, nessuna statistica inviata. L'unica connessione a internet che l'app apre è verso le release del progetto, per aggiornarsi.
- Ogni aggiornamento viene controllato per impronta SHA-256, firma, nome e versione prima di installarsi, e mai durante una sessione.
- Le azioni che cambiano i dati passano da una porta interna: un'altra app non può far partire una sessione né segnare una bevuta.
- Un file rovinato non cancella tutto: l'app recupera quello che si legge e tiene da parte l'originale.
- Un ripristino non può fare danni. Un file tagliato, vuoto o di un'altra app viene rifiutato con un messaggio chiaro; se ne manca un pezzo l'app lo dice prima di procedere; «Annulla il ripristino» rimette i dati com'erano, identici byte per byte.
- La copia salvata a mano è completa: ci sono anche i battiti, che l'app tiene in file separati.
- Cinque anni di uso quotidiano peserebbero circa 5 MB, e la Salute si ricalcolerebbe in 38 millisecondi (misurato su PC).
- 205 test su 205 passano, nessun errore di lint, telefono da 24 MB e orologio da 3.

## 4. Che cosa non va

28 issue aperte. Ognuna spiega che cosa succede, da quale punto del codice nasce e come correggerla; per i difetti ci sono i passi o la prova fatta. «Provata» vuol dire che ho applicato la correzione in una copia dell'app e ho visto sparire il difetto.

| Gravità | Issue | In breve | Correzione |
|---|---|---|---|
| 🔴 Alta | [#22](https://github.com/hackerinotrollerino/Fulcro/issues/22) | Orologio da 41 mm: «Non sto bene» sparisce e «chiama il 112» perde il numero | Cinque righe, **provata** |
| 🔴 Alta | [#29](https://github.com/hackerinotrollerino/Fulcro/issues/29) | Con TalkBack non si riesce a fermare una serie a tempo | Una riga, **provata** |
| 🔴 Alta | [#6](https://github.com/hackerinotrollerino/Fulcro/issues/6) | Un sintomo lieve segnato oggi trasforma in riposo tutti i giorni saltati del passato | Una riga, **provata** |
| 🔴 Alta | [#7](https://github.com/hackerinotrollerino/Fulcro/issues/7) | Chi sblocca una variante più dura e non ci riesce resta bloccato lì | Quattro righe, **provata** |
| 🟠 Media | [#12](https://github.com/hackerinotrollerino/Fulcro/issues/12) | Chi non risponde agli avvisi dell'acqua ne riceve il doppio, senza mai diradarsi | Media |
| 🟠 Media | [#11](https://github.com/hackerinotrollerino/Fulcro/issues/11) | «Segna da solo» registra bicchieri per avvisi mai comparsi | Piccola |
| 🟠 Media | [#10](https://github.com/hackerinotrollerino/Fulcro/issues/10) | «Segna da solo» può contare due volte lo stesso bicchiere (telefono e orologio) | Media |
| 🟠 Media | [#26](https://github.com/hackerinotrollerino/Fulcro/issues/26) | Dopo una ricarica dell'orologio l'avviso può arrivare due volte | Piccola |
| 🟠 Media | [#13](https://github.com/hackerinotrollerino/Fulcro/issues/13) | «Prossimo avviso alle…» anche con le notifiche negate | Piccola |
| 🟠 Media | [#8](https://github.com/hackerinotrollerino/Fulcro/issues/8) | Pausa e attese contano come minuti di allenamento | Piccola |
| 🟠 Media | [#9](https://github.com/hackerinotrollerino/Fulcro/issues/9) | Correggere la faccina sbagliata non annulla l'effetto della prima | Piccola |
| 🟠 Media | [#21](https://github.com/hackerinotrollerino/Fulcro/issues/21) | Un doppio tocco su «Fatto» salta recupero e voto | Piccola |
| 🟠 Media | [#23](https://github.com/hackerinotrollerino/Fulcro/issues/23) | Orologio: un battito vecchio vale come attuale, e l'allarme può non fermarsi | Piccola |
| 🟠 Media | [#24](https://github.com/hackerinotrollerino/Fulcro/issues/24) | Orologio: se un'altra app sta misurando, il battito non riparte più | Piccola |
| 🟠 Media | [#31](https://github.com/hackerinotrollerino/Fulcro/issues/31) | Nel test iniziale lo schermo si spegne a metà cronometro, e il risultato si gonfia | Tre righe, **provata** |
| 🟠 Media | [#25](https://github.com/hackerinotrollerino/Fulcro/issues/25) | Orologio: permessi chiesti due volte insieme, nessuna strada dopo un rifiuto | Piccola |
| 🟠 Media | [#27](https://github.com/hackerinotrollerino/Fulcro/issues/27) | Schermo ingrandito: il conto alla rovescia dice «0:3» invece di «0:37». In orizzontale non si vede «Cambia lato» | Una riga per il tempo, **provata** |
| 🟠 Media | [#28](https://github.com/hackerinotrollerino/Fulcro/issues/28) | Grafici a colonne: numeri falsi col testo grande, colonne quasi invisibili nel tema chiaro | Piccola, **provata** |
| 🟡 Bassa | [#14](https://github.com/hackerinotrollerino/Fulcro/issues/14) | Il widget dell'acqua e l'avviso della pelle si scambiano la destinazione; iniziare una sessione cancella l'avviso dell'acqua | Due numeri, **provata** |
| 🟡 Bassa | [#30](https://github.com/hackerinotrollerino/Fulcro/issues/30) | Dopo due rifiuti il tasto «Collega» di Connessione Salute non fa più niente | Piccola |
| 🟡 Bassa | [#32](https://github.com/hackerinotrollerino/Fulcro/issues/32) | A mezzanotte, con l'app aperta, il giorno non cambia e i bicchieri sembrano non registrarsi | Cinque righe, **provata** |
| 🟡 Bassa | [#33](https://github.com/hackerinotrollerino/Fulcro/issues/33) | Sette piccole incongruenze: frasi fuori orario, risposte perse a metà del test, testi tagliati o in inglese, scelte lette due volte da TalkBack | Piccola, in parte **provata** |
| 🔵 Miglioria | [#15](https://github.com/hackerinotrollerino/Fulcro/issues/15) | Oggi si apre senza nessun «Inizia» in vista | Una condizione, **provata** |
| 🔵 Miglioria | [#16](https://github.com/hackerinotrollerino/Fulcro/issues/16) | L'invito al test non si può rimandare e nasconde gli altri | Piccola |
| 🔵 Miglioria | [#17](https://github.com/hackerinotrollerino/Fulcro/issues/17) | Solo le ultime 10 sessioni, e una sbagliata non si toglie | Media |
| 🔵 Miglioria | [#18](https://github.com/hackerinotrollerino/Fulcro/issues/18) | Corsa e bici non contano per Salute, giorni di fila e promemoria | Media |
| 🔵 Miglioria | [#19](https://github.com/hackerinotrollerino/Fulcro/issues/19) | Il grafico della Salute fa sembrare un crollo un calo di pochi punti | Piccola, **provata** |
| 🔵 Miglioria | [#20](https://github.com/hackerinotrollerino/Fulcro/issues/20) | Al primo avvio l'app dà per scontati elastico e tavolo robusto | Piccola |

### Prima e dopo, nella copia di prova

**Orologio da 41 mm** ([#22](https://github.com/hackerinotrollerino/Fulcro/issues/22)): torna «Non sto bene», e il 112 si legge per primo.

![Orologio da 41 mm, prima e dopo la correzione](immagini/orologio-41mm.png)

**TalkBack durante una serie** ([#29](https://github.com/hackerinotrollerino/Fulcro/issues/29)): il riquadro verde è il cursore. Dopo un tocco su «Ferma» oggi resta in alto.

![TalkBack, prima e dopo la correzione](immagini/talkback.png)

**Schermo ingrandito** ([#27](https://github.com/hackerinotrollerino/Fulcro/issues/27)): il tempo torna intero.

![Tempo tagliato, prima e dopo la correzione](immagini/tempo-tagliato.png)

**Grafici a colonne** ([#28](https://github.com/hackerinotrollerino/Fulcro/issues/28)): valori veri e colonne visibili. Le date restano corte: a questa misura conviene mostrarne una sì e una no.

![Grafico a colonne, prima e dopo la correzione](immagini/grafico-colonne.png)

## 5. UI e UX, schermata per schermata

**L'impressione generale.** L'interfaccia ha un carattere suo: forme morbide, numeri grandi, i colori presi dallo sfondo del telefono, movimenti che servono a capire. I testi sono la parte migliore: brevi, caldi, mai colpevolizzanti, e dicono sempre che cosa succede dopo.

| Schermata | Che cosa funziona | Che cosa manca |
|---|---|---|
| **Oggi** | Salute, settimana e un tocco per segnare acqua e pelle. «Cambia» su ogni esercizio | L'allenamento sta sotto la piega ([#15](https://github.com/hackerinotrollerino/Fulcro/issues/15)). Pagina lunga: quattro o cinque schermate |
| **Primo avvio** | Nessuna registrazione, si può iniziare subito | Non chiede quali attrezzi hai ([#20](https://github.com/hackerinotrollerino/Fulcro/issues/20)), l'invito al test non si può rimandare ([#16](https://github.com/hackerinotrollerino/Fulcro/issues/16)) |
| **Sessione** | La migliore dell'app: robot, numero gigante, un tasto, voce, vibrazione, faccine. «Non sto bene» a due tocchi | Con TalkBack non si riesce a fermarla ([#29](https://github.com/hackerinotrollerino/Fulcro/issues/29)). Con lo schermo ingrandito il tempo si taglia, e in orizzontale «Cambia lato» non si vede ([#27](https://github.com/hackerinotrollerino/Fulcro/issues/27)). Un tocco sbagliato sulla faccina non si corregge davvero ([#9](https://github.com/hackerinotrollerino/Fulcro/issues/9)); la pausa conta come allenamento ([#8](https://github.com/hackerinotrollerino/Fulcro/issues/8)) |
| **Riepilogo** | Racconta la sessione in dieci secondi: Salute, record, sudore, viso | Solo una minuzia: 92 ml di sudore diventano «circa 50» ([#33](https://github.com/hackerinotrollerino/Fulcro/issues/33)) |
| **Acqua** | Il livello che sale, «Perché oggi 1,65 litri», bicchieri che si tolgono con un tocco | Promette avvisi che non può mandare ([#13](https://github.com/hackerinotrollerino/Fulcro/issues/13)) e ne manda troppi a chi non risponde ([#12](https://github.com/hackerinotrollerino/Fulcro/issues/12)) |
| **Pelle** | Domande semplici, controindicazioni prima di tutto, guida con le prove | Solo una minuzia: se Android chiude l'app a metà delle domande, si ricomincia ([#33](https://github.com/hackerinotrollerino/Fulcro/issues/33)) |
| **Instagram** | La pausa è esemplare: numeri senza giudizio, «Lascia stare» come scelta principale, un'alternativa concreta | Solo una minuzia: in piena notte la frase è quella della sera ([#33](https://github.com/hackerinotrollerino/Fulcro/issues/33)) |
| **Esercizi** | Griglia chiara, filtri, scheda con robot e muscoli, varianti più facili e più dure | «Per te» mostra solo l'ultima volta (vedi 7.2) |
| **Andamenti** | Ricca e spiegata a parole, muscoli della settimana sul robot | Solo le ultime 10 sessioni, nessuna cancellazione ([#17](https://github.com/hackerinotrollerino/Fulcro/issues/17)). Le colonne nel tema chiaro quasi non si vedono, e col testo grande i numeri diventano falsi ([#28](https://github.com/hackerinotrollerino/Fulcro/issues/28)) |
| **Salute** | Dice quanto sali e quanto scendi, prossimi traguardi vicini | Il grafico trasforma un calo di 6 punti in un crollo ([#19](https://github.com/hackerinotrollerino/Fulcro/issues/19)) |
| **Profilo** | Ordinato, ogni voce spiega il suo effetto | Copia dei dati da scoprire da soli (vedi 7.3) |
| **Notifiche** | Anello della Salute, contenuto della sessione, «Inizia» dalla notifica | Con il widget dell'acqua sulla Home, l'avviso della pelle può aprire l'acqua e viceversa; iniziare una sessione cancella l'avviso dell'acqua ([#14](https://github.com/hackerinotrollerino/Fulcro/issues/14)) |
| **Widget e scorciatoia** | Il widget dell'acqua è bello e il «+» funziona senza aprire l'app | Solo acqua, e l'app non dice che esiste (vedi 6.5) |
| **Orologio** | Acqua: un numero, una frase, un tasto. Notifica, riquadro e dato sul quadrante sono la parte migliore. L'allarme rosso è inequivocabile | Sul 41 mm sparisce «Non sto bene» ([#22](https://github.com/hackerinotrollerino/Fulcro/issues/22)). Nelle serie a tempo il battito è grande il doppio del tempo, che è ciò che si guarda. Un tocco sbagliato su «Ho bevuto» si toglie solo dal telefono: basterebbe «Annulla» per qualche secondo |

### Accessibilità, misurata

| Voce | Esito | Misura |
|---|---|---|
| Contrasto dei testi | ✅ Bene | Nessuno sotto 4,5:1, misurato sui pixel in tema chiaro e scuro |
| Misura dei tasti | ✅ Bene | Tutti almeno 48 dp |
| Tema scuro | ✅ Bene | Nessun riquadro chiaro dimenticato, nessuna icona sparita |
| Sessione con il testo al 200% | ✅ Bene | Tutto leggibile e raggiungibile |
| Animazioni di sistema spente | ✅ Bene | Sessione usabile in ogni fase |
| Schermo grande (2208×1840) | ✅ Bene | Robot a sinistra, comandi a destra |
| TalkBack fuori dalle serie | ✅ Bene | Ordine logico, nomi e stati giusti. Unico neo: le scelte si leggono due volte ([#33](https://github.com/hackerinotrollerino/Fulcro/issues/33)) |
| TalkBack durante una serie a tempo | ❌ Da correggere | «Pausa» e «Ferma» non si raggiungono ([#29](https://github.com/hackerinotrollerino/Fulcro/issues/29)) |
| Grafici con il testo al 200% | ❌ Da correggere | 152 si legge «15» ([#28](https://github.com/hackerinotrollerino/Fulcro/issues/28)) |
| Grafici senza colori (modalità Riposo) | ❌ Da correggere | Le colonne normali spariscono ([#28](https://github.com/hackerinotrollerino/Fulcro/issues/28)) |
| Schermo ingrandito al massimo | ❌ Da correggere | 37 secondi si leggono «0:3» ([#27](https://github.com/hackerinotrollerino/Fulcro/issues/27)) |

Le basi sono solide: i difetti stanno in tre punti precisi e le correzioni sono già provate. Le misure le ha fatte un agente su emulatore, e le ho ricontrollate a campione.

## 6. Come portarla nella vita di tutti i giorni

Fulcro oggi è un'ottima app **da aprire**. Per entrare nella giornata deve chiedere meno e farsi trovare nel momento giusto. Le proposte sono in ordine di valore rispetto allo sforzo. Quasi tutte riusano pezzi che ci sono già.

### 6.1 «Adesso»: una sola cosa in cima a Oggi
**Impegno: piccolo.** L'app sa già che cosa manca in ogni momento. Quando apri Instagram, `Scroll.instead()` guarda la giornata e propone un'alternativa: allenamento, acqua, pelle o sonno. È la funzione più intelligente dell'app, ed è nascosta dove la vede solo chi sta per distrarsi.

La stessa idea in cima a Oggi, con un tasto solo:

| Quando | Che cosa mostra |
|---|---|
| Appena svegli | «Un bicchiere e il viso: tre minuti» |
| All'ora in cui ti alleni di solito | «Gambe e addominali, 24 minuti» con **Inizia** |
| Un'ora prima di dormire | «Il viso, poi posa il telefono» |
| Tutto fatto | «Per oggi sei a posto» |

Ho interrogato quella funzione su una giornata finta: sa che cosa manca, ma mette l'allenamento per primo già alle 7:20. Per «Adesso» deve rispettare anche l'ora: acqua appena svegli, allenamento da un'ora prima del tuo orario solito (che `Reminders.time()` calcola già), pelle nei suoi due momenti.

Risolve anche la issue [#15](https://github.com/hackerinotrollerino/Fulcro/issues/15): oggi con tutte le schede attive il tasto Inizia non si vede.

### 6.2 «Sono in pausa»: vacanze, influenza, periodi pieni
**Impegno: piccolo.** È il momento in cui è più facile smettere, e il costo si misura. Partendo da Salute 100 e 17 settimane di fila:

| Giorni senza allenarsi | Salute | Settimane di fila | Giorni di fila per tornare come prima |
|---|---|---|---|
| 3 | 88 | 17 | 8 |
| 7 | 64 | 0 | 15 |
| 14 | **22** | 0 | **23** |

Due settimane al mare cancellano quattro mesi di costanza. Serve «Sono in pausa fino al…», nel Profilo e nel promemoria: Salute ferma, avvisi zitti, al ritorno una sessione leggera. Il giorno «fermo» esiste già nel codice (`Kind.FERMO`): basta un modo per dichiararlo.

### 6.3 Meno avvisi, più accorpati
**Impegno: piccolo.** Chi risponde a tutto riceve ogni giorno 7-10 avvisi per l'acqua, 2 per la pelle e 1-2 per l'allenamento. Chi non risponde ne riceve ancora di più ([#12](https://github.com/hackerinotrollerino/Fulcro/issues/12)). Oltre a diradarli:
- la mattina un avviso unico, «Un bicchiere e il viso», con due tasti;
- con l'orologio al polso, solo una vibrazione leggera.

### 6.4 Due minuti alla scrivania
**Impegno: medio.** Oggi la sessione più corta è di 10 minuti con riscaldamento, tappetino e abiti comodi. Chi sta seduto tutto il giorno ha bisogno anche d'altro, e gli esercizi ci sono già: mento indietro, estensione sulla sedia, angeli al muro, apertura del petto, polpacci, equilibrio su una gamba. Si fanno vestiti, in due minuti.

Un tasto «Due minuti» in Oggi, e dall'orologio un invito dopo un paio d'ore senza passi. Secondo le [linee guida OMS del 2020](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC7719906/), sostituire il tempo seduto con movimento di qualsiasi intensità, anche leggera, fa bene.

Aiuterebbe anche chi parte piano: nella simulazione, due sessioni da 10 minuti a settimana lasciano la Salute **fra 0 e 6 anche dopo sei mesi**. È un messaggio duro per chi ha appena trovato un'abitudine. Una pausa di due minuti potrebbe almeno non farla scendere.

### 6.5 Allenarsi da fuori l'app
**Impegno: piccolo.**
- **Scorciatoia «Allenati 10 minuti»** tenendo premuta l'icona. L'ho provata in una copia: bastano cinque righe in `shortcuts.xml`, perché la porta interna esiste già.
- **Un widget «Oggi»** con l'anello della Salute, la settimana e il tasto Inizia. Adesso c'è solo quello dell'acqua, che per giunta l'app non nomina mai: dopo qualche giorno d'uso potrebbe proporre «Mettilo sulla Home» con un tocco (`requestPinAppWidget`).

### 6.6 Il movimento fatto fuori conta
**Impegno: medio.** Una corsa, una partita, una pedalata oggi valgono solo per l'acqua ([#18](https://github.com/hackerinotrollerino/Fulcro/issues/18)). Il primo passo è il più semplice: se oggi ti sei già mosso, il promemoria tace.

### 6.7 Il recupero sempre in vista
**Impegno: piccolo, da provare su un telefono vero.** Durante una sessione si cambia spesso app: musica, messaggi. Android 16 ha i [Live Updates](https://developer.android.com/develop/ui/views/notifications/live-update), che mettono un'etichetta con il conto alla rovescia nella barra di stato. La notifica della sessione rispetta già tutti i requisiti. Mancano il permesso `POST_PROMOTED_NOTIFICATIONS` nel manifesto e `setRequestPromotedOngoing(true)`.

L'ho provato in una copia: la richiesta parte, ma l'emulatore ha la prima versione di Android 16 e non la mostra. Quindi l'effetto non l'ho visto.

### 6.8 Il sonno come quarta area di Cura
**Impegno: medio-grande.** Il sonno è già il dato più usato dietro le quinte: decide quanto è dura la sessione, quando arriva il primo bicchiere, a che ora parte la routine della sera, quanto dura il respiro prima di Instagram. In primo piano però è solo un grafico in Andamenti.

Un'area Sonno metterebbe insieme la sera, che oggi è fatta di pezzi staccati: «Per svegliarti alle 7 dopo 8 ore, a letto alle 23», poi viso, telefono in carica in un'altra stanza, pausa di Instagram più lunga.

## 7. Come farla durare oltre i primi mesi

### 7.1 La progressione finisce presto
**Impegno: grande, ma si può dividere.** Tre sessioni da 25 minuti a settimana, fatica giusta, livello di partenza medio. Quanti esercizi di forza sono già al massimo delle ripetizioni e senza una variante più dura?

| Settimana 4 | Settimana 12 | Settimana 24 | Settimana 40 |
|---|---|---|---|
| 9% | **44%** | 55% | **77%** |

Dal terzo mese quasi metà del lavoro di forza resta uguale a sé stesso. In ordine di costo:
1. **Versione lenta**: tre secondi a scendere. Stesse animazioni rallentate, stessa voce che conta. È il modo più economico di aggiungere un gradino a tutto il catalogo.
2. **Una quarta serie** a chi è al massimo da due settimane.
3. **Cinque esercizi nuovi** dove il catalogo è scoperto: flessioni a V per le spalle (oggi nessun esercizio di forza le allena per prime), rematore sotto il tavolo (l'unico rematore richiede l'elastico), ponte su una gamba, affondo con il piede sulla sedia, tenuta a barchetta.

### 7.2 Far vedere la strada fatta
**Impegno: piccolo.** Nella scheda di un esercizio «Per te» mostra solo l'ultima volta. I dati di mesi ci sono e il componente del grafico anche: una frase come «Flessioni: da 6 a 14 in tre mesi» racconta i progressi meglio di una medaglia. Va insieme allo storico completo ([#17](https://github.com/hackerinotrollerino/Fulcro/issues/17)).

Lo stesso vale per il test. L'app consiglia di rifarlo ogni 4-6 settimane, ma non lo ricorda mai, e il risultato nuovo cancella quello vecchio. Tenere i risultati e metterli a confronto («Plank: da 35 a 70 secondi») è il modo più onesto di dire che sta funzionando.

### 7.3 Proteggere i dati prima che servano
**Impegno: piccolo.** La copia settimanale automatica esiste, ma nessuno la propone. Se il telefono si perde, si perde tutto. Dopo dieci sessioni un invito solo: «Hai qualcosa da non perdere: scegli dove tenere una copia». Conviene anche ricordare che una cartella sullo stesso telefono non protegge dal furto o dal guasto.

## 8. In che ordine lo farei

**Subito** (piccole, **tutte già provate in una copia**: tolgono i difetti che contano)
1. Orologio: il 112 come prima parola e «Non sto bene» sempre visibile ([#22](https://github.com/hackerinotrollerino/Fulcro/issues/22)): cinque righe
2. TalkBack che può fermare la serie ([#29](https://github.com/hackerinotrollerino/Fulcro/issues/29)): una riga
3. Il sintomo lieve che riscrive il passato ([#6](https://github.com/hackerinotrollerino/Fulcro/issues/6)): una riga
4. La variante troppo dura che non torna indietro ([#7](https://github.com/hackerinotrollerino/Fulcro/issues/7)): quattro righe
5. Il tempo tagliato con lo schermo ingrandito ([#27](https://github.com/hackerinotrollerino/Fulcro/issues/27)): una riga
6. Il tasto Inizia sempre in vista ([#15](https://github.com/hackerinotrollerino/Fulcro/issues/15)): una condizione

**Poi** (rendono affidabili i numeri e gli avvisi)
- Acqua: avvisi che si diradano, «Segna da solo» onesto, permesso chiesto al posto giusto, niente doppioni ([#10](https://github.com/hackerinotrollerino/Fulcro/issues/10), [#11](https://github.com/hackerinotrollerino/Fulcro/issues/11), [#12](https://github.com/hackerinotrollerino/Fulcro/issues/12), [#13](https://github.com/hackerinotrollerino/Fulcro/issues/13), [#26](https://github.com/hackerinotrollerino/Fulcro/issues/26))
- Sessione: pausa, faccine e doppio tocco ([#8](https://github.com/hackerinotrollerino/Fulcro/issues/8), [#9](https://github.com/hackerinotrollerino/Fulcro/issues/9), [#21](https://github.com/hackerinotrollerino/Fulcro/issues/21))
- Orologio: battito che riparte, allarme che si ferma, permessi in ordine ([#23](https://github.com/hackerinotrollerino/Fulcro/issues/23), [#24](https://github.com/hackerinotrollerino/Fulcro/issues/24), [#25](https://github.com/hackerinotrollerino/Fulcro/issues/25))

**La prossima versione** (il salto nella vita quotidiana)
- «Adesso» in cima a Oggi, «Sono in pausa», scorciatoia e widget (6.1, 6.2, 6.5)

**Più avanti**
- Due minuti alla scrivania, versione lenta degli esercizi, area Sonno (6.4, 7.1, 6.8)

**Un appunto sul metodo.** Le quattro PR aperte ([#2](https://github.com/hackerinotrollerino/Fulcro/pull/2), [#3](https://github.com/hackerinotrollerino/Fulcro/pull/3), [#4](https://github.com/hackerinotrollerino/Fulcro/pull/4), [#5](https://github.com/hackerinotrollerino/Fulcro/pull/5)) sono una sull'altra e in bozza, mentre `main` è fermo alla 0.6.1 e i dispositivi alla 0.10.0. Chi apre il repository legge un README che non conosce acqua, pelle e Instagram. Conviene unirle in ordine e rilasciare da `main`. E i difetti dell'orologio stanno quasi tutti in 1.385 righe **senza nemmeno un test**: già tre schermate fotografate alle tre misure avrebbero mostrato il più grave.

## 9. Sospetti scartati

Li elenco perché anche un controllo andato bene è un'informazione.

- **Lentezza con anni di dati**: misurata, trascurabile.
- **Sessioni di Fulcro rilette come allenamenti esterni**: no, vengono escluse.
- **Giorni di malessere del passato che cambiano quando i dati di sonno invecchiano**: no, i dati non vengono mai potati.
- **Sessioni più corte del tempo scelto**: no, scarto di uno o tre minuti (con 45 minuti e molta stanchezza scendono a 37, ed è giusto).
- **Il sonno letto ma mai mostrato**: il grafico c'è, in Andamenti.
- **Sveglie dell'orologio perse dopo un riavvio**: no, tornano da sole.
- **Due tocchi rapidi sul riquadro dell'acqua**: contano una bevuta sola, com'è giusto.
- **Misura del battito che resta accesa se l'app dell'orologio si chiude**: no, il sistema la ferma entro circa quattro minuti.
- **Sessione persa ruotando il telefono, o quando Android libera memoria**: no, in entrambi i casi.
- **L'avviso dell'acqua che copre la notifica della sessione**: no, durante la sessione l'acqua aspetta. Succede il contrario, ed è nella issue [#14](https://github.com/hackerinotrollerino/Fulcro/issues/14).
- **Due copie identiche appena scelta la cartella**: no, un file solo, cinque volte su cinque.
- **Testi sbiaditi e tasti piccoli segnalati dallo strumento automatico**: falsi allarmi, erano elementi scorsi a metà.

## 10. Che cosa non ho potuto verificare

- Il collegamento vero fra telefono e orologio: gli emulatori non si abbinano. Lo scambio dei dati è stato provato pezzo per pezzo.
- Il battito da un polso vero, la voce ad alta voce, la batteria di una giornata intera.
- **Da provare al polso prima di tutto il resto:** l'allarme del battito a schermo spento. Le vibrazioni ripetute usano un'attesa semplice (`delay`, senza `WakeLock`): se il processore si addormenta potrebbero diradarsi. È poco probabile, perché la misura lo sveglia spesso, ma riguarda la sicurezza.
- Il consumo del robot 3D in movimento: l'emulatore traduce la grafica e gonfia i numeri.
- I [Live Updates](https://developer.android.com/develop/ui/views/notifications/live-update) della proposta 6.7: serve un telefono con Android 16 aggiornato.
- TalkBack su un telefono vero: l'emulatore è più lento, quindi i tempi di reazione possono cambiare.
- Lo schermo diviso vero: l'ho simulato rimpicciolendo la finestra.
- Tema scuro e testo grande su tutte le schermate: mancano il widget, la pausa di Instagram, «Fermati e siediti», la scheda di un esercizio e Muscoli.
- Mentre il robot 3D si carica, l'immagine che lo sostituisce ha un bordo rettangolare visibile. Sull'emulatore si nota, su un telefono potrebbe durare un attimo: basta guardarlo una volta.

## Fonti

- Android, [Live Updates](https://developer.android.com/develop/ui/views/notifications/live-update): requisiti ed etichetta nella barra di stato
- Android, [Connessione Salute: permessi](https://developer.android.com/health-and-fitness/health-connect/ui/permissions) e [lettura dei dati](https://developer.android.com/health-and-fitness/guides/health-connect/develop/read-data)
- OMS 2020, [linee guida su attività fisica e sedentarietà](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC7719906/)
- W3C, [WCAG 2.2, contrasto degli elementi grafici](https://www.w3.org/WAI/WCAG22/Understanding/non-text-contrast.html)
