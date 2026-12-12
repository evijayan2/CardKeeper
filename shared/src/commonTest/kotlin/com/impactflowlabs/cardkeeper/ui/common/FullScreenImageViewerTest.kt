package com.impactflowlabs.cardkeeper.ui.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FullScreenImageViewerTest {
    @Test
    fun previousAndNextPagesStayWithinTheImageList() {
        assertNull(adjacentImagePage(currentPage = 0, pageCount = 3, direction = -1))
        assertEquals(1, adjacentImagePage(currentPage = 0, pageCount = 3, direction = 1))
        assertEquals(0, adjacentImagePage(currentPage = 1, pageCount = 3, direction = -1))
        assertEquals(2, adjacentImagePage(currentPage = 1, pageCount = 3, direction = 1))
        assertEquals(1, adjacentImagePage(currentPage = 2, pageCount = 3, direction = -1))
        assertNull(adjacentImagePage(currentPage = 2, pageCount = 3, direction = 1))
    }

    @Test
    fun navigationIsUnavailableForSingleImageAndInvalidPages() {
        assertNull(adjacentImagePage(currentPage = 0, pageCount = 1, direction = 1))
        assertNull(adjacentImagePage(currentPage = 3, pageCount = 3, direction = -1))
        assertNull(adjacentImagePage(currentPage = 0, pageCount = 3, direction = 0))
    }
}
