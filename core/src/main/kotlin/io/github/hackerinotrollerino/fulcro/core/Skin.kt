@file:UseSerializers(DateSerializer::class)

package io.github.hackerinotrollerino.fulcro.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/** Il tipo di pelle si ricava da cosa succede a metà giornata ([sign]): chiedere "che pelle hai?" dà risposte poco affidabili. */
enum class SkinType(val label: String, val sign: String) {
    SECCA("Secca", "Tira, è ruvido o si squama"), NORMALE("Normale", "È come al mattino"),
    MISTA("Mista", "È lucido su fronte, naso e mento"), GRASSA("Grassa", "È lucido dappertutto"),
}

enum class SkinNeed(val label: String) { BRUFOLI("Brufoli e punti neri"), SECCHEZZA("Secchezza e rossori"), MACCHIE("Macchie e segni scuri") }

enum class Shave(val label: String) { LAMA("Rasoio a lama"), MACCHINETTA("Rasoio elettrico o regolabarba"), BARBA("Porto la barba"), NIENTE("Non mi rado") }

/** [days]: ogni quanti giorni lavarli, quando l'utente non dice altro. */
enum class Hair(val label: String, val days: Int) { GRASSI("Dopo un giorno", 1), NORMALI("Dopo due o tre", 3), SECCHI("Più tardi, o sono ricci", 7) }

/** Quello che cambia le regole. [stops]: finché vale, Fulcro non propone trattamenti. [sun]: la protezione solare serve tutto l'anno. */
enum class SkinCaution(val label: String, val advice: String, val stops: Boolean, val sun: Boolean) {
    ISOTRETINOINA("Isotretinoina per bocca, ora o negli ultimi 6 mesi", "Solo detergente delicato, crema e protezione solare. Niente acidi, perossido di benzoile, scrub, peeling o ceretta. Prima di allenarti forte parlane con il medico: può dare dolori seri a muscoli e articolazioni.", true, true),
    CURA("Una cura del medico per il viso", "Segui la sua. Qui trovi solo la base, senza altri trattamenti.", true, true),
    SOLE("Farmaci che non vanno d'accordo con il sole", "Protezione solare tutto l'anno. Dopo il gel al ketoprofene la zona va tenuta coperta durante la cura e per altre 2 settimane. Prima di un trattamento chiedi al farmacista.", true, true),
    DERMATITE("Rosacea, eczema o dermatite", "Molti prodotti contro i brufoli la peggiorano. Qui trovi la base più delicata: per il resto senti il dermatologo.", true, true),
    CORTISONE("Una crema al cortisone sul viso", "Non usarla sul viso di tua iniziativa, e non smettere di colpo se te l'ha data il medico: chiedi a lui.", true, false),
    INTERVENTO("Peeling, laser o altro nell'ultimo mese", "Valgono le indicazioni di chi l'ha fatto. Niente trattamenti finché non ti dà il via.", true, true),
    GRAVIDANZA("Gravidanza, ricerca o allattamento", "Niente retinoidi, nemmeno il retinolo. Per qualunque trattamento chiedi prima al medico.", true, false),
    ALLERGIE("Allergia a creme, profumi o cosmetici", "Scegli prodotti senza profumo e prova sempre quelli nuovi sul braccio per due settimane.", false, false),
}

/** I trattamenti che in Italia si comprano senza ricetta e hanno prove solide. */
enum class Active(val label: String, val find: String, val amount: String, val know: String) {
    AZELAICO("Acido azelaico", "In farmacia, senza ricetta: crema al 20% o gel al 15%.", "Un filo di gel lungo 2,5 cm, o altrettanta crema, basta per tutto il viso.",
        "All'inizio può pizzicare. Il foglietto del gel dice due volte al giorno, e di risentire il medico se dopo un mese non migliora: qui si parte più piano per non irritare, ma nel dubbio vale il foglietto. Se hai l'asma, chiedi prima al farmacista."),
    BENZOILE("Perossido di benzoile", "In farmacia, senza ricetta: gel al 5%, la concentrazione più bassa. Dai 12 anni in su.", "Un velo sottile: metterne di più irrita e non fa prima.",
        "Scolorisce asciugamani, vestiti e capelli tinti. Rende la pelle più sensibile al sole. Va tenuto sotto i 25 gradi, mai in auto."),
}

