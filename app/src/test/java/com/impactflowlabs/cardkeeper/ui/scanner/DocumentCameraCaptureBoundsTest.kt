package com.impactflowlabs.cardkeeper.ui.scanner

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class DocumentCameraCaptureBoundsTest {

    @Test
    fun `portrait frame centers card crop inside bounds`() {
        val bounds = calculateCardCropBounds(maxWidth = 1080, maxHeight = 1920)!!

        assertThat(bounds.width).isEqualTo((1080 * 0.88f).toInt())
        assertThat(bounds.height).isLessThan(1920)
        assertThat(bounds.x).isEqualTo((1080 - bounds.width) / 2)
        assertThat(bounds.y).isEqualTo((1920 - bounds.height) / 2)
        assertThat(bounds.x + bounds.width).isAtMost(1080)
        assertThat(bounds.y + bounds.height).isAtMost(1920)
    }

    @Test
    fun `wide landscape frame clamps height and keeps crop inside bounds`() {
        val bounds = calculateCardCropBounds(maxWidth = 2400, maxHeight = 600)!!

        assertThat(bounds.height).isEqualTo((600 * 0.88f).toInt())
        assertThat(bounds.width).isAtMost(2400)
        assertThat(bounds.x).isAtLeast(0)
        assertThat(bounds.y).isAtLeast(0)
        assertThat(bounds.x + bounds.width).isAtMost(2400)
        assertThat(bounds.y + bounds.height).isAtMost(600)
    }

    @Test
    fun `invalid dimensions return null`() {
        assertThat(calculateCardCropBounds(maxWidth = 0, maxHeight = 100)).isNull()
        assertThat(calculateCardCropBounds(maxWidth = 100, maxHeight = 0)).isNull()
        assertThat(calculateCardCropBounds(maxWidth = 100, maxHeight = 100, aspectRatio = 0f)).isNull()
    }
}
