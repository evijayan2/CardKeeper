package com.impactflowlabs.cardkeeper.ui.common

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class Story5ComponentsTest {

    @Test
    fun `shouldShowCardImagePair returns false when both paths are null or blank`() {
        assertThat(shouldShowCardImagePair(null, null)).isFalse()
        assertThat(shouldShowCardImagePair("", null)).isFalse()
        assertThat(shouldShowCardImagePair(null, "   ")).isFalse()
        assertThat(shouldShowCardImagePair("", "")).isFalse()
    }

    @Test
    fun `shouldShowCardImagePair returns true when either or both paths are present`() {
        assertThat(shouldShowCardImagePair("front.jpg", null)).isTrue()
        assertThat(shouldShowCardImagePair(null, "back.jpg")).isTrue()
        assertThat(shouldShowCardImagePair("front.jpg", "back.jpg")).isTrue()
    }

    @Test
    fun `shouldShowVaultThumbnail returns true only for non-blank image paths`() {
        assertThat(shouldShowVaultThumbnail(null)).isFalse()
        assertThat(shouldShowVaultThumbnail("")).isFalse()
        assertThat(shouldShowVaultThumbnail("   ")).isFalse()
        assertThat(shouldShowVaultThumbnail("/data/user/0/card.jpg")).isTrue()
    }

    @Test
    fun `formatVaultLastFour masks long values and handles short or blank values safely`() {
        assertThat(formatVaultLastFour(null)).isEqualTo("")
        assertThat(formatVaultLastFour("")).isEqualTo("")
        assertThat(formatVaultLastFour("   ")).isEqualTo("")
        assertThat(formatVaultLastFour("123")).isEqualTo("•••")
        assertThat(formatVaultLastFour("1234")).isEqualTo("••••")
        assertThat(formatVaultLastFour("4111 2222 3333 4444")).isEqualTo("•••• 4444")
        assertThat(formatVaultLastFour("ABCDE1234F")).isEqualTo("•••• 234F")
    }
}
