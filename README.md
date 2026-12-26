# Fulcro

App Android personale per allenarsi in casa e prendersi cura di sé: esercizi a corpo libero o con oggetti comuni, acqua, pelle e tempo su Instagram, con compagna per Pixel Watch.

- 39 esercizi, dalle flessioni ai burpee, con un robot 3D ruotabile che mostra ogni posizione e accende i muscoli al lavoro
- Test iniziale che decide il livello di partenza, poi varianti sempre più impegnative
- Per ogni esercizio: a cosa serve, dove si sente, cosa fanno muscoli e articolazioni, con i nomi indicati sul robot e il primo piano di ogni muscolo
- Sessione del giorno scelta in base a tempo, recupero, sonno e punti deboli. Ogni esercizio si può cambiare, escludere o fare da solo
- La sessione continua anche cambiando app, si segue dalla notifica e si riprende se viene interrotta
- Voce guida: esercizio, cambio lato, ultimi secondi e ritmo delle ripetizioni, senza guardare lo schermo
- Battito dal vivo dall'orologio, collegato a ogni serie, con avviso al polso oltre un limite facoltativo
- Andamenti: aree che hanno più bisogno, esercizi più faticosi, recupero del battito, dettaglio di ogni sessione
- Salute da 0 a 100: sale ogni giorno in cui ti alleni, di più se la sessione è dura, scende poco alla volta quando salti, si ferma se non stai bene. Contano anche corsa, bici e gli allenamenti fatti con altre app. Con traguardi e settimane di fila
- Acqua: quanto bere ogni giorno in base a peso, sesso, allenamento, calorie bruciate, passi e caldo. Bicchieri distribuiti dal risveglio a due ore prima di dormire, con avviso al polso e tasto "Bevuto". Se non rispondi gli avvisi si diradano, non aumentano
- L'orologio avvisa da solo, anche lontano dal telefono: tace se dormi o è in carica, e si adatta a quando ti svegli davvero. Sull'orologio un widget accanto al quadrante, con il tasto per segnare un bicchiere (quanti ml, si sceglie anche dal polso), e un dato per il quadrante; sul telefono widget e scorciatoia
- Pelle: una routine di pochi passi, mattina e sera, costruita su poche domande. Viso, labbra, barba e capelli. Protezione solare solo nei mesi in cui serve, un trattamento alla volta introdotto piano, e uno stop se irrita o se c'è già una cura del medico
- Per la pelle anche una guida: cosa cercare in etichetta, le abitudini con quanto sono solide le prove, i miti, i segnali da far vedere al medico. Avviso mattina e sera, anche al polso, con il tasto "Fatto"
- Instagram: quanto tempo se ne va, in che ore e perché. Un respiro prima di entrare, con "Lascia stare" sempre a portata e qualcosa da fare al suo posto, scelto fra quello che quel giorno manca (sessione, acqua, pelle, sonno). Limite al giorno scelto da te: abbassarlo vale subito, alzarlo da domani
- Promemoria all'ora in cui ti alleni di solito, mai se la sessione è già fatta
- Aggiornamenti automatici dalle release di questo repository

### Da dove vengono i numeri dell'acqua

