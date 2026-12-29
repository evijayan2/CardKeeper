package com.impactflowlabs.cardkeeper.pipeline

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BoundedRegexLruCacheTest {

    @Test
    fun evictsOnlyLeastRecentlyUsedEntryInsteadOfClearingCache() {
        val cache = BoundedRegexLruCache(maxSize = 3)
        cache.get("a")
        cache.get("b")
        cache.get("c")
        // Touch "a" so "b" becomes the least recently used entry.
        cache.get("a")
        cache.get("d")

        assertEquals(3, cache.size())
        assertTrue(cache.containsPattern("a"))
        assertFalse(cache.containsPattern("b"))
        assertTrue(cache.containsPattern("c"))
        assertTrue(cache.containsPattern("d"))
    }
}
