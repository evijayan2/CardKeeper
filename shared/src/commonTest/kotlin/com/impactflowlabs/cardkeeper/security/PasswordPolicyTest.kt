package com.impactflowlabs.cardkeeper.security

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PasswordPolicyTest {

    @Test
    fun strictTierAcceptsPassphraseWithoutSymbols() {
        val result = PasswordPolicy.validate("correct horse battery", PasswordTier.FALLBACK_MASTER)
        assertTrue(result.isValid)
        assertNull(result.errorMessage)
        assertEquals(PasswordStrength.STRONG, result.strength)

        assertTrue(PasswordPolicy.validate("my vault words", PasswordTier.BACKUP).isValid)
    }

    @Test
    fun strictTierAcceptsComplexEightCharPassword() {
        assertTrue(PasswordPolicy.validate("Kards@26", PasswordTier.FALLBACK_MASTER).isValid)
        assertTrue(PasswordPolicy.validate("Kards@2026", PasswordTier.BACKUP).isValid)
    }

    @Test
    fun strictTierRejectsShortCommonLowEntropyAndOverlongPasswords() {
        assertFalse(PasswordPolicy.validate("", PasswordTier.FALLBACK_MASTER).isValid)
        assertFalse(PasswordPolicy.validate("   ", PasswordTier.BACKUP).isValid)
        assertFalse(PasswordPolicy.validate("Ab1!", PasswordTier.FALLBACK_MASTER).isValid)
        assertFalse(PasswordPolicy.validate("Abcdefg1", PasswordTier.FALLBACK_MASTER).isValid)
        assertFalse(PasswordPolicy.validate("Abcdefgh!", PasswordTier.BACKUP).isValid)
        assertFalse(PasswordPolicy.validate("password123!", PasswordTier.FALLBACK_MASTER).isValid)
        assertFalse(PasswordPolicy.validate("aaaaaaaaaaaa", PasswordTier.BACKUP).isValid)
        assertFalse(PasswordPolicy.validate("abababababab", PasswordTier.FALLBACK_MASTER).isValid)
        assertFalse(PasswordPolicy.validate("A".repeat(PasswordPolicy.MAX_LENGTH + 1), PasswordTier.BACKUP).isValid)
    }

    @Test
    fun pdfExportTierUsesSofterFloorWithNonBlockingWarning() {
        val tooShort = PasswordPolicy.validate("12345", PasswordTier.PDF_EXPORT)
        assertFalse(tooShort.isValid)
        assertNotNull(tooShort.errorMessage)

        val weakOk = PasswordPolicy.validate("abc123", PasswordTier.PDF_EXPORT)
        assertTrue(weakOk.isValid)
        assertNull(weakOk.errorMessage)
        assertNotNull(weakOk.warningMessage)

        val strongOk = PasswordPolicy.validate("Kards@2026Secure!", PasswordTier.PDF_EXPORT)
        assertTrue(strongOk.isValid)
        assertNull(strongOk.warningMessage)
    }

    @Test
    fun validateConfirmationChecksMatchAfterPolicy() {
        val invalidPolicy = PasswordPolicy.validateConfirmation("abc", "abc", PasswordTier.BACKUP)
        assertFalse(invalidPolicy.isValid)
        assertNotNull(invalidPolicy.errorMessage)

        val mismatch = PasswordPolicy.validateConfirmation("Kards@2026", "Kards@2027", PasswordTier.FALLBACK_MASTER)
        assertFalse(mismatch.isValid)
        assertEquals("Passwords do not match.", mismatch.errorMessage)

        val matched = PasswordPolicy.validateConfirmation("Kards@2026", "Kards@2026", PasswordTier.FALLBACK_MASTER)
        assertTrue(matched.isValid)
    }
}
