# Fulcro

App Android personale per allenarsi in casa, a corpo libero o con oggetti comuni, con compagna per Pixel Watch.

- 39 esercizi, dalle flessioni ai burpee, con un robot 3D ruotabile che mostra ogni posizione e accende i muscoli al lavoro
- Test iniziale che decide il livello di partenza, poi varianti sempre più impegnative
- Per ogni esercizio: a cosa serve, dove si sente, cosa fanno muscoli e articolazioni, con i nomi indicati sul robot e il primo piano di ogni muscolo
- Sessione del giorno scelta in base a tempo, recupero, sonno e punti deboli. Ogni esercizio si può cambiare, escludere o fare da solo
- La sessione continua anche cambiando app, si segue dalla notifica e si riprende se viene interrotta
- Voce guida: esercizio, cambio lato, ultimi secondi e ritmo delle ripetizioni, senza guardare lo schermo
- Battito dal vivo dall'orologio, collegato a ogni serie, con avviso al polso oltre un limite facoltativo
- Andamenti: aree che hanno più bisogno, esercizi più faticosi, recupero del battito, dettaglio di ogni sessione
- Salute da 0 a 100: sale ogni giorno in cui ti alleni, di più se la sessione è dura, scende poco alla volta quando salti, si ferma se non stai bene. Con traguardi e settimane di fila
- Acqua: quanto bere ogni giorno in base a peso, sesso, allenamento, calorie bruciate, passi e caldo. Bicchieri distribuiti dal risveglio a due ore prima di dormire, con avviso al polso e tasto "Bevuto"
- L'orologio avvisa da solo, anche lontano dal telefono: tace se dormi o è in carica, e si adatta a quando ti svegli davvero. Sull'orologio un widget accanto al quadrante, con il tasto per segnare un bicchiere, e un dato per il quadrante; sul telefono widget e scorciatoia
- Promemoria all'ora in cui ti alleni di solito, mai se la sessione è già fatta
- Aggiornamenti automatici dalle release di questo repository

### Da dove vengono i numeri dell'acqua

- Punto di partenza: [EFSA 2010](https://efsa.onlinelibrary.wiley.com/doi/10.2903/j.efsa.2010.1459), 2,5 litri al giorno per gli uomini e 2 per le donne, cibo compreso. Dalle bevande ne arriva circa l'80%: 2 e 1,6 litri, adattati al peso.
- Sudore: dalle calorie misurate dall'orologio, circa un millilitro per caloria oltre quelle a riposo; senza orologio, da durata e fatica, fra 0,25 e 0,8 litri all'ora per 70 kg. Si reintegra il 25% in più. Riferimento: [ACSM 2007](https://pubmed.ncbi.nlm.nih.gov/17277604/).
- Mai più di un litro in un'ora, e avvisi in pausa se si segnalano gambe gonfie.

Il rapporto fra calorie e sudore, il 25% e il mezzo litro per il caldo sono scelte di Fulcro, non valori presi da quei documenti.

I dati di allenamento e di salute restano sui dispositivi dell'utente. Una copia si può salvare a mano, oppure da sola ogni settimana in una cartella scelta dall'utente.

**Fulcro non è un dispositivo medico e non sostituisce il parere di un medico.**

## Installazione

Dalla [release più recente](https://github.com/hackerinotrollerino/Fulcro/releases/latest):

1. **Telefono** (Android 12 o successivo): scarica `fulcro-telefono.apk`, aprilo e consenti l'installazione. In *Profilo > Aggiornamenti* dai il permesso di installare app: da lì in poi si aggiorna da sola.
2. **Orologio** (Wear OS 4 o successivo): attiva *Debug wireless* nelle opzioni sviluppatore, poi dal computer `adb pair IP:PORTA`, `adb connect IP:PORTA` e `adb install fulcro-orologio.apk`. Apri Fulcro sull'orologio e tocca *Permetti aggiornamenti*: anche lui poi si aggiorna da solo.

## Struttura

| Cartella | Contenuto |
|---|---|
| `core` | Regole di sicurezza, pianificatore, analisi, svolgimento della sessione, idratazione. Kotlin puro, con test |
| `app` | App del telefono (Compose, Filament, Connessione Salute): dati, sessione e schermate. Con test |
| `wear` | App dell'orologio (Compose per Wear OS, Health Services) |
| `updates` | Aggiornamento automatico, comune ai due |
| `tools/blender` | Script che costruiscono il robot, controllano ogni posizione contro i valori da manuale ed esportano i movimenti |

Test: `./gradlew :core:test :app:testDebugUnitTest`. Test, lint e compilazione girano anche su GitHub a ogni push. Pubblicazione: `tools/release.sh 0.2.0 "Cosa cambia"`; le note compaiono anche nell'app dopo l'aggiornamento.

L'APK di rilascio contiene solo le librerie arm64. Per provarlo su un emulatore x86_64: `./gradlew :app:assembleRelease -Pfulcro.emulatore=1`.

Materiali di terzi: [CREDITI.md](CREDITI.md).
