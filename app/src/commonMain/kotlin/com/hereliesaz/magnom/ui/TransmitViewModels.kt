package com.hereliesaz.magnom.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hereliesaz.magnom.domain.Card
import com.hereliesaz.magnom.domain.Backups
import com.hereliesaz.magnom.domain.BackupInfo
import com.hereliesaz.magnom.domain.CardRepository
import com.hereliesaz.magnom.domain.SettingsRepository
import com.hereliesaz.magnom.domain.TransmitResult
import com.hereliesaz.magnom.domain.Transmitter
import com.hereliesaz.magnom.domain.TransportKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class TransmitUiState(
    val card: Card? = null,
    val available: List<TransportKind> = emptyList(),
    val selected: TransportKind? = null,
    val busy: Boolean = false,
    val message: String? = null,
)

/**
 * Drives the single transmit screen for all transports. It regenerates nothing and trusts
 * nothing loose — it hands the whole [Card] to the chosen [Transmitter], whose contract
 * only accepts a Card, so empty track data can never be sent.
 */
class TransmitViewModel(
    private val transmitters: List<Transmitter>,
    private val repo: CardRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(TransmitUiState())
    val state: StateFlow<TransmitUiState> = _state.asStateFlow()

    /** Probe the transports once per load; probing touches USB/Bluetooth, so never per recomposition. */
    fun load(cardId: String) {
        val card = repo.get(cardId)
        val kinds = transmitters.filter { it.isAvailable() }.map { it.kind }
        _state.value = TransmitUiState(card = card, available = kinds, selected = kinds.firstOrNull())
    }

    fun select(kind: TransportKind) = _state.update { it.copy(selected = kind, message = null) }

    fun transmit() {
        val s = _state.value
        val card = s.card ?: return
        val tx = transmitters.firstOrNull { it.kind == s.selected && it.isAvailable() } ?: return
        viewModelScope.launch {
            _state.value = s.copy(busy = true, message = "Transmitting over ${tx.kind}…")
            val result = tx.transmit(card)
            _state.value = _state.value.copy(
                busy = false,
                message = when (result) {
                    is TransmitResult.Success -> "Sent."
                    is TransmitResult.Failure -> "Failed: ${result.message}"
                },
            )
        }
    }

    override fun onCleared() { transmitters.forEach { it.release() } }

    private inline fun MutableStateFlow<TransmitUiState>.update(block: (TransmitUiState) -> TransmitUiState) {
        value = block(value)
    }
}

/** Settings: consent, app-lock, transport availability, and encrypted backups. */
class SettingsViewModel(
    val settings: SettingsRepository,
    private val transmitters: List<Transmitter>,
    private val backups: Backups,
) : ViewModel() {
    val appLockEnabled: StateFlow<Boolean> = settings.appLockEnabled
    val consentAccepted: StateFlow<Boolean> = settings.consentAccepted

    private val _backupList = MutableStateFlow(backups.list())
    val backupList: StateFlow<List<BackupInfo>> = _backupList.asStateFlow()

    private val _backupMessage = MutableStateFlow<String?>(null)
    val backupMessage: StateFlow<String?> = _backupMessage.asStateFlow()

    fun setAppLock(enabled: Boolean) = settings.setAppLockEnabled(enabled)
    fun setConsent(accepted: Boolean) = settings.setConsentAccepted(accepted)

    fun transports(): List<Pair<TransportKind, Boolean>> =
        transmitters.map { it.kind to it.isAvailable() }

    fun createBackup(password: String) {
        viewModelScope.launch {
            backups.create(password).fold(
                onSuccess = { _backupMessage.value = "Backup created: $it"; _backupList.value = backups.list() },
                onFailure = { _backupMessage.value = "Backup failed: ${it.message}" },
            )
        }
    }

    fun restoreBackup(name: String, password: String) {
        viewModelScope.launch {
            backups.restore(name, password).fold(
                onSuccess = { _backupMessage.value = "Restored $it card(s)" },
                onFailure = { _backupMessage.value = "Restore failed (wrong password?)" },
            )
        }
    }

    /** Encrypted bytes of a backup, ready to hand to a save dialog. Reports a failure message itself. */
    suspend fun backupBytes(name: String): ByteArray? =
        backups.export(name).getOrElse { _backupMessage.value = "Export failed: ${it.message}"; null }

    fun reportExport(ok: Boolean) {
        _backupMessage.value = if (ok) "Backup exported." else "Export cancelled or failed."
    }

    fun importBackup(bytes: ByteArray) {
        viewModelScope.launch {
            backups.import(bytes).fold(
                onSuccess = { _backupMessage.value = "Imported $it. Enter its password and tap Restore."; _backupList.value = backups.list() },
                onFailure = { _backupMessage.value = "Import failed: ${it.message}" },
            )
        }
    }

    fun deleteBackup(name: String) {
        viewModelScope.launch { backups.delete(name); _backupList.value = backups.list() }
    }

}
