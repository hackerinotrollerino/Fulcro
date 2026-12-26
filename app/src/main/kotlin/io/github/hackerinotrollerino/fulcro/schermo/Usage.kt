package io.github.hackerinotrollerino.fulcro.schermo

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Process
import io.github.hackerinotrollerino.fulcro.core.ScreenEvent
import io.github.hackerinotrollerino.fulcro.core.Scroll
import io.github.hackerinotrollerino.fulcro.core.ScrollDay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Quanto è stato aperto Instagram, dal registro d'uso di Android. Si guardano solo i suoi eventi e quelli dello schermo: il resto si scarta mentre si legge. */
object Usage {
    val APPS = setOf("com.instagram.android", "com.instagram.lite")
    /** Android tiene gli eventi solo per qualche giorno: chiederne di più non costa niente. */
    private const val DAYS = 10L
    private const val RECENT = 4 * 3_600_000L

    fun installed(context: Context): Boolean = APPS.any { runCatching { context.packageManager.getPackageInfo(it, 0) }.isSuccess }

    /** L'utente ha dato l'accesso ai dati di utilizzo. */
    fun granted(context: Context): Boolean =
        when (context.getSystemService(AppOpsManager::class.java).checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)) {
            AppOpsManager.MODE_ALLOWED -> true
            AppOpsManager.MODE_DEFAULT -> context.checkSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
            else -> false
        }

    /** Gli ultimi giorni, oggi compreso. Vuoto se manca il permesso o il telefono non è ancora stato sbloccato. */
    fun read(context: Context, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, ScrollDay> {
        if (!granted(context)) return emptyMap()
        val now = System.currentTimeMillis()
        val today = LocalDate.now(zone)
        val (first, events) = events(context, today.minusDays(DAYS).atStartOfDay(zone).toInstant().toEpochMilli(), now)
        if (first == null) return emptyMap()
        // Il giorno più vecchio può essere già stato cancellato a metà: si parte da quello dopo.
        val start = minOf(Instant.ofEpochMilli(first).atZone(zone).toLocalDate().plusDays(1), today)
        return Scroll.days(Scroll.uses(events, now), start, today, zone)
    }

    /** Vero se Instagram è davanti in questo momento. */
    fun inside(context: Context): Boolean {
        val now = System.currentTimeMillis()
        return granted(context) && Scroll.uses(events(context, now - RECENT, now).second, now).lastOrNull()?.to == now
    }

    /** L'ora del primo evento di qualunque app, e gli eventi che servono. */
    private fun events(context: Context, from: Long, to: Long): Pair<Long?, List<ScreenEvent>> {
        val log = context.getSystemService(UsageStatsManager::class.java).queryEvents(from, to) ?: return null to emptyList()
        var first: Long? = null
        val out = mutableListOf<ScreenEvent>()
        val e = UsageEvents.Event()
        while (log.getNextEvent(e)) {
            if (first == null) first = e.timeStamp
            when (e.eventType) {
                UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.DEVICE_SHUTDOWN, UsageEvents.Event.DEVICE_STARTUP -> out += ScreenEvent(e.timeStamp, null, false)
                UsageEvents.Event.ACTIVITY_RESUMED, UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED ->
                    if (e.packageName in APPS) out += ScreenEvent(e.timeStamp, "${e.packageName}/${e.className}", e.eventType == UsageEvents.Event.ACTIVITY_RESUMED)
            }
        }
        return first to out
    }
}
