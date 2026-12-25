@file:UseSerializers(DateSerializer::class)

package io.github.hackerinotrollerino.fulcro.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/** Quello che hai bevuto in una volta. [at] sono millisecondi dall'epoca e fa anche da nome: se telefono e orologio lo raccontano entrambi, conta una volta sola. */
@Serializable
data class Drink(val at: Long, val ml: Int)

/** Serve solo a scegliere il valore di partenza. [ml]: quanto bere in una giornata normale; [kilos]: il peso a cui si riferisce. */
enum class Sex(val label: String, internal val ml: Int, internal val kilos: Int) { DONNA("Donna", 1600, 60), UOMO("Uomo", 2000, 70) }

/** Il colore della pipì: il segnale più semplice per capire se si beve abbastanza. [extra]: quanto aggiungere oggi. */
enum class Shade(val label: String, val advice: String, val extra: Int) {
    TRASPARENTE("Trasparente", "Stai bevendo anche più del necessario: rallenta un po'.", 0),
    CHIARA("Giallo chiaro", "È il colore giusto: continua così.", 0),
    GIALLA("Giallo", "Ti manca un po' d'acqua: un bicchiere adesso ci sta bene.", 250),
    SCURA("Giallo scuro", "Sei a corto d'acqua: un bicchiere adesso e un altro fra mezz'ora.", 500),
}

/** Un allenamento registrato da un'altra app. [rpe]: quanto fa sudare, sulla stessa scala delle serie. [kcal]: le calorie totali, se si sanno. */
@Serializable
data class Activity(val start: Long, val end: Long, val rpe: Int, val name: String, val kcal: Int? = null)

/**
 * Quanto ti sei mosso oggi, visto dall'orologio o da Connessione Salute. [steps] e [kcal] (anche quelle bruciate stando fermi) sono il totale dalla mezzanotte fino ad [at].
 * [woke]: quando ti sei svegliato; [sweatAt]: quando è finito l'ultimo allenamento, con qualunque app.
 */
@Serializable
data class Move(val date: LocalDate, val at: Long, val steps: Int? = null, val kcal: Int? = null, val woke: Long? = null, val sweatAt: Long? = null) {
    /** Due letture dello stesso giorno: i totali possono solo crescere. */
    fun merge(o: Move): Move {
        fun top(a: Int?, b: Int?) = listOfNotNull(a, b).maxOrNull()
        val newer = if ((o.kcal ?: 0) >= (kcal ?: 0)) o else this
        return Move(date, newer.at, top(steps, o.steps), top(kcal, o.kcal), listOfNotNull(woke, o.woke).minOrNull(), listOfNotNull(sweatAt, o.sweatAt).maxOrNull())
    }
}

/**
 * Quello che manca lo decide l'app: [goal] dal peso e dal sesso, [from] e [to] (minuti dalla mezzanotte) dal sonno.
 * [sips]: i sorsi durante la sessione. [auto]: un avviso senza risposta vale come bevuto. */
@Serializable
data class WaterSettings(
    val on: Boolean = true, val sex: Sex? = null, val kilos: Int? = null, val goal: Int? = null, val glass: Int = 250,
    val from: Int? = null, val to: Int? = null, val sips: Boolean = true, val auto: Boolean = false,
) {
    internal fun clean() = copy(kilos = kilos?.takeIf { it in KILOS }, goal = goal?.takeIf { it in GOAL }, glass = glass.takeIf { it in GLASS } ?: 250,
        from = from?.takeIf { it in 0 until 24 * 60 }, to = to?.takeIf { it in 0 until 24 * 60 })

    companion object {
        val KILOS = 30..250
        val GOAL = 1000..4000
        val GLASS = 50..1000
    }
}

/** Da cosa è fatto l'obiettivo di un giorno, in millilitri. */
class WaterGoal(val base: Int, val effort: Int, val move: Int, val heat: Int, val shade: Int) {
    val total get() = (base + effort + move + heat + shade).coerceAtMost(Water.MOST)
}

