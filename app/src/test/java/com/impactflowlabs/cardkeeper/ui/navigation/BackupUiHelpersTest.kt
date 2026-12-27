package com.impactflowlabs.cardkeeper.ui.navigation

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class BackupUiHelpersTest {

    @Test
    fun `userFacingBackupError keeps known safe messages and hides internal details`() {
        val safe = Exception("Incorrect backup password or corrupted backup file.")
        assertThat(userFacingBackupError(safe, "fallback"))
            .isEqualTo("Incorrect backup password or corrupted backup file.")

        val oversized = IllegalArgumentException("Backup image entry exceeds the maximum allowed size.")
        assertThat(userFacingBackupError(oversized, "fallback"))
            .isEqualTo("Backup image entry exceeds the maximum allowed size.")

        val unsafe = IllegalStateException("Unexpected JSON token at offset 12 in /data/user/0/app")
        assertThat(
            userFacingBackupError(
                unsafe,
                "Restore failed. Check the file and password, then try again."
            )
        ).isEqualTo("Restore failed. Check the file and password, then try again.")

        assertThat(userFacingBackupError(null, "fallback")).isEqualTo("fallback")
    }
}
