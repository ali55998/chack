package com.chack.diagnostics.model

enum class Verdict {
    PASS,
    WARN,
    FAIL,
    UNKNOWN
}

data class StatusValue(
    val label: String,
    val verdict: Verdict
)

enum class WearTier(val label: String, val verdict: Verdict) {
    PRISTINE("Pristine", Verdict.PASS),
    STANDARD_WEAR("Standard Wear", Verdict.WARN),
    USED("Used", Verdict.WARN),
    HIGH_RISK("High Risk", Verdict.FAIL),
    UNKNOWN("Unknown", Verdict.UNKNOWN)
}

data class DeviceIdentity(
    val brand: String?,
    val model: String?,
    val name: String?,
    val androidVersion: String?,
    val fingerprint: String?,
    val chipset: String?,
    val imei: String?
)

data class BatteryInfo(
    val asocPercent: Int?,
    val wearTier: WearTier,
    val cycleCount: Int?,
    val chargeCounterMah: Int?,
    val voltageMv: Int?,
    val temperatureC: Float?
)

data class SecurityInfo(
    val bootloader: StatusValue,
    val verifiedBoot: StatusValue,
    val knoxWarranty: StatusValue,
    val carrierRegion: String?,
    val rootStatus: StatusValue
)

data class StabilityInfo(
    val crashLog: StatusValue,
    val uptime: String?,
    val anrStatus: StatusValue
)

data class PerformanceInfo(
    val displayJankPercent: Float?,
    val displayStatus: StatusValue,
    val ramAvailable: String?,
    val thermalState: String?
)

data class StorageInfo(
    val dataUsage: String?,
    val sdcardUsage: String?,
    val buildDate: String?
)

data class ReportData(
    val device: DeviceIdentity,
    val battery: BatteryInfo,
    val security: SecurityInfo,
    val stability: StabilityInfo,
    val performance: PerformanceInfo,
    val storage: StorageInfo,
    val overallGrade: String
)
