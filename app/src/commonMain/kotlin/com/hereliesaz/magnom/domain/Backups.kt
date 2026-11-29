package com.hereliesaz.magnom.domain

/** Metadata for a stored backup file. */
data class BackupInfo(val name: String, val sizeBytes: Long)

/**
 * Password-protected, portable export/import of all cards. Backups are encrypted with a
 * key derived from the user's password (independent of the device key), so a backup file
 * is safe to move off-device and only restorable with the same password. Files live in the
 * app's own folder (deleted on uninstall), so [export] / [import] move them in and out.
 */
interface Backups {
    fun list(): List<BackupInfo>
    /** Create an encrypted backup of all cards. Returns the created file name. */
    suspend fun create(password: String): Result<String>
    /** Restore cards from a named backup. Returns the number of cards imported. */
    suspend fun restore(name: String, password: String): Result<Int>
    suspend fun delete(name: String)
    /** The raw encrypted bytes of a named backup, for saving outside the app. */
    suspend fun export(name: String): Result<ByteArray>
    /** Add an encrypted backup file from outside the app. Returns its stored name; restore it as usual. */
    suspend fun import(bytes: ByteArray): Result<String>
}
