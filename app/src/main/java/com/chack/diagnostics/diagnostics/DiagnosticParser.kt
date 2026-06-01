package com.chack.diagnostics.diagnostics

import com.chack.diagnostics.model.BatteryInfo
import com.chack.diagnostics.model.DeviceIdentity
import com.chack.diagnostics.model.PerformanceInfo
import com.chack.diagnostics.model.ReportData
import com.chack.diagnostics.model.SecurityInfo
import com.chack.diagnostics.model.StatusValue
import com.chack.diagnostics.model.StorageInfo
import com.chack.diagnostics.model.StabilityInfo
import com.chack.diagnostics.model.Verdict
import com.chack.diagnostics.model.WearTier

object DiagnosticParser {
    fun parse(raw: RawDiagnostics): ReportData {
        val device = DeviceIdentity(
            brand = cleanValue(raw.identity["manufacturer"]),
            model = cleanValue(raw.identity["model"]),
            name = cleanValue(raw.identity["name"]),
            androidVersion = cleanValue(raw.identity["androidVersion"]),
            fingerprint = cleanValue(raw.identity["fingerprint"]),
            chipset = cleanValue(raw.identity["chipset"]),
            imei = parseImei(raw.identity["imei"])
        )

        val batteryInfo = parseBattery(raw.battery)
        val securityInfo = parseSecurity(raw.security)
        val stabilityInfo = parseStability(raw.stability)
        val performanceInfo = parsePerformance(raw.performance)
        val storageInfo = parseStorage(raw.storage)
        val overallGrade = calculateOverallGrade(batteryInfo, securityInfo, stabilityInfo)

        return ReportData(
            device = device,
            battery = batteryInfo,
            security = securityInfo,
            stability = stabilityInfo,
            performance = performanceInfo,
            storage = storageInfo,
            overallGrade = overallGrade
        )
    }

    private fun parseBattery(battery: Map<String, String>): BatteryInfo {
        val dump = battery["batteryDump"].orEmpty()
        val stats = battery["batteryStats"].orEmpty()

        val asoc = findInt(Regex("mSavedBatteryAsoc\\s*[:=]\\s*(\\d+)").find(dump + "\n" + stats)?.groupValues?.get(1))

        val cycleCount = firstInt(
            battery["cycleCount"],
            battery["batteryCycle"],
            stats
        )

        val chargeCounterRaw = firstInt(battery["chargeCounter"])
        val chargeCounterMah = chargeCounterRaw?.let { if (it > 100000) it / 1000 else it }

        val voltageMv = findInt(Regex("voltage:\\s*(\\d+)").find(dump)?.groupValues?.get(1))
        val tempRaw = findInt(Regex("temperature:\\s*(\\d+)").find(dump)?.groupValues?.get(1))
        val temperatureC = tempRaw?.let { it / 10f }

        val wearTier = when (asoc) {
            null -> WearTier.UNKNOWN
            in 90..100 -> WearTier.PRISTINE
            in 80..89 -> WearTier.STANDARD_WEAR
            in 70..79 -> WearTier.USED
            in 0..69 -> WearTier.HIGH_RISK
            else -> WearTier.UNKNOWN
        }

        return BatteryInfo(
            asocPercent = asoc,
            wearTier = wearTier,
            cycleCount = cycleCount,
            chargeCounterMah = chargeCounterMah,
            voltageMv = voltageMv,
            temperatureC = temperatureC
        )
    }

    private fun parseSecurity(security: Map<String, String>): SecurityInfo {
        val bootloaderRaw = cleanValue(security["flashLocked"])
        val verifiedRaw = cleanValue(security["verifiedBootState"])
        val warrantyRaw = firstNonBlank(
            security["warrantyBit"],
            security["knoxWarrantyBit"]
        )
        val carrierRaw = firstNonBlank(
            security["carrierId"],
            security["cscSalesCode"]
        )

        val bootloader = parseBootloader(bootloaderRaw)
        val verifiedBoot = parseVerifiedBoot(verifiedRaw)
        val knox = parseKnox(warrantyRaw)
        val carrier = parseCarrierRegion(carrierRaw)
        val rootStatus = parseRootStatus(bootloader, verifiedBoot)

        return SecurityInfo(
            bootloader = bootloader,
            verifiedBoot = verifiedBoot,
            knoxWarranty = knox,
            carrierRegion = carrier,
            rootStatus = rootStatus
        )
    }

