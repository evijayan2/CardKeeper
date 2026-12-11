package com.impactflowlabs.cardkeeper.ui.settings

import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsAboutTest {

    @Test
    fun formatAboutRowVersion_formatsNonBlankVersionWithVPrefix() {
        assertEquals("v1.0.0-alpha.25", formatAboutRowVersion("1.0.0-alpha.25"))
        assertEquals("v2.1.0", formatAboutRowVersion(" 2.1.0 "))
    }

    @Test
    fun formatAboutRowVersion_fallsBackWhenVersionIsNullOrBlank() {
        assertEquals("Version —", formatAboutRowVersion(null))
        assertEquals("Version —", formatAboutRowVersion(""))
        assertEquals("Version —", formatAboutRowVersion("   "))
    }

    @Test
    fun formatAboutDialogVersion_formatsNonBlankVersionWithVersionLabel() {
        assertEquals("Version 1.0.0-alpha.25", formatAboutDialogVersion("1.0.0-alpha.25"))
        assertEquals("Version 2.1.0", formatAboutDialogVersion(" 2.1.0 "))
    }

    @Test
    fun formatAboutDialogVersion_fallsBackWhenVersionIsNullOrBlank() {
        assertEquals("Version —", formatAboutDialogVersion(null))
        assertEquals("Version —", formatAboutDialogVersion(""))
        assertEquals("Version —", formatAboutDialogVersion("   "))
    }
}
