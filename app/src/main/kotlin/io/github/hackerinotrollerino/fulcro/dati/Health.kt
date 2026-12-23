package io.github.hackerinotrollerino.fulcro.dati

import android.content.Context
import android.os.Build
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import io.github.hackerinotrollerino.fulcro.core.DayHealth
import io.github.hackerinotrollerino.fulcro.core.SessionRecord
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.reflect.KClass

/** Connessione Salute: legge sonno, battito a riposo e variabilità, scrive le sessioni fatte. */
class Health(private val context: Context) {
    val available get() = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    suspend fun granted(): Set<String> = if (available) client.permissionController.getGrantedPermissions() else emptySet()

    /** Ultimi 30 giorni. Il sonno conta per il giorno in cui ci si sveglia. */
    suspend fun read(today: LocalDate): List<DayHealth> {
        val granted = granted()
        val zone = ZoneId.systemDefault()
        val range = TimeRangeFilter.between(today.minusDays(29).atStartOfDay(zone).toInstant(), Instant.now())
        val sleep = all(SleepSessionRecord::class, READ_SLEEP in granted, range)
            .groupBy { it.endTime.atZone(zone).toLocalDate() }
            // App diverse possono scrivere la stessa notte: vale la fonte che ne ha registrata di più.
            .mapValues { (_, l) -> l.groupBy { it.metadata.dataOrigin }.values.maxOf { s -> s.sumOf(::asleep) }.toInt() }
        val rest = all(RestingHeartRateRecord::class, READ_REST in granted, range)
            .groupBy { it.time.atZone(zone).toLocalDate() }.mapValues { (_, l) -> l.maxBy { it.time }.beatsPerMinute.toInt() }
        val hrv = all(HeartRateVariabilityRmssdRecord::class, READ_HRV in granted, range)
            .groupBy { it.time.atZone(zone).toLocalDate() }.mapValues { (_, l) -> l.map { it.heartRateVariabilityMillis }.average() }
        return (sleep.keys + rest.keys + hrv.keys).sorted().map { DayHealth(it, sleep[it], rest[it], hrv[it]) }
    }

    private fun asleep(s: SleepSessionRecord): Long {
        val awake = setOf(SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED)
        val lost = s.stages.filter { it.stage in awake }.sumOf { Duration.between(it.startTime, it.endTime).toMinutes() }
        return Duration.between(s.startTime, s.endTime).toMinutes() - lost
    }

    private suspend fun <T : Record> all(type: KClass<T>, allowed: Boolean, range: TimeRangeFilter): List<T> {
        if (!allowed) return emptyList()
        val found = mutableListOf<T>()
        var page: String? = null
        do {
            val r = client.readRecords(ReadRecordsRequest(type, range, pageToken = page))
            found += r.records
            page = r.pageToken
        } while (page != null)
        return found
    }

    /** Falso se manca il permesso: la sessione resta da scrivere. Riscrivere la stessa non fa doppioni. */
    suspend fun write(session: SessionRecord): Boolean {
        val granted = granted()
        val start = Instant.ofEpochMilli(session.startedAt)
        val end = Instant.ofEpochMilli(session.endedAt)
        if (WRITE_EXERCISE !in granted) return false
        if (!end.isAfter(start)) return true
        val offset = ZoneId.systemDefault().rules.getOffset(start)
        // L'allenamento lo registra il telefono; dall'orologio arriva solo il battito.
        val phone = Device(type = Device.TYPE_PHONE, manufacturer = Build.MANUFACTURER, model = Build.MODEL)
        val meta = Metadata.activelyRecorded(phone, clientRecordId = "fulcro-${session.startedAt}")
        val records = mutableListOf<Record>(
            ExerciseSessionRecord(start, offset, end, offset, meta, ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS, "Fulcro"),
        )
        val beats = session.heart.filter { it.at in session.startedAt until session.endedAt }
        if (WRITE_HEART in granted && beats.isNotEmpty()) records += HeartRateRecord(
            start, offset, end, offset, beats.map { HeartRateRecord.Sample(Instant.ofEpochMilli(it.at), it.bpm.toLong()) },
            Metadata.activelyRecorded(Device(type = Device.TYPE_WATCH), clientRecordId = "fulcro-battito-${session.startedAt}"),
        )
        client.insertRecords(records)
        return true
    }

    companion object {
        val READ_SLEEP = HealthPermission.getReadPermission(SleepSessionRecord::class)
        val READ_REST = HealthPermission.getReadPermission(RestingHeartRateRecord::class)
        val READ_HRV = HealthPermission.getReadPermission(HeartRateVariabilityRmssdRecord::class)
        val WRITE_EXERCISE = HealthPermission.getWritePermission(ExerciseSessionRecord::class)
        val WRITE_HEART = HealthPermission.getWritePermission(HeartRateRecord::class)
        val PERMISSIONS = setOf(READ_SLEEP, READ_REST, READ_HRV, WRITE_EXERCISE, WRITE_HEART)
    }
}
