package io.github.hackerinotrollerino.fulcro.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.serialization.Serializable

/** [minute]: minuti dalla mezzanotte; se manca, l'ora la impara l'app. */
@Serializable
data class ReminderSettings(val on: Boolean = true, val minute: Int? = null, val again: Boolean = true, val recap: Boolean = true)

enum class NudgeKind { PROMEMORIA, SECONDO, RIEPILOGO }

/** Un avviso. [minutes]: il tempo da dare alla sessione che propone; zero se è solo da leggere. */
data class Nudge(val kind: NudgeKind, val title: String, val text: String, val minutes: Int, val value: Int)

object Reminders {
    private val USUAL = LocalTime.of(18, 0)
    private val LAST = LocalTime.of(21, 30)
    private val RECAP = LocalTime.of(9, 0)
    private val AWAKE = LocalTime.of(6, 30)..LocalTime.of(22, 30)
    /** Dopo una pausa lunga insistere non serve: gli avvisi si diradano. */
    private const val SOME_DAYS = 7L
    private const val MANY_DAYS = 21L
    const val SHORT_MINUTES = 10

    /** L'ora del promemoria: quella scelta, altrimenti un quarto d'ora prima di quando ti alleni di solito. */
    fun time(d: AppData, zone: ZoneId = ZoneId.systemDefault()): LocalTime {
        d.reminders.minute?.let { return LocalTime.of(it / 60 % 24, it % 60) }
        val starts = d.sessions.filter { it.counts }.takeLast(10).map { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalTime().toSecondOfDay() / 60 }.sorted()
        if (starts.size < 3) return USUAL
        val minute = (starts[starts.size / 2] - 15) / 5 * 5
        return LocalTime.of(0, 0).plusMinutes(minute.coerceIn(7 * 60, 21 * 60).toLong())
    }

    /** Il secondo avviso, due ore e mezza dopo; se è troppo tardi non c'è. */
    private fun second(first: LocalTime): LocalTime? = LAST.takeIf { first > LAST.minusMinutes(150) && first <= LAST.minusHours(1) } ?: first.plusMinutes(150).takeIf { it in first..LAST }

    /** Di notte si sta zitti, ma solo se l'ora l'ha scelta l'app: quella scelta a mano e "Fra un'ora" ([later]) valgono sempre. */
    fun muted(d: AppData, kind: NudgeKind, now: LocalTime, later: Boolean = false): Boolean =
        now !in AWAKE && !later && !(kind == NudgeKind.PROMEMORIA && d.reminders.minute != null)

    /** Il prossimo momento in cui controllare se avvisare. */
    fun next(d: AppData, now: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): Pair<LocalDateTime, NudgeKind>? {
        if (!d.reminders.on) return null
        val first = time(d, zone)
        val second = second(first)?.takeIf { d.reminders.again }
        // Due avvisi alla stessa ora si coprirebbero: il riepilogo può aspettare qualche minuto.
        val recap = generateSequence(RECAP) { it.plusMinutes(10) }.first { it != first && it != second }
        return (0L..7L).asSequence().flatMap { i ->
            val day = now.toLocalDate().plusDays(i)
            listOfNotNull(
                (day.atTime(recap) to NudgeKind.RIEPILOGO).takeIf { d.reminders.recap && day.dayOfWeek == DayOfWeek.MONDAY },
                day.atTime(first) to NudgeKind.PROMEMORIA,
                second?.let { day.atTime(it) to NudgeKind.SECONDO },
            ).sortedBy { it.first }
        }.firstOrNull { it.first > now }
    }