/** Un trattamento in corso. [since]: il primo giorno della prova sul braccio. */
@Serializable
data class SkinCure(val active: Active, val since: LocalDate)

enum class SkinMoment(val label: String) { MATTINA("Mattina"), SERA("Sera") }

enum class SkinStep(val moment: SkinMoment) {
    LAVA_MATTINA(SkinMoment.MATTINA), PROVA_MATTINA(SkinMoment.MATTINA), CREMA_MATTINA(SkinMoment.MATTINA), SOLE(SkinMoment.MATTINA), LABBRA_MATTINA(SkinMoment.MATTINA),
    LAVA_SERA(SkinMoment.SERA), PROVA_SERA(SkinMoment.SERA), TRATTAMENTO(SkinMoment.SERA), CREMA_SERA(SkinMoment.SERA), LABBRA_SERA(SkinMoment.SERA),
}

/** Quello che non si fa tutti i giorni. */
enum class SkinExtra { SHAMPOO, FORFORA, RASATURA, LAMA, NEI }

@Serializable
data class SkinEvent(val date: LocalDate, val extra: SkinExtra)

/** Come sta la pelle, chiesto una volta a settimana. */
enum class SkinFeel(val label: String) { CALMA("Calma"), TIRA("Secca"), BRUCIA("Irritata") }

enum class SkinTrend(val label: String) { MEGLIO("Meglio"), UGUALE("Uguale"), PEGGIO("Peggio") }

/** [trend]: i brufoli o i segni rispetto all'inizio del trattamento, solo quando è il momento di fare un bilancio. */
@Serializable
data class SkinCheck(val date: LocalDate, val feel: SkinFeel, val trend: SkinTrend? = null)

/** [type] manca finché l'utente non ha risposto: allora la cura della pelle non è ancora cominciata. [morning] ed [evening]: minuti dalla mezzanotte; se mancano, l'ora segue il sonno. */
@Serializable
data class SkinSettings(
    val type: SkinType? = null, val sensitive: Boolean = false, val needs: Set<SkinNeed> = emptySet(), val shave: Shave = Shave.NIENTE,
    val hair: Hair = Hair.NORMALI, val dandruff: Boolean = false, val south: Boolean = false, val cautions: Set<SkinCaution> = emptySet(),
    val since: LocalDate? = null, val cure: SkinCure? = null, val on: Boolean = true, val morning: Int? = null, val evening: Int? = null, val moles: Boolean = true,
) {
    internal fun clean() = copy(morning = morning?.takeIf { it in 0 until 24 * 60 }, evening = evening?.takeIf { it in 0 until 24 * 60 })
}

/** Un passo della routine, già scritto. [short]: due o tre parole, per gli elenchi. */
class SkinTask(val step: SkinStep, val title: String, val short: String, val how: String, val why: String, val optional: Boolean = false)

/** Un avviso della routine, già scritto. */
data class SkinCall(val moment: SkinMoment, val title: String, val text: String)

/** Qualcosa da fare ogni tanto. [late]: è il momento. */
class SkinDue(val extra: SkinExtra, val title: String, val text: String, val late: Boolean, val done: String)

/** Giorni in cui la routine è stata fatta, sugli ultimi [days]. */
class SkinKept(val mornings: Int, val evenings: Int, val days: Int)

/**
 * La cura della pelle: pochi passi, scelti dalle linee guida (AAD 2024, NICE NG198 aggiornata nel 2026, EuroGuiDerm 2025, OMS per il sole).
 * Vale la regola del meno: un prodotto nuovo alla volta, e mai trattamenti a chi ha una cura o una malattia della pelle.
 */
object Skin {
    /** Prima di aggiungere un trattamento la pelle deve stare bene con la sola base. */
    const val BASE_DAYS = 14
    /** Per quanto provare un prodotto nuovo sul braccio, e per quanto se ci sono allergie. */
    private const val TEST = 7
    private const val TEST_LONG = 14
    /** Le prime due settimane ogni tre sere, altre due a sere alterne, poi ogni sera: è all'inizio che un trattamento irrita. */
    private const val SLOW = 14
    private const val HALF = 28
    /** Se brucia, una settimana di sola base. */
    private const val REST = 7
    /** Il primo bilancio e quello definitivo. */
    const val FIRST_LOOK = 56
    const val VERDICT = 84
    private const val WEEK = 7L
    /** Da marzo a ottobre in Italia l'indice UV arriva a 3; al Sud e nelle isole già da febbraio. */
    private val SUNNY = 3..10
    private val SUNNY_SOUTH = 2..10

