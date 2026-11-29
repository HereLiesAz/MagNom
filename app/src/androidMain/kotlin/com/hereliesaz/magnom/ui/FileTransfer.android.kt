package com.hereliesaz.magnom.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** Storage Access Framework: no storage permission needed, the user grants one file at a time. */
@Composable
actual fun rememberFileTransfer(): FileTransfer {
    val context = LocalContext.current
    var pendingOpen by remember { mutableStateOf<((ByteArray) -> Unit)?>(null) }
    var pendingSave by remember { mutableStateOf<Pair<ByteArray, (Boolean) -> Unit>?>(null) }

    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val callback = pendingOpen
        pendingOpen = null
        if (uri != null && callback != null) {
            runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }
                .getOrNull()
                ?.let(callback)
        }
    }
    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val pending = pendingSave
        pendingSave = null
        if (pending != null) {
            val (bytes, onDone) = pending
            val ok = uri != null && runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } != null
            }.getOrDefault(false)
            onDone(ok)
        }
    }

    return remember(openLauncher, saveLauncher) {
        object : FileTransfer {
            override fun open(onBytes: (ByteArray) -> Unit) {
                pendingOpen = onBytes
                openLauncher.launch(arrayOf("*/*"))
            }

            override fun save(suggestedName: String, bytes: ByteArray, onDone: (Boolean) -> Unit) {
                pendingSave = bytes to onDone
                saveLauncher.launch(suggestedName)
            }
        }
    }
}
