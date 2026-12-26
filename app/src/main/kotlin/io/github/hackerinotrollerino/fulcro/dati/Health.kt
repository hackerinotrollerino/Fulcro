package io.github.hackerinotrollerino.fulcro.dati

import android.content.Context
import android.os.Build
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Volume
import io.github.hackerinotrollerino.fulcro.core.Activity
import io.github.hackerinotrollerino.fulcro.core.DayHealth
import io.github.hackerinotrollerino.fulcro.core.Drink
import io.github.hackerinotrollerino.fulcro.core.Move
import io.github.hackerinotrollerino.fulcro.core.SessionRecord
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.reflect.KClass

/** Connessione Salute: legge sonno, battito a riposo, variabilità, peso e movimento; scrive le sessioni fatte e quello che bevi. */
class Health(private val context: Context) {
    val available get() = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    suspend fun granted(): Set<String> = if (available) client.permissionController.getGrantedPermissions() else emptySet()

    /** Ultimi 30 giorni. Il sonno conta per il giorno in cui ci si sveglia. */
    suspend fun read(today: LocalDate): List<DayHealth> {
        val granted = granted()
        val zone = ZoneId.systemDefault()
        val range = TimeRangeFilter.between(today.minusDays(29).atStartOfDay(zone).toInstant(), Instant.now())
        val nights = all(SleepSessionRecord::class, READ_SLEEP in granted, range).groupBy { it.endTime.atZone(zone).toLocalDate() }
        // App diverse possono scrivere la stessa notte: vale la fonte che ne ha registrata di più.
        val sleep = nights.mapValues { (_, l) -> l.groupBy { it.metadata.dataOrigin }.values.maxOf { s -> s.sumOf(::asleep) }.toInt() }
        // Gli orari sono quelli del sonno più lungo: un pisolino non sposta la giornata.
        val main = nights.mapValues { (_, l) -> l.maxBy(::asleep) }
        val rest = all(RestingHeartRateRecord::class, READ_REST in granted, range)
            .groupBy { it.time.atZone(zone).toLocalDate() }.mapValues { (_, l) -> l.maxBy { it.time }.beatsPerMinute.toInt() }
        val hrv = all(HeartRateVariabilityRmssdRecord::class, READ_HRV in granted, range)
            .groupBy { it.time.atZone(zone).toLocalDate() }.mapValues { (_, l) -> l.map { it.heartRateVariabilityMillis }.average() }
        return (sleep.keys + rest.keys + hrv.keys).sorted().map { day ->
            fun minute(at: Instant?) = at?.let { Duration.between(day.atStartOfDay(zone), it.atZone(zone)).toMinutes().toInt() }
            DayHealth(day, sleep[day], rest[day], hrv[day], minute(main[day]?.endTime), minute(main[day]?.startTime))
        }
    }

    /** L'ultimo peso registrato, in chili. */
    suspend fun weight(): Int? {
        if (READ_WEIGHT !in granted()) return null
        val range = TimeRangeFilter.after(Instant.now().minus(Duration.ofDays(400)))
        return client.readRecords(ReadRecordsRequest(WeightRecord::class, range, ascendingOrder = false, pageSize = 1)).records.firstOrNull()?.weight?.inKilograms?.roundToInt()
    }

    /** Gli allenamenti dell'ultima settimana fatti con altre app. */
    suspend fun activities(today: LocalDate): List<Activity> {
        val granted = granted()
        val range = TimeRangeFilter.between(today.minusDays(6).atStartOfDay(ZoneId.systemDefault()).toInstant(), Instant.now())
        return all(ExerciseSessionRecord::class, READ_EXERCISE in granted, range).filter { it.metadata.dataOrigin.packageName != context.packageName }.map { e ->
            val kind = kind(e.exerciseType)
            val kcal = if (READ_CALORIES in granted) client.aggregate(AggregateRequest(setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL), TimeRangeFilter.between(e.startTime, e.endTime)))[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories?.roundToInt() else null
            Activity(e.startTime.toEpochMilli(), e.endTime.toEpochMilli(), kind.rpe, e.title?.takeIf { it.isNotBlank() } ?: kind.name, kcal, kind.legs)
        }
    }

    /** Quanto fa sudare, a grandi linee, come si chiama, e se a stancarsi sono soprattutto le gambe. */
    private class Kind(val rpe: Int, val name: String, val legs: Boolean = false)