    fun ready(d: AppData) = d.skin.type != null

    // ---- Il trattamento

    /** Quello che non permette di proporre trattamenti. */
    fun stops(s: SkinSettings): List<SkinCaution> = s.cautions.filter { it.stops }.sorted()

    /** Il trattamento adatto, se ne serve uno. Chi ha la pelle che si irrita parte da quello che la rispetta di più. */
    fun suggest(s: SkinSettings): Active? = when {
        s.type == null || stops(s).isNotEmpty() -> null
        SkinNeed.BRUFOLI in s.needs -> if (delicate(s) || SkinNeed.MACCHIE in s.needs) Active.AZELAICO else Active.BENZOILE
        SkinNeed.MACCHIE in s.needs -> Active.AZELAICO
        else -> null
    }

    private fun delicate(s: SkinSettings) = s.sensitive || s.type == SkinType.SECCA || SkinNeed.SECCHEZZA in s.needs || SkinCaution.DERMATITE in s.cautions
    private fun dry(s: SkinSettings) = s.type == SkinType.SECCA || SkinNeed.SECCHEZZA in s.needs

    /** A che punto è il trattamento in un certo giorno. */
    sealed interface Stage {
        /** Si prova sul braccio: mancano [left] giorni, oggi compreso. */
        class Test(val left: Int) : Stage
        /** Sul viso, da [day] giorni. [every]: ogni quante sere. [tonight]: stasera tocca. */
        class Going(val day: Int, val every: Int, val tonight: Boolean) : Stage { val week get() = day / 7 + 1 }
        /** Ha irritato: solo base fino al giorno [until] escluso. [again]: è già successo, meglio non insistere. */
        class Rest(val until: LocalDate, val again: Boolean) : Stage
    }

    fun stage(d: AppData, day: LocalDate): Stage? {
        val cure = d.skin.cure?.takeIf { stops(d.skin).isEmpty() } ?: return null
        val test = if (SkinCaution.ALLERGIE in d.skin.cautions) TEST_LONG else TEST
        val start = cure.since.plusDays(test.toLong())
        if (day < start) return Stage.Test(ChronoUnit.DAYS.between(day, start).toInt())
        var from = start
        var burns = 0
        for (c in d.skinChecks.filter { it.date in start..day }) when (c.feel) {
            // Tira: si torna al passo prima, senza fermarsi; il giorno in più lascia stare la sera del controllo.
            SkinFeel.TIRA -> from = maxOf(from, c.date.minusDays(if (ChronoUnit.DAYS.between(from, c.date) >= HALF) SLOW + 1L else 1L))
            // Se brucia ancora mentre è già fermo, la colpa non è del trattamento: si aspetta e basta.
            SkinFeel.BRUCIA -> { if (c.date >= from) burns++; from = c.date.plusDays(REST.toLong()) }
            SkinFeel.CALMA -> {}
        }
        if (burns >= 2 || day < from) return Stage.Rest(from, burns >= 2)
        val pace = ChronoUnit.DAYS.between(from, day).toInt()
        val every = if (pace < SLOW) 3 else if (pace < HALF) 2 else 1
        return Stage.Going(ChronoUnit.DAYS.between(start, day).toInt(), every, pace % every == 0)
    }

    /** Fra quanti giorni si può cominciare un trattamento; zero se si può già. */
    fun wait(d: AppData, today: LocalDate): Int = d.skin.since?.let { (BASE_DAYS - ChronoUnit.DAYS.between(it, today)).toInt().coerceAtLeast(0) } ?: BASE_DAYS

    // ---- La routine

    /** Vero se oggi la protezione solare serve: per la stagione, o perché la pelle in cura la chiede sempre. */
    fun sunny(d: AppData, day: LocalDate): Boolean = day.monthValue in (if (d.skin.south) SUNNY_SOUTH else SUNNY) || always(d)
    private fun always(d: AppData) = SkinNeed.MACCHIE in d.skin.needs || d.skin.cautions.any { it.sun } || d.skin.cure?.active == Active.BENZOILE

