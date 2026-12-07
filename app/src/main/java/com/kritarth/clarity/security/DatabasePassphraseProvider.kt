package com.kritarth.clarity.security

import android.content.Context
import android.util.AtomicFile
import com.kritarth.clarity.data.db.ClarityDatabase
import java.io.File
import java.security.SecureRandom

/**
 * Supplies the SQLCipher passphrase: 32 random bytes generated on first use, wrapped by the Keystore key
 * ([KeystoreKeyManager]) and stored as IV + ciphertext in the no-backup files directory (never backed up, never
 * readable in plain text). No key material is ever written in source or resources.
 *
 * [passphrase] returns a fresh array on every call; hand it to SQLCipher, which clears it after opening. Blocking:
 * it is only called lazily from the database layer, on its IO dispatcher.
 *
 * Failure policy: a wrong/missing Keystore key or a corrupt key file throws. If the database file exists but
 * its key file does not, the database is unreadable and a new key would silently orphan it, so this throws
 * instead of generating one.
 */
class DatabasePassphraseProvider(
    context: Context,
    private val keyManager: KeystoreKeyManager,
    private val databaseName: String = ClarityDatabase.DEFAULT_NAME,
) {
    private val appContext: Context = context.applicationContext
    private val lock = Any()

    fun passphrase(): ByteArray = synchronized(lock) {
        val store = AtomicFile(File(appContext.noBackupFilesDir, WRAPPED_FILE_NAME))
        if (store.baseFile.exists()) {
            val unwrapped = keyManager.decrypt(store.readFully())
            check(unwrapped.size == PASSPHRASE_BYTES) { "Stored database key is corrupt" }
            unwrapped
        } else {
            check(!appContext.getDatabasePath(databaseName).exists()) {
                "Database key file is missing while an encrypted database exists; refusing to create a new key"
            }
            createAndStore(store)
        }
    }

    private fun createAndStore(store: AtomicFile): ByteArray {
        val fresh = ByteArray(PASSPHRASE_BYTES)
        SecureRandom().nextBytes(fresh)
        val wrapped = keyManager.encrypt(fresh)
        val output = store.startWrite()
        var stored = false
        try {
            output.write(wrapped)
            store.finishWrite(output)
            stored = true
        } finally {
            if (!stored) {
                store.failWrite(output)
                fresh.fill(0)
            }
        }
        return fresh
    }

    private companion object {
        const val WRAPPED_FILE_NAME = "db.key"
        const val PASSPHRASE_BYTES = 32
    }
}
