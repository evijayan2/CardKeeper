package com.impactflowlabs.cardkeeper.ui.settings

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.pack.PackIndexEntry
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

    private fun pack(packId: String, displayName: String, labels: Map<String, String>) = PackIndexEntry(
        packId = packId,
        displayName = displayName,
        version = "1.0.0",
        file = "$packId.json",
        sha256 = "sha256-00",
        countryCode = "IN",
        labels = labels
    )

    @Test
    fun `export region labels follow the active app language tag`() {
        val packs = listOf(
            pack("global", "Global Essentials", mapOf("hi" to "वैश्विक", "ta" to "உலகளாவியது")),
            pack("in", "India", mapOf("hi" to "भारत", "ta" to "இந்தியா"))
        )

        assertThat(buildExportRegionLabels(packs, "hi-IN").map { it.label })
            .containsExactly("वैश्विक", "भारत").inOrder()
        assertThat(buildExportRegionLabels(packs, "ta").map { it.label })
            .containsExactly("உலகளாவியது", "இந்தியா").inOrder()
        assertThat(buildExportRegionLabels(packs, "fr-FR").map { it.label })
            .containsExactly("Global Essentials", "India").inOrder()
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
