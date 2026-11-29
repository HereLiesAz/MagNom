package com.hereliesaz.magnom.ui

import androidx.compose.runtime.Composable

/**
 * Platform file dialogs: the system document picker on Android, an AWT file dialog on desktop.
 * Callbacks may arrive on any thread and are never invoked if the user cancels (except
 * [save]'s `onDone`, which reports `false`).
 */
interface FileTransfer {
    /** Let the user pick a file and hand back its bytes. */
    fun open(onBytes: (ByteArray) -> Unit)

    /** Let the user choose where to write [bytes]; [onDone] reports whether it was written. */
    fun save(suggestedName: String, bytes: ByteArray, onDone: (Boolean) -> Unit)
}

@Composable
expect fun rememberFileTransfer(): FileTransfer
