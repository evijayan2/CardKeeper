package com.impactflowlabs.cardkeeper.ui.settings

import kotlin.test.Test
import kotlin.test.assertEquals

class LanguageOptionsTest {

    @Test
    fun `dropdown tags keep system first then configured languages in order`() {
        assertEquals(
            listOf("system", "en", "hi", "ta"),
            languageDropdownTags(listOf("system", "en", "hi", "ta"))
        )
    }

    @Test
    fun `dropdown tags normalize case and whitespace and remove duplicates`() {
        assertEquals(
            listOf("system", "en", "hi", "ta"),
            languageDropdownTags(listOf(" EN ", "hi", "hi", "", "Ta"))
        )
    }

    @Test
    fun `dropdown tags always include system even when config omits it`() {
        assertEquals(
            listOf("system", "en"),
            languageDropdownTags(listOf("en"))
        )
    }

    @Test
    fun `dropdown tags for empty config contain only system`() {
        assertEquals(
            listOf("system"),
            languageDropdownTags(emptyList())
        )
    }

    @Test
    fun `new locale config language appears after existing ones`() {
        assertEquals(
            listOf("system", "en", "hi", "ta", "fr"),
            languageDropdownTags(listOf("system", "en", "hi", "ta", "fr"))
        )
    }
}
