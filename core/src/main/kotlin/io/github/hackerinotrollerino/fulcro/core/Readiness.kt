package io.github.hackerinotrollerino.fulcro.core

import java.time.LocalDate

enum class ReadinessLevel { PIENO, RIDOTTO, RECUPERO }

data class Readiness(val level: ReadinessLevel, val reasons: List<String> = emptyList()) {
    companion object {
        private const val GIORNI_MINIMI = 7

        /** Confronta oggi con la media personale, mai con valori "normali" generici. [feeling] va da 1 a 5. */
        fun of(days: List<DayHealth>, today: LocalDate, feeling: Int? = null): Readiness {
            val now = days.lastOrNull { it.date == today }
            val past = days.filter { it.date < today && it.date >= today.minusDays(28) }
            val reasons = mutableListOf<String>()
            var points = 0
            fun add(p: Int, why: String) { points += p; reasons += why }

            now?.sleepMinutes?.let {
                if (it < 300) add(2, "Hai dormito meno di 5 ore.") else if (it < 360) add(1, "Hai dormito meno di 6 ore.")
            }
            val restBase = past.mapNotNull { it.restingHr?.toDouble() }.medianOrNull(GIORNI_MINIMI)
            val rest = now?.restingHr
            if (restBase != null && rest != null) {
                if (rest >= restBase + 10) add(2, "Battito a riposo molto più alto del tuo solito.")
                else if (rest >= restBase + 5) add(1, "Battito a riposo più alto del tuo solito.")
            }
            val hrvBase = past.mapNotNull { it.hrvMs }.medianOrNull(GIORNI_MINIMI)
            val hrv = now?.hrvMs
            if (hrvBase != null && hrv != null && hrv < hrvBase * 0.8) add(1, "Variabilità del battito più bassa del solito.")
            when (feeling) {
                1 -> add(3, "Oggi ti senti molto stanco o poco bene.")
                2 -> add(1, "Oggi ti senti un po' stanco.")
            }
            val level = when {
                points == 0 -> ReadinessLevel.PIENO
                points <= 2 -> ReadinessLevel.RIDOTTO
                else -> ReadinessLevel.RECUPERO
            }
            return Readiness(level, reasons)
        }
    }
}

internal fun List<Double>.medianOrNull(atLeast: Int = 1): Double? {
    if (size < maxOf(atLeast, 1)) return null
    val s = sorted()
    return if (size % 2 == 1) s[size / 2] else (s[size / 2 - 1] + s[size / 2]) / 2
}
