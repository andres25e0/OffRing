package com.example.offring

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import com.example.offring.data.DataStoreSettingsRepository
import com.example.offring.domain.Appearance
import com.example.offring.domain.AreaCodeEffect
import com.example.offring.domain.AreaCodeRule
import com.example.offring.domain.CallAction
import com.example.offring.domain.CallDecisionEngine
import com.example.offring.domain.CallDirection
import com.example.offring.domain.CountryPlan
import com.example.offring.domain.FilterSettings
import com.example.offring.domain.IncomingCall
import com.example.offring.domain.NumberException
import com.example.offring.domain.PauseRules
import com.example.offring.domain.Presentation
import com.example.offring.domain.ScheduleRule
import com.example.offring.domain.SettingsMutations
import com.example.offring.fakes.FakeClock
import java.io.File
import java.nio.file.Files
import java.time.DayOfWeek
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Persistencia real con DataStore sobre un archivo temporal. Cerrar el ámbito y abrir otro sobre el
 * mismo archivo equivale a que Android termine el proceso o a reiniciar el teléfono.
 *
 * En Windows, la JVM no puede renombrar sobre un archivo existente, así que aquí cada instancia
 * escribe una sola vez. La corrupción y las escrituras consecutivas se prueban en el dispositivo
 * (androidTest/SettingsStoreDeviceTest).
 */
class SettingsPersistenceTest {
    private val directory: File = Files.createTempDirectory("offring-prefs").toFile()
    private val file = File(directory, "offring_prefs.preferences_pb")
    private val scopes = mutableListOf<CoroutineScope>()

    private fun open(): DataStoreSettingsRepository {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }
        val store = PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            scope = scope,
            produceFile = { file },
        )
        return DataStoreSettingsRepository(store)
    }

    private fun closeAll() = runBlocking {
        scopes.forEach { it.coroutineContext[Job]?.cancelAndJoin() }
        scopes.clear()
    }

    @After
    fun tearDown() {
        closeAll()
        directory.deleteRecursively()
    }

    @Test
    fun freshInstallIsUnconfiguredAndEverythingOptionalIsOff() = runBlocking {
        val settings = open().snapshot()
        assertEquals(FilterSettings(), settings)
        assertFalse(settings.historyEnabled)
        assertFalse(settings.noticesEnabled)
    }

    @Test
    fun activationPauseAndPreferencesSurviveAProcessRestart() = runBlocking {
        val clock = FakeClock()
        val end = PauseRules.pauseEnd(clock.now, 30)
        open().update {
            val active = SettingsMutations.activate(it)
            val paused = SettingsMutations.pause(active, end)
            val withPrefs = SettingsMutations.appearance(SettingsMutations.history(paused, true), Appearance.DARK)
            val withRules = SettingsMutations.addAreaCode(
                SettingsMutations.addSchedule(
                    SettingsMutations.addException(
                        SettingsMutations.country(withPrefs, CountryPlan.MX),
                        NumberException("e", "+525512345678", null),
                    ),
                    ScheduleRule("s", setOf(DayOfWeek.FRIDAY), 22 * 60, 6 * 60),
                ),
                AreaCodeRule("a", "33", AreaCodeEffect.REJECT),
            )
            SettingsMutations.deviceTipsDismissed(SettingsMutations.secondAttempt(withRules, true))
        }
        closeAll()

        val restored = open().snapshot()
        assertTrue(restored.confirmed)
        assertTrue(restored.enabled)
        assertEquals(end, restored.pauseUntilMillis)
        assertTrue(restored.historyEnabled)
        assertEquals(Appearance.DARK, restored.appearance)
        assertEquals(1, restored.optional.exceptions.size)
        assertEquals(1, restored.optional.schedules.size)
        assertEquals(1, restored.optional.areaCodes.size)
        assertTrue(restored.optional.secondAttemptEnabled)
        assertTrue(restored.deviceTipsDismissed)

        // Después del «reinicio», la pausa sigue vigente y vence sola en el instante guardado.
        val engine = CallDecisionEngine(clock)
        val call = IncomingCall(CallDirection.INCOMING, "tel", "+528112345678", Presentation.ALLOWED)
        assertEquals(CallAction.ALLOW, engine.decide(call, restored).action)
        clock.now = end
        assertEquals(CallAction.REJECT, engine.decide(call, restored).action)
    }

}
