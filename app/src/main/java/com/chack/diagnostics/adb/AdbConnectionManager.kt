package com.chack.diagnostics.adb

import dadb.AdbKeyPair
import dadb.Dadb
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

class AdbConnectionManager(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private var dadb: Dadb? = null

    suspend fun connect(
        host: String,
        port: Int,
        pairingCode: String,
        pairingPort: Int
    ): ConnectionResult = withContext(ioDispatcher) {
        var lastError: String? = null

        repeat(3) {
            try {
                if (pairingCode.isNotBlank() && pairingPort > 0) {
                    attemptPairing(host, pairingPort, pairingCode)
                }

                dadb?.close()
                val keyPair = AdbKeyPair.readDefault()
                dadb = Dadb.create(
                    host = host,
                    port = port,
                    keyPair = keyPair,
                    connectTimeout = 3000,
                    socketTimeout = 3000,
                    keepAlive = true
                )

                val probe = dadb?.shell("echo chack")?.output ?: ""
                if (probe.contains("chack")) {
                    return@withContext ConnectionResult.Success
                }
            } catch (t: Throwable) {
                lastError = t.message ?: "Connection failed"
            }

            delay(400L)
        }

        ConnectionResult.Failure(lastError ?: "Connection failed")
    }

    suspend fun execute(command: String): String = withContext(ioDispatcher) {
        val device = dadb ?: return@withContext ""
        return@withContext try {
            val response = device.shell(command)
            response.output + response.errorOutput
        } catch (_: Throwable) {
            ""
        }
    }

    fun close() {
        try {
            dadb?.close()
        } catch (_: Throwable) {
        } finally {
            dadb = null
        }
    }

    private fun attemptPairing(host: String, port: Int, pairingCode: String) {
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 2000)
                val payload = pairingCode.toByteArray()
                socket.getOutputStream().use { out ->
                    out.write(payload)
                    out.flush()
                }
            }
        } catch (_: Throwable) {
        }
    }
}

sealed class ConnectionResult {
    data object Success : ConnectionResult()
    data class Failure(val message: String) : ConnectionResult()
}