    private fun kind(type: Int): Kind = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> Kind(9, "Camminata")
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> Kind(9, "Yoga")
        ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> Kind(10, "Pilates")
        ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING -> Kind(9, "Stretching")
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> Kind(12, "Escursione", legs = true)
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> Kind(13, "Bicicletta", legs = true)
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> Kind(15, "Corsa", legs = true)
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> Kind(16, "Allenamento a intervalli", legs = true)
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> Kind(12, "Nuoto")
        ExerciseSessionRecord.EXERCISE_TYPE_SOCCER -> Kind(15, "Calcio", legs = true)
        ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL -> Kind(15, "Basket", legs = true)
        ExerciseSessionRecord.EXERCISE_TYPE_TENNIS -> Kind(14, "Tennis", legs = true)
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> Kind(12, "Pesi")
        else -> Kind(12, "Allenamento")
    }

    /** Passi e calorie di oggi: servono a chi non ha l'orologio, o mentre è scarico. */
    suspend fun move(today: LocalDate): Move? {
        val granted = granted()
        val wanted = setOfNotNull(StepsRecord.COUNT_TOTAL.takeIf { READ_STEPS in granted }, TotalCaloriesBurnedRecord.ENERGY_TOTAL.takeIf { READ_CALORIES in granted })
        if (wanted.isEmpty()) return null
        val now = Instant.now()
        val r = client.aggregate(AggregateRequest(wanted, TimeRangeFilter.between(today.atStartOfDay(ZoneId.systemDefault()).toInstant(), now)))
        val steps = r[StepsRecord.COUNT_TOTAL]?.toInt()
        // Senza passi le calorie sono solo quelle a riposo, stimate da Android: non dicono niente.
        val kcal = r[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories?.roundToInt()?.takeIf { (steps ?: 0) > 0 }
        return if (steps == null && kcal == null) null else Move(today, now.toEpochMilli(), steps, kcal)
    }

    suspend fun writeWater(drinks: List<Drink>) {
        if (drinks.isEmpty() || WRITE_WATER !in granted()) return
        client.insertRecords(drinks.map { d ->
            // Una bevuta è un istante, ma qui serve un intervallo: dura il minimo.
            val at = Instant.ofEpochMilli(d.at)
            val offset = ZoneId.systemDefault().rules.getOffset(at)
            HydrationRecord(at, offset, at.plusSeconds(1), offset, Volume.milliliters(d.ml.toDouble()), Metadata.manualEntry(clientRecordId = water(d.at)))
        })
    }

    suspend fun eraseWater(at: Long) {
        if (WRITE_WATER in granted()) client.deleteRecords(HydrationRecord::class, emptyList(), listOf(water(at)))
    }

    /** Toglie una sessione cancellata, con il suo battito. */
    suspend fun erase(startedAt: Long) {
        val granted = granted()
        if (WRITE_EXERCISE in granted) client.deleteRecords(ExerciseSessionRecord::class, emptyList(), listOf(exercise(startedAt)))
        if (WRITE_HEART in granted) client.deleteRecords(HeartRateRecord::class, emptyList(), listOf(beats(startedAt)))
    }

    private fun exercise(startedAt: Long) = "fulcro-$startedAt"
    private fun beats(startedAt: Long) = "fulcro-battito-$startedAt"
    private fun water(at: Long) = "fulcro-acqua-$at"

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
        val meta = Metadata.activelyRecorded(phone, clientRecordId = exercise(session.startedAt))
        val records = mutableListOf<Record>(
            ExerciseSessionRecord(start, offset, end, offset, meta, ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS, "Fulcro"),
        )
        val beats = session.heart.filter { it.at in session.startedAt until session.endedAt }
        if (WRITE_HEART in granted && beats.isNotEmpty()) records += HeartRateRecord(
            start, offset, end, offset, beats.map { HeartRateRecord.Sample(Instant.ofEpochMilli(it.at), it.bpm.toLong()) },
            Metadata.activelyRecorded(Device(type = Device.TYPE_WATCH), clientRecordId = beats(session.startedAt)),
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
        val READ_WEIGHT = HealthPermission.getReadPermission(WeightRecord::class)
        val READ_EXERCISE = HealthPermission.getReadPermission(ExerciseSessionRecord::class)
        val READ_STEPS = HealthPermission.getReadPermission(StepsRecord::class)
        val READ_CALORIES = HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class)
        val WRITE_WATER = HealthPermission.getWritePermission(HydrationRecord::class)
        /** Quelli che servono all'acqua. */
        val WATER = setOf(READ_WEIGHT, READ_EXERCISE, READ_STEPS, READ_CALORIES, WRITE_WATER)
        val PERMISSIONS = setOf(READ_SLEEP, READ_REST, READ_HRV, WRITE_EXERCISE, WRITE_HEART) + WATER
    }
}