/** Quanto si è sudato in un allenamento. [name] manca per le sessioni di Fulcro. */
class Sweat(val start: Long, val minutes: Int, val ml: Int, val name: String?)

class WaterDay(val date: LocalDate, val ml: Int, val goal: Int) { val reached get() = ml >= goal }

/**
 * Quanto bere. Le cifre vengono dai valori di riferimento EFSA del 2010 (2,5 litri al giorno per gli uomini e 2 per le donne, cibo compreso:
 * dalle bevande ne arriva circa l'80%) e dal documento ACSM del 2007 su esercizio e liquidi. Sono stime per adulti sani, non una prescrizione.
 * Con le calorie dell'orologio il conto è più diretto: quasi tutta l'energia spesa diventa calore, e smaltirlo costa circa un millilitro di sudore per caloria.
 */
object Water {
    /** Oltre non si va, qualunque sia la somma. */
    const val MOST = 4500
    /** Più di così in un'ora i reni faticano a smaltirlo. */
    const val HOURLY = 1000
    const val HEAT = 500
    const val SIP = 150
    /** Si reintegra un po' più di quello che si perde: una parte se ne va subito. */
    private const val REFUND = 1.25
    /** A 28 gradi si suda circa il 15% in più che a 18. */
    private const val WARM = 1.15
    /** Uno sforzo medio, quando non si sa altro. */
    private const val USUAL = 12.0
    private val BASE = 1400..3000
    private val WAKE = 5 * 60..11 * 60
    private val STOP = 19 * 60..23 * 60
    private const val HOUR = 3_600_000L
    /** Quello che ci si muove in una giornata normale: circa 8000 passi, o un terzo delle calorie bruciate stando fermi. */
    const val STEPS = 8000
    private const val NORMAL = 0.35

    fun kilos(d: AppData): Int? = d.water.kilos ?: d.kilos

    /** Quanto bere in un giorno normale, senza allenamento. */
    fun base(d: AppData): Int {
        d.water.goal?.let { return it }
        val (ml, reference) = d.water.sex?.let { it.ml to it.kilos } ?: (1800 to 65)
        return round(ml * (kilos(d) ?: reference).toDouble() / reference).coerceIn(BASE)
    }

    fun goal(d: AppData, day: LocalDate, today: LocalDate = day, zone: ZoneId = ZoneId.systemDefault()): WaterGoal {
        // Cambiare peso o obiettivo non riscrive i giorni passati.
        val base = d.bases[day]?.takeIf { day < today } ?: base(d)
        val hot = day in d.hot
        val back = REFUND * if (hot) WARM else 1.0
        return WaterGoal(base, round(sweat(d, day, zone).sumOf { it.ml } * back).coerceAtMost(2000), round(move(d, day, zone) * back), if (hot) HEAT else 0, d.shades[day]?.extra ?: 0)
    }

