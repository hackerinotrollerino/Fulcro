# Lavorare su Fulcro

## Da dove partire

- **Il codice più recente** (0.10.0) è nel ramo `schermo`. Le PR [#2](https://github.com/hackerinotrollerino/Fulcro/pull/2), [#3](https://github.com/hackerinotrollerino/Fulcro/pull/3), [#4](https://github.com/hackerinotrollerino/Fulcro/pull/4) e [#5](https://github.com/hackerinotrollerino/Fulcro/pull/5) sono una sull'altra. Quando saranno unite si partirà da `main`; fino ad allora `main` è fermo alla 0.6.1.
- **Che cosa c'è da fare** è nelle [issue aperte](https://github.com/hackerinotrollerino/Fulcro/issues): ognuna indica il punto del codice e la correzione proposta.
- **In che ordine** lo dice la sezione 8 del [report dell'audit](docs/audit-0.10.0/Report.md). Prima di tutto: [#22](https://github.com/hackerinotrollerino/Fulcro/issues/22), [#29](https://github.com/hackerinotrollerino/Fulcro/issues/29), [#6](https://github.com/hackerinotrollerino/Fulcro/issues/6), [#7](https://github.com/hackerinotrollerino/Fulcro/issues/7), [#27](https://github.com/hackerinotrollerino/Fulcro/issues/27), [#15](https://github.com/hackerinotrollerino/Fulcro/issues/15).

## Preparare il computer

Servono JDK 21 o successivo e l'SDK di Android con la piattaforma 37 (`compileSdk`). Android Studio li installa entrambi. Senza Android Studio, indica l'SDK con la variabile `ANDROID_HOME`.

```bash
git clone --branch schermo https://github.com/hackerinotrollerino/Fulcro.git
cd Fulcro
./gradlew :core:test :app:testDebugUnitTest         # test
./gradlew :app:assembleDebug :wear:assembleDebug    # app di prova per telefono e orologio
```

Non serve nessuna chiave: la versione di prova usa quella di debug del tuo computer. Funziona anche sugli emulatori x86_64.

**Usa un emulatore o un telefono senza Fulcro.** La versione di prova ha lo stesso identificativo di quella pubblicata ma una firma diversa, quindi non si installa sopra. Disinstallare quella pubblicata cancella tutti i dati: prima salva una copia da *Profilo > Salva una copia*.

Il collegamento fra telefono e orologio si prova solo su dispositivi veri, con le due app compilate sullo stesso computer (serve la stessa firma).

## Proporre una modifica

1. Crea un ramo dal codice più recente, per esempio `correzione-22`.
2. Prima di inviare lancia gli stessi controlli di GitHub:
   ```bash
   ./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :wear:lintDebug :updates:lintDebug
   ```
3. Apri una PR verso il ramo da cui sei partito e scrivi `Closes #22` nella descrizione. GitHub chiude la issue da solo quando la modifica arriva in `main`.

Le regole dell'app stanno in `core`, che è Kotlin puro: è il posto giusto per la logica, e lì ogni modifica deve avere un test. La struttura delle cartelle è nel [README](README.md#struttura).

## Due regole

- **Il repository è pubblico.** Niente dati personali o di salute, copie dell'app o schermate con dati veri in codice, commit, issue e PR. Per le prove usa dati inventati.
- **Le versioni le pubblica solo il proprietario.** Una release aggiorna da sola tutti i telefoni e gli orologi con Fulcro. `tools/release.sh` richiede la chiave di firma, che non è e non deve finire nel repository.

## Rifare il robot 3D

Serve solo per cambiare il robot o i movimenti: il modello già pronto è nel repository. Gli script in `tools/blender` sono scritti per Git Bash su Windows e vogliono Blender con l'estensione MPFB. Uso e materiali sono spiegati all'inizio di `tools/blender/build.sh`; il percorso di Blender si indica con la variabile `BLENDER`.