    fun routine(d: AppData, day: LocalDate, moment: SkinMoment): List<SkinTask> {
        val s = d.skin
        if (s.type == null) return emptyList()
        val spots = SkinNeed.BRUFOLI in s.needs
        val stage = stage(d, day)
        val sun = sunny(d, day)
        val active = s.cure?.active
        val rinse = "Acqua tiepida, mai calda, e solo le dita. Poi tampona, senza strofinare."
        val cream = when {
            s.type == SkinType.GRASSA && !dry(s) && stage == null -> CREAM_LIGHT
            s.type == SkinType.MISTA && !dry(s) -> "Sulle zone che tirano; dove è lucido ne basta un velo."
            else -> "Un velo su viso e collo, anche con la pelle ancora umida."
        }
        val lips = "Un balsamo semplice, senza menta, cannella o agrumi."
        fun test(step: SkinStep, left: Int) = SkinTask(step, "Prova sul braccio", "prova sul braccio", "Un po' di ${active!!.label.lowercase()} all'interno del gomito, sempre nello stesso punto, mattina e sera. " + (if (left == 1) "È l'ultimo giorno." else "Ancora $left giorni."),
            "Un'allergia può farsi vedere dopo giorni. Se prude, si gonfia o fa bolle, lavalo via e non usarlo.")
        return if (moment == SkinMoment.MATTINA) listOfNotNull(
            if (spots || s.type == SkinType.GRASSA || s.type == SkinType.MISTA && !delicate(s))
                SkinTask(SkinStep.LAVA_MATTINA, "Lava il viso", "detergente", "Detergente delicato. $rinse" + if (dry(s)) " Se poi tira, la mattina basta l'acqua." else "", "Due lavaggi al giorno sono il massimo utile: di più irrita e non toglie brufoli.")
            else SkinTask(SkinStep.LAVA_MATTINA, "Sciacqua il viso", "acqua", rinse, "Al mattino la tua pelle non ha bisogno di sapone: il lavaggio che conta è quello della sera."),
            (stage as? Stage.Test)?.let { test(SkinStep.PROVA_MATTINA, it.left) },
            SkinTask(SkinStep.CREMA_MATTINA, "Crema idratante", "crema", cream, CREAM_WHY, optional = cream == CREAM_LIGHT),
            SkinTask(SkinStep.SOLE, "Protezione solare", "protezione solare", "Due dita di crema per viso, orecchie e collo, meglio in due passate. Un quarto d'ora prima di uscire. All'aperto rimettila ogni 2 ore e dopo aver sudato.",
                "È l'unico passo che in uno studio di quattro anni e mezzo ha rallentato l'invecchiamento della pelle, del 24%." + if (always(d)) " A te serve tutto l'anno." else " Serve da ${if (s.south) "febbraio" else "marzo"} a ottobre.").takeIf { sun },
            SkinTask(SkinStep.LABBRA_MATTINA, "Labbra", "labbra", if (sun) "Un balsamo con protezione 30. Rimettilo ogni 2 ore se stai fuori." else lips, "Leccarle le secca ancora di più: meglio averlo in tasca."),
        ) else listOfNotNull(
            SkinTask(SkinStep.LAVA_SERA, "Lava il viso", "detergente", "Detergente delicato. $rinse" + (if (s.shave == Shave.BARBA) " Arriva alla pelle sotto la barba." else "") + if (sun) " Se la protezione solare era resistente all'acqua, prima un olio o latte detergente." else "",
                "È il lavaggio più importante: toglie sudore, smog e protezione solare."),
            (stage as? Stage.Test)?.let { test(SkinStep.PROVA_SERA, it.left) },
            if (SkinCaution.CURA in s.cautions) SkinTask(SkinStep.TRATTAMENTO, "La cura del medico", "la tua cura", "Come ti ha detto lui. Se è una crema, di solito va sulla pelle pulita e asciutta, prima dell'idratante.", "L'ordine giusto è: lavaggio, cura, crema.", optional = true)
            else (stage as? Stage.Going)?.takeIf { it.tonight }?.let {
                SkinTask(SkinStep.TRATTAMENTO, active!!.label, active.label.lowercase(), "Sulla pelle asciutta. ${active.amount} Su tutta la zona, non solo sui segni. Lontano da occhi, labbra e tagli della rasatura." + if (delicate(s)) " Se pizzica, metti prima la crema." else "",
                    (if (spots) "Lavora anche sui brufoli che ancora non si vedono." else "Schiarisce i segni un po' alla volta: servono mesi.") + " Si comincia piano perché è nelle prime settimane che può irritare.")
            },
            SkinTask(SkinStep.CREMA_SERA, "Crema idratante", "crema", cream, if (stage is Stage.Going) "Con un trattamento la crema serve sempre: lo fa sopportare meglio." else CREAM_WHY, optional = cream == CREAM_LIGHT),
            SkinTask(SkinStep.LABBRA_SERA, "Labbra", "labbra", "$lips Se sono screpolate, vaselina.", "Di notte il balsamo resta su per ore: è il momento in cui rende di più."),
        )
    }