    private fun parseStability(stability: Map<String, String>): StabilityInfo {
        val logcat = stability["logcat"].orEmpty().trim()
        val crashDetected = logcat.isNotBlank()
        val crashStatus = if (crashDetected) {
            StatusValue("FAULTS DETECTED", Verdict.FAIL)
        } else {
            StatusValue("CLEAN", Verdict.PASS)
        }

        val uptime = cleanValue(stability["uptime"])
        val anrStatus = StatusValue("N/A", Verdict.UNKNOWN)

        return StabilityInfo(
            crashLog = crashStatus,
            uptime = uptime,
            anrStatus = anrStatus
        )
    }

    private fun parsePerformance(performance: Map<String, String>): PerformanceInfo {
        val gfx = performance["gfxinfo"].orEmpty()
        val jankPercent = Regex("Janky frames:.*\\((\\d+(?:\\.\\d+)?)%\\)")
            .find(gfx)?.groupValues?.get(1)?.toFloatOrNull()

        val displayStatus = if (jankPercent == null) {
            StatusValue("N/A", Verdict.UNKNOWN)
        } else if (jankPercent > 15f) {
            StatusValue("HIGH LATENCY", Verdict.FAIL)
        } else {
            StatusValue("STABLE", Verdict.PASS)
        }

        val meminfo = performance["meminfo"].orEmpty()
        val ramAvailable = parseRam(meminfo)
        val thermal = parseThermal(performance["thermal"].orEmpty())

        return PerformanceInfo(
            displayJankPercent = jankPercent,
            displayStatus = displayStatus,
            ramAvailable = ramAvailable,
            thermalState = thermal
        )
    }

    private fun parseStorage(storage: Map<String, String>): StorageInfo {
        val dataUsage = parseDf(storage["dfData"].orEmpty())
        val sdcardUsage = parseDf(storage["dfSdcard"].orEmpty())
        val buildDate = cleanValue(storage["buildDate"])

        return StorageInfo(
            dataUsage = dataUsage,
            sdcardUsage = sdcardUsage,
            buildDate = buildDate
        )
    }

    private fun parseBootloader(raw: String?): StatusValue {
        return when (raw?.lowercase()) {
            "1", "locked" -> StatusValue("LOCKED", Verdict.PASS)
            "0", "unlocked" -> StatusValue("UNLOCKED", Verdict.FAIL)
            else -> StatusValue("N/A", Verdict.UNKNOWN)
        }
    }

    private fun parseVerifiedBoot(raw: String?): StatusValue {
        return when (raw?.lowercase()) {
            "green", "yellow" -> StatusValue("STOCK", Verdict.PASS)
            "orange", "red" -> StatusValue("MODIFIED", Verdict.FAIL)
            else -> StatusValue("N/A", Verdict.UNKNOWN)
        }
    }

    private fun parseKnox(raw: String?): StatusValue {
        return when (raw?.trim()) {
            "0" -> StatusValue("INTACT", Verdict.PASS)
            "1" -> StatusValue("TRIPPED", Verdict.FAIL)
            else -> StatusValue("N/A", Verdict.UNKNOWN)
        }
    }

    private fun parseCarrierRegion(raw: String?): String? {
        val code = raw?.trim()?.uppercase() ?: return null
        val us = setOf("VZW", "ATT", "TMB", "TMO", "USC", "SPR", "XAS", "XAA")
        val eu = setOf("BTU", "DBT", "XEU", "ITV", "FTM", "O2U", "VDF", "XEF", "PHN")
        val me = setOf("KSA", "XSG", "MID", "TPH", "XTE")
        val global = setOf("INS", "INU", "XME", "XID", "XSA")

        return when {
            code in us -> "US"
            code in eu -> "Europe"
            code in me -> "Middle East"
            code in global -> "Global"
            else -> "Unknown"
        }
    }

