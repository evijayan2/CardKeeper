package com.impactflowlabs.cardkeeper.util

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class AppLanguageTest {

    private val supported = listOf("system", "en", "hi", "ta")

    @Test
    fun `normalize keeps supported tags and trims case`() {
        assertThat(AppLanguage.normalize("en", supported)).isEqualTo("en")
        assertThat(AppLanguage.normalize("HI", supported)).isEqualTo("hi")
        assertThat(AppLanguage.normalize(" ta ", supported)).isEqualTo("ta")
        assertThat(AppLanguage.normalize("system", supported)).isEqualTo("system")
    }

    @Test
    fun `normalize falls back to system for unknown or null tags`() {
        assertThat(AppLanguage.normalize(null, supported)).isEqualTo("system")
        assertThat(AppLanguage.normalize("", supported)).isEqualTo("system")
        assertThat(AppLanguage.normalize("fr", supported)).isEqualTo("system")
        assertThat(AppLanguage.normalize("hi-IN", supported)).isEqualTo("system")
    }

    @Test
    fun `localeTagFor uses the first active locale and falls back to english`() {
        assertThat(AppLanguage.localeTagFor(listOf("hi-IN", "en-US"))).isEqualTo("hi-IN")
        assertThat(AppLanguage.localeTagFor(listOf("ta"))).isEqualTo("ta")
        assertThat(AppLanguage.localeTagFor(listOf(" ", "en-GB"))).isEqualTo("en-GB")
        assertThat(AppLanguage.localeTagFor(emptyList())).isEqualTo("en")
    }

    @Test
    fun `normalize uses the given supported list, not a fixed one`() {
        val custom = listOf("system", "en", "fr")
        assertThat(AppLanguage.normalize("fr", custom)).isEqualTo("fr")
        assertThat(AppLanguage.normalize("hi", custom)).isEqualTo("system")
    }
}
