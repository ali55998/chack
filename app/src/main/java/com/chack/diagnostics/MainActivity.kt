package com.chack.diagnostics

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.shadow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chack.diagnostics.model.ReportData
import com.chack.diagnostics.model.StatusValue
import com.chack.diagnostics.model.Verdict
import com.chack.diagnostics.model.WearTier
import com.chack.diagnostics.ui.theme.Accent
import com.chack.diagnostics.ui.theme.BackgroundDark
import com.chack.diagnostics.ui.theme.CardDark
import com.chack.diagnostics.ui.theme.ChackTheme
import com.chack.diagnostics.ui.theme.Danger
import com.chack.diagnostics.ui.theme.Success
import com.chack.diagnostics.ui.theme.TextPrimary
import com.chack.diagnostics.ui.theme.TextSecondary
import com.chack.diagnostics.ui.theme.Warning

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ChackTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = BackgroundDark) {
                    DiagnosticsApp()
                }
            }
        }
    }
}

@Composable
fun DiagnosticsApp(viewModel: DiagnosticsViewModel = viewModel()) {
    val state = viewModel.uiState
    val context = LocalContext.current

    LaunchedEffect(state.toastMessage) {
        val message = state.toastMessage
        if (!message.isNullOrBlank()) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            viewModel.consumeMessage()
        }
    }

    if (state.report == null) {
        HomeScreen(
            state = state,
            onIpChange = viewModel::updateIpAddress,
            onPairingCodeChange = viewModel::updatePairingCode,
            onPairingPortChange = viewModel::updatePairingPort,
            onStart = viewModel::startDiagnostics
        )
    } else {
        ReportScreen(
            report = state.report,
            isGeneratingPdf = state.isGeneratingPdf,
            onGeneratePdf = { viewModel.generatePdf(context) },
            onRunAgain = viewModel::reset
        )
    }
}

@Composable
private fun HomeScreen(
    state: DiagnosticsUiState,
    onIpChange: (String) -> Unit,
    onPairingCodeChange: (String) -> Unit,
    onPairingPortChange: (String) -> Unit,
    onStart: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Chack Diagnostics",
            color = TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold
        )

        OutlinedTextField(
            value = state.ipAddress,
            onValueChange = onIpChange,
            label = { Text("Target IP") },
            modifier = Modifier.fillMaxWidth(),
            colors = fieldColors()
        )

        OutlinedTextField(
            value = state.pairingCode,
            onValueChange = onPairingCodeChange,
            label = { Text("Pairing Code") },
            modifier = Modifier.fillMaxWidth(),
            colors = fieldColors()
        )

        OutlinedTextField(
            value = state.pairingPort,
            onValueChange = onPairingPortChange,
            label = { Text("Pairing Port") },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = fieldColors()
        )

        StatusIndicator(state.connectionState)

        Button(
            onClick = onStart,
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isRunning,
            colors = ButtonDefaults.buttonColors(containerColor = Accent)
        ) {
            Text("Start Diagnostic")
        }

        if (state.isRunning) {
            LinearProgressIndicator(
                progress = state.progress.coerceIn(0f, 1f),
                color = Accent,
                trackColor = CardDark,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (state.connectionState == ConnectionState.FAILED) {
            Text(
                text = state.errorMessage ?: "Connection failed.",
                color = Danger
            )
            Button(
                onClick = onStart,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Warning)
            ) {
                Text("Retry")
            }
        }
    }
}

@Composable
private fun StatusIndicator(state: ConnectionState) {
    val (label, color) = when (state) {
        ConnectionState.IDLE -> "Idle" to TextSecondary
        ConnectionState.CONNECTING -> "Connecting" to Warning
        ConnectionState.CONNECTED -> "Connected" to Success
        ConnectionState.FAILED -> "Failed" to Danger
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, CircleShape)
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text(text = "Status: $label", color = TextSecondary)
    }
}