    /** Cosa dire adesso, o niente: mai a chi si è già allenato, sta male o ha gli allenamenti in pausa. */
    fun message(d: AppData, today: LocalDate, kind: NudgeKind): Nudge? {
        if (!d.reminders.on || d.symptoms.any { it.date >= today.minusDays(1) }) return null
        val plan = d.plan(today) as? Plan.Session ?: return null
        val v = Vitality.of(d, today)
        if (kind == NudgeKind.RIEPILOGO) return recap(d, today, v)
        if (v.doneToday) return null
        val away = v.days.lastOrNull { it.kind == Vitality.Kind.ALLENATO }?.let { ChronoUnit.DAYS.between(it.date, today) }
        if (away != null && (away > MANY_DAYS && away % 7 != 0L || away in SOME_DAYS + 1..MANY_DAYS && away % 2 != 0L)) return null
        val minutes = (plan.seconds + 30) / 60
        val what = plan.focus.take(3).map { it.short }.let { l -> if (l.size < 2) l.joinToString() else l.dropLast(1).joinToString() + " e " + l.last() }.replaceFirstChar(Char::uppercase)
        if (kind == NudgeKind.SECONDO) {
            // Il secondo avviso ha senso solo se c'è qualcosa da salvare.
            if (away == null || away > 3 || d.stopped(today) || v.loss == 0) return null
            val short = (d.copy(minutes = SHORT_MINUTES).plan(today) as? Plan.Session)?.let(v::gain) ?: 0
            val text = if (short > 0) "Salvi la giornata e la salute sale da ${v.value} a ${v.value + short}." else "Salvi la giornata e tieni la salute a ${v.value}."
            return Nudge(kind, "Bastano $SHORT_MINUTES minuti", text, SHORT_MINUTES, v.value)
        }
        val rise = v.value + v.gain(plan)
        val light = d.readiness(today).level == ReadinessLevel.RECUPERO
        val title = when {
            away == null -> "La tua prima sessione è pronta"
            away > SOME_DAYS -> "Si riparte con calma"
            light -> "Oggi basta una sessione leggera"
            v.run >= 3 -> "${v.run} giorni di fila: continui?"
            else -> "È ora di allenarti"
        }
        val text = when {
            v.value >= 100 -> "$what, $minutes minuti. Tieni la salute a 100."
            v.value == 0 -> "$what, $minutes minuti. La salute parte da 0: con oggi arriva a $rise."
            else -> "$what, $minutes minuti. La salute sale da ${v.value} a $rise."
        }
        return Nudge(kind, title, text, d.minutes, v.value)
    }

    private fun recap(d: AppData, today: LocalDate, v: Vitality): Nudge? {
        val monday = today.minusDays(7)
        val week = d.sessions.filter { it.counts && it.date >= monday && it.date < today }
        if (week.isEmpty()) return null
        val before = d.sessions.count { it.counts && it.date >= monday.minusDays(7) && it.date < monday }
        val minutes = week.sumOf { it.minutes }
        val time = if (minutes < 60) "$minutes minuti" else "${minutes / 60} h" + if (minutes % 60 > 0) " e ${minutes % 60} min" else ""
        val was = v.days.lastOrNull { it.date < monday }?.value ?: 0
        val trend = if (v.value > was) "La salute è salita da $was a ${v.value}." else if (v.value < was) "La salute è scesa da $was a ${v.value}: questa settimana la riprendi." else "La salute è a ${v.value}."
        val more = if (before in 1..<week.size) " Più della settimana prima." else ""
        val water = Water.days(d, today, 8).filter { it.date < today && it.ml > 0 }
        val drunk = if (water.size < 3) "" else " Acqua: obiettivo raggiunto ${water.count { it.reached }} giorni su ${water.size}."
        val skin = if (Skin.ready(d)) Skin.kept(d, today.minusDays(1), 7).takeIf { it.days >= 3 }?.let { " Pelle: ${it.evenings} ${if (it.evenings == 1) "sera" else "sere"} su ${it.days}." }.orEmpty() else ""
        return Nudge(NudgeKind.RIEPILOGO, "La tua settimana: ${week.size} ${if (week.size == 1) "sessione" else "sessioni"}, $time", trend + more + drunk + skin + Scroll.recap(d, today)?.let { " $it" }.orEmpty(), 0, v.value)
    }
}
