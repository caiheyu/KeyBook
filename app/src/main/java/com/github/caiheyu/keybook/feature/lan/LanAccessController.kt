package com.github.caiheyu.keybook.feature.lan

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.github.caiheyu.keybook.BuildConfig
import com.github.caiheyu.keybook.data.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.Inet4Address
import java.net.InetAddress
import javax.inject.Inject
import javax.inject.Singleton

enum class LanServerStatus { STOPPED, WAITING_WIFI, RUNNING, ERROR }

data class LanServerUiState(
    val enabled: Boolean = false,
    val status: LanServerStatus = LanServerStatus.STOPPED,
    val preferredPort: Int = SettingsRepository.DEFAULT_LAN_PORT,
    val boundPort: Int? = null,
    val hostIp: String? = null,
    val passcode: String? = null,
    val certShortFingerprint: String? = null,
    val certSanIps: List<String> = emptyList(),
    val connectedClient: LanConnectedClient? = null,
    val securityNotice: String? = null,
    val errorMessage: String? = null,
) {
    val accessUrl: String?
        get() = if (status == LanServerStatus.RUNNING && hostIp != null && boundPort != null) {
            "https://$hostIp:$boundPort"
        } else null
}

@Singleton
class LanAccessController @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val certificateManager: LanCertificateManager,
    private val networkMonitor: LanNetworkMonitor,
    private val staticAssets: LanStaticAssets,
    private val vaultApiHandler: LanVaultApiHandler,
    private val syncBus: LanVaultSyncBus,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val authManager = LanAuthManager()
    private val sseHub = LanSseHub()

    @Volatile
    private var server: LanHttpServer? = null

    @Volatile
    private var wifiObserveJob: Job? = null

    private val _state = MutableStateFlow(LanServerUiState())
    val state: StateFlow<LanServerUiState> = _state.asStateFlow()

    init {
        scope.launch {
            settingsRepository.lanPort.collect { port ->
                _state.update { it.copy(preferredPort = port) }
            }
        }
        scope.launch {
            refreshCertSummary()
        }
        scope.launch {
            syncBus.changes.collect { event ->
                val payload = """{"source":"${event.source.name}","workspaceId":${event.workspaceId?.let { "\"$it\"" } ?: "null"},"kind":"${event.kind}","ts":${event.timestampMillis}}"""
                sseHub.broadcast("vault_changed", payload)
            }
        }
    }

    fun requestStart() {
        if (_state.value.enabled) return
        val intent = Intent(context, LanAccessService::class.java).apply {
            action = LanAccessService.ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun requestStop() {
        if (!_state.value.enabled && server == null) return
        val intent = Intent(context, LanAccessService::class.java).apply {
            action = LanAccessService.ACTION_STOP
        }
        runCatching { context.startService(intent) }
        stopInternalAsync()
    }

    fun setPreferredPort(port: Int) {
        if (_state.value.enabled) return
        scope.launch {
            runCatching { settingsRepository.setLanPort(port) }
                .onFailure { err -> _state.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun refreshPasscode() {
        if (!_state.value.enabled) return
        val next = authManager.startNewPasscode()
        _state.update { it.copy(passcode = next, securityNotice = null) }
    }

    fun kickActiveClient() {
        // Closing the browser SSE connection performs a TLS write, which is
        // forbidden on the main thread; always run on the IO scope.
        scope.launch {
            val had = authManager.kickActiveSession()
            if (had) {
                vaultApiHandler.clearPendingImport()
                sseHub.closeAll("kicked")
                _state.update { it.copy(connectedClient = null, securityNotice = "已断开当前电脑连接") }
            }
        }
    }

    fun resetCertificate() {
        scope.launch {
            val currentIp = _state.value.hostIp ?: networkMonitor.currentWifiIpv4()?.safeHostAddress()
            val wasRunning = _state.value.enabled
            if (wasRunning) {
                stopServerSocketOnly()
            }
            val material = certificateManager.resetCertificate(currentIp)
            _state.update {
                it.copy(
                    certShortFingerprint = material?.shortFingerprint,
                    certSanIps = material?.sanIps.orEmpty(),
                    securityNotice = "已重置 TLS 证书",
                )
            }
            if (wasRunning) {
                val ipv4 = networkMonitor.currentWifiIpv4()
                if (ipv4 != null) {
                    bindServerForAddress(ipv4)
                } else {
                    _state.update { it.copy(status = LanServerStatus.WAITING_WIFI, hostIp = null, boundPort = null) }
                }
            }
        }
    }

    fun clearNotices() {
        _state.update { it.copy(securityNotice = null, errorMessage = null) }
    }

    internal fun startFromService(onStateUpdated: (LanServerUiState) -> Unit) {
        if (wifiObserveJob?.isActive == true) {
            onStateUpdated(_state.value)
            return
        }
        val passcode = authManager.startNewPasscode()
        _state.update {
            it.copy(
                enabled = true,
                status = LanServerStatus.WAITING_WIFI,
                passcode = passcode,
                connectedClient = null,
                securityNotice = null,
                errorMessage = null,
            )
        }
        onStateUpdated(_state.value)

        wifiObserveJob = scope.launch {
            networkMonitor.observeWifiIpv4().collectLatest { ipv4 ->
                if (ipv4 == null) {
                    stopServerSocketOnly()
                    _state.update {
                        it.copy(
                            status = LanServerStatus.WAITING_WIFI,
                            hostIp = null,
                            boundPort = null,
                            errorMessage = null,
                        )
                    }
                    onStateUpdated(_state.value)
                } else {
                    bindServerForAddress(ipv4)
                    onStateUpdated(_state.value)
                }
            }
        }
    }

    // Stopping pushes a "session_revoked" event over the browser's TLS
    // connection, i.e. network I/O — never allowed on the main thread.
    internal fun stopInternalAsync() {
        scope.launch { stopInternal() }
    }

    @Synchronized
    internal fun stopInternal() {
        wifiObserveJob?.cancel()
        wifiObserveJob = null
        stopServerSocketOnly()
        vaultApiHandler.clearPendingImport()
        authManager.resetAll()
        val summary = certificateManager.currentSummary()
        _state.update {
            it.copy(
                enabled = false,
                status = LanServerStatus.STOPPED,
                boundPort = null,
                hostIp = null,
                passcode = null,
                connectedClient = null,
                certShortFingerprint = summary?.shortFingerprint,
                certSanIps = summary?.sanIps.orEmpty(),
                securityNotice = null,
                errorMessage = null,
            )
        }
    }

    private suspend fun bindServerForAddress(ipv4: Inet4Address) {
        val ip = ipv4.safeHostAddress()
        val currentServer = server
        if (currentServer != null && _state.value.hostIp == ip && _state.value.status == LanServerStatus.RUNNING) {
            return
        }
        stopServerSocketOnly()
        try {
            val preferredPort = settingsRepository.lanPort.first()
            val tlsMaterial = certificateManager.ensureCertificateForIp(ip)
            val router = LanApiRouter(
                authManager = authManager,
                staticAssets = staticAssets,
                appVersion = BuildConfig.VERSION_NAME,
                onAuthStateChanged = { notice ->
                    _state.update { state ->
                        state.copy(
                            passcode = authManager.currentPasscode(),
                            connectedClient = authManager.currentClient(),
                            securityNotice = notice ?: state.securityNotice,
                        )
                    }
                },
                onSessionReplaced = { activeSessionId ->
                    vaultApiHandler.clearPendingImport()
                    sseHub.closeSessionsOtherThan(activeSessionId.ifEmpty { null })
                },
                apiHandler = vaultApiHandler::handle,
            )
            val httpServer = LanHttpServer(
                bindAddress = ipv4,
                additionalBindAddresses = listOf(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))),
                preferredPort = preferredPort,
                sslContext = tlsMaterial.sslContext,
                sseHub = sseHub,
                handler = router::handle,
            )
            val boundPort = httpServer.start()
            server = httpServer
            _state.update {
                it.copy(
                    status = LanServerStatus.RUNNING,
                    hostIp = ip,
                    boundPort = boundPort,
                    certShortFingerprint = tlsMaterial.shortFingerprint,
                    certSanIps = tlsMaterial.sanIps,
                    errorMessage = null,
                )
            }
        } catch (error: Exception) {
            stopServerSocketOnly()
            _state.update {
                it.copy(
                    status = LanServerStatus.ERROR,
                    hostIp = ip,
                    boundPort = null,
                    errorMessage = error.message ?: "无法启动局域网 HTTPS 服务",
                )
            }
        }
    }

    @Synchronized
    private fun stopServerSocketOnly() {
        server?.stop()
        server = null
    }

    private fun refreshCertSummary() {
        val summary = certificateManager.currentSummary() ?: return
        _state.update {
            it.copy(
                certShortFingerprint = summary.shortFingerprint,
                certSanIps = summary.sanIps,
            )
        }
    }
}
