package com.chack.diagnostics

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chack.diagnostics.adb.AdbConnectionManager
import com.chack.diagnostics.adb.ConnectionResult
import com.chack.diagnostics.diagnostics.DiagnosticEngine
import com.chack.diagnostics.model.ReportData
import com.chack.diagnostics.report.ReportGenerator
import kotlinx.coroutines.launch

enum class ConnectionState {
    IDLE,
    CONNECTING,
    CONNECTED,
    FAILED
}

data class DiagnosticsUiState(
    val ipAddress: String = "",
    val pairingCode: String = "",
    val pairingPort: String = "",
    val connectionState: ConnectionState = ConnectionState.IDLE,
    val progress: Float = 0f,
    val isRunning: Boolean = false,
    val report: ReportData? = null,
    val errorMessage: String? = null,
    val isGeneratingPdf: Boolean = false,
    val toastMessage: String? = null
)

class DiagnosticsViewModel : ViewModel() {
    var uiState by mutableStateOf(DiagnosticsUiState())
        private set

    private val adbManager = AdbConnectionManager()
    private val engine = DiagnosticEngine(adbManager)

    fun updateIpAddress(value: String) {
        uiState = uiState.copy(ipAddress = value)
    }

    fun updatePairingCode(value: String) {
        uiState = uiState.copy(pairingCode = value)
    }

    fun updatePairingPort(value: String) {
        uiState = uiState.copy(pairingPort = value)
    }

    fun startDiagnostics() {
        if (uiState.isRunning) return

        val port = uiState.pairingPort.toIntOrNull()
        if (uiState.ipAddress.isBlank() || port == null || port <= 0) {
            showMessage("Enter a valid IP address and pairing port.")
            return
        }

        viewModelScope.launch {
            uiState = uiState.copy(
                isRunning = true,
                progress = 0f,
                connectionState = ConnectionState.CONNECTING,
                errorMessage = null,
                report = null
            )
            try {
                when (val result = adbManager.connect(
                    host = uiState.ipAddress.trim(),
                    port = port,
                    pairingCode = uiState.pairingCode.trim(),
                    pairingPort = port
                )) {
                    is ConnectionResult.Success -> {
                        uiState = uiState.copy(connectionState = ConnectionState.CONNECTED)
                        val report = engine.runDiagnostics { progress ->
                            uiState = uiState.copy(progress = progress)
                        }
                        adbManager.close()
                        uiState = uiState.copy(
                            isRunning = false,
                            progress = 1f,
                            report = report
                        )
                    }
                    is ConnectionResult.Failure -> {
                        adbManager.close()
                        uiState = uiState.copy(
                            isRunning = false,
                            connectionState = ConnectionState.FAILED,
                            errorMessage = result.message
                        )
                    }
                }
            } catch (t: Throwable) {
                adbManager.close()
                uiState = uiState.copy(
                    isRunning = false,
                    connectionState = ConnectionState.FAILED,
                    errorMessage = t.message ?: "Diagnostics failed"
                )
            }
        }
    }

    fun generatePdf(context: Context) {
        val report = uiState.report ?: return
        if (uiState.isGeneratingPdf) return

        viewModelScope.launch {
            uiState = uiState.copy(isGeneratingPdf = true)
            val result = ReportGenerator.generate(context, report)
            uiState = uiState.copy(isGeneratingPdf = false)

            result.fold(
                onSuccess = { uri ->
                    ReportGenerator.share(context, uri)
                },
                onFailure = {
                    showMessage("PDF generation failed.")
                }
            )
        }
    }

    fun reset() {
        uiState = DiagnosticsUiState()
    }

    fun consumeMessage() {
        uiState = uiState.copy(toastMessage = null)
    }

    private fun showMessage(message: String) {
        uiState = uiState.copy(toastMessage = message)
    }
}