    private const val CREAM_LIGHT = "Un gel leggero, solo se la pelle tira."
    private const val CREAM_WHY = "Trattiene l'acqua nella pelle. Non c'è fretta: subito o dopo mezz'ora funziona uguale."

    // ---- Quello che è stato fatto

    fun done(d: AppData, day: LocalDate): Set<SkinStep> = d.skinDone[day].orEmpty()

    /** Vero se la routine è stata fatta: basta cominciarla, saltare un passo non la cancella. */
    fun kept(d: AppData, day: LocalDate, moment: SkinMoment) = done(d, day).any { it.moment == moment }

    /** Sugli ultimi [count] giorni, dal primo in cui si è cominciato. Oggi entra solo per quello che è già stato fatto. */
    fun kept(d: AppData, today: LocalDate, count: Int = 30): SkinKept {
        val first = maxOf(d.skin.since ?: today, today.minusDays(count - 1L))
        val days = generateSequence(first) { it.plusDays(1) }.takeWhile { it <= today }.toList()
        fun sum(m: SkinMoment) = days.count { kept(d, it, m) }
        return SkinKept(sum(SkinMoment.MATTINA), sum(SkinMoment.SERA), days.size)
    }

    /** Prima di quest'ora vale ancora la sera di ieri: chi si lava a mezzanotte e mezza non ha saltato niente. */
    private val DAWN = LocalTime.of(4, 0)

    /** Il giorno a cui appartiene la routine che si fa adesso. */
    fun day(now: LocalDateTime): LocalDate = if (now.toLocalTime() < DAWN) now.toLocalDate().minusDays(1) else now.toLocalDate()

    private fun at(d: AppData, day: LocalDate, moment: SkinMoment, zone: ZoneId): LocalDateTime = time(d, day, moment, zone).let { (if (it < DAWN) day.plusDays(1) else day).atTime(it) }

    /** Il momento da mostrare: quello che è ora di fare. */
    fun now(d: AppData, now: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): SkinMoment {
        val day = day(now)
        val morning = at(d, day, SkinMoment.MATTINA, zone)
        return if (now < morning.plusMinutes(ChronoUnit.MINUTES.between(morning, at(d, day, SkinMoment.SERA, zone)) / 2)) SkinMoment.MATTINA else SkinMoment.SERA
    }

    // ---- Come va

    /** Vero se è ora di chiedere come sta la pelle: una volta a settimana, mai di più. Guardarla ogni giorno da vicino fa solo stare peggio. */
    fun asks(d: AppData, today: LocalDate): Boolean {
        val since = d.skin.since ?: return false
        return ChronoUnit.DAYS.between(d.skinChecks.lastOrNull()?.date ?: since, today) >= WEEK
    }

    /** Vero se è il momento di chiedere anche se il trattamento funziona. */
    fun judges(d: AppData, today: LocalDate): Boolean = (stage(d, today) as? Stage.Going)?.let { it.day >= FIRST_LOOK } == true

