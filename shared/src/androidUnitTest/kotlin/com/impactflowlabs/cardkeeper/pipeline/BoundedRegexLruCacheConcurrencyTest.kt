package com.impactflowlabs.cardkeeper.pipeline

import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BoundedRegexLruCacheConcurrencyTest {

    @Test
    fun `concurrent get preserves bounded cache size and never throws or corrupts maps`() {
        val cache = BoundedRegexLruCache(maxSize = 8)
        val threads = 8
        val iterations = 500
        val start = CountDownLatch(1)
        val done = CountDownLatch(threads)
        val errors = ConcurrentLinkedQueue<Throwable>()
        val pool = Executors.newFixedThreadPool(threads)
        try {
            repeat(threads) { threadIndex ->
                pool.execute {
                    try {
                        start.await()
                        repeat(iterations) { i ->
                            val pattern = "pattern-${(threadIndex * 31 + i) % 32}-\\d+"
                            val regex = cache.get(pattern, ignoreCase = i % 2 == 0)
                            assertTrue(regex.pattern.startsWith("pattern-"))
                            assertTrue(cache.size() in 1..8)
                            cache.containsPattern(pattern, ignoreCase = i % 2 == 0)
                        }
                    } catch (e: Throwable) {
                        errors.add(e)
                    } finally {
                        done.countDown()
                    }
                }
            }
            start.countDown()
            assertTrue(done.await(15, TimeUnit.SECONDS), "Concurrent cache readers timed out")
        } finally {
            pool.shutdownNow()
        }
        assertTrue(errors.isEmpty(), errors.joinToString { it.toString() })
        assertTrue(cache.size() in 1..8)
        assertEquals(cache.get("final-check-\\d+").pattern, "final-check-\\d+")
    }

    @Test
    fun `AtomicStampCounter produces unique monotonic stamps across threads`() {
        val counter = AtomicStampCounter()
        val threads = 8
        val iterations = 1_000
        val start = CountDownLatch(1)
        val done = CountDownLatch(threads)
        val stamps = ConcurrentLinkedQueue<Long>()
        val pool = Executors.newFixedThreadPool(threads)
        try {
            repeat(threads) {
                pool.execute {
                    try {
                        start.await()
                        repeat(iterations) {
                            stamps.add(counter.next())
                        }
                    } finally {
                        done.countDown()
                    }
                }
            }
            start.countDown()
            assertTrue(done.await(15, TimeUnit.SECONDS), "Concurrent stamp readers timed out")
        } finally {
            pool.shutdownNow()
        }
        val total = threads * iterations
        assertEquals(total, stamps.size)
        val sorted = stamps.toList().sorted()
        assertEquals((1L..total.toLong()).toList(), sorted)
    }
}
