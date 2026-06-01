package com.chack.diagnostics.report

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import com.chack.diagnostics.model.ReportData
import com.chack.diagnostics.model.StatusValue
import com.chack.diagnostics.model.Verdict
import com.itextpdf.kernel.pdf.PdfDocument
import com.itextpdf.kernel.pdf.PdfWriter
import com.itextpdf.layout.Document
import com.itextpdf.layout.element.Cell
import com.itextpdf.layout.element.Paragraph
import com.itextpdf.layout.element.Table
import com.itextpdf.layout.properties.UnitValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportGenerator {
    suspend fun generate(context: Context, report: ReportData): Result<Uri> = withContext(Dispatchers.IO) {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val displayName = "chack_report_${timestamp}.pdf"

        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, displayName)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/Chack")
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: return@withContext Result.failure(IllegalStateException("Unable to create PDF"))

        return@withContext try {
            resolver.openOutputStream(uri)?.use { output ->
                val writer = PdfWriter(output)
                val pdf = PdfDocument(writer)
                val doc = Document(pdf)

                doc.add(Paragraph("Chack Diagnostic Report").setBold().setFontSize(18f))
                doc.add(Paragraph("Generated: ${readableTimestamp()}").setFontSize(10f))

                addSection(doc, "Device DNA", listOf(
                    "Brand" to valueOrNA(report.device.brand),
                    "Model" to valueOrNA(report.device.model),
                    "Android" to valueOrNA(report.device.androidVersion),
                    "Chipset" to valueOrNA(report.device.chipset),
                    "IMEI" to valueOrNA(report.device.imei)
                ))

                addSection(doc, "Battery Health", listOf(
                    "ASoC" to percentOrNA(report.battery.asocPercent),
                    "Wear Tier" to report.battery.wearTier.label,
                    "Cycle Count" to numberOrNA(report.battery.cycleCount),
                    "Charge Counter" to numberOrNA(report.battery.chargeCounterMah, "mAh"),
                    "Temperature" to tempOrNA(report.battery.temperatureC),
                    "Voltage" to numberOrNA(report.battery.voltageMv, "mV")
                ))

                addSection(doc, "Security", listOf(
                    "Bootloader" to statusLabel(report.security.bootloader),
                    "OS Integrity" to statusLabel(report.security.verifiedBoot),
                    "Knox Warranty" to statusLabel(report.security.knoxWarranty),
                    "Carrier" to valueOrNA(report.security.carrierRegion),
                    "Root" to statusLabel(report.security.rootStatus)
                ))

                addSection(doc, "Stability", listOf(
                    "Crash Log" to statusLabel(report.stability.crashLog),
                    "Uptime" to valueOrNA(report.stability.uptime),
                    "ANR" to statusLabel(report.stability.anrStatus)
                ))

                addSection(doc, "Performance", listOf(
                    "Display Jank" to percentOrNA(report.performance.displayJankPercent),
                    "Display" to statusLabel(report.performance.displayStatus),
                    "RAM Available" to valueOrNA(report.performance.ramAvailable),
                    "Thermal" to valueOrNA(report.performance.thermalState)
                ))

                addSection(doc, "Storage", listOf(
                    "Data" to valueOrNA(report.storage.dataUsage),
                    "SD Card" to valueOrNA(report.storage.sdcardUsage),
                    "Build Date" to valueOrNA(report.storage.buildDate)
                ))

                doc.add(Paragraph("Overall Grade: ${report.overallGrade}").setBold())
                doc.close()
            }

            Result.success(uri)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun share(context: Context, uri: Uri) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Report"))
    }

    private fun addSection(doc: Document, title: String, rows: List<Pair<String, String>>) {
        doc.add(Paragraph(title).setBold().setMarginTop(10f))
        val table = Table(UnitValue.createPercentArray(floatArrayOf(3f, 7f))).useAllAvailableWidth()
        rows.forEach { (label, value) ->
            table.addCell(Cell().add(Paragraph(label)).setBold())
            table.addCell(Cell().add(Paragraph(value)))
        }
        doc.add(table)
    }

    private fun statusLabel(status: StatusValue): String {
        val verdict = when (status.verdict) {
            Verdict.PASS -> "PASS"
            Verdict.WARN -> "WARN"
            Verdict.FAIL -> "FAIL"
            Verdict.UNKNOWN -> "N/A"
        }
        return "${status.label} (${verdict})"
    }

    private fun valueOrNA(value: String?): String = value?.ifBlank { null } ?: "N/A"

    private fun percentOrNA(value: Int?): String = value?.let { "${it}%" } ?: "N/A"

    private fun percentOrNA(value: Float?): String = value?.let { "${"%.1f".format(it)}%" } ?: "N/A"

    private fun numberOrNA(value: Int?, unit: String? = null): String {
        return value?.let { if (unit == null) it.toString() else "$it $unit" } ?: "N/A"
    }

    private fun tempOrNA(value: Float?): String = value?.let { "${"%.1f".format(it)} C" } ?: "N/A"

    private fun readableTimestamp(): String {
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
    }
}
