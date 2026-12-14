package com.example.offring.fakes

import com.example.offring.data.RejectionDao
import com.example.offring.data.RejectionEntity
import com.example.offring.data.RejectionTotalEntity
import com.example.offring.data.RejectionTotalsDao
import com.example.offring.data.SettingsRepository
import com.example.offring.domain.AppClock
import com.example.offring.domain.CallLogEraser
import com.example.offring.domain.Cancellable
import com.example.offring.domain.DeadlineScheduler
import com.example.offring.domain.FaultCode
import com.example.offring.domain.FilterSettings
import com.example.offring.domain.RoleStatus
import com.example.offring.platform.DeviceFamily
import com.example.offring.platform.DeviceInfoSource
import com.example.offring.platform.DeviceReport
import com.example.offring.platform.FaultStore
import com.example.offring.platform.StandbyBucket
import com.example.offring.platform.StatusNotices
import com.example.offring.platform.TileComponent
import com.example.offring.platform.RoleGateway
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** Dobles de prueba compartidos por pruebas locales e instrumentadas. Nunca se empaquetan en la app. */

val MEXICO_CITY: ZoneId = ZoneId.of("America/Mexico_City")

fun millisAt(text: String, zone: ZoneId = MEXICO_CITY): Long =
    LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

class FakeClock(var now: Long = millisAt("2026-12-12T10:00:00"), var zoneId: ZoneId = MEXICO_CITY) : AppClock {
    override fun nowMillis(): Long = now
    override fun zone(): ZoneId = zoneId
    fun advanceMinutes(minutes: Long) {
        now += minutes * 60_000L
    }
}

class FakeSettingsRepository(initial: FilterSettings = FilterSettings()) : SettingsRepository {
    val state = MutableStateFlow(initial)
    var failReads = false
    var failWrites = false
    var readDelayMillis = 0L
    var reads = 0
        private set

    override val settings: Flow<FilterSettings> = state.map {
        if (failReads) throw IOException("lectura simulada fallida")
        it
    }

    override suspend fun snapshot(): FilterSettings {
        reads++
        if (readDelayMillis > 0) delay(readDelayMillis)
        if (failReads) throw IOException("lectura simulada fallida")
        return state.value
    }

    override suspend fun update(transform: (FilterSettings) -> FilterSettings): FilterSettings {
        if (failWrites) throw IOException("escritura simulada fallida")
        val next = transform(state.value)
        state.value = next
        return next
    }
}

/** DAO en memoria. `holdInserts` permite simular una escritura que sigue en curso. */
class FakeRejectionDao : RejectionDao {
    val rows = MutableStateFlow<List<RejectionEntity>>(emptyList())
    private var nextId = 1
    var failInserts = false
    var holdInserts: CompletableDeferred<Unit>? = null

    override suspend fun insert(entity: RejectionEntity): Long {
        holdInserts?.await()
        if (failInserts) throw IOException("escritura simulada fallida")
        val stored = entity.copy(id = nextId++)
        rows.value = rows.value + stored
        return stored.id.toLong()
    }

    override fun observeAll(): Flow<List<RejectionEntity>> =
        rows.map { list -> list.sortedWith(compareByDescending<RejectionEntity> { it.timestampMillis }.thenByDescending { it.id }) }

    override suspend fun deleteOlderThan(cutoffMillis: Long): Int {
        val before = rows.value.size
        rows.value = rows.value.filter { it.timestampMillis >= cutoffMillis }
        return before - rows.value.size
    }

    override suspend fun delete(id: Int): Int {
        val before = rows.value.size
        rows.value = rows.value.filter { it.id != id }
        return before - rows.value.size
    }

    override suspend fun deleteAll(): Int {
        val before = rows.value.size
        rows.value = emptyList()
        return before
    }

    override suspend fun count(): Int = rows.value.size

    override suspend fun find(id: Int): RejectionEntity? = rows.value.firstOrNull { it.id == id }
}

/** Totales sin número (D-46) con la misma semántica que las consultas de Room. */
class FakeTotalsDao : RejectionTotalsDao {
    val rows = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val total: Int get() = rows.value.values.sum()

