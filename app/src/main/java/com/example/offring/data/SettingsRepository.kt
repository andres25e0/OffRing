package com.example.offring.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.offring.domain.Appearance
import com.example.offring.domain.CountryPlan
import com.example.offring.domain.FilterSettings
import com.example.offring.domain.OptionalRules
import com.example.offring.domain.OptionalRulesCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Único origen de verdad de las preferencias para la interfaz, el servicio, el aviso y el botón rápido. */
interface SettingsRepository {
    val settings: Flow<FilterSettings>

    /** Lectura puntual. El servicio la limita en el tiempo y permite la llamada si falla. */
    suspend fun snapshot(): FilterSettings

    /** Leer-modificar-escribir atómico. Devuelve el valor guardado. */
    suspend fun update(transform: (FilterSettings) -> FilterSettings): FilterSettings
}

/** Archivo privado de la app; excluido de copias y transferencias (backup_rules.xml y data_extraction_rules.xml). */
val Context.offRingDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "offring_prefs",
    // Si el archivo se corrompe se vuelve al estado de fábrica: filtro sin confirmar (las llamadas pasan).
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class DataStoreSettingsRepository(private val store: DataStore<Preferences>) : SettingsRepository {

    override val settings: Flow<FilterSettings> = store.data.map(::read)

    override suspend fun snapshot(): FilterSettings = settings.first()

    override suspend fun update(transform: (FilterSettings) -> FilterSettings): FilterSettings {
        var result: FilterSettings? = null
        store.edit { prefs ->
            val next = transform(read(prefs))
            write(prefs, next)
            result = next
        }
        return checkNotNull(result)
    }

    private fun read(p: Preferences) = FilterSettings(
        welcomed = p[Keys.welcomed] ?: false,
        confirmed = p[Keys.confirmed] ?: false,
        enabled = p[Keys.enabled] ?: false,
        pauseUntilMillis = p[Keys.pauseUntil] ?: 0L,
        historyEnabled = p[Keys.history] ?: false,
        historyEpoch = p[Keys.historyEpoch] ?: 0L,
        callLogCleanup = p[Keys.callLogCleanup] ?: false,
        callLogCleanupSinceMillis = p[Keys.callLogCleanupSince] ?: 0L,
        appearance = Appearance.entries.firstOrNull { it.name == p[Keys.appearance] } ?: Appearance.SYSTEM,
        noticesEnabled = p[Keys.notices] ?: false,
        deviceTipsDismissed = p[Keys.deviceTipsDismissed] ?: false,
        optional = OptionalRules(
            country = CountryPlan.entries.firstOrNull { it.name == p[Keys.country] } ?: CountryPlan.MX,
            exceptionsEnabled = p[Keys.exceptionsEnabled] ?: false,
            exceptions = p[Keys.exceptions].orEmpty().mapNotNull(OptionalRulesCodec::decodeException).sortedBy { it.number },
            rulesEnabled = p[Keys.rulesEnabled] ?: false,
            schedules = p[Keys.schedules].orEmpty().mapNotNull(OptionalRulesCodec::decodeSchedule).sortedBy { it.startMinute },
            areaCodes = p[Keys.areaCodes].orEmpty().mapNotNull(OptionalRulesCodec::decodeAreaCode).sortedBy { it.areaCode },
            secondAttemptEnabled = p[Keys.secondAttempt] ?: false,
            tileEnabled = p[Keys.tile] ?: false,
        ),
    )

    private fun write(p: MutablePreferences, s: FilterSettings) {
        p[Keys.welcomed] = s.welcomed
        p[Keys.confirmed] = s.confirmed
        p[Keys.enabled] = s.enabled
        p[Keys.pauseUntil] = s.pauseUntilMillis
        p[Keys.history] = s.historyEnabled
        p[Keys.historyEpoch] = s.historyEpoch
        p[Keys.callLogCleanup] = s.callLogCleanup
        p[Keys.callLogCleanupSince] = s.callLogCleanupSinceMillis
        p[Keys.appearance] = s.appearance.name
        p[Keys.notices] = s.noticesEnabled
        // Hasta 1.2.0, descartar el aviso lo ocultaba hasta reactivarlo; desde 1.3.0 es fijo (D-45).
        p.remove(Keys.legacyNoticeDismissed)
        p[Keys.deviceTipsDismissed] = s.deviceTipsDismissed
        p[Keys.country] = s.optional.country.name
        p[Keys.exceptionsEnabled] = s.optional.exceptionsEnabled
        p[Keys.exceptions] = s.optional.exceptions.map(OptionalRulesCodec::encodeException).toSet()
        p[Keys.rulesEnabled] = s.optional.rulesEnabled
        p[Keys.schedules] = s.optional.schedules.map(OptionalRulesCodec::encodeSchedule).toSet()
        p[Keys.areaCodes] = s.optional.areaCodes.map(OptionalRulesCodec::encodeAreaCode).toSet()
        p[Keys.secondAttempt] = s.optional.secondAttemptEnabled
        p[Keys.tile] = s.optional.tileEnabled
    }

    private object Keys {
        // Se conservan los nombres de versiones anteriores para no perder la configuración instalada.
        val welcomed = booleanPreferencesKey("has_completed_onboarding")
        val confirmed = booleanPreferencesKey("confirmed_v2")
        val enabled = booleanPreferencesKey("is_filter_active")
        val pauseUntil = longPreferencesKey("pause_until_millis")
        val history = booleanPreferencesKey("is_history_enabled")
        val historyEpoch = longPreferencesKey("history_epoch")
        val callLogCleanup = booleanPreferencesKey("op_call_log_cleanup")
        val callLogCleanupSince = longPreferencesKey("op_call_log_cleanup_since")
        val appearance = stringPreferencesKey("appearance")
        val notices = booleanPreferencesKey("notifications")
        val legacyNoticeDismissed = booleanPreferencesKey("notification_dismissed")
        val deviceTipsDismissed = booleanPreferencesKey("device_tips_dismissed")
        val country = stringPreferencesKey("op_country")
        val exceptionsEnabled = booleanPreferencesKey("op_exceptions_enabled")
        val exceptions = stringSetPreferencesKey("op_exceptions")
        val rulesEnabled = booleanPreferencesKey("op_rules_enabled")
        val schedules = stringSetPreferencesKey("op_schedules")
        val areaCodes = stringSetPreferencesKey("op_area_codes")
        val secondAttempt = booleanPreferencesKey("op_second_attempt")
        val tile = booleanPreferencesKey("op_tile")
    }
}
