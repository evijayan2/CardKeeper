package com.impactflowlabs.cardkeeper.ui.document

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.capture.AamvaPdf417CaptureEngine
import com.impactflowlabs.cardkeeper.capture.BarcodePassthroughEngine
import com.impactflowlabs.cardkeeper.capture.CAPTURE_ENGINE_ICAO_MRZ
import com.impactflowlabs.cardkeeper.capture.DocumentCaptureRouter
import com.impactflowlabs.cardkeeper.capture.IcaoMrzCaptureEngine
import com.impactflowlabs.cardkeeper.capture.IcaoMrzParser
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.monetization.EntitlementPolicy
import com.impactflowlabs.cardkeeper.monetization.FeatureGate
import com.impactflowlabs.cardkeeper.monetization.SaveOutcome
import com.impactflowlabs.cardkeeper.pack.DocumentFieldDefinition
import com.impactflowlabs.cardkeeper.pack.DocumentTypeDefinition
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.util.VaultWriteLock
import com.impactflowlabs.cardkeeper.util.deleteUnreferencedImages
import com.impactflowlabs.cardkeeper.util.isExpiryDateFieldKey
import com.impactflowlabs.cardkeeper.util.purgeRecordImages
import com.impactflowlabs.cardkeeper.util.referencedImageKeys
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.junit.jupiter.api.Test
import java.io.File

class DynamicDocumentWiringTest {

    private fun sampleDocType(fields: List<DocumentFieldDefinition>): ResolvedDocumentType {
        val definition = DocumentTypeDefinition(
            typeId = "voter_id",
            category = "identity",
            displayName = "Voter ID",
            fields = fields
        )
        return ResolvedDocumentType(
            packId = "in",
            packVersion = "1.0.0",
            qualifiedTypeId = "in:voter_id",
            definition = definition,
            effectiveCaptureModes = definition.captureModes,
            effectiveSupportedScans = definition.supportedScans,
            isDegraded = false
        )
    }

    private class ToggleCardGate(initialCanAdd: Boolean) : FeatureGate {
        var canAdd = initialCanAdd
        override val isPro: StateFlow<Boolean> = MutableStateFlow(false)
        override suspend fun canAddCard(): Boolean = canAdd
        override fun canEnableRegionPack(currentEnabledPackIds: Set<String>, packId: String): Boolean =
            EntitlementPolicy.canEnableRegionPack(false, currentEnabledPackIds, packId)

        override fun canUseSelectivePdfExport(): Boolean = false
        override fun canExportRegions(selectedPackIds: Set<String>): Boolean = selectedPackIds.size <= 1
        override fun canCreateCustomTemplate(currentTemplateCount: Int): Boolean = currentTemplateCount < 3
        override fun canUseFamilyProfiles(existingProfileCount: Int): Boolean = existingProfileCount < 1
    }

    @Test
    fun `standalone dynamic save gate blocks new records and always allows edits`() = runBlocking {
        val gate = ToggleCardGate(initialCanAdd = false)
        var saves = 0

        val blocked = saveDynamicDocumentGated(isNewRecord = true, featureGate = gate) { saves++ }
        assertThat(blocked).isEqualTo(SaveOutcome.PRO_REQUIRED)
        assertThat(saves).isEqualTo(0)

        gate.canAdd = true
        val saved = saveDynamicDocumentGated(isNewRecord = true, featureGate = gate) { saves++ }
        assertThat(saved).isEqualTo(SaveOutcome.SAVED)
        assertThat(saves).isEqualTo(1)

        gate.canAdd = false
        val edited = saveDynamicDocumentGated(isNewRecord = false, featureGate = gate) { saves++ }
        assertThat(edited).isEqualTo(SaveOutcome.SAVED)
        assertThat(saves).isEqualTo(2)
    }

    @Test
    fun `resolveSavedDynamicCategory normalizes new custom cards and preserves missing edit category`() {
        val existingRewards = DocumentRecord(
            id = "doc:custom-1",
            qualifiedTypeId = "custom:card",
            packId = "global",
            category = "rewards",
            displayTitle = "Custom Card",
            fieldsJson = "{}",
            createdAt = 1L,
            updatedAt = 1L
        )

        assertThat(resolveSavedDynamicCategory("custom:card", "finance", emptyMap(), null))
            .isEqualTo("finance")
        assertThat(resolveSavedDynamicCategory("custom:card", "finance", mapOf("category" to "Identity"), null))
            .isEqualTo("identity")
        assertThat(resolveSavedDynamicCategory("custom:card", "finance", emptyMap(), existingRewards))
            .isEqualTo("rewards")
        assertThat(
            resolveSavedDynamicCategory(
                "custom:card",
                "finance",
                mapOf("category" to "Travel"),
                existingRewards
            )
        ).isEqualTo("travel")
        assertThat(
            resolveSavedDynamicCategory(
                "global:credit_card",
                "finance",
                mapOf("category" to "Identity"),
                null
            )
        ).isEqualTo("finance")
    }