    private fun parseRootStatus(bootloader: StatusValue, verifiedBoot: StatusValue): StatusValue {
        return when {
            bootloader.verdict == Verdict.FAIL || verifiedBoot.verdict == Verdict.FAIL ->
                StatusValue("POSSIBLE ROOT", Verdict.FAIL)
            bootloader.verdict == Verdict.PASS && verifiedBoot.verdict == Verdict.PASS ->
                StatusValue("NOT DETECTED", Verdict.PASS)
            else -> StatusValue("N/A", Verdict.UNKNOWN)
        }
    }

    private fun parseImei(raw: String?): String? {
        val match = Regex("(\\d{14,16})").find(raw.orEmpty())
        return match?.groupValues?.get(1)
    }

    private fun parseRam(meminfo: String): String? {
        val available = Regex("Available RAM:\\s*([^\\n]+)", RegexOption.IGNORE_CASE)
            .find(meminfo)?.groupValues?.get(1)
        val free = Regex("Free RAM:\\s*([^\\n]+)", RegexOption.IGNORE_CASE)
            .find(meminfo)?.groupValues?.get(1)
        return cleanValue(available ?: free)
    }

    private fun parseThermal(thermal: String): String? {
        val status = Regex("Thermal Status:\\s*([^\\n]+)", RegexOption.IGNORE_CASE)
            .find(thermal)?.groupValues?.get(1)
        val fallback = Regex("Status:\\s*([^\\n]+)", RegexOption.IGNORE_CASE)
            .find(thermal)?.groupValues?.get(1)
        return cleanValue(status ?: fallback)
    }

    private fun parseDf(dfOutput: String): String? {
        val line = dfOutput.lines()
            .map { it.trim() }
            .lastOrNull { it.isNotBlank() && !it.startsWith("Filesystem") }
            ?: return null

        val parts = line.split(Regex("\\s+"))
        if (parts.size < 5) return line

        val totalKb = parts.getOrNull(1)?.toLongOrNull() ?: return line
        val usedKb = parts.getOrNull(2)?.toLongOrNull() ?: return line
        val usePct = parts.getOrNull(4) ?: ""

        return "${formatSize(usedKb * 1024L)} / ${formatSize(totalKb * 1024L)} $usePct"
    }

    private fun formatSize(bytes: Long): String {
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        return String.format("%.1f GB", gb)
    }

    private fun calculateOverallGrade(
        battery: BatteryInfo,
        security: SecurityInfo,
        stability: StabilityInfo
    ): String {
        var score = 100

        score -= when (battery.wearTier) {
            WearTier.PRISTINE -> 0
            WearTier.STANDARD_WEAR -> 10
            WearTier.USED -> 20
            WearTier.HIGH_RISK -> 30
            WearTier.UNKNOWN -> 15
        }

        if (security.bootloader.verdict == Verdict.FAIL) score -= 20
        if (security.verifiedBoot.verdict == Verdict.FAIL) score -= 20
        if (security.knoxWarranty.verdict == Verdict.FAIL) score -= 15
        if (stability.crashLog.verdict == Verdict.FAIL) score -= 15

        return when {
            score >= 85 -> "A"
            score >= 70 -> "B"
            score >= 55 -> "C"
            else -> "D"
        }
    }

    private fun cleanValue(value: String?): String? {
        val trimmed = value?.trim()?.trim('\u0000')
        return trimmed?.ifBlank { null }
    }

    private fun firstNonBlank(vararg values: String?): String? {
        return values.firstOrNull { !it.isNullOrBlank() }?.trim()
    }

    private fun findInt(raw: String?): Int? {
        return raw?.toIntOrNull()
    }

    private fun firstInt(vararg values: String?): Int? {
        values.forEach { value ->
            if (!value.isNullOrBlank()) {
                val match = Regex("(\\d+)").find(value)
                val parsed = match?.groupValues?.get(1)?.toIntOrNull()
                if (parsed != null) return parsed
            }
        }
        return null
    }
}
