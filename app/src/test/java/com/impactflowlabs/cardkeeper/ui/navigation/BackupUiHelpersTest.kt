package com.impactflowlabs.cardkeeper.ui.navigation

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.data.backup.BackupUserException
import com.impactflowlabs.cardkeeper.data.backup.BackupUserFailure
import org.junit.jupiter.api.Test

class BackupUiHelpersTest {

    @Test
    fun `userFacingBackupError shows copy only for typed backup failures`() {
        val wrongPassword = BackupUserException(BackupUserFailure.INCORRECT_PASSWORD_OR_CORRUPT)
        assertThat(userFacingBackupError(wrongPassword, "fallback"))
            .isEqualTo("Incorrect backup password or corrupted backup file.")

        val oversized = BackupUserException(BackupUserFailure.IMAGE_ENTRY_TOO_LARGE)
        assertThat(userFacingBackupError(oversized, "fallback"))
            .isEqualTo("Backup image entry exceeds the maximum allowed size.")

        // An unexpected exception must not reach the UI even when its text matches safe copy.
        val spoofed = IllegalStateException("Backup image entry exceeds the maximum allowed size.")
        assertThat(userFacingBackupError(spoofed, "fallback")).isEqualTo("fallback")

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