    @Test
    fun `extractExpiryEpochMs parses declarative expiry date fields and ignores non-expiry dates`() {
        val docType = sampleDocType(
            listOf(
                DocumentFieldDefinition(key = "dob", label = "DOB", inputType = "date"),
                DocumentFieldDefinition(key = "expiry_date", label = "Expiry Date", inputType = "date")
            )
        )
        val epoch = extractExpiryEpochMs(
            docType = docType,
            fieldValues = mapOf("dob" to "1990-01-01", "expiry_date" to "2030-05-15")
        )
        val expected = LocalDate(2030, 5, 15).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        assertThat(epoch).isEqualTo(expected)

        assertThat(extractExpiryEpochMs(docType, mapOf("dob" to "1990-01-01"))).isNull()
        assertThat(extractExpiryEpochMs(docType, mapOf("expiry_date" to "not-a-date"))).isNull()
    }

    @Test
    fun `extractExpiryEpochMs recognizes common validity aliases for custom templates`() {
        val docType = sampleDocType(
            listOf(DocumentFieldDefinition(key = "valid_until", label = "Valid Until", inputType = "date"))
        )
        val epoch = extractExpiryEpochMs(docType, mapOf("valid_until" to "2030-05-15"))
        val expected = LocalDate(2030, 5, 15).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        assertThat(epoch).isEqualTo(expected)
    }

    @Test
    fun `every bundled pack expiry date field is discovered for reminders`() {
        val packsDir = File("src/main/assets/packs")
        val index = RegionPackParser.parseIndex(File(packsDir, "pack-index.json").readText())
        val expiryFields = mutableListOf<String>()
        index.packs.forEach { entry ->
            val manifest = RegionPackParser.parseManifest(File(packsDir, entry.file).readText())
            manifest.documentTypeFiles.forEach { ref ->
                val definition = RegionPackParser.parseDocumentType(
                    manifest.packId,
                    File(packsDir, ref.file).readText()
                )
                val resolved = ResolvedDocumentType(
                    packId = manifest.packId,
                    packVersion = manifest.version,
                    qualifiedTypeId = definition.qualifiedTypeId(manifest.packId),
                    definition = definition,
                    effectiveCaptureModes = definition.captureModes,
                    effectiveSupportedScans = definition.supportedScans,
                    isDegraded = false
                )
                definition.fields
                    .filter { it.inputType == "date" && isExpiryDateFieldKey(it.key) }
                    .forEach { field ->
                        expiryFields.add("${resolved.qualifiedTypeId}:${field.key}")
                        val epoch = extractExpiryEpochMs(resolved, mapOf(field.key to "2030-05-15"))
                        assertThat(epoch).isNotNull()
                    }
            }
        }
        assertThat(expiryFields).containsAtLeast(
            "global:credit_card:expiry_date",
            "global:passport:date_of_expiry",
            "in:driving_license:expiry_date",
            "us:drivers_license:expiry_date",
            "us:global_entry:expiry_date",
            "us:green_card:expiry_date"
        )
    }

    @Test
    fun `encodeSchemaSnapshot and decodeSchemaSnapshot round-trip cleanly`() {
        val docType = sampleDocType(
            listOf(DocumentFieldDefinition(key = "epic_number", label = "EPIC", sensitive = true))
        )
        val snapshotJson = encodeSchemaSnapshot(docType)
        assertThat(snapshotJson).isNotNull()

        val record = DocumentRecord(
            id = "doc:1",
            qualifiedTypeId = "in:voter_id",
            packId = "in",
            category = "identity",
            displayTitle = "Voter ID",
            fieldsJson = "{}",
            schemaSnapshotJson = snapshotJson,
            createdAt = 1L,
            updatedAt = 1L
        )
        val restored = decodeSchemaSnapshot(record)
        assertThat(restored).isNotNull()
        assertThat(restored!!.qualifiedTypeId).isEqualTo("in:voter_id")
        assertThat(restored.definition.displayName).isEqualTo("Voter ID")
        assertThat(restored.definition.fields.single().sensitive).isTrue()
    }