- Punto di partenza: [EFSA 2010](https://efsa.onlinelibrary.wiley.com/doi/10.2903/j.efsa.2010.1459), 2,5 litri al giorno per gli uomini e 2 per le donne, cibo compreso. Dalle bevande ne arriva circa l'80%: 2 e 1,6 litri, adattati al peso.
- Sudore: dalle calorie misurate dall'orologio, circa un millilitro per caloria oltre quelle a riposo; senza orologio, da durata e fatica, fra 0,25 e 0,8 litri all'ora per 70 kg. Si reintegra il 25% in più. Riferimento: [ACSM 2007](https://pubmed.ncbi.nlm.nih.gov/17277604/).
- Mai più di un litro in un'ora, e avvisi in pausa se si segnalano gambe gonfie.

Il rapporto fra calorie e sudore, il 25% e il mezzo litro per il caldo sono scelte di Fulcro, non valori presi da quei documenti.

### Da dove vengono i consigli sulla pelle

- Lavaggio, crema, rasatura e prova sul braccio: [American Academy of Dermatology](https://www.aad.org/public/everyday-care).
- Brufoli: linee guida [NICE NG198](https://www.nice.org.uk/guidance/ng198/chapter/Recommendations), [AAD 2024](https://pubmed.ncbi.nlm.nih.gov/38300170/) ed [EuroGuiDerm 2025](https://www.guidelines.edf.one/uploads/attachments/cmkmicwv8yrsarwjrzxnr41db-euroguiderm-acne-guideline-long-version.pdf); confronto fra i trattamenti: [Cochrane 2020](https://pubmed.ncbi.nlm.nih.gov/32356369/). Cosa si compra senza ricetta in Italia: [AIFA](https://medicinali.aifa.gov.it).
- Sole: ci si protegge da indice UV 3 ([OMS](https://www.who.int/news-room/fact-sheets/detail/ultraviolet-radiation)). I mesi vengono da vent'anni di dati [TEMIS/KNMI](https://www.temis.nl/uvradiation/UVarchive/stations_uv.php) a cielo sereno. Effetto sull'invecchiamento: [Hughes 2013](https://pubmed.ncbi.nlm.nih.gov/23732711/).
- Forfora: [Br J Dermatol 1995](https://pubmed.ncbi.nlm.nih.gov/7718463/). Costanza: [Healthcare 2024](https://pubmed.ncbi.nlm.nih.gov/39685110/).

Le due settimane di sola base, le tappe del trattamento sera per sera, la settimana di pausa quando irrita e l'ordine delle abitudini sono scelte di Fulcro: mettono insieme più fonti, nessuna le prescrive così.

### Da dove viene la pausa prima di Instagram

- Il respiro e la possibilità di rinunciare: [PNAS 2023](https://pmc.ncbi.nlm.nih.gov/articles/PMC9974409), 280 persone per sei settimane con l'app one sec. Il 36% delle aperture finisce in una rinuncia e i tentativi calano del 37%. Conta soprattutto poter dire di no; l'attesa aiuta, un messaggio da solo no. Non c'era un gruppo di confronto, e uno degli autori ha creato l'app.
- Nel tempo: [CHI 2024](https://doi.org/10.1145/3613904.3642370), 1.039 persone. Si apre meno e con più intenzione, ma l'effetto dura finché la pausa c'è.
- Il limite scelto da sé: [Digital Addiction](https://www.nber.org/papers/w28936), esperimento con circa 2.000 persone. 22 minuti al giorno di social in meno, per dodici settimane; sull'umore nessun cambiamento chiaro.
- Le idee vengono da app che lo fanno già: [one sec](https://one-sec.app) (respiro, e pausa che ritorna), [ScreenZen](https://www.screenzen.co) (il motivo, le alternative), [StayFree](https://stayfreeapps.com) (limite al giorno e per ogni ingresso), ActionDash (ore e confronto fra settimane), [Scrolless](https://github.com/DuarteBarbosaDev/Scrolless) e [Opal](https://opalapp.com). Nessun codice preso da loro.

I secondi del respiro, i minuti per ogni motivo e il limite proposto, un quarto in meno di adesso, sono scelte di Fulcro.

Servono due permessi, da dare a mano nelle impostazioni di Android. *Dati sull'utilizzo delle app*, per contare: Fulcro tiene solo gli eventi di Instagram. *Accessibilità*, per mostrare la pausa: il servizio riceve solo i cambi di schermata di Instagram e non chiede di leggere lo schermo ([configurazione](app/src/main/res/xml/guardia.xml)). Instagram aperto dal browser non si vede. Fulcro non è collegato a Instagram né a Meta.

I dati di allenamento e di salute restano sui dispositivi dell'utente. Una copia si può salvare a mano, oppure da sola ogni settimana in una cartella scelta dall'utente.

**Fulcro non è un dispositivo medico e non sostituisce il parere di un medico.**

## Installazione

Dalla [release più recente](https://github.com/hackerinotrollerino/Fulcro/releases/latest):

1. **Telefono** (Android 12 o successivo): scarica `fulcro-telefono.apk`, aprilo e consenti l'installazione. In *Profilo > Aggiornamenti* dai il permesso di installare app: da lì in poi si aggiorna da sola.
2. **Orologio** (Wear OS 4 o successivo): attiva *Debug wireless* nelle opzioni sviluppatore, poi dal computer `adb pair IP:PORTA`, `adb connect IP:PORTA` e `adb install fulcro-orologio.apk`. Apri Fulcro sull'orologio e tocca *Permetti aggiornamenti*: anche lui poi si aggiorna da solo.

## Struttura

| Cartella | Contenuto |
|---|---|
| `core` | Regole di sicurezza, pianificatore, analisi, svolgimento della sessione, idratazione, cura della pelle, tempo su Instagram. Kotlin puro, con test |
| `app` | App del telefono (Compose, Filament, Connessione Salute): dati, sessione e schermate. Con test |
| `wear` | App dell'orologio (Compose per Wear OS, Health Services). Con prove delle schermate su ogni misura di quadrante |
| `updates` | Aggiornamento automatico, comune ai due |
| `tools/blender` | Script che costruiscono il robot, controllano ogni posizione contro i valori da manuale ed esportano i movimenti |

Test: `./gradlew :core:test :app:testDebugUnitTest :wear:testDebugUnitTest`. Test, lint e compilazione girano anche su GitHub a ogni push. Pubblicazione: `tools/release.sh 0.2.0 "Cosa cambia"`; le note compaiono anche nell'app dopo l'aggiornamento.

L'APK di rilascio contiene solo le librerie arm64. Per provarlo su un emulatore x86_64: `./gradlew :app:assembleRelease -Pfulcro.emulatore=1`.

Per lavorare sul codice: [CONTRIBUTING.md](CONTRIBUTING.md). Ultimo audit, con voto e proposte: [docs/audit-0.10.0](docs/audit-0.10.0/Report.md).

Materiali di terzi: [CREDITI.md](CREDITI.md).