    /** Quello che si è perso sudando, allenamento per allenamento. */
    fun sweat(d: AppData, day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<Sweat> {
        val own = d.sessions.filter { it.date == day && it.minutes > 0 }
        val sessions = own.map { s ->
            val sets = d.setsOf(s)
            val seconds = sets.sumOf { seconds(it) }
            val rpe = if (seconds == 0) USUAL else sets.sumOf { rpe(it) * seconds(it) } / seconds
            Sweat(s.startedAt, s.minutes, burnt(s.kcal, s.minutes, d) ?: sweat(s.minutes, rpe, kilos(d)), null)
        }
        // La stessa corsa può arrivare da due app, e l'orologio può aver registrato anche la sessione di Fulcro: ogni minuto conta una volta sola.
        val taken = own.map { it.startedAt to it.endedAt }.toMutableList()
        val others = d.activities.filter { date(it.start, zone) == day }.sortedByDescending { it.end - it.start }.mapNotNull { a ->
            val minutes = ((a.start until a.end step 60_000).count { t -> taken.none { t >= it.first && t < it.second } })
            taken += a.start to a.end
            if (minutes < 5) null else Sweat(a.start, minutes, burnt(a.kcal, minutes, d)?.takeIf { minutes * 60_000L >= (a.end - a.start) * 9 / 10 } ?: sweat(minutes, a.rpe.toDouble(), kilos(d)), a.name)
        }
        return (sessions + others).sortedBy { it.start }
    }

    /** Le calorie che si bruciano comunque, stando fermi: circa una all'ora per chilo. */
    private fun resting(minutes: Int, d: AppData) = minutes * (kilos(d) ?: d.water.sex?.kilos ?: 65) / 60.0

    /** Il sudore dalle calorie misurate; niente se il numero non sta in piedi (sensore partito tardi, orologio tolto). */
    private fun burnt(kcal: Int?, minutes: Int, d: AppData): Int? = kcal?.let { it - resting(minutes, d) }?.takeIf { it in minutes * 1.0..minutes * 22.0 }?.roundToInt()

    /** Il sudore del resto della giornata: conta solo quello che va oltre una giornata normale, già compresa nel valore di partenza. */
    fun move(d: AppData, day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Int {
        val m = d.moves[day] ?: return 0
        val trained = sweat(d, day, zone).sumOf { it.ml }
        val whole = resting(24 * 60, d)
        val extra = m.kcal?.let { it - resting(if (date(m.at, zone) == day) minute(m.at, zone) else 24 * 60, d) - trained - whole * NORMAL }
            ?: m.steps?.let { (it - STEPS) * 0.045 * whole / (24 * 70) - trained } ?: 0.0
        return extra.roundToInt().coerceIn(0, 1200)
    }

    /** Lo sforzo detto dall'utente, altrimenti quello previsto per l'esercizio. */
    private fun rpe(r: SetRecord): Double = r.rpe?.toDouble() ?: Catalog.find(r.exerciseId)?.let { with(Work) { it.effort.rpe } } ?: USUAL
    private fun seconds(r: SetRecord) = Catalog.find(r.exerciseId)?.dose?.seconds(r.counted) ?: 0

    /** Da un quarto di litro all'ora per un'attività leggera a otto decimi per una molto dura, a 70 chili; chi pesa di più suda di più. */
    internal fun sweat(minutes: Int, rpe: Double, kilos: Int?): Int =
        (minutes.coerceAtMost(240) * (4 + (rpe - 9) * 1.3).coerceIn(4.0, 13.0) * (kilos ?: 70) / 70).roundToInt()

    /** L'ora a cui si comincia: quella scelta, altrimenti quando ti sei svegliato oggi, altrimenti quando ti svegli di solito. */
    fun from(d: AppData, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Int = d.water.from ?: d.moves[today]?.woke?.let { minute(it, zone) }?.coerceIn(4 * 60, 13 * 60) ?: dawn(d, today)

    /** L'ora di inizio di un giorno qualunque. */
    private fun dawn(d: AppData, today: LocalDate): Int = d.water.from ?: usual(d, today) { it.woke }?.coerceIn(WAKE) ?: (8 * 60)

    /** L'ora dell'ultimo bicchiere: due ore prima di dormire, così non ci si alza di notte. */
    fun to(d: AppData, today: LocalDate): Int =
        (d.water.to ?: usual(d, today) { it.bed }?.let { (it + 24 * 60 - 120).coerceIn(STOP) } ?: (21 * 60 + 30)).coerceIn(minOf(from(d, today) + 4 * 60, LAST), LAST)

    private const val LAST = 23 * 60 + 59

    /** L'ora di sempre, dagli ultimi quattordici giorni. */
    internal fun usual(d: AppData, today: LocalDate, value: (DayHealth) -> Int?): Int? =
        d.health.filter { it.date > today.minusDays(14) }.mapNotNull { value(it)?.toDouble() }.takeIf { it.size >= 3 }?.medianOrNull()?.let { (it / 5).roundToInt() * 5 }

    /** Con le gambe gonfie bere di più può essere sbagliato: finché non è chiarito gli avvisi tacciono. */
    fun paused(d: AppData) = d.symptoms.any { it.symptom == Symptom.GAMBE_GONFIE && !it.cleared }

    /** Tutto quello che serve per avvisare, senza più bisogno del diario: è anche quello che riceve l'orologio. */
    fun plan(d: AppData, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): WaterPlan {
        val sweat = sweat(d, today, zone)
        val last = listOfNotNull(d.sessions.filter { it.date == today }.maxOfOrNull { it.endedAt }, d.moves[today]?.sweatAt).maxOrNull()
        return WaterPlan(d.water.on && !paused(d), today, goal(d, today).total, base(d), d.water.glass, from(d, today, zone), to(d, today), d.drinks.takeLastWhile { date(it.at, zone) >= today },
            last, sweat.sumOf { it.ml }, d.symptoms.any { !it.symptom.serious && it.date >= today.minusDays(1) }, d.water.auto, d.water.from != null, dawn(d, today))
    }

    fun drunk(d: AppData, day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Int = d.drinks.filter { date(it.at, zone) == day }.sumOf { it.ml }

    /** Gli ultimi [count] giorni, oggi compreso. Prima del primo bicchiere segnato non c'è niente da raccontare. */
    fun days(d: AppData, today: LocalDate, count: Int, zone: ZoneId = ZoneId.systemDefault()): List<WaterDay> {
        val start = today.minusDays(count - 1L)
        val drinks = d.drinks.asReversed().asSequence().map { date(it.at, zone) to it.ml }.takeWhile { it.first >= start }.groupBy({ it.first }, { it.second })
        val first = d.drinks.firstOrNull()?.let { date(it.at, zone) } ?: return emptyList()
        return (0L until count).map(start::plusDays).filter { it >= first }.map { WaterDay(it, drinks[it]?.sum() ?: 0, goal(d, it, today).total) }
    }

    /** Giorni di fila con l'obiettivo raggiunto. Oggi conta solo se ci sei già arrivato. */
    fun run(d: AppData, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Int =
        days(d, today, 366, zone).let { l -> if (l.lastOrNull()?.reached == false) l.dropLast(1) else l }.takeLastWhile { it.reached }.size

    /** Una cosa sola da sapere sulle tue abitudini, se ce n'è una che vale la pena. */
    fun habit(d: AppData, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): String? {
        val days = days(d, today, 15, zone).filter { it.date < today && it.ml > 0 }
        if (days.size < 4) return null
        if (days.count { it.reached && (d.shades[it.date]?.extra ?: 0) > 0 } >= 3) return "Anche nei giorni in cui arrivi all'obiettivo il colore resta scuro: prova ad alzarlo di un bicchiere."
        val dates = days.map { it.date }.toSet()
        val from = from(d, today)
        val to = to(d, today)
        val all = days.sumOf { it.ml }.toDouble()
        val parts = listOf("La mattina" to from..12 * 60, "Il pomeriggio" to 12 * 60..18 * 60, "La sera" to 18 * 60..24 * 60)
        val drinks = d.drinks.filter { date(it.at, zone) in dates }.map { minute(it.at, zone) to it.ml }
        /** Quota bevuta in ogni parte della giornata, meno quella che ci starebbe distribuendo bene. */
        val gaps = parts.mapIndexed { i, (name, range) ->
            val real = drinks.filter { (m, _) -> (if (i == 0) m < range.last else m >= range.first && m < range.last) }.sumOf { it.second } / all
            val even = (minOf(range.last, to) - maxOf(range.first, from)).coerceAtLeast(0).toDouble() / (to - from)
            name to real - even
        }
        val (name, gap) = gaps.minBy { it.second }
        if (gaps[2].second > 0.15 && gaps[2].second >= -gap) return "Bevi molto la sera: anticipa qualche bicchiere, dormirai meglio."
        if (gap < -0.1) return "$name è il momento in cui bevi meno: tieni un bicchiere dove lo vedi."
        val reached = days.count { it.reached }
        return if (reached * 5 >= days.size * 4) "Bevi con regolarità per tutta la giornata: è il modo giusto." else null
    }

    /** "1,5": litri con al massimo due decimali. */
    fun litres(ml: Int): String = "%.2f".format(java.util.Locale.ITALIAN, ml / 1000.0).trimEnd('0').trimEnd(',')

    /** "250 ml", "1,5 litri": come si direbbe a voce. */
    fun amount(ml: Int): String = if (ml < 1000) "$ml ml" else if (ml == 1000) "1 litro" else "${litres(ml)} litri"

    private fun round(ml: Double) = (ml / 50).roundToInt() * 50

    internal fun date(at: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    internal fun minute(at: Long, zone: ZoneId) = Instant.ofEpochMilli(at).atZone(zone).let { it.hour * 60 + it.minute }
}

/** Segna una bevuta. Con lo stesso [at] non si aggiunge due volte. */
fun AppData.drink(at: Long, ml: Int, zone: ZoneId = ZoneId.systemDefault()): AppData =
    if (drinks.any { it.at == at }) this else copy(drinks = (drinks + Drink(at, ml)).sortedBy { it.at }, bases = bases + (Water.date(at, zone) to Water.base(this)))

fun AppData.undrink(at: Long): AppData = copy(drinks = drinks.filter { it.at != at })

enum class WaterMoment { RISVEGLIO, ALLENAMENTO, ULTIMO, QUASI, INDIETRO, SOLITO }

/** Un invito a bere, già scritto. */
data class WaterCall(val moment: WaterMoment, val title: String, val text: String, val ml: Int)

/**
 * La giornata dell'acqua, uguale su telefono e orologio: ognuno decide da solo quando avvisare, anche se l'altro è lontano.
 * [goal] vale per il giorno [day]; dal giorno dopo, finché non arrivano notizie, vale [base]. [sweatAt]: la fine dell'ultima sessione, con [sweat] millilitri persi.
 */
@Serializable
data class WaterPlan(
    val on: Boolean, val day: LocalDate, val goal: Int, val base: Int, val glass: Int, val from: Int, val to: Int, val drinks: List<Drink>,
    val sweatAt: Long? = null, val sweat: Int = 0, val unwell: Boolean = false, val auto: Boolean = false,
    /** L'ora di inizio l'ha scelta l'utente: il risveglio non la sposta. */
    val fixed: Boolean = false,
    /** L'ora di inizio degli altri giorni: [from] è quella di [day], che segue il risveglio vero. */
    val dawn: Int = from,
) {
    private fun start(today: LocalDate, zone: ZoneId) = at(today, if (today == day) from else dawn, zone)

    fun goal(today: LocalDate) = if (today == day) goal else base
    fun drunk(today: LocalDate, zone: ZoneId = ZoneId.systemDefault()) = drinks.filter { Water.date(it.at, zone) == today }.sumOf { it.ml }

    /** Aggiunge quello segnato qui e non ancora arrivato dall'altra parte. */
    fun plus(mine: List<Drink>): WaterPlan = if (mine.isEmpty()) this else copy(drinks = (drinks + mine).distinctBy { it.at }.sortedBy { it.at })

    /** La stessa giornata vista da [today]: se è già domani e dal telefono non è arrivato niente, si riparte dall'obiettivo e dall'ora di sempre. */
    fun rolled(today: LocalDate): WaterPlan = if (today <= day) this else copy(day = today, goal = base, from = dawn, sweatAt = null, sweat = 0)

    /** Quello che ha visto l'orologio prima ancora di dirlo al telefono: il risveglio e la fine di un allenamento. */
    fun seen(m: Move?, zone: ZoneId = ZoneId.systemDefault()): WaterPlan = if (m == null || m.date < day) this
    else if (m.date > day) rolled(m.date).seen(m, zone)
    else copy(
        from = m.woke?.let { Water.minute(it, zone) }?.coerceIn(4 * 60, 13 * 60)?.takeIf { it < to - 60 && !fixed } ?: from,
        sweatAt = listOfNotNull(sweatAt, m.sweatAt).maxOrNull(), sweat = if ((m.sweatAt ?: 0) > (sweatAt ?: 0) + 10 * 60_000L) 0 else sweat)

    /** L'avviso delle [ring] è rimasto senza risposta. */
    fun missed(now: Long, ring: Long, later: Long = 0, zone: ZoneId = ZoneId.systemDefault()): Boolean =
        Water.date(now, zone).let { today -> Water.date(ring, zone) == today && last(today, zone) < ring && later < ring }

    /** Con "Segna da solo" un avviso senza risposta, dopo un po', diventa una bevuta: è questa, da segnare adesso. */
    fun silent(now: Long, ring: Long, later: Long = 0, zone: ZoneId = ZoneId.systemDefault()): Drink? =
        if (auto && missed(now, ring, later, zone) && now >= ring + SILENCE) Drink(ring, glass) else null

    /** Quanto si è bevuto nell'ultima ora. */
    fun lately(now: Long) = drinks.filter { it.at > now - HOUR && it.at <= now }.sumOf { it.ml }
    fun tooFast(now: Long) = lately(now) > Water.HOURLY

    /** Quanto si dovrebbe aver bevuto a quest'ora, distribuendo l'obiettivo sulla giornata. */
    fun pace(now: Long, zone: ZoneId = ZoneId.systemDefault()): Int {
        val today = Water.date(now, zone)
        val share = ((now - start(today, zone)).toDouble() / (at(today, to, zone) - start(today, zone))).coerceIn(0.0, 1.0)
        return if (share == 0.0) 0 else (glass + (goal(today) - glass).coerceAtLeast(0) * share).roundToInt()
    }

    /**
     * Quando dare il prossimo avviso; null se gli avvisi sono spenti. I bicchieri che mancano si distribuiscono da qui all'ultimo della giornata.
     * [ring]: l'ultimo avviso dato. [later]: l'ora a cui è stato rimandato.
     */
    fun next(now: Long, ring: Long = 0, later: Long = 0, zone: ZoneId = ZoneId.systemDefault()): Long? {
        if (!on) return null
        val today = Water.date(now, zone)
        // Se il silenzio vale come un sì, i conti del prossimo avviso si fanno come se si fosse bevuto.
        val sure = if (auto && missed(now, ring, later, zone)) plus(listOf(Drink(ring, glass))) else this
        return sure.today(now, today, ring, later, zone) ?: start(today.plusDays(1), zone)
    }

    /** Quando mettere la sveglia: al prossimo avviso, oppure prima se c'è da segnare una bevuta data per fatta ([silent]). */
    fun wake(now: Long, ring: Long = 0, later: Long = 0, zone: ZoneId = ZoneId.systemDefault()): Long? {
        val next = next(now, ring, later, zone) ?: return null
        return if (auto && missed(now, ring, later, zone)) minOf(next, maxOf(ring + SILENCE, now)) else next
    }

    /** Vero se è il momento di avvisare. */
    fun due(now: Long, ring: Long = 0, later: Long = 0, zone: ZoneId = ZoneId.systemDefault()) = next(now, ring, later, zone)?.let { it <= now + 30_000 } == true

    private fun today(now: Long, today: LocalDate, ring: Long, later: Long, zone: ZoneId): Long? {
        val left = goal(today) - drunk(today, zone)
        if (left <= 0) return null
        val start = start(today, zone)
        val end = at(today, to, zone)
        val last = last(today, zone)
        if (later > ring && last < ring && Water.date(later, zone) == today) return maxOf(later, now)
        if (sweating(now, today, last) && ring < sweatAt!! + AFTER) return maxOf(sweatAt + AFTER, now)
        val anchor = maxOf(start, last, ring)
        val even = (end - anchor) / ceil(left.toDouble() / glass).toLong()
        // Un avviso lasciato cadere non si ripete subito: insistere non aiuta.
        var due = if (maxOf(last, ring) < start) maxOf(start, last + NEAR) else anchor + even.coerceIn(if (ring > last) HOUR else NEAR, FAR)
        if (lately(now) + glass > Water.HOURLY) due = maxOf(due, last + HOUR)
        return maxOf(due, now).takeIf { it <= end }
    }

    private fun last(today: LocalDate, zone: ZoneId) = drinks.lastOrNull { Water.date(it.at, zone) == today }?.at ?: 0

    /** Allenamento appena finito e ancora niente da bere. */
    private fun sweating(now: Long, today: LocalDate, last: Long) = sweatAt != null && today == day && last < sweatAt && now >= sweatAt && now < sweatAt + HOUR

    /** Cosa dire adesso. */
    fun call(now: Long, zone: ZoneId = ZoneId.systemDefault()): WaterCall {
        val today = Water.date(now, zone)
        val drunk = drunk(today, zone)
        val goal = goal(today)
        val left = goal - drunk
        val so = "Sei a ${Water.litres(drunk)} di ${Water.amount(goal)}."
        val moment = when {
            sweating(now, today, last(today, zone)) -> WaterMoment.ALLENAMENTO
            drunk == 0 && now < start(today, zone) + 2 * HOUR -> WaterMoment.RISVEGLIO
            left in 1..glass -> WaterMoment.QUASI
            now > at(today, to, zone) - NEAR -> WaterMoment.ULTIMO
            pace(now, zone) - drunk > 2 * glass -> WaterMoment.INDIETRO
            else -> WaterMoment.SOLITO
        }
        val (title, text) = when (moment) {
            WaterMoment.ALLENAMENTO -> "Allenamento finito, ora bevi" to (if (sweat >= 50) "Hai sudato circa ${sweat / 50 * 50} ml. " else "") + "Un bicchiere adesso, a piccoli sorsi."
            WaterMoment.RISVEGLIO -> "Buongiorno, parti dall'acqua" to "Dopo la notte il corpo ne ha bisogno. Oggi l'obiettivo è ${Water.amount(goal)}."
            WaterMoment.QUASI -> "Ne manca uno" to "Con questo bicchiere arrivi all'obiettivo di oggi."
            WaterMoment.ULTIMO -> "L'ultimo di oggi" to "$so Dopo basta, così dormi senza alzarti."
            WaterMoment.INDIETRO -> "Un po' d'acqua?" to "$so Niente fretta: uno adesso, gli altri con calma."
            WaterMoment.SOLITO -> "È ora di bere" to "Un bicchiere d'acqua. $so"
        }
        return WaterCall(moment, title, if (unwell) "$text Se hai nausea, un sorso alla volta." else text, glass)
    }

    /** Come sta andando, in poche parole: si legge anche al polso. */
    fun mood(now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val today = Water.date(now, zone)
        val drunk = drunk(today, zone)
        val left = goal(today) - drunk
        val behind = pace(now, zone) - drunk
        val glasses = ceil(left.toDouble() / glass).toInt()
        return when {
            tooFast(now) -> "Adesso fai una pausa"
            left <= 0 -> "Obiettivo raggiunto"
            sweating(now, today, last(today, zone)) -> "Hai appena sudato: bevi un bicchiere"
            // Rincorrere l'obiettivo prima di dormire costa sonno.
            now > at(today, to, zone) -> "Per oggi va bene così"
            drunk == 0 -> "Comincia con un bicchiere"
            behind > glass -> "Sei un po' indietro"
            else -> if (glasses == 1) "Ci sei quasi: manca un bicchiere" else "A buon ritmo: mancano $glasses bicchieri"
        }
    }

    companion object {
        private const val HOUR = 3_600_000L
        private const val NEAR = 45 * 60_000L
        private const val FAR = 3 * HOUR
        /** Dopo l'allenamento si lascia il tempo di riprendere fiato. */
        private const val AFTER = 5 * 60_000L
        /** Quanto dura "Più tardi". */
        const val LATER = 30 * 60_000L
        /** Dopo quanto un avviso senza risposta si dà per bevuto, se l'utente l'ha chiesto. */
        const val SILENCE = 20 * 60_000L

        internal fun at(day: LocalDate, minute: Int, zone: ZoneId): Long = day.atTime(minute / 60, minute % 60).atZone(zone).toInstant().toEpochMilli()
    }
}