    @Test
    fun `decodeSchemaSnapshot rejects malformed, mismatched, and invalid-field snapshots`() {
        val base = DocumentRecord(
            id = "doc:1",
            qualifiedTypeId = "in:voter_id",
            packId = "in",
            category = "identity",
            displayTitle = "Voter ID",
            fieldsJson = "{}",
            createdAt = 1L,
            updatedAt = 1L
        )
        assertThat(decodeSchemaSnapshot(base.copy(schemaSnapshotJson = "not json"))).isNull()
        assertThat(
            decodeSchemaSnapshot(
                base.copy(
                    schemaSnapshotJson = """{"typeId":"pan","category":"identity","displayName":"PAN"}"""
                )
            )
        ).isNull()
        assertThat(
            decodeSchemaSnapshot(
                base.copy(
                    schemaSnapshotJson = """{"typeId":"voter_id","category":"other","displayName":"Voter"}"""
                )
            )
        ).isNull()
        assertThat(
            decodeSchemaSnapshot(
                base.copy(
                    schemaSnapshotJson =
                        """{"typeId":"voter_id","category":"identity","displayName":"Voter","fields":[{"key":"epic","label":"EPIC","inputType":"evil"}]}"""
                )
            )
        ).isNull()
        assertThat(
            decodeSchemaSnapshot(
                base.copy(
                    schemaSnapshotJson =
                        """{"typeId":"voter_id","category":"travel","displayName":"Voter"}"""
                )
            )
        ).isNull()
        // extractionSchemaVersion must be >= 1
        assertThat(
            decodeSchemaSnapshot(
                base.copy(
                    schemaSnapshotJson =
                        """{"typeId":"voter_id","category":"identity","displayName":"Voter","extractionSchemaVersion":0}"""
                )
            )
        ).isNull()
        // Duplicate field keys are rejected
        assertThat(
            decodeSchemaSnapshot(
                base.copy(
                    schemaSnapshotJson =
                        """{"typeId":"voter_id","category":"identity","displayName":"Voter","fields":[{"key":"epic","label":"EPIC","inputType":"text"},{"key":"epic","label":"EPIC 2","inputType":"text"}]}"""
                )
            )
        ).isNull()
        // Invalid regex inside extraction pipeline is rejected
        assertThat(
            decodeSchemaSnapshot(
                base.copy(
                    schemaSnapshotJson =
                        """{"typeId":"voter_id","category":"identity","displayName":"Voter","extractions":{"epic":{"steps":[{"op":"regex","pattern":"[unclosed"}]}}}"""
                )
            )
        ).isNull()
        // Unknown pipeline op is rejected
        assertThat(
            decodeSchemaSnapshot(
                base.copy(
                    schemaSnapshotJson =
                        """{"typeId":"voter_id","category":"identity","displayName":"Voter","extractions":{"epic":{"steps":[{"op":"not_a_real_op"}]}}}"""
                )
            )
        ).isNull()
        // Invalid regex in validate/reject_if steps is rejected
        assertThat(
            decodeSchemaSnapshot(
                base.copy(
                    schemaSnapshotJson =
                        """{"typeId":"voter_id","category":"identity","displayName":"Voter","extractions":{"epic":{"steps":[{"op":"validate","rule":"regex","pattern":"("}]}}}"""
                )
            )
        ).isNull()
        assertThat(
            decodeSchemaSnapshot(
                base.copy(
                    schemaSnapshotJson =
                        """{"typeId":"voter_id","category":"identity","displayName":"Voter","extractions":{"epic":{"steps":[{"op":"reject_if","rule":"matches_any","patterns":["*invalid"]}]}}}"""
                )
            )
        ).isNull()
    }

    @Test
    fun `decodeSchemaSnapshot degrades gracefully when snapshot requires a newer schema`() {
        val record = DocumentRecord(
            id = "doc:1",
            qualifiedTypeId = "in:voter_id",
            packId = "in",
            category = "identity",
            displayTitle = "Voter ID",
            fieldsJson = "{}",
            schemaSnapshotJson =
                """{"typeId":"voter_id","category":"identity","displayName":"Voter","extractionSchemaVersion":99}""",
            createdAt = 1L,
            updatedAt = 1L
        )
        val restored = decodeSchemaSnapshot(record)
        assertThat(restored).isNotNull()
        assertThat(restored!!.isDegraded).isTrue()
        assertThat(restored.effectiveCaptureModes).contains("manual")
        assertThat(restored.effectiveSupportedScans).containsExactly("photo")
    }

    @Test
    fun `resolveStructuredScanFields maps AAMVA PDF417 payload onto driver license fields`() {
        val packsDir = File("src/main/assets/packs")
        val definition = RegionPackParser.parseDocumentType(
            "us",
            File(packsDir, "us/drivers_license.json").readText(Charsets.UTF_8)
        )
        val docType = ResolvedDocumentType(
            packId = "us",
            packVersion = "1.0.0",
            qualifiedTypeId = "us:drivers_license",
            definition = definition,
            effectiveCaptureModes = definition.captureModes,
            effectiveSupportedScans = definition.supportedScans,
            isDegraded = false,
            countryCode = "US"
        )
        val router = DocumentCaptureRouter(
            listOf(AamvaPdf417CaptureEngine(), BarcodePassthroughEngine())
        )
        val payload = """
            ANSI 636014080002DL00410288ZC03290015DLDAQD12345678
            DCSDOE
            DACJANE
            DBB05151990
            DBA05152030
            DAG123 MAIN ST
            DAIANYTOWN
            DAJCA
            DCA C
        """.trimIndent()

        val outcome = resolveStructuredScanFields(docType, "pdf417", payload, "PDF417", router)

        assertThat(outcome.rejected).isFalse()
        assertThat(outcome.appliedFields["doc_number"]).isEqualTo("D12345678")
        assertThat(outcome.appliedFields["holder_name"]).isEqualTo("JANE DOE")
        assertThat(outcome.appliedFields["state"]).isEqualTo("CA")
        assertThat(outcome.appliedFields).doesNotContainKey("first_name")

        val invalid = resolveStructuredScanFields(docType, "pdf417", "not-a-license", "PDF417", router)
        assertThat(invalid.rejected).isTrue()
        assertThat(invalid.appliedFields).isEmpty()
    }

