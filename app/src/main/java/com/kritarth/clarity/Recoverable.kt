package com.kritarth.clarity

import android.database.SQLException
import com.kritarth.clarity.domain.model.BackupException
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.security.GeneralSecurityException

/**
 * Runs [block] and turns the failures the app can actually expect from its I/O, crypto, database and
 * platform calls into a failed [Result]. Cancellation is always rethrown (it is an [IllegalStateException]
 * subclass and must never be treated as a failure). Programming errors such as NullPointerException or
 * IndexOutOfBoundsException are deliberately not caught: they propagate and crash visibly instead of being hidden.
 *
 * Caught: [IOException], [GeneralSecurityException], [SQLException] (also SQLCipher's exceptions),
 * [IllegalStateException] (Room, Keystore, key checks), [IllegalArgumentException],
 * [SecurityException] and [UnsupportedOperationException] (platform calls).
 */
inline fun <T> recoverable(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: IOException) {
    Result.failure(e)
} catch (e: BackupException) {
    Result.failure(e)
} catch (e: GeneralSecurityException) {
    Result.failure(e)
} catch (e: SQLException) {
    Result.failure(e)
} catch (e: IllegalStateException) {
    Result.failure(e)
} catch (e: IllegalArgumentException) {
    Result.failure(e)
} catch (e: SecurityException) {
    Result.failure(e)
} catch (e: UnsupportedOperationException) {
    Result.failure(e)
}
