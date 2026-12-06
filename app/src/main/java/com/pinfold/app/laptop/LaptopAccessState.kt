package com.pinfold.app.laptop

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom

data class PendingApproval(val clientIp: String, val userAgent: String, val pin: String)

data class LaptopActivity(val time: Long, val action: String, val clientIp: String)

object LaptopAccessState {
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _pin = MutableStateFlow("")
    val pin: StateFlow<String> = _pin.asStateFlow()

    private val _fingerprint = MutableStateFlow("")
    val fingerprint: StateFlow<String> = _fingerprint.asStateFlow()

    private val _addresses = MutableStateFlow<List<String>>(emptyList())
    val addresses: StateFlow<List<String>> = _addresses.asStateFlow()

    private val _pendingApproval = MutableStateFlow<PendingApproval?>(null)
    val pendingApproval: StateFlow<PendingApproval?> = _pendingApproval.asStateFlow()

    private val _activity = MutableStateFlow<List<LaptopActivity>>(emptyList())
    val activity: StateFlow<List<LaptopActivity>> = _activity.asStateFlow()

    private val _lastError = MutableStateFlow("")
    val lastError: StateFlow<String> = _lastError.asStateFlow()

    var currentPin: String = ""
        private set

    fun setRunning(value: Boolean) { _running.value = value }
    fun setError(value: String) { _lastError.value = value }
    fun setFingerprint(value: String) { _fingerprint.value = value }
    fun setAddresses(value: List<String>) { _addresses.value = value }

    fun newPin() {
        currentPin = SecureRandom().nextInt(1_000_000).toString().padStart(6, '0')
        _pin.value = currentPin
    }

    private var approvalResult: CompletableDeferred<Boolean>? = null

    fun requestApproval(ip: String, ua: String): CompletableDeferred<Boolean>? {
        if (_pendingApproval.value != null) return null
        val deferred = CompletableDeferred<Boolean>()
        approvalResult = deferred
        _pendingApproval.value = PendingApproval(ip, ua, currentPin)
        return deferred
    }

    fun resolveApproval(allow: Boolean) {
        _pendingApproval.value = null
        approvalResult?.complete(allow)
        approvalResult = null
        if (allow) newPin()
    }

    /** Called when phone approval is not granted within the timeout. */
    fun timeoutApproval() {
        if (_pendingApproval.value == null) return
        _pendingApproval.value = null
        approvalResult?.complete(false)
        approvalResult = null
    }

    fun log(action: String, ip: String) {
        _activity.value = (listOf(LaptopActivity(System.currentTimeMillis(), action, ip)) + _activity.value).take(50)
    }

    fun clear() {
        _running.value = false
        _pin.value = ""
        currentPin = ""
        _pendingApproval.value = null
        approvalResult?.complete(false)
        approvalResult = null
        _addresses.value = emptyList()
        _fingerprint.value = ""
    }
}
