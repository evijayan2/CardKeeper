package com.impactflowlabs.cardkeeper.util

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Single vault-wide write lock shared by startup migrations, backup export/restore,
 * UI document saves/deletes, and Region Pack purges. Serializing mutations prevents
 * restores from interleaving with migration mirrors or concurrent image cleanup.
 */
class VaultWriteLock {
    internal val mutex: Mutex = Mutex()

    suspend fun <T> runExclusively(block: suspend () -> T): T = mutex.withLock { block() }

    /** Non-suspending view of the mutex for legacy migration managers that take a [Mutex]. */
    internal fun migrationMutex(): Mutex = mutex
}
