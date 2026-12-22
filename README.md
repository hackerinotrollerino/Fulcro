# Fulcro

App Android personale per allenarsi in casa, a corpo libero o con oggetti comuni, con compagna per Pixel Watch.

- 25 esercizi con dimostrazione 3D realistica, ruotabile, con i muscoli al lavoro in evidenza
- Sessione del giorno scelta in base a tempo, recupero, sonno e punti deboli
- Battito dal vivo dall'orologio, collegato a ogni serie, con allarme al polso oltre il limite inserito dall'utente
- Andamenti: aree che hanno più bisogno, esercizi più faticosi, recupero del battito
- Aggiornamenti automatici dalle release di questo repository

I limiti di sforzo li inserisce l'utente su indicazione del proprio medico: l'app non li stima con formule per età.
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
| `tools/blender` | Script che generano e controllano persona, stanza e movimenti |

Test: `./gradlew :core:test`. Pubblicazione: `tools/release.sh 0.2.0 "Cosa cambia"`.

Materiali di terzi: [CREDITI.md](CREDITI.md).
