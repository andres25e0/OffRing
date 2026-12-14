package com.example.offring.ui

import com.example.offring.domain.ProtectionState
import com.example.offring.platform.DeviceFamily
import com.example.offring.platform.DeviceReport
import com.example.offring.platform.StandbyBucket

/** Tarjeta de Inicio sobre los ajustes del fabricante (DECISIONES D-44). */
enum class DeviceCard { NONE, RESTRICTED, RECOMMENDED }

/**
 * Cuándo recomendar los ajustes de batería de Samsung y Xiaomi. La app no los pide con la API
 * (no declara REQUEST_IGNORE_BATTERY_OPTIMIZATIONS): solo explica dónde están y abre la ficha.
 *
 * En el emulador AOSP, Telecom siguió despertando a OffRing con la app «Restringida» y el proceso
 * detenido, así que en otras marcas la restricción solo se muestra en Diagnóstico. One UI y
 * MIUI/HyperOS tienen su propia gestión de energía, que puede impedirlo.
 */
object DeviceGuidance {
    fun hasOwnPowerManager(family: DeviceFamily): Boolean =
        family == DeviceFamily.SAMSUNG || family == DeviceFamily.XIAOMI

    /** «Restringida» en la batería de la app (en One UI equivale a «suspensión profunda»). */
    fun restricted(device: DeviceReport): Boolean =
        device.backgroundRestricted == true || device.standbyBucket == StandbyBucket.RESTRICTED

    fun homeCard(protection: ProtectionState, device: DeviceReport?, dismissed: Boolean): DeviceCard {
        if (device == null || !hasOwnPowerManager(device.family)) return DeviceCard.NONE
        if (protection != ProtectionState.ACTIVE && protection != ProtectionState.PAUSED) return DeviceCard.NONE
        return when {
            restricted(device) -> DeviceCard.RESTRICTED
            !dismissed -> DeviceCard.RECOMMENDED
            else -> DeviceCard.NONE
        }
    }
}
