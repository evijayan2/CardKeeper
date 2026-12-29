package com.impactflowlabs.cardkeeper.util

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.security.SecureRandom
import javax.crypto.AEADBadTagException

class FallbackRecoveryEnvelopeTest {

    @Test
    fun `password policy enforces passphrase or complexity and rejects weak inputs`() {
        assertThat(FallbackPasswordPolicy.validate("Ab1!").isValid).isFalse()
        assertThat(FallbackPasswordPolicy.validate("12345678!").isValid).isFalse()
        assertThat(FallbackPasswordPolicy.validate("Abcdefgh!").isValid).isFalse()
        assertThat(FallbackPasswordPolicy.validate("Abcdefg1").isValid).isFalse()
        assertThat(FallbackPasswordPolicy.validate("password123!").isValid).isFalse()
        assertThat(FallbackPasswordPolicy.validate("Kards@2026").isValid).isTrue()
        assertThat(FallbackPasswordPolicy.validate("my safe vault phrase").isValid).isTrue()
        assertThat(FallbackPasswordPolicy.ZERO_SERVER_WARNING).contains("no servers")
    }

    @Test
    fun `unwrap rejects out-of-range iterations and invalid salt or iv lengths`() {
        val vmk = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val valid = FallbackRecoveryCodec.wrapVmk(vmk, "Strong@Pass9", iterations = 1_000)

        assertThrows<IllegalArgumentException> {
            FallbackRecoveryCodec.unwrapVmk(valid.copy(iterations = 500), "Strong@Pass9")
        }
        assertThrows<IllegalArgumentException> {
            FallbackRecoveryCodec.unwrapVmk(valid.copy(iterations = 5_000_000), "Strong@Pass9")
        }
        assertThrows<IllegalArgumentException> {
            FallbackRecoveryCodec.unwrapVmk(valid.copy(saltBase64 = "AAAA"), "Strong@Pass9")
        }
        assertThrows<IllegalArgumentException> {
            FallbackRecoveryCodec.unwrapVmk(valid.copy(ivBase64 = "AAAA"), "Strong@Pass9")
        }
    }

    @Test
    fun `wrap and unwrap recover the exact 32-byte VMK and reject wrong password`() {
        val vmk = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val envelope = FallbackRecoveryCodec.wrapVmk(vmk, "Strong@Pass9", iterations = 1_000)

        val recovered = FallbackRecoveryCodec.unwrapVmk(envelope, "Strong@Pass9")
        assertThat(recovered).isEqualTo(vmk)

        assertThrows<AEADBadTagException> {
            FallbackRecoveryCodec.unwrapVmk(envelope, "Wrong@Pass9")
        }
    }

    @Test
    fun `progressive lockout enforces 30s cooldown after 5 failures and doubles at 10`() {
        var state = RecoveryLockoutState()
        val now = 1_000_000L

        repeat(4) {
            state = state.recordFailure(now)
            assertThat(state.isLockedOut(now)).isFalse()
        }

        state = state.recordFailure(now)
        assertThat(state.isLockedOut(now)).isTrue()
        assertThat(state.remainingCooldownMs(now)).isEqualTo(30_000L)
        assertThat(state.isLockedOut(now + 30_000L)).isFalse()

        repeat(5) { state = state.recordFailure(now + 40_000L) }
        assertThat(state.remainingCooldownMs(now + 40_000L)).isEqualTo(60_000L)
    }
}
