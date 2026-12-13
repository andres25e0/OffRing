package com.example.offring.platform

import android.app.ActivityManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.telecom.TelecomManager

enum class DeviceFamily { SAMSUNG, XIAOMI, OTHER }

enum class StandbyBucket { ACTIVE, WORKING_SET, FREQUENT, RARE, RESTRICTED, OTHER }

/**
 * Datos locales que el diagnóstico puede comprobar sin permisos. No incluye IMEI, número de
 * serie, número propio ni identificadores publicitarios. La familia solo elige el texto de ayuda.
 */
data class DeviceReport(
    val manufacturer: String,
    val model: String,
    val androidRelease: String,
    val sdkInt: Int,
    val defaultDialer: String?,
    val powerSaveMode: Boolean?,
    val backgroundRestricted: Boolean?,
    val ignoringBatteryOptimizations: Boolean?,
    val standbyBucket: StandbyBucket?,
    val family: DeviceFamily,
)

fun interface DeviceInfoSource {
    fun read(): DeviceReport
}

class AndroidDeviceInfoSource(context: Context) : DeviceInfoSource {
    private val appContext = context.applicationContext

    override fun read(): DeviceReport {
        val power = appContext.getSystemService(PowerManager::class.java)
        val activity = appContext.getSystemService(ActivityManager::class.java)
        val usage = appContext.getSystemService(UsageStatsManager::class.java)
        val telecom = appContext.getSystemService(TelecomManager::class.java)
        val maker = Build.MANUFACTURER.orEmpty()
        val brand = Build.BRAND.orEmpty()
        return DeviceReport(
            manufacturer = maker,
            model = Build.MODEL.orEmpty(),
            androidRelease = Build.VERSION.RELEASE.orEmpty(),
            sdkInt = Build.VERSION.SDK_INT,
            defaultDialer = runCatching { telecom?.defaultDialerPackage }.getOrNull(),
            powerSaveMode = runCatching { power?.isPowerSaveMode }.getOrNull(),
            backgroundRestricted = runCatching { activity?.isBackgroundRestricted }.getOrNull(),
            ignoringBatteryOptimizations = runCatching { power?.isIgnoringBatteryOptimizations(appContext.packageName) }.getOrNull(),
            standbyBucket = runCatching { usage?.appStandbyBucket?.let(::bucket) }.getOrNull(),
            family = familyOf(maker, brand),
        )
    }

    private fun bucket(value: Int) = when (value) {
        UsageStatsManager.STANDBY_BUCKET_ACTIVE -> StandbyBucket.ACTIVE
        UsageStatsManager.STANDBY_BUCKET_WORKING_SET -> StandbyBucket.WORKING_SET
        UsageStatsManager.STANDBY_BUCKET_FREQUENT -> StandbyBucket.FREQUENT
        UsageStatsManager.STANDBY_BUCKET_RARE -> StandbyBucket.RARE
        UsageStatsManager.STANDBY_BUCKET_RESTRICTED -> StandbyBucket.RESTRICTED
        else -> StandbyBucket.OTHER
    }

    companion object {
        fun familyOf(manufacturer: String, brand: String): DeviceFamily {
            val text = "$manufacturer $brand".lowercase()
            return when {
                "samsung" in text -> DeviceFamily.SAMSUNG
                "xiaomi" in text || "redmi" in text || "poco" in text -> DeviceFamily.XIAOMI
                else -> DeviceFamily.OTHER
            }
        }
    }
}
