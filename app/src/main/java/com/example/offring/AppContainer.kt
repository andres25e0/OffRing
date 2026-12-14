package com.example.offring

import android.content.Context
import androidx.room.withTransaction
import com.example.offring.data.DataStoreSettingsRepository
import com.example.offring.data.HistoryDatabase
import com.example.offring.data.HistoryRepository
import com.example.offring.data.RoomHistoryRepository
import com.example.offring.data.SettingsRepository
import com.example.offring.data.offRingDataStore
import com.example.offring.domain.AppClock
import com.example.offring.domain.CallLogCleaner
import com.example.offring.domain.CallDecisionEngine
import com.example.offring.domain.DecisionMetrics
import com.example.offring.domain.ScreeningCoordinator
import com.example.offring.domain.SecondAttemptMemory
import com.example.offring.domain.SystemAppClock
import com.example.offring.platform.AndroidCallLogEraser
import com.example.offring.platform.AndroidDeviceInfoSource
import com.example.offring.platform.AndroidRoleGateway
import com.example.offring.platform.AndroidStatusNotices
import com.example.offring.platform.AndroidTileComponent
import com.example.offring.platform.ExecutorDeadlineScheduler
import com.example.offring.platform.FileFaultStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Dependencias de producción, creadas bajo demanda. Room solo se abre al consultar o escribir el
 * historial, nunca en la ruta de respuesta de una llamada.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val clock: AppClock = SystemAppClock

    /** Ámbito del proceso: sobrevive a la desvinculación del servicio para terminar tareas cortas. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settings: SettingsRepository = DataStoreSettingsRepository(appContext.offRingDataStore)

    private val database by lazy { HistoryDatabase.create(appContext) }

    val history: HistoryRepository = RoomHistoryRepository(
        settings = settings,
        dao = { database.rejections() },
        clock = clock,
        totals = { database.totals() },
        transaction = { block -> database.withTransaction { block() } },
    )

    val role = AndroidRoleGateway(appContext)

    val faults = FileFaultStore(appContext.noBackupFilesDir)

    val notices = AndroidStatusNotices(appContext, clock)

    val tile = AndroidTileComponent(appContext)

    val deviceInfo = AndroidDeviceInfoSource(appContext)

    val attempts = SecondAttemptMemory()

    val metrics = DecisionMetrics(keepSeries = BuildConfig.DEBUG)

    /** OP-05: solo escribe en el registro de Android (borra) y solo si el usuario la activó. */
    val callLog = CallLogCleaner(AndroidCallLogEraser(appContext), { settings.snapshot() })

    val coordinator = ScreeningCoordinator(
        engine = CallDecisionEngine(clock),
        readSettings = { settings.snapshot() },
        attempts = attempts,
        recorder = history,
        faults = faults,
        clock = clock,
        scheduler = ExecutorDeadlineScheduler(),
        cleanup = callLog,
    )
}