    /** Cosa dire dopo l'ultimo controllo, se c'è qualcosa da dire. */
    fun verdict(d: AppData, today: LocalDate): String? {
        val last = d.skinChecks.lastOrNull()?.takeIf { ChronoUnit.DAYS.between(it.date, today) < WEEK } ?: return null
        val stage = stage(d, today)
        val day = (stage as? Stage.Going)?.day
        return when {
            stage is Stage.Rest && stage.again -> "Ha irritato due volte: questo trattamento non fa per te. Smetti e chiedi al farmacista o al dermatologo."
            stage is Stage.Rest -> "Per una settimana solo la base. Se bolle, si gonfia o peggiora, senti il medico."
            last.feel == SkinFeel.BRUCIA -> "Torna all'essenziale: detergente delicato e crema senza profumo. Se in due settimane non passa, senti il medico."
            last.feel == SkinFeel.TIRA && day != null -> "Rallento: il trattamento torna un po' più raro."
            last.feel == SkinFeel.TIRA -> "Usa una crema più ricca, e acqua appena tiepida."
            last.trend == null || day == null -> null
            last.trend == SkinTrend.MEGLIO -> "Funziona: continua così."
            last.trend == SkinTrend.PEGGIO || day >= VERDICT -> "È il momento di sentire il dermatologo: con la ricetta ci sono cure più efficaci, come adapalene e perossido di benzoile insieme."
            else -> "È presto: il risultato si giudica a 12 settimane. Non cambiare prodotto adesso."
        }
    }

    // ---- Ogni tanto

    private fun last(d: AppData, extra: SkinExtra) = d.skinEvents.lastOrNull { it.extra == extra }?.date

    /** Quante volte si è usata la lama che c'è adesso. */
    fun shaves(d: AppData): Int = d.skinEvents.takeLastWhile { it.extra != SkinExtra.LAMA }.filter { it.extra == SkinExtra.RASATURA }.distinctBy { it.date }.size

    fun extras(d: AppData, today: LocalDate): List<SkinDue> {
        val s = d.skin
        if (s.type == null) return emptyList()
        fun ago(date: LocalDate?) = when (val n = date?.let { ChronoUnit.DAYS.between(it, today) }) { null -> null; 0L -> "oggi"; 1L -> "ieri"; else -> "$n giorni fa" }
        fun late(date: LocalDate?, days: Int) = date == null || ChronoUnit.DAYS.between(date, today) >= days
        val special = last(d, SkinExtra.FORFORA)
        val washed = listOfNotNull(last(d, SkinExtra.SHAMPOO), special).maxOrNull()
        val began = d.skinEvents.firstOrNull { it.extra == SkinExtra.FORFORA }?.date
        /** Quattro settimane due volte a settimana, poi una per non farla tornare. */
        val cure = began == null || ChronoUnit.DAYS.between(began, today) < 28
        val used = shaves(d)
        val checked = last(d, SkinExtra.NEI)
        return listOfNotNull(
            SkinDue(SkinExtra.SHAMPOO, "Shampoo", washed?.let { "L'ultimo ${ago(it)}." } ?: "Sulla cute, non sulle lunghezze.", late(washed, s.hair.days), "Fatto"),
            SkinDue(SkinExtra.FORFORA, "Shampoo antiforfora", (if (cure) "Due volte a settimana per 4 settimane, 5 minuti in posa." else "Una volta a settimana, per non farla tornare.") + (ago(special)?.let { " L'ultimo $it." } ?: ""), late(special, if (cure) 3 else 7), "Fatto").takeIf { s.dandruff },
            SkinDue(SkinExtra.RASATURA, "Rasatura", last(d, SkinExtra.RASATURA)?.let { "L'ultima ${ago(it)}" + (if (s.shave == Shave.LAMA && used > 0) ", con una lama usata ${if (used == 1) "una volta" else "$used volte"}." else ".") } ?: "Tocca per vedere come evitare irritazioni.", false, "Fatta").takeIf { s.shave == Shave.LAMA || s.shave == Shave.MACCHINETTA },
            SkinDue(SkinExtra.LAMA, "Cambia la lama", "L'hai usata $used volte: dopo 5-7 rasature irrita di più.", true, "Cambiata").takeIf { s.shave == Shave.LAMA && used >= BLADE },
            SkinDue(SkinExtra.NEI, "Guarda la pelle", checked?.let { "L'ultima volta ${ago(it)}." } ?: "Una volta al mese, dalla testa ai piedi.", late(checked, 30), "Fatto").takeIf { s.moles },
        )
    }

    private const val BLADE = 5

    // ---- Avvisi

    private val AWAKE = 5 * 60..12 * 60
    private val BED = 19 * 60..23 * 60 + 30