    @Test
    fun `resolveFundingDocumentType picks Credit or Debit Card type from scanned funding type`() {
        val packsDir = File("src/main/assets/packs")
        fun resolved(typeId: String): ResolvedDocumentType {
            val definition = RegionPackParser.parseDocumentType(
                "global",
                File(packsDir, "global/$typeId.json").readText(Charsets.UTF_8)
            )
            return ResolvedDocumentType(
                packId = "global",
                packVersion = "1.0.0",
                qualifiedTypeId = "global:$typeId",
                definition = definition,
                effectiveCaptureModes = definition.captureModes,
                effectiveSupportedScans = definition.supportedScans,
                isDegraded = false,
                countryCode = "XX"
            )
        }

        val credit = resolved("credit_card")
        val debit = resolved("debit_card")
        val types = mapOf(credit.qualifiedTypeId to credit, debit.qualifiedTypeId to debit)

        assertThat(
            resolveFundingDocumentType(credit, mapOf("card_funding_type" to "Debit"), types).qualifiedTypeId
        ).isEqualTo("global:debit_card")
        assertThat(
            resolveFundingDocumentType(credit, mapOf("card_funding_type" to "Credit"), types).qualifiedTypeId
        ).isEqualTo("global:credit_card")
        assertThat(resolveFundingDocumentType(credit, emptyMap(), types).qualifiedTypeId)
            .isEqualTo("global:credit_card")
        assertThat(
            resolveFundingDocumentType(debit, mapOf("card_funding_type" to "Debit"), types).qualifiedTypeId
        ).isEqualTo("global:debit_card")
        assertThat(
            resolveFundingDocumentType(debit, mapOf("card_funding_type" to "Credit"), types).qualifiedTypeId
        ).isEqualTo("global:credit_card")
        assertThat(resolveFundingDocumentType(debit, emptyMap(), types).qualifiedTypeId)
            .isEqualTo("global:debit_card")
    }

    @Test
    fun `resolveStructuredScanFields leaves passthrough barcode actions to single-field handling`() {
        val packsDir = File("src/main/assets/packs")
        val definition = RegionPackParser.parseDocumentType(
            "in",
            File(packsDir, "in/voter_id.json").readText(Charsets.UTF_8)
        )
        val docType = ResolvedDocumentType(
            packId = "in",
            packVersion = "1.0.0",
            qualifiedTypeId = "in:voter_id",
            definition = definition,
            effectiveCaptureModes = definition.captureModes,
            effectiveSupportedScans = definition.supportedScans,
            isDegraded = false,
            countryCode = "IN"
        )
        val router = DocumentCaptureRouter(
            listOf(AamvaPdf417CaptureEngine(), BarcodePassthroughEngine())
        )

        val outcome = resolveStructuredScanFields(docType, "barcode", "ABC1234567", "CODE_128", router)

        assertThat(outcome.rejected).isFalse()
        assertThat(outcome.appliedFields).isEmpty()
    }

    @Test
    fun `obsoleteDocumentImagePaths reports only image refs removed by an edit`() {
        val existing = DocumentRecord(
            id = "doc:1",
            qualifiedTypeId = "in:voter_id",
            packId = "in",
            category = "identity",
            displayTitle = "Voter ID",
            fieldsJson = "{}",
            frontImageRef = "/private/front-old.enc",
            backImageRef = "/private/back.enc",
            extraImageRefsJson = DocumentRecord.encodeExtraImageRefs(
                listOf("/private/extra1.enc", "/private/extra2.enc")
            ),
            createdAt = 1L,
            updatedAt = 1L
        )
        val updated = existing.copy(
            frontImageRef = "/private/front-new.enc",
            backImageRef = null,
            extraImageRefsJson = DocumentRecord.encodeExtraImageRefs(listOf("/private/extra2.enc"))
        )
        assertThat(obsoleteDocumentImagePaths(existing, updated)).containsExactly(
            "/private/front-old.enc",
            "/private/back.enc",
            "/private/extra1.enc"
        )
        assertThat(obsoleteDocumentImagePaths(null, updated)).isEmpty()
        assertThat(obsoleteDocumentImagePaths(existing, existing)).isEmpty()
    }

