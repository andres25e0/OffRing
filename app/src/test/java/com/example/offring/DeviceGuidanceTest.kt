package com.example.offring

import com.example.offring.domain.ProtectionState
import com.example.offring.fakes.sampleDevice
import com.example.offring.platform.AndroidDeviceInfoSource
import com.example.offring.platform.DeviceFamily
import com.example.offring.platform.StandbyBucket
import com.example.offring.ui.DeviceCard
import com.example.offring.ui.DeviceGuidance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** D-44: cuándo Inicio recomienda los ajustes de Samsung y Xiaomi y cuándo advierte una restricción. */
class DeviceGuidanceTest {
    private fun device(family: DeviceFamily, restricted: Boolean? = false, bucket: StandbyBucket? = StandbyBucket.ACTIVE) =
        sampleDevice(family).copy(backgroundRestricted = restricted, standbyBucket = bucket)

    @Test
    fun samsungAndXiaomiGetTheRecommendationOnlyWhileTheFilterIsOnOrPaused() {
        for (family in listOf(DeviceFamily.SAMSUNG, DeviceFamily.XIAOMI)) {
            assertEquals(DeviceCard.RECOMMENDED, DeviceGuidance.homeCard(ProtectionState.ACTIVE, device(family), dismissed = false))
            assertEquals(DeviceCard.RECOMMENDED, DeviceGuidance.homeCard(ProtectionState.PAUSED, device(family), dismissed = false))
            ProtectionState.entries
                .filter { it != ProtectionState.ACTIVE && it != ProtectionState.PAUSED }
                .forEach { state ->
                    assertEquals(state.name, DeviceCard.NONE, DeviceGuidance.homeCard(state, device(family, restricted = true), dismissed = false))
                }
        }
    }

    @Test
    fun dismissingHidesTheRecommendationButNeverTheRestrictionWarning() {
        assertEquals(DeviceCard.NONE, DeviceGuidance.homeCard(ProtectionState.ACTIVE, device(DeviceFamily.SAMSUNG), dismissed = true))
        assertEquals(
            DeviceCard.RESTRICTED,
            DeviceGuidance.homeCard(ProtectionState.ACTIVE, device(DeviceFamily.SAMSUNG, restricted = true), dismissed = true),
        )
        assertEquals(
            DeviceCard.RESTRICTED,
            DeviceGuidance.homeCard(ProtectionState.PAUSED, device(DeviceFamily.XIAOMI, bucket = StandbyBucket.RESTRICTED), dismissed = true),
        )
    }

    /** En el emulador AOSP, Telecom despertó a OffRing aunque estuviera «Restringida» (PRUEBAS.md §4.4). */
    @Test
    fun otherBrandsNeverGetAHomeCard() {
        val restrictedOther = device(DeviceFamily.OTHER, restricted = true, bucket = StandbyBucket.RESTRICTED)
        assertEquals(DeviceCard.NONE, DeviceGuidance.homeCard(ProtectionState.ACTIVE, restrictedOther, dismissed = false))
        assertEquals(DeviceCard.NONE, DeviceGuidance.homeCard(ProtectionState.ACTIVE, null, dismissed = false))
    }

    @Test
    fun restrictionNeedsAPositiveSignal() {
        assertFalse("sin datos no se acusa una restricción", DeviceGuidance.restricted(device(DeviceFamily.SAMSUNG, restricted = null, bucket = null)))
        assertFalse(DeviceGuidance.restricted(device(DeviceFamily.SAMSUNG, bucket = StandbyBucket.RARE)))
        assertTrue(DeviceGuidance.restricted(device(DeviceFamily.SAMSUNG, restricted = true)))
        assertTrue(DeviceGuidance.restricted(device(DeviceFamily.SAMSUNG, bucket = StandbyBucket.RESTRICTED)))
    }

    @Test
    fun familyComesFromManufacturerOrBrand() {
        assertEquals(DeviceFamily.SAMSUNG, AndroidDeviceInfoSource.familyOf("samsung", "samsung"))
        assertEquals(DeviceFamily.XIAOMI, AndroidDeviceInfoSource.familyOf("Xiaomi", "Redmi"))
        assertEquals(DeviceFamily.XIAOMI, AndroidDeviceInfoSource.familyOf("Xiaomi", "POCO"))
        assertEquals(DeviceFamily.XIAOMI, AndroidDeviceInfoSource.familyOf("Xiaomi", "Xiaomi"))
        assertEquals(DeviceFamily.OTHER, AndroidDeviceInfoSource.familyOf("Google", "google"))
        assertEquals(DeviceFamily.OTHER, AndroidDeviceInfoSource.familyOf("", ""))
    }
}
