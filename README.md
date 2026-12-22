# Fulcro

App Android personale per allenarsi in casa, a corpo libero o con oggetti comuni, con compagna per Pixel Watch.

- 39 esercizi, dalle flessioni ai burpee, con un robot 3D ruotabile che mostra ogni posizione e accende i muscoli al lavoro
- Test iniziale che decide il livello di partenza, poi varianti sempre più impegnative
- Per ogni esercizio: a cosa serve, dove si sente, cosa fanno muscoli e articolazioni, con i nomi indicati sul robot e il primo piano di ogni muscolo
- Sessione del giorno scelta in base a tempo, recupero, sonno e punti deboli
- Voce guida: esercizio, cambio lato e ultimi secondi, senza guardare lo schermo
- Battito dal vivo dall'orologio, collegato a ogni serie, con avviso al polso oltre un limite facoltativo
- Andamenti: aree che hanno più bisogno, esercizi più faticosi, recupero del battito
- Salute da 0 a 100: sale ogni giorno in cui ti alleni, di più se la sessione è dura, scende poco alla volta quando salti, si ferma se non stai bene. Con traguardi e settimane di fila
- Promemoria all'ora in cui ti alleni di solito, mai se la sessione è già fatta
- Aggiornamenti automatici dalle release di questo repository

I dati di allenamento e di salute restano sui dispositivi dell'utente.

**Fulcro non è un dispositivo medico e non sostituisce il parere di un medico.**

## Installazione

Dalla [release più recente](https://github.com/hackerinotrollerino/Fulcro/releases/latest):

1. **Telefono** (Android 12 o successivo): scarica `fulcro-telefono.apk`, aprilo e consenti l'installazione. In *Profilo > Aggiornamenti* dai il permesso di installare app: da lì in poi si aggiorna da sola.
2. **Orologio** (Wear OS 4 o successivo): attiva *Debug wireless* nelle opzioni sviluppatore, poi dal computer `adb pair IP:PORTA`, `adb connect IP:PORTA` e `adb install fulcro-orologio.apk`. Apri Fulcro sull'orologio e tocca *Permetti aggiornamenti*: anche lui poi si aggiorna da solo.

## Struttura

| Cartella | Contenuto |
|---|---|
| `core` | Regole di sicurezza, pianificatore, analisi, svolgimento della sessione. Kotlin puro, con test |
| `app` | App del telefono (Compose, Filament, Connessione Salute) |
| `wear` | App dell'orologio (Compose per Wear OS, Health Services) |
| `updates` | Aggiornamento automatico, comune ai due |
| `tools/blender` | Script che costruiscono il robot, controllano ogni posizione contro i valori da manuale ed esportano i movimenti |

Test: `./gradlew :core:test`. Pubblicazione: `tools/release.sh 0.2.0 "Cosa cambia"`.

Materiali di terzi: [CREDITI.md](CREDITI.md).