    @Test
    fun `discardUnpersistedSessionImage deletes only unsaved replacement images inside card_images`() {
        val tempDir =
            File(System.getProperty("java.io.tmpdir"), "session-image-cleanup-${System.nanoTime()}").apply { mkdirs() }
        val outsideDir =
            File(System.getProperty("java.io.tmpdir"), "outside-image-cleanup-${System.nanoTime()}").apply { mkdirs() }
        try {
            val persistedFile = File(tempDir, "persisted.enc").apply { writeBytes(byteArrayOf(1)) }
            val replacementFile = File(tempDir, "replacement.enc").apply { writeBytes(byteArrayOf(2)) }
            val sharedFile = File(tempDir, "shared.enc").apply { writeBytes(byteArrayOf(3)) }
            val childFile = File(tempDir, "nested/shared.enc").apply {
                parentFile?.mkdirs()
                writeBytes(byteArrayOf(4))
            }
            val outsideFile = File(outsideDir, "outside.enc").apply { writeBytes(byteArrayOf(5)) }
            val existing = DocumentRecord(
                id = "doc:1",
                qualifiedTypeId = "in:voter_id",
                packId = "in",
                category = "identity",
                displayTitle = "Voter ID",
                fieldsJson = "{}",
                frontImageRef = persistedFile.absolutePath,
                backImageRef = sharedFile.absolutePath,
                extraImageRefsJson = DocumentRecord.encodeExtraImageRefs(listOf(childFile.absolutePath)),
                createdAt = 1L,
                updatedAt = 1L
            )

            discardUnpersistedSessionImage(persistedFile.absolutePath, existing, tempDir)
            discardUnpersistedSessionImage(sharedFile.absolutePath, existing, tempDir)
            discardUnpersistedSessionImage(childFile.absolutePath, existing, tempDir)
            discardUnpersistedSessionImage(replacementFile.absolutePath, existing, tempDir)
            discardUnpersistedSessionImage(outsideFile.absolutePath, existing, tempDir)
            discardUnpersistedSessionImage(File(tempDir, "../outside-image-cleanup").absolutePath, existing, tempDir)

            assertThat(persistedFile.exists()).isTrue()
            assertThat(sharedFile.exists()).isTrue()
            assertThat(childFile.exists()).isTrue()
            assertThat(replacementFile.exists()).isFalse()
            assertThat(outsideFile.exists()).isTrue()
        } finally {
            tempDir.deleteRecursively()
            outsideDir.deleteRecursively()
        }
    }

    @Test
    fun `purgeRecordImages deletes owned images but keeps shared, nested, and outside files`() {
        val tempDir =
            File(System.getProperty("java.io.tmpdir"), "purge-image-cleanup-${System.nanoTime()}").apply { mkdirs() }
        val outsideDir =
            File(System.getProperty("java.io.tmpdir"), "purge-outside-${System.nanoTime()}").apply { mkdirs() }
        try {
            val front = File(tempDir, "front.enc").apply { writeBytes(byteArrayOf(1)) }
            val back = File(tempDir, "back.enc").apply { writeBytes(byteArrayOf(2)) }
            val extra1 = File(tempDir, "extra1.enc").apply { writeBytes(byteArrayOf(3)) }
            val extra2 = File(tempDir, "extra2.enc").apply { writeBytes(byteArrayOf(4)) }
            val shared = File(tempDir, "shared.enc").apply { writeBytes(byteArrayOf(5)) }
            val nested = File(tempDir, "nested/extra.enc").apply {
                parentFile?.mkdirs()
                writeBytes(byteArrayOf(6))
            }
            val outside = File(outsideDir, "outside.enc").apply { writeBytes(byteArrayOf(7)) }
            val records = listOf(
                DocumentRecord(
                    id = "doc:1",
                    qualifiedTypeId = "global:passport",
                    packId = "global",
                    category = "travel",
                    displayTitle = "Passport",
                    fieldsJson = "{}",
                    frontImageRef = front.absolutePath,
                    backImageRef = back.absolutePath,
                    extraImageRefsJson = DocumentRecord.encodeExtraImageRefs(
                        listOf(
                            extra1.absolutePath,
                            extra2.absolutePath,
                            shared.absolutePath,
                            nested.absolutePath,
                            outside.absolutePath
                        )
                    ),
                    createdAt = 1L,
                    updatedAt = 1L
                )
            )
            val remaining = listOf(
                records.single().copy(
                    id = "doc:2",
                    frontImageRef = shared.absolutePath,
                    backImageRef = null,
                    extraImageRefsJson = null
                )
            )
            val deleted = mutableListOf<String>()

            purgeRecordImages(records, tempDir, remaining) { path ->
                deleted.add(path)
                File(path).delete()
            }

            assertThat(deleted).containsExactly(
                front.absolutePath,
                back.absolutePath,
                extra1.absolutePath,
                extra2.absolutePath
            )
            assertThat(front.exists()).isFalse()
            assertThat(back.exists()).isFalse()
            assertThat(extra1.exists()).isFalse()
            assertThat(extra2.exists()).isFalse()
            assertThat(shared.exists()).isTrue()
            assertThat(nested.exists()).isTrue()
            assertThat(outside.exists()).isTrue()
        } finally {
            tempDir.deleteRecursively()
            outsideDir.deleteRecursively()
        }
    }

