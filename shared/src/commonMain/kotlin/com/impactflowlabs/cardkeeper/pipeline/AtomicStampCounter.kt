package com.impactflowlabs.cardkeeper.pipeline

/**
 * Monotonic, thread-safe stamp source used by the compiled-regex LRU cache.
 * Kept as expect/actual so `commonMain` remains free of JVM-only atomic APIs.
 */
internal expect class AtomicStampCounter() {
    fun next(): Long
}