    override suspend fun increment(slot: Long) {
        rows.value = rows.value + (slot to (rows.value[slot] ?: 0) + 1)
    }

    override suspend fun decrement(slot: Long): Int {
        val calls = rows.value[slot] ?: return 0
        if (calls <= 0) return 0
        rows.value = rows.value + (slot to calls - 1)
        return 1
    }

    override suspend fun deleteIfEmpty(slot: Long): Int {
        val calls = rows.value[slot] ?: return 0
        if (calls > 0) return 0
        rows.value = rows.value - slot
        return 1
    }

    override fun observeAll(): Flow<List<RejectionTotalEntity>> =
        rows.map { map -> map.entries.sortedBy { it.key }.map { RejectionTotalEntity(it.key, it.value) } }

    override suspend fun deleteAll(): Int {
        val before = rows.value.size
        rows.value = emptyMap()
        return before
    }
}

class FakeRoleGateway(var current: RoleStatus = RoleStatus.HELD) : RoleGateway {
    var checks = 0
        private set

    override fun status(): RoleStatus {
        checks++
        return current
    }
}

class FakeNotices(var permitted: Boolean = true) : StatusNotices {
    val updates = mutableListOf<Pair<FilterSettings, RoleStatus>>()
    var cancels = 0
        private set

    override fun permissionGranted(): Boolean = permitted
    override fun update(settings: FilterSettings, role: RoleStatus, nowMillis: Long) {
        updates += settings to role
    }

    override fun cancel() {
        cancels++
    }
}

class FakeFaultStore : FaultStore {
    val reported = mutableListOf<FaultCode>()
    private var lastCode: FaultCode? = null

    @Synchronized
    override fun report(code: FaultCode) {
        reported += code
        lastCode = code
    }

    override fun last(): FaultCode? = lastCode
    override fun clear() {
        lastCode = null
    }
}

class FakeTile : TileComponent {
    var tileEnabled = false
    var refreshes = 0
        private set

    override fun setEnabled(enabled: Boolean) {
        tileEnabled = enabled
    }

    override fun requestRefresh() {
        refreshes++
    }
}

class FakeDeviceInfo(private val report: DeviceReport = sampleDevice()) : DeviceInfoSource {
    override fun read(): DeviceReport = report
}

fun sampleDevice(family: DeviceFamily = DeviceFamily.OTHER) = DeviceReport(
    manufacturer = "Prueba",
    model = "Equipo de prueba",
    androidRelease = "13",
    sdkInt = 33,
    defaultDialer = "com.android.dialer",
    powerSaveMode = false,
    backgroundRestricted = false,
    ignoringBatteryOptimizations = false,
    standbyBucket = StandbyBucket.ACTIVE,
    family = family,
)

/** Planificador manual: la salida de contingencia solo se ejecuta cuando la prueba lo indica. */
class ManualScheduler : DeadlineScheduler {
    private val pending = mutableListOf<Pair<Long, () -> Unit>>()
    var scheduled = 0
        private set
    var cancelled = 0
        private set

    override fun schedule(delayMillis: Long, action: () -> Unit): Cancellable {
        scheduled++
        val entry = delayMillis to action
        pending += entry
        return Cancellable {
            if (pending.remove(entry)) cancelled++
        }
    }

    fun fireAll() {
        val due = pending.toList()
        pending.clear()
        due.forEach { it.second() }
    }

    val pendingCount: Int get() = pending.size
}

/**
 * OP-05: registro de llamadas simulado. [pending] son las filas de rechazos de OffRing que el borrado
 * encontraría; cada llamada a [eraseRejectedSince] queda anotada con su instante de inicio.
 */
class FakeCallLogEraser(@Volatile var granted: Boolean = false) : CallLogEraser {
    val sinceCalls: MutableList<Long> = java.util.Collections.synchronizedList(mutableListOf())

    @Volatile
    var pending: Int = 0

    @Volatile
    var failure: Exception? = null

    override fun permitted(): Boolean = granted

    override fun eraseRejectedSince(sinceMillis: Long): Int {
        failure?.let { throw it }
        if (!granted) throw SecurityException("WRITE_CALL_LOG no concedido")
        sinceCalls += sinceMillis
        return pending.also { pending = 0 }
    }
}