    @Test
    fun `deleteUnreferencedImages deletes only owned unreferenced files and counts them`() {
        val tempDir =
            File(System.getProperty("java.io.tmpdir"), "delete-unreferenced-${System.nanoTime()}").apply { mkdirs() }
        val outsideDir = File(
            System.getProperty("java.io.tmpdir"),
            "delete-unreferenced-outside-${System.nanoTime()}"
        ).apply { mkdirs() }
        try {
            val orphan = File(tempDir, "orphan.enc").apply { writeBytes(byteArrayOf(1)) }
            val shared = File(tempDir, "shared.enc").apply { writeBytes(byteArrayOf(2)) }
            val nested = File(tempDir, "nested/extra.enc").apply {
                parentFile?.mkdirs()
                writeBytes(byteArrayOf(3))
            }
            val outside = File(outsideDir, "outside.enc").apply { writeBytes(byteArrayOf(4)) }
            val remaining = listOf(
                DocumentRecord(
                    id = "doc:2",
                    qualifiedTypeId = "global:passport",
                    packId = "global",
                    category = "travel",
                    displayTitle = "Passport",
                    fieldsJson = "{}",
                    frontImageRef = shared.absolutePath,
                    createdAt = 1L,
                    updatedAt = 1L
                )
            )
            val referenced = referencedImageKeys(remaining, tempDir)

            val deletedCount = deleteUnreferencedImages(
                listOf(orphan.absolutePath, shared.absolutePath, nested.absolutePath, outside.absolutePath),
                tempDir,
                referenced
            )

            assertThat(deletedCount).isEqualTo(1)
            assertThat(orphan.exists()).isFalse()
            assertThat(shared.exists()).isTrue()
            assertThat(nested.exists()).isTrue()
            assertThat(outside.exists()).isTrue()
        } finally {
            tempDir.deleteRecursively()
            outsideDir.deleteRecursively()
        }
    }

    @Test
    fun `cleanupUnpersistedSessionImages removes orphaned session captures and respects VaultWriteLock`() =
        runBlocking {
            val tempDir = File(
                System.getProperty("java.io.tmpdir"),
                "session-dispose-cleanup-${System.nanoTime()}"
            ).apply { mkdirs() }
            val outsideDir = File(
                System.getProperty("java.io.tmpdir"),
                "session-dispose-outside-${System.nanoTime()}"
            ).apply { mkdirs() }
            try {
                val unsaved = File(tempDir, "unsaved.enc").apply { writeBytes(byteArrayOf(1)) }
                val persisted = File(tempDir, "persisted.enc").apply { writeBytes(byteArrayOf(2)) }
                val outside = File(outsideDir, "outside.enc").apply { writeBytes(byteArrayOf(3)) }
                val lock = VaultWriteLock()
                val lockHeld = CompletableDeferred<Unit>()
                val releaseLock = CompletableDeferred<Unit>()
                val cleanupStarted = CompletableDeferred<Unit>()

                val holder = launch(Dispatchers.Default) {
                    lock.runExclusively {
                        lockHeld.complete(Unit)
                        releaseLock.await()
                    }
                }
                withTimeoutOrNull(2_000) { lockHeld.await() } ?: error("Holder never acquired lock")

                val cleanupJob = launch(Dispatchers.Default) {
                    cleanupUnpersistedSessionImages(
                        sessionPaths = setOf(unsaved.absolutePath, persisted.absolutePath, outside.absolutePath),
                        imageDirectory = tempDir,
                        vaultWriteLock = lock,
                        loadReferencedPaths = {
                            cleanupStarted.complete(Unit)
                            setOf(persisted.absolutePath)
                        }
                    )
                }
                assertThat(withTimeoutOrNull(200) { cleanupStarted.await() }).isNull()
                releaseLock.complete(Unit)
                holder.join()
                cleanupJob.join()

                assertThat(unsaved.exists()).isFalse()
                assertThat(persisted.exists()).isTrue()
                assertThat(outside.exists()).isTrue()
            } finally {
                tempDir.deleteRecursively()
                outsideDir.deleteRecursively()
            }
        }

