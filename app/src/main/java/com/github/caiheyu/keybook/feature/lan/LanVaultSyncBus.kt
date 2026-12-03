package com.github.caiheyu.keybook.feature.lan

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import javax.inject.Inject
import javax.inject.Singleton

enum class VaultChangeSource { PHONE, WEB }

data class VaultChangeEvent(
    val source: VaultChangeSource,
    val workspaceId: String? = null,
    val kind: String = "mutation",
    val timestampMillis: Long = System.currentTimeMillis(),
)

@Singleton
class LanVaultSyncBus @Inject constructor() {
    private val _changes = MutableSharedFlow<VaultChangeEvent>(extraBufferCapacity = 32)
    val changes: SharedFlow<VaultChangeEvent> = _changes.asSharedFlow()

    private val _transferLocked = MutableStateFlow(false)
    val transferLocked: StateFlow<Boolean> = _transferLocked.asStateFlow()

    val transferMutex = Mutex()

    fun notifyFromPhone(workspaceId: String? = null, kind: String = "mutation") {
        _changes.tryEmit(VaultChangeEvent(VaultChangeSource.PHONE, workspaceId, kind))
    }

    fun notifyFromWeb(workspaceId: String? = null, kind: String = "mutation") {
        _changes.tryEmit(VaultChangeEvent(VaultChangeSource.WEB, workspaceId, kind))
    }

    fun setTransferLocked(locked: Boolean) {
        _transferLocked.value = locked
    }
}
