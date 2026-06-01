package com.chack.diagnostics.diagnostics

import com.chack.diagnostics.adb.AdbConnectionManager
import com.chack.diagnostics.model.ReportData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DiagnosticEngine(private val adb: AdbConnectionManager) {
    suspend fun runDiagnostics(onProgress: (Float) -> Unit): ReportData = withContext(Dispatchers.IO) {
        val identity = mutableMapOf<String, String>()
        val battery = mutableMapOf<String, String>()
        val security = mutableMapOf<String, String>()
        val stability = mutableMapOf<String, String>()
        val performance = mutableMapOf<String, String>()
        val storage = mutableMapOf<String, String>()

        val identityCommands = listOf(
            "manufacturer" to "getprop ro.product.manufacturer",
            "model" to "getprop ro.product.model",
            "name" to "getprop ro.product.name",
            "androidVersion" to "getprop ro.build.version.release",
            "fingerprint" to "getprop ro.build.fingerprint",
            "chipset" to "getprop ro.board.platform",
            "imei" to "service call iphonesubinfo 1"
        )

        val batteryCommands = listOf(
            "batteryDump" to "dumpsys battery",
            "batteryStats" to "dumpsys batterystats | grep -i cycle",
            "cycleCount" to "cat /sys/class/power_supply/battery/cycle_count",
            "batteryCycle" to "cat /sys/class/power_supply/battery/battery_cycle",
            "chargeCounter" to "cat /sys/class/power_supply/battery/charge_counter"
        )

        val securityCommands = listOf(
            "flashLocked" to "getprop ro.boot.flash.locked",
            "verifiedBootState" to "getprop ro.boot.verifiedbootstate",
            "warrantyBit" to "getprop ro.boot.warranty_bit",
            "knoxWarrantyBit" to "getprop ro.knox.warrantybit",
            "carrierId" to "getprop ro.boot.carrierid",
            "cscSalesCode" to "getprop ro.csc.sales_code",
            "verityMode" to "getprop ro.boot.veritymode"
        )

        val stabilityCommands = listOf(
            "logcat" to "logcat -d *:E | grep -E \"Fatal|timeout\" | tail -n 10",
            "crash" to "dumpsys activity | grep -i crash",
            "uptime" to "uptime"
        )

        val performanceCommands = listOf(
            "gfxinfo" to "dumpsys gfxinfo",
            "meminfo" to "dumpsys meminfo",
            "cpuinfo" to "cat /proc/cpuinfo",
            "thermal" to "dumpsys thermalservice"
        )

        val storageCommands = listOf(
            "dfData" to "df /data",
            "dfSdcard" to "df /sdcard",
            "buildDate" to "getprop ro.product.build.date"
        )

        val total = identityCommands.size + batteryCommands.size + securityCommands.size +
            stabilityCommands.size + performanceCommands.size + storageCommands.size
        var completed = 0

        suspend fun runCommand(target: MutableMap<String, String>, key: String, command: String) {
            target[key] = adb.execute(command)
            completed += 1
            onProgress(completed.toFloat() / total.toFloat())
        }

        identityCommands.forEach { (key, command) -> runCommand(identity, key, command) }
        batteryCommands.forEach { (key, command) -> runCommand(battery, key, command) }
        securityCommands.forEach { (key, command) -> runCommand(security, key, command) }
        stabilityCommands.forEach { (key, command) -> runCommand(stability, key, command) }
        performanceCommands.forEach { (key, command) -> runCommand(performance, key, command) }
        storageCommands.forEach { (key, command) -> runCommand(storage, key, command) }

        val raw = RawDiagnostics(
            identity = identity,
            battery = battery,
            security = security,
            stability = stability,
            performance = performance,
            storage = storage
        )

        DiagnosticParser.parse(raw)
    }
}

data class RawDiagnostics(
    val identity: Map<String, String>,
    val battery: Map<String, String>,
    val security: Map<String, String>,
    val stability: Map<String, String>,
    val performance: Map<String, String>,
    val storage: Map<String, String>
)