@Composable
private fun ReportScreen(
    report: ReportData,
    isGeneratingPdf: Boolean,
    onGeneratePdf: () -> Unit,
    onRunAgain: () -> Unit
) {
    AnimatedVisibility(visible = true, enter = fadeIn()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "Diagnostic Report",
                    color = TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            item {
                SectionCard(title = "Overall Grade", statusColor = Accent) {
                    Text(
                        text = report.overallGrade,
                        fontSize = 48.sp,
                        color = Accent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            item {
                SectionCard(title = "Device DNA", statusColor = Accent) {
                    InfoRow("Brand", report.device.brand)
                    InfoRow("Model", report.device.model)
                    InfoRow("Android", report.device.androidVersion)
                    InfoRow("Chipset", report.device.chipset)
                    InfoRow("IMEI", report.device.imei)
                }
            }

            item {
                SectionCard(title = "Battery Health", statusColor = verdictColor(report.battery.wearTier.verdict)) {
                    InfoRow("ASoC", report.battery.asocPercent?.let { "$it%" })
                    InfoRow("Wear Tier", report.battery.wearTier.label)
                    InfoRow("Cycle Count", report.battery.cycleCount?.toString())
                    InfoRow("Charge Counter", report.battery.chargeCounterMah?.let { "$it mAh" })
                    InfoRow("Temperature", report.battery.temperatureC?.let { "${"%.1f".format(it)} C" })
                    InfoRow("Voltage", report.battery.voltageMv?.let { "$it mV" })
                }
            }

            item {
                SectionCard(title = "Security", statusColor = aggregateVerdictColor(listOf(
                    report.security.bootloader,
                    report.security.verifiedBoot,
                    report.security.knoxWarranty,
                    report.security.rootStatus
                ))) {
                    StatusRow("Bootloader", report.security.bootloader)
                    StatusRow("OS Integrity", report.security.verifiedBoot)
                    StatusRow("Knox Warranty", report.security.knoxWarranty)
                    InfoRow("Carrier", report.security.carrierRegion)
                    StatusRow("Root", report.security.rootStatus)
                }
            }

            item {
                SectionCard(title = "Stability", statusColor = aggregateVerdictColor(listOf(
                    report.stability.crashLog,
                    report.stability.anrStatus
                ))) {
                    StatusRow("Crash Log", report.stability.crashLog)
                    InfoRow("Uptime", report.stability.uptime)
                    StatusRow("ANR", report.stability.anrStatus)
                }
            }

            item {
                SectionCard(
                    title = "Performance",
                    statusColor = verdictColor(report.performance.displayStatus.verdict)
                ) {
                    InfoRow(
                        "Display Jank",
                        report.performance.displayJankPercent?.let { "${"%.1f".format(it)}%" }
                    )
                    StatusRow("Display", report.performance.displayStatus)
                    InfoRow("RAM Available", report.performance.ramAvailable)
                    InfoRow("Thermal", report.performance.thermalState)
                }
            }

            item {
                SectionCard(title = "Storage", statusColor = Accent) {
                    InfoRow("Data", report.storage.dataUsage)
                    InfoRow("SD Card", report.storage.sdcardUsage)
                    InfoRow("Build Date", report.storage.buildDate)
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = onGeneratePdf,
                        enabled = !isGeneratingPdf,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent)
                    ) {
                        Text(if (isGeneratingPdf) "Generating..." else "Save and Share PDF")
                    }
                    Button(
                        onClick = onRunAgain,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = CardDark)
                    ) {
                        Text("Run Again")
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    statusColor: Color,
    content: @Composable Column.() -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(16.dp),
                ambientColor = statusColor.copy(alpha = 0.35f),
                spotColor = statusColor.copy(alpha = 0.35f)
            )
            .border(1.dp, statusColor.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = title, color = TextPrimary, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String?) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = label, color = TextSecondary)
        Text(text = value ?: "N/A", color = TextPrimary)
    }
}

@Composable
private fun StatusRow(label: String, status: StatusValue) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = label, color = TextSecondary)
        Text(text = status.label, color = verdictColor(status.verdict), fontWeight = FontWeight.SemiBold)
    }
}

private fun aggregateVerdictColor(values: List<StatusValue>): Color {
    val verdicts = values.map { it.verdict }
    return when {
        verdicts.any { it == Verdict.FAIL } -> Danger
        verdicts.any { it == Verdict.WARN } -> Warning
        verdicts.any { it == Verdict.UNKNOWN } -> Warning
        else -> Success
    }
}

private fun verdictColor(verdict: Verdict): Color {
    return when (verdict) {
        Verdict.PASS -> Success
        Verdict.WARN -> Warning
        Verdict.FAIL -> Danger
        Verdict.UNKNOWN -> Warning
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun fieldColors() = TextFieldDefaults.outlinedTextFieldColors(
    focusedBorderColor = Accent,
    unfocusedBorderColor = CardDark,
    cursorColor = Accent,
    focusedLabelColor = Accent,
    unfocusedLabelColor = TextSecondary,
    containerColor = CardDark,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary
)
