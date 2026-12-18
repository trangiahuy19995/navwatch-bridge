package com.navwatch.bridge.data

import com.navwatch.bridge.model.NavigationInstruction
import com.navwatch.bridge.model.RelayLogEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object NavigationStateBus {

    private val _isServiceConnected = MutableStateFlow(false)
    val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

    private val _isNavigating = MutableStateFlow(false)
    val isNavigating: StateFlow<Boolean> = _isNavigating.asStateFlow()

    private val _currentInstruction = MutableStateFlow<NavigationInstruction?>(null)
    val currentInstruction: StateFlow<NavigationInstruction?> = _currentInstruction.asStateFlow()

    private val _diagnosticText = MutableStateFlow("Chưa nhận sự kiện nào từ Google Maps.")
    val diagnosticText: StateFlow<String> = _diagnosticText.asStateFlow()

    private val _wearEngineStatus = MutableStateFlow("Wear Engine P2P: Chưa kiểm tra")
    val wearEngineStatus: StateFlow<String> = _wearEngineStatus.asStateFlow()

    private val _logs = MutableStateFlow<List<RelayLogEntry>>(emptyList())
    val logs: StateFlow<List<RelayLogEntry>> = _logs.asStateFlow()

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    fun onServiceConnectionChanged(connected: Boolean) {
        _isServiceConnected.value = connected
    }

    fun onDiagnostic(message: String) {
        _diagnosticText.value = "${timeFormat.format(Date())} • $message"
    }

    fun onWearEngineStatus(status: String) {
        _wearEngineStatus.value = "${timeFormat.format(Date())} • $status"
    }

    fun onNavigationUpdate(instruction: NavigationInstruction) {
        _isNavigating.value = true
        _currentInstruction.value = instruction
    }

    fun onNavigationStopped() {
        _isNavigating.value = false
    }

    fun appendLog(title: String, body: String, reason: String, isSimulated: Boolean = false) {
        val entry = RelayLogEntry(
            timeFormatted = timeFormat.format(Date()),
            title = title,
            body = body.replace('\n', ' '),
            reason = reason,
            isSimulated = isSimulated
        )
        _logs.value = (listOf(entry) + _logs.value).take(12)
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }
}
