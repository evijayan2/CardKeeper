package com.impactflowlabs.cardkeeper

import com.impactflowlabs.cardkeeper.data.model.BackupData
import com.impactflowlabs.cardkeeper.data.model.OrganizationAssignment
import com.impactflowlabs.cardkeeper.ui.viewmodel.matchesOrganizationFilter
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val backupJson = Json { ignoreUnknownKeys = true }

class OrganizationFeatureTest {
    @Test
    fun legacyBackupDecodesWithoutOrganizationField() {
        val legacyJson = """{"version":1,"timestamp":1234,"aadharCards":[],"financialAccounts":[],"giftCards":[],"greenCards":[],"identityDocuments":[],"insuranceCards":[],"panCards":[],"passports":[],"rewardCards":[]}"""
        val backup = backupJson.decodeFromString<BackupData>(legacyJson)

        assertEquals(1234, backup.timestamp)
        assertTrue(backup.organizationAssignments.isEmpty())
    }

    @Test
    fun organizationMetadataRoundTripsInBackup() {
        val assignment = OrganizationAssignment("passport", 7, "Travel", listOf("Work"))
        val backup = BackupData(timestamp = 1234, organizationAssignments = listOf(assignment))

        val restored = backupJson.decodeFromString<BackupData>(backupJson.encodeToString(backup))

        assertEquals(listOf(assignment), restored.organizationAssignments)
    }

    @Test
    fun organizationFilterMatchesFolderAndTag() {
        val assignments = listOf(
            OrganizationAssignment("passport", 7, "Travel", listOf("Work", "International"))
        )

        assertTrue(matchesOrganizationFilter(assignments, "passport", 7, "Travel", "Work"))
        assertTrue(!matchesOrganizationFilter(assignments, "passport", 7, "Family", null))
        assertTrue(!matchesOrganizationFilter(assignments, "passport", 8, null, "Work"))
    }
}
