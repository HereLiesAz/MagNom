package com.hereliesaz.magnom.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import kotlin.concurrent.thread

@Composable
actual fun rememberFileTransfer(): FileTransfer = remember { AwtFileTransfer }

/** AWT dialogs block until closed, so each runs on its own thread to keep the UI responsive. */
private object AwtFileTransfer : FileTransfer {

    override fun open(onBytes: (ByteArray) -> Unit) {
        thread(name = "magnom-open-dialog", isDaemon = true) {
            val dialog = FileDialog(null as Frame?, "Open", FileDialog.LOAD).apply { isVisible = true }
            val name = dialog.file ?: return@thread
            runCatching { File(dialog.directory, name).readBytes() }.getOrNull()?.let(onBytes)
        }
    }

    override fun save(suggestedName: String, bytes: ByteArray, onDone: (Boolean) -> Unit) {
        thread(name = "magnom-save-dialog", isDaemon = true) {
            val dialog = FileDialog(null as Frame?, "Save", FileDialog.SAVE).apply {
                file = suggestedName
                isVisible = true
            }
            val name = dialog.file
            if (name == null) {
                onDone(false)
                return@thread
            }
            onDone(runCatching { File(dialog.directory, name).writeBytes(bytes) }.isSuccess)
        }
    }
}
