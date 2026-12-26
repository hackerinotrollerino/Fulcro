package io.github.hackerinotrollerino.fulcro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import io.github.hackerinotrollerino.fulcro.ui.FulcroTheme
import io.github.hackerinotrollerino.fulcro.ui.Group
import io.github.hackerinotrollerino.fulcro.ui.Page
import io.github.hackerinotrollerino.fulcro.ui.Segni
import io.github.hackerinotrollerino.fulcro.ui.Tint

/** Come vengono usati i dati. La apre anche Connessione Salute, quando chiede perché servono i permessi. */
class DataUseActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            FulcroTheme {
                Page("Come Fulcro usa i tuoi dati", WindowInsets.navigationBars.asPaddingValues(), onBack = ::finish) {
                    item {
                        Group("Da Connessione Salute") {
                            row("Sonno", "Se hai dormito poco la sessione si alleggerisce.", Segni.Sonno, Tint.THREE)
                            row("Battito a riposo e variabilità", "Confrontati con i tuoi valori delle ultime settimane, dicono quanto hai recuperato.", Segni.Battito, Tint.THREE)
                            row("Peso, passi, calorie e allenamenti", "Servono a calcolare quanto devi bere: chi si muove di più suda di più.", Segni.Goccia, Tint.TWO)
                            row("Allenamenti, battito e acqua", "Fulcro scrive le sessioni che fai e quello che bevi, così le vedono anche le altre app che autorizzi.", Segni.Manubrio, Tint.ONE)
                        }
                    }
                    item {
                        Group("Se conti il tempo su Instagram") {
                            row("Dati di utilizzo", "Minuti, aperture e orari di Instagram, letti da Android. Le altre app non vengono guardate.", Segni.Cronometro, Tint.TWO)
                            row("Accessibilità", "Serve solo per accorgersi che apri Instagram e mostrare la pausa. Non ha il permesso di leggere cosa c'è sullo schermo.", Segni.Occhio, Tint.ONE)
                        }
                    }
                    item {
                        Group("Dove stanno") {
                            row("Solo sui tuoi dispositivi", "Allenamenti, sintomi, battito e acqua restano su telefono e orologio. Fulcro non ha un server e non ha pubblicità.", Segni.Scudo, Tint.ONE)
                            row("Le copie le decidi tu", "Una copia esce dal telefono solo se la salvi, o se scegli una cartella per quelle automatiche.", Segni.Cartella, Tint.TWO)
                            row("In rete solo per aggiornarsi", "Fulcro si collega a GitHub per cercare e scaricare le versioni nuove. Non manda niente di tuo.", Segni.Aggiorna, Tint.TWO)
                        }
                    }
                    item {
                        Group("Se cambi idea") {
                            row("Togli i permessi quando vuoi", "Da Connessione Salute. Fulcro continua a funzionare, senza tenerne conto.", Segni.Chiudi, Tint.TWO)
                            row("Disinstallando sparisce tutto", "Tranne le copie che hai salvato e quello che è già in Connessione Salute.", Segni.Vietato, Tint.TWO)
                        }
                    }
                }
            }
        }
    }
}
