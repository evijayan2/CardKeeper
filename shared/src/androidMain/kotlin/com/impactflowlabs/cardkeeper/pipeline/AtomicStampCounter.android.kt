package com.impactflowlabs.cardkeeper.pipeline

import java.util.concurrent.atomic.AtomicLong

internal actual class AtomicStampCounter actual constructor() {
    private val counter = AtomicLong(0L)

    actual fun next(): Long = counter.incrementAndGet()
}
