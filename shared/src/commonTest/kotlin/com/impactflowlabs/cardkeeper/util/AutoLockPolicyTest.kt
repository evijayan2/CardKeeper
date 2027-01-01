package com.impactflowlabs.cardkeeper.util

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AutoLockPolicyTest {

    private val minute = 60_000L

    @Test
    fun `never timeout never locks`() {
        assertFalse(AutoLockPolicy.shouldLock(-1, 1_000L, 1_000_000_000L))
        assertFalse(AutoLockPolicy.shouldLock(-1, null, 50_000L))
    }

    @Test
    fun `immediately locks after a background event`() {
        assertTrue(AutoLockPolicy.shouldLock(0, 1_000L, 1_001L))
    }

    @Test
    fun `immediately does not lock without a background event`() {
        // Fresh unlock or config change: must not lock the user out in a loop.
        assertFalse(AutoLockPolicy.shouldLock(0, null, 50_000L))
        assertFalse(AutoLockPolicy.shouldLock(0, 0L, 50_000L))
        assertFalse(AutoLockPolicy.shouldLock(0, -5L, 50_000L))
    }

    @Test
    fun `one minute locks at and after the threshold`() {
        assertFalse(AutoLockPolicy.shouldLock(1, 10_000L, 10_000L + minute - 1))
        assertTrue(AutoLockPolicy.shouldLock(1, 10_000L, 10_000L + minute))
        assertTrue(AutoLockPolicy.shouldLock(1, 10_000L, 10_000L + 5 * minute))
    }

    @Test
    fun `five and fifteen minute timeouts use their own thresholds`() {
        assertFalse(AutoLockPolicy.shouldLock(5, 1L, 1L + 4 * minute))
        assertTrue(AutoLockPolicy.shouldLock(5, 1L, 1L + 5 * minute))
        assertFalse(AutoLockPolicy.shouldLock(15, 1L, 1L + 14 * minute))
        assertTrue(AutoLockPolicy.shouldLock(15, 1L, 1L + 15 * minute))
    }

    @Test
    fun `positive timeout never locks without a valid background timestamp`() {
        assertFalse(AutoLockPolicy.shouldLock(1, null, 10_000_000L))
        assertFalse(AutoLockPolicy.shouldLock(15, 0L, 10_000_000L))
    }

    @Test
    fun `timestamp from before a clock reset is ignored`() {
        assertFalse(AutoLockPolicy.shouldLock(1, 500_000L, 100_000L))
    }
}