    /** L'ora della routine: quella scelta, altrimenti poco dopo il risveglio e poco prima di dormire. */
    fun time(d: AppData, day: LocalDate, moment: SkinMoment, zone: ZoneId = ZoneId.systemDefault()): LocalTime {
        val minute = if (moment == SkinMoment.MATTINA) d.skin.morning ?: ((d.moves[day]?.woke?.let { Water.minute(it, zone) } ?: Water.usual(d, day) { it.woke })?.plus(20) ?: (7 * 60 + 45)).coerceIn(AWAKE)
        else d.skin.evening ?: (Water.usual(d, day) { it.bed }?.let { it + 24 * 60 - 45 } ?: (22 * 60)).coerceIn(BED)
        return LocalTime.of(minute / 60, minute % 60)
    }

    /** Il prossimo avviso; niente se sono spenti o se la routine non è ancora cominciata. */
    fun next(d: AppData, now: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): Pair<LocalDateTime, SkinMoment>? {
        if (!d.skin.on || !ready(d)) return null
        return (0L..7L).flatMap { i -> day(now).plusDays(i).let { day -> SkinMoment.entries.filterNot { kept(d, day, it) }.map { at(d, day, it, zone) to it } } }
            .filter { it.first > now }.minByOrNull { it.first }
    }

    /** Cosa dire adesso, o niente: mai a chi l'ha già fatta. A chi la salta da giorni si parla di meno, e si chiede solo il primo passo. */
    fun call(d: AppData, day: LocalDate, moment: SkinMoment): SkinCall? {
        if (!d.skin.on || !ready(d) || kept(d, day, moment)) return null
        val since = d.skin.since ?: day
        val missed = generateSequence(day.minusDays(1)) { it.minusDays(1) }.takeWhile { it >= since && !kept(d, it, moment) }.take(60).count()
        if (missed >= FEW && missed % FEW != 0) return null
        val tasks = routine(d, day, moment).filterNot { it.optional }
        val list = tasks.map { it.short }.let { l -> if (l.size < 2) l.joinToString() else l.dropLast(1).joinToString() + " e " + l.last() }.replaceFirstChar(Char::uppercase)
        val title = if (moment == SkinMoment.MATTINA) "Dopo i denti, il viso" else "Prima di dormire, il viso"
        if (missed >= FEW) return SkinCall(moment, "Riparti da una cosa sola", if (moment == SkinMoment.MATTINA) "Un minuto per il viso, dopo i denti. Il resto verrà da sé." else "Stasera lava soltanto il viso. Il resto verrà da sé.")
        // Solo a chi segna i lavaggi: agli altri sarebbe un avviso ogni sera.
        val wash = moment == SkinMoment.SERA && last(d, SkinExtra.SHAMPOO) != null && extras(d, day).any { it.extra == SkinExtra.SHAMPOO && it.late }
        return SkinCall(moment, title, "$list." + if (wash) " Oggi tocca anche allo shampoo." else "")
    }
    private const val FEW = 3
}

/** Segna un passo, o lo toglie. */
fun AppData.skinStep(day: LocalDate, step: SkinStep, on: Boolean): AppData {
    val steps = Skin.done(this, day).let { if (on) it + step else it - step }
    return copy(skinDone = if (steps.isEmpty()) skinDone - day else skinDone + (day to steps))
}

/** Segna tutta la routine in un colpo solo. */
fun AppData.skinRoutine(day: LocalDate, moment: SkinMoment): AppData =
    Skin.routine(this, day, moment).fold(this) { d, t -> d.skinStep(day, t.step, true) }

fun AppData.skinCheck(check: SkinCheck): AppData = copy(skinChecks = skinChecks.filter { it.date != check.date } + check)

/** Toglie il controllo di quel giorno: un tocco sbagliato non deve fermare un trattamento per una settimana. */
fun AppData.skinUncheck(day: LocalDate): AppData = copy(skinChecks = skinChecks.filter { it.date != day })

/** Una volta al giorno: segnarla due volte non aggiunge niente. */
fun AppData.skinExtra(day: LocalDate, extra: SkinExtra): AppData =
    if (skinEvents.any { it.date == day && it.extra == extra }) this else copy(skinEvents = skinEvents + SkinEvent(day, extra))

fun AppData.skinUnextra(day: LocalDate, extra: SkinExtra): AppData = copy(skinEvents = skinEvents.filterNot { it.date == day && it.extra == extra })
