package com.github.caiheyu.keybook.ui

import androidx.lifecycle.ViewModel
import com.github.caiheyu.keybook.core.clipboard.SensitiveClipboard
import com.github.caiheyu.keybook.feature.lan.LanAccessController
import com.github.caiheyu.keybook.feature.lan.LanServerUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class LanAccessViewModel @Inject constructor(
    private val controller: LanAccessController,
    val clipboard: SensitiveClipboard,
) : ViewModel() {
    val state: StateFlow<LanServerUiState> = controller.state

    fun start() = controller.requestStart()
    fun stop() = controller.requestStop()
    fun setPreferredPort(port: Int) = controller.setPreferredPort(port)
    fun refreshPasscode() = controller.refreshPasscode()
    fun kickActiveClient() = controller.kickActiveClient()
    fun resetCertificate() = controller.resetCertificate()
    fun clearNotices() = controller.clearNotices()
}