    @Test
    fun `cleanupUnpersistedSessionImages fails closed when reference loading throws`() = runBlocking {
        val tempDir =
            File(System.getProperty("java.io.tmpdir"), "session-fail-closed-${System.nanoTime()}").apply { mkdirs() }
        try {
            val maybePersisted = File(tempDir, "maybe_persisted.enc").apply { writeBytes(byteArrayOf(7)) }

            val deletedCount = cleanupUnpersistedSessionImages(
                sessionPaths = setOf(maybePersisted.absolutePath),
                imageDirectory = tempDir,
                vaultWriteLock = VaultWriteLock(),
                loadReferencedPaths = { throw IllegalStateException("Transient DB read failure") }
            )

            assertThat(deletedCount).isEqualTo(0)
            assertThat(maybePersisted.exists()).isTrue()
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `cleanupUnpersistedSessionImages rethrows CancellationException`() = runBlocking {
        val tempDir =
            File(System.getProperty("java.io.tmpdir"), "session-cancel-${System.nanoTime()}").apply { mkdirs() }
        try {
            val sessionFile = File(tempDir, "session.enc").apply { writeBytes(byteArrayOf(9)) }
            var cancelled = false
            try {
                cleanupUnpersistedSessionImages(
                    sessionPaths = setOf(sessionFile.absolutePath),
                    imageDirectory = tempDir,
                    loadReferencedPaths = { throw kotlinx.coroutines.CancellationException("cancelled") }
                )
            } catch (_: kotlinx.coroutines.CancellationException) {
                cancelled = true
            }

            assertThat(cancelled).isTrue()
            assertThat(sessionFile.exists()).isTrue()
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `resolveMrzScanFields extracts declared TD3 passport fields when icao_mrz is enabled`() {
        val passportType = RegionPackParser.parseDocumentType(
            "global",
            File("src/main/assets/packs/global/passport.json").readText()
        ).let { def ->
            ResolvedDocumentType(
                packId = "global",
                packVersion = "1.0.0",
                qualifiedTypeId = "global:passport",
                definition = def,
                effectiveCaptureModes = def.captureModes,
                effectiveSupportedScans = def.supportedScans,
                isDegraded = false
            )
        }
        assertThat(supportsMrzCapture(passportType)).isTrue()

        val docRaw = "P1234567<"
        val dobRaw = "900115"
        val expRaw = "350114"
        val syntheticMrz = buildString {
            appendLine("P<UTODOE<<JANE<MARIE<<<<<<<<<<<<<<<<<<<<<<<<")
            append(docRaw)
            append(IcaoMrzParser.computeCheckDigit(docRaw))
            append("UTO")
            append(dobRaw)
            append(IcaoMrzParser.computeCheckDigit(dobRaw))
            append("F")
            append(expRaw)
            append(IcaoMrzParser.computeCheckDigit(expRaw))
            append("<<<<<<<<<<<<<<00")
        }

        val router = DocumentCaptureRouter(engines = listOf(IcaoMrzCaptureEngine()))
        val fields = resolveMrzScanFields(passportType, syntheticMrz, router)

        assertThat(fields["passport_number"]).isEqualTo("P1234567")
        assertThat(fields["country_code"]).isEqualTo("UTO")
        assertThat(fields["surname"]).isEqualTo("DOE")
        assertThat(fields["given_names"]).isEqualTo("JANE MARIE")
        assertThat(fields["nationality"]).isEqualTo("UTO")
        assertThat(fields["dob"]).isEqualTo("1990-01-15")
        assertThat(fields["sex"]).isEqualTo("F")
        assertThat(fields["date_of_expiry"]).isEqualTo("2035-01-14")
    }

    @Test
    fun `resolveMrzScanFields returns empty when icao_mrz is not declared or no MRZ text exists`() {
        val router = DocumentCaptureRouter(engines = listOf(IcaoMrzCaptureEngine()))
        val nonMrzType = sampleDocType(
            listOf(DocumentFieldDefinition(key = "passport_number", label = "Passport Number"))
        )
        assertThat(supportsMrzCapture(nonMrzType)).isFalse()

        val syntheticMrz = "P<UTODOE<<JANE<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<\n" +
                "P1234567<0UTO9001150F3501140<<<<<<<<<<<<<<00"
        assertThat(resolveMrzScanFields(nonMrzType, syntheticMrz, router)).isEmpty()

        val mrzType = ResolvedDocumentType(
            packId = "global",
            packVersion = "1.0.0",
            qualifiedTypeId = "global:passport",
            definition = nonMrzType.definition.copy(captureModes = listOf(CAPTURE_ENGINE_ICAO_MRZ)),
            effectiveCaptureModes = listOf(CAPTURE_ENGINE_ICAO_MRZ),
            effectiveSupportedScans = listOf("photo"),
            isDegraded = false
        )
        assertThat(resolveMrzScanFields(mrzType, "PLAIN TEXT WITHOUT MRZ", router)).isEmpty()
        assertThat(resolveMrzScanFields(mrzType, "   ", router)).isEmpty()
    }

    @Test
    fun `aadhaar pack declares qr scanAction and AadhaarSecureQrCaptureEngine maps to declared keys`() {
        val manifestFile = File("src/main/assets/packs/in.pack.json")
        val aadhaarFile = File("src/main/assets/packs/in/aadhaar.json")
        val manifest = RegionPackParser.parseManifest(manifestFile.readText())
        val definition = RegionPackParser.parseDocumentType("in", aadhaarFile.readText())
        val uidField = definition.fields.first { it.key == "uid" }
        assertThat(uidField.scanAction).isEqualTo("qr")
        assertThat(resolveBarcodeScanMode(uidField.scanAction)).isEqualTo(com.impactflowlabs.cardkeeper.ui.scanner.BarcodeScanMode.QR_CODE)

        val scanner = io.mockk.mockk<com.impactflowlabs.cardkeeper.scanning.AadharQrScanner>()
        io.mockk.every { scanner.parse("SYNTHETIC_QR") } returns com.impactflowlabs.cardkeeper.scanning.AadharQrScanner.AadharQrResult(
            referenceId = "123420240101000000",
            name = "Asha Tester",
            dob = "01-01-1990",
            gender = "F",
            pincode = "560001",
            maskedAadhaar = "XXXXXXXX1234",
            fullAddress = "123 Test Rd, Bengaluru, 560001",
            signatureValid = true,
            signatureVerificationAttempted = true
        )
        io.mockk.every { scanner.isCertificateAvailable() } returns true

        val resolved = ResolvedDocumentType(
            packId = "in",
            packVersion = manifest.version,
            qualifiedTypeId = "in:aadhaar",
            definition = definition,
            effectiveCaptureModes = definition.captureModes,
            effectiveSupportedScans = definition.supportedScans,
            isDegraded = false
        )
        val router = DocumentCaptureRouter(
            engines = listOf(com.impactflowlabs.cardkeeper.scanning.router.AadhaarSecureQrCaptureEngine(scanner))
        )
        val outcome = resolveStructuredScanFields(
            docType = resolved,
            scanAction = uidField.scanAction,
            payload = "SYNTHETIC_QR",
            barcodeFormat = "QR_CODE",
            router = router
        )

        assertThat(outcome.rejected).isFalse()
        assertThat(outcome.appliedFields).containsEntry("holder_name", "Asha Tester")
        assertThat(outcome.appliedFields).containsEntry("dob", "01-01-1990")
        assertThat(outcome.appliedFields).containsEntry("sex", "F")
        assertThat(outcome.appliedFields).containsEntry("address", "123 Test Rd, Bengaluru, 560001")
        assertThat(outcome.appliedFields).containsEntry("pincode", "560001")
    }

    @Test
    fun `resolveMrzScanFields rejects MRZ values that fail field regex validators on EAD cards`() {
        val manifestFile = File("src/main/assets/packs/us.pack.json")
        val eadFile = File("src/main/assets/packs/us/ead_card.json")
        val manifest = RegionPackParser.parseManifest(manifestFile.readText())
        val definition = RegionPackParser.parseDocumentType("us", eadFile.readText())
        val resolved = ResolvedDocumentType(
            packId = "us",
            packVersion = manifest.version,
            qualifiedTypeId = "us:ead_card",
            definition = definition,
            effectiveCaptureModes = definition.captureModes,
            effectiveSupportedScans = definition.supportedScans,
            isDegraded = false
        )

        val docRaw = "123456789"
        val dobRaw = "900515"
        val expRaw = "300515"
        val mrz = buildString {
            appendLine("C1USA${docRaw}${IcaoMrzParser.computeCheckDigit(docRaw)}000000000000000")
            appendLine(
                "${dobRaw}${IcaoMrzParser.computeCheckDigit(dobRaw)}F${expRaw}${
                    IcaoMrzParser.computeCheckDigit(
                        expRaw
                    )
                }IND<<<<<<<<<<<0"
            )
            append("DOE<<JANE<MARIE<<<<<<<<<<<<<<<")
        }

        val router = DocumentCaptureRouter(engines = listOf(IcaoMrzCaptureEngine()))
        val fields = resolveMrzScanFields(resolved, mrz, router)

        assertThat(fields["uscis_number"]).isEqualTo("123456789")
        assertThat(fields).doesNotContainKey("card_number")
        assertThat(fields["full_name"]).isEqualTo("JANE MARIE DOE")
        assertThat(fields["date_of_birth"]).isEqualTo("1990-05-15")
    }

    @Test
    fun `buildDynamicRecordForSave preserves isPinned when editing and defaults false for new records`() {
        val docType = sampleDocType(
            listOf(
                DocumentFieldDefinition(
                    key = "holder_name",
                    label = "Holder Name",
                    displayOrder = 0
                )
            )
        )
        val pinnedExisting = DocumentRecord(
            id = "doc:pinned-1",
            qualifiedTypeId = docType.qualifiedTypeId,
            packId = docType.packId,
            category = "identity",
            displayTitle = "Voter ID",
            fieldsJson = """{"holder_name":"Ada"}""",
            isPinned = true,
            createdAt = 100L,
            updatedAt = 200L
        )

        val edited = buildDynamicRecordForSave(
            targetType = docType,
            existingRecord = pinnedExisting,
            fieldValues = mapOf("holder_name" to "Ada Lovelace"),
            localeTag = "en",
            organizationFolder = "",
            organizationTagsText = "",
            frontImagePath = null,
            backImagePath = null,
            extraImagePaths = emptyList(),
            barcodePayload = null,
            barcodeFormat = null,
            now = 300L
        )
        val created = buildDynamicRecordForSave(
            targetType = docType,
            existingRecord = null,
            fieldValues = mapOf("holder_name" to "Ada Lovelace"),
            localeTag = "en",
            organizationFolder = "",
            organizationTagsText = "",
            frontImagePath = null,
            backImagePath = null,
            extraImagePaths = emptyList(),
            barcodePayload = null,
            barcodeFormat = null,
            now = 300L
        )

        assertThat(edited.isPinned).isTrue()
        assertThat(created.isPinned).isFalse()
    }
}
