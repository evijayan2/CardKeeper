package com.impactflowlabs.cardkeeper.ui.settings

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import org.junit.jupiter.api.Test

class RegionExportOptionsTest {

    private fun record(id: String, packId: String) = DocumentRecord(
        id = id,
        qualifiedTypeId = "$packId:card",
        packId = packId,
        category = "identity",
        displayTitle = "Card",
        fieldsJson = "{}",
        createdAt = 1L,
        updatedAt = 1L
    )

    @Test
    fun `card counts exclude derived legacy mirrors and count standalone records per region`() {
        val records = listOf(
            record("legacy:financial:1", "global"),
            record("legacy:passport:2", "global"),
            record("migrated:financial:3", "global"),
            record("doc:global-1", "global"),
            record("legacy:aadhaar:4", "in"),
            record("migrated:aadhaar:5", "in"),
            record("legacy:greencard:6", "us"),
            record("doc:us-1", "us")
        )

        assertThat(countCardsByPack(records))
            .containsExactly("global", 2, "in", 1, "us", 1)
    }

    @Test
    fun `region options keep installed pack order and append unknown packs`() {
        val merged = mergeExportRegionOptions(
            installedPacks = listOf(
                ExportRegionPack("global", "Global Essentials"),
                ExportRegionPack("in", "India"),
                ExportRegionPack("us", "United States Pack")
            ),
            countsByPackId = mapOf("us" to 1, "global" to 3, "in" to 2, "de" to 4)
        )

        assertThat(merged.map { it.packId }).containsExactly("global", "in", "us", "de").inOrder()
        assertThat(merged.map { it.documentCount }).containsExactly(3, 2, 1, 4).inOrder()
        assertThat(merged.map { it.label })
            .containsExactly("Global Essentials", "India", "United States Pack", "DE").inOrder()
    }

    @Test
    fun `regions without saved cards show zero`() {
        val merged = mergeExportRegionOptions(
            installedPacks = listOf(
                ExportRegionPack("global", "Global Essentials"),
                ExportRegionPack("in", "India")
            ),
            countsByPackId = emptyMap()
        )

        assertThat(merged.map { it.documentCount }).containsExactly(0, 0).inOrder()
    }
}
