package io.github.hackerinotrollerino.fulcro.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.hackerinotrollerino.fulcro.AppModel
import io.github.hackerinotrollerino.fulcro.core.Hair
import io.github.hackerinotrollerino.fulcro.core.Shave
import io.github.hackerinotrollerino.fulcro.core.Skin
import io.github.hackerinotrollerino.fulcro.core.SkinCaution
import io.github.hackerinotrollerino.fulcro.core.SkinMoment
import io.github.hackerinotrollerino.fulcro.core.SkinNeed
import io.github.hackerinotrollerino.fulcro.core.SkinSettings
import io.github.hackerinotrollerino.fulcro.core.SkinType
import java.time.LocalDate
import kotlinx.serialization.json.Json

/** Una scelta fra righe intere, quando le risposte sono frasi. */
private fun <T> GroupScope.pick(options: List<T>, chosen: T?, title: (T) -> String, onPick: (T) -> Unit) {
    for (o in options) custom({ RadioButton(o == chosen, null) }, null, { onPick(o) }, null, on = o == chosen) { Text(title(o), style = MaterialTheme.typography.titleMedium) }
}

/** Le risposte date finora, se Android chiude l'app a metà del questionario. */
private val answers = Saver<SkinSettings, String>({ Json.encodeToString(SkinSettings.serializer(), it) }, { runCatching { Json.decodeFromString(SkinSettings.serializer(), it) }.getOrNull() })

/** Le domande sulla pelle. La prima volta creano la routine; dopo, ogni risposta vale subito. */
@Composable
fun SkinSetupScreen(model: AppModel, today: LocalDate, onReady: () -> Unit, onBack: () -> Unit) {
    UprightOnly()
    val ready = Skin.ready(model.data)
    // All'uscita la schermata resta visibile un attimo: se era la prima volta non deve trasformarsi in quella delle impostazioni.
    val first = rememberSaveable { !ready }
    var draft by rememberSaveable(stateSaver = answers) { mutableStateOf(SkinSettings()) }
    val s = if (first) draft else model.data.skin
    fun set(change: (SkinSettings) -> SkinSettings) { if (first) draft = change(draft) else model.skin(change) }
    val ask = askToNotify(model)
    var picking by remember { mutableStateOf<SkinMoment?>(null) }
    Page("La tua pelle", WindowInsets.navigationBars.asPaddingValues(), onBack = onBack) {
        if (first) item { Note("Restano sul telefono. Puoi cambiarle quando vuoi.") }
        item { Group("A metà giornata, senza averlo toccato, il viso…") { pick(SkinType.entries, s.type, { it.sign }) { v -> set { it.copy(type = v) } } } }
        item {
            Group("Cosa vuoi migliorare?") {
                fun need(need: SkinNeed, detail: String) = toggle(need.label, detail, when (need) { SkinNeed.BRUFOLI -> Segni.Viso; SkinNeed.SECCHEZZA -> Segni.Crema; SkinNeed.MACCHIE -> Segni.Pelle }, Tint.TWO, need in s.needs) { on -> set { it.copy(needs = if (on) it.needs + need else it.needs - need) } }
                need(SkinNeed.BRUFOLI, "Anche pochi, anche solo ogni tanto.")
                need(SkinNeed.SECCHEZZA, "Tira, si squama o si arrossa.")
                need(SkinNeed.MACCHIE, "Anche quelli lasciati dai brufoli.")
                toggle("Si irrita facilmente", "Brucia o pizzica con creme, saponi o acqua.", Segni.Attenzione, Tint.THREE, s.sensitive) { on -> set { it.copy(sensitive = on) } }
            }
        }
        item { Group("Barba") { pick(Shave.entries, s.shave, { it.label }) { v -> set { it.copy(shave = v) } } } }
        item {
            Group("I capelli si ungono…") {
                pick(Hair.entries, s.hair, { it.label }) { v -> set { it.copy(hair = v) } }
                toggle("Forfora", "Squame sulla cute, con o senza prurito.", Segni.Doccia, Tint.TWO, s.dandruff) { on -> set { it.copy(dandruff = on) } }
            }
        }
        item { Group("Sole") { toggle("Vivo al Sud o nelle isole", "Lì è già forte a febbraio.", Segni.Sole, Tint.THREE, s.south) { on -> set { it.copy(south = on) } } } }
        item {
            Group("Qualcosa di questo ti riguarda?") {
                for (c in SkinCaution.entries) toggle(c.label, c.advice.takeIf { c in s.cautions }, Segni.Scudo, Tint.ALERT, c in s.cautions) { on -> set { it.copy(cautions = if (on) it.cautions + c else it.cautions - c) } }
            }
        }
        if (first) item {
            BigButton(if (s.type == null) "Manca la prima risposta" else "Crea la mia routine", Modifier.fillMaxWidth(), Segni.CuraPiena, 72.dp, enabled = s.type != null) {
                model.skin { draft.copy(since = today) }
                if (!model.nudged) ask()
                onReady()
            }
        } else item {
            Group("Avvisi") {
                toggle("Ricordamelo", "Uno la mattina e uno la sera, solo se non l'hai ancora fatta. Arrivano anche al polso.", Segni.Campana, Tint.ONE, s.on) { on -> set { it.copy(on = on) }; if (on && !model.nudged) ask() }
                if (s.on) {
                    if (!model.nudged) row("Serve un permesso", "Le notifiche di Fulcro sono spente.", Segni.Campana, Tint.ALERT) { SmallButton("Permetti", onClick = ask) }
                    for (m in SkinMoment.entries) {
                        val time = Skin.time(model.data, today, m)
                        row(m.label, if ((if (m == SkinMoment.MATTINA) s.morning else s.evening) != null) "Scelta da te." else if (m == SkinMoment.MATTINA) "Poco dopo il risveglio." else "Poco prima di dormire.",
                            if (m == SkinMoment.MATTINA) Segni.Sole else Segni.Sonno, Tint.TWO, { picking = m }) { Text("%d:%02d".format(time.hour, time.minute), style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.primary) }
                    }
                }
                toggle("Controllo della pelle", "Una volta al mese, fra le cose da fare ogni tanto.", Segni.Occhio, Tint.TWO, s.moles) { on -> set { it.copy(moles = on) } }
            }
        }
    }
    picking?.let { m ->
        val morning = m == SkinMoment.MATTINA
        fun save(minute: Int?) = set { if (morning) it.copy(morning = minute) else it.copy(evening = minute) }
        PickTime(if (morning) "A che ora la mattina?" else "A che ora la sera?", Skin.time(model.data, today, m), (if (morning) s.morning else s.evening) != null, { picking = null }, { save(null) }) { t -> save(t.hour * 60 + t.minute) }
    }
}
