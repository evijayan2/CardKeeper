package com.impactflowlabs.cardkeeper.pipeline

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Zero-PII synthetic golden test suite for the 8 Tier 1 & Tier 2 US document pipelines.
 * Verifies regex extraction, format validation, topological dependency order, and
 * cross-field reject_if hygiene in :shared (KMP commonTest / kotlin.test).
 */
class UsPackExtractionGoldenTest {

    // --- Tier 1: Standardized Federal & State IDs ---

    @Test
    fun us_passport_card_extracts_card_number_and_isolates_dob_issue_and_expiry_dates() {
        val sampleOcr = """
            UNITED STATES OF AMERICA
            PASSPORT CARD NO
            C09876543
            SURNAME: DOE
            GIVEN NAMES: JANE MARIE
            DATE OF BIRTH: 04/12/1990
            DATE OF ISSUE: 06/15/2023
            DATE OF EXPIRATION: 06/14/2033
        """.trimIndent()

        val cardNumStep = PipelineStep.RegexMatch(
            pattern = "\\b(C\\d{8})\\b",
            caseInsensitive = true,
            captureGroup = 1
        )
        val cardNum = RegexExtractor.extractAll(sampleOcr, cardNumStep).firstOrNull()
        assertEquals("C09876543", cardNum)
        assertTrue(
            ValidateEvaluator.isValid(
                cardNum!!,
                PipelineStep.Validate(rule = "regex", pattern = "^C\\d{8}$")
            )
        )

        val dateStep = PipelineStep.RegexMatch(
            pattern = "\\b((?:0[1-9]|1[0-2])[/-](?:0[1-9]|[12]\\d|3[01])[/-]\\d{4})\\b",
            captureGroup = 1
        )
        val dates = RegexExtractor.extractAll(sampleOcr, dateStep)
        assertEquals(listOf("04/12/1990", "06/15/2023", "06/14/2033"), dates)

        val extracted = mapOf("date_of_birth" to "04/12/1990", "issue_date" to "06/15/2023")
        val rejectDob = PipelineStep.RejectIf(rule = "equals_field", refField = "date_of_birth")
        val rejectIssue = PipelineStep.RejectIf(rule = "equals_field", refField = "issue_date")

        val expiryCandidates = dates.filterNot {
            RejectIfEvaluator.shouldReject(it, rejectDob, extracted) ||
                    RejectIfEvaluator.shouldReject(it, rejectIssue, extracted)
        }
        assertEquals(listOf("06/14/2033"), expiryCandidates)
    }

    @Test
    fun ead_card_extracts_uscis_number_card_number_and_category_code() {
        val sampleOcr = """
            EMPLOYMENT AUTHORIZATION CARD
            USCIS# 123-456-789
            Card# SRC2390123456
            Category C09
            Date of Birth 08/22/1992
            Valid From 01/10/2025
            Card Expires 01/09/2027
        """.trimIndent()

        val uscis = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b(\\d{3}[-\\s]?\\d{3}[-\\s]?\\d{3})\\b",
                strip = "[\\s-]",
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("123456789", uscis)

        val cardNum = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b([A-Z]{3}\\d{10})\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("SRC2390123456", cardNum)

        val category = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b([A-Z]\\d{2}[A-Z]?)\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("C09", category)
    }

    @Test
    fun state_id_extracts_alphanumeric_id_number_and_enforces_topological_date_order() {
        val sampleOcr = """
            COMMONWEALTH OF PENNSYLVANIA
            IDENTIFICATION CARD
            ID NO 12-345-678
            DOB 03/19/1988
            ISS 05/01/2024
            EXP 03/20/2028
        """.trimIndent()

        val idNum = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b([A-Z0-9-]{6,16})\\b",
                caseInsensitive = true,
                minDigits = 4,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("12-345-678", idNum)

        val extractions = mapOf(
            "expiry_date" to FieldPipeline(
                steps = listOf(
                    PipelineStep.RejectIf(rule = "equals_field", refField = "date_of_birth"),
                    PipelineStep.RejectIf(rule = "equals_field", refField = "issue_date")
                )
            ),
            "issue_date" to FieldPipeline(
                steps = listOf(
                    PipelineStep.RejectIf(rule = "equals_field", refField = "date_of_birth")
                )
            ),
            "date_of_birth" to FieldPipeline(
                steps = listOf(PipelineStep.Ocr(scope = "full"))
            )
        )
        assertEquals(
            listOf("date_of_birth", "issue_date", "expiry_date"),
            PipelineDependencySorter.sort(extractions)
        )
    }

    @Test
    fun medicare_card_validates_strict_11_char_mbi_and_rejects_forbidden_letters() {
        val sampleOcr = """
            MEDICARE HEALTH INSURANCE
            Name: JOHN A SAMPLE
            Medicare Number
            1EG4-TE5-MK72
            HOSPITAL (PART A) 07/01/2024
            MEDICAL (PART B) 07/01/2024
        """.trimIndent()

        val mbiRegex = PipelineStep.RegexMatch(
            pattern = "\\b([1-9][AC-HJKMNP-RT-Y][AC-HJKMNP-RT-Y0-9]\\d[-\\s]?[AC-HJKMNP-RT-Y][AC-HJKMNP-RT-Y0-9]\\d[-\\s]?[AC-HJKMNP-RT-Y]{2}\\d{2})\\b",
            strip = "[\\s-]",
            caseInsensitive = true,
            captureGroup = 1
        )
        val mbi = RegexExtractor.extractAll(sampleOcr, mbiRegex).firstOrNull()
        assertEquals("1EG4TE5MK72", mbi)

        // Forbidden letters (O, S, I, L, B, Z) must NOT match MBI format
        val invalidOcr = "Medicare Number 1OG4-SE5-IK72"
        assertTrue(RegexExtractor.extractAll(invalidOcr, mbiRegex).isEmpty())
    }

    // --- Tier 2: Everyday US Wallet & Healthcare IDs ---

    @Test
    fun auto_insurance_extracts_vin_naic_phone_and_rejects_vin_as_policy_number() {
        val sampleOcr = """
            GEICO INDEMNITY COMPANY
            NAIC 22055
            POLICY NUMBER: 4198-72-3310
            VIN: 1HGCM82633A004352
            EFFECTIVE: 01/01/2026
            EXPIRATION: 07/01/2026
            24/7 CLAIMS: 1-800-841-3000
        """.trimIndent()

        val vin = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b([A-HJ-NPR-Z0-9]{17})\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("1HGCM82633A004352", vin)

        // Ensure reject_if blocks VIN from being accepted as policy_number
        val extracted = mapOf("vin" to vin!!)
        val rejectVin = PipelineStep.RejectIf(rule = "equals_field", refField = "vin")
        assertTrue(RejectIfEvaluator.shouldReject("1HGCM82633A004352", rejectVin, extracted))
        assertFalse(RejectIfEvaluator.shouldReject("4198-72-3310", rejectVin, extracted))

        val naic = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(pattern = "\\b(\\d{5})\\b", captureGroup = 1)
        ).firstOrNull()
        assertEquals("22055", naic)

        val phone = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b((?:1[-.\\s]?)?\\(?[2-9]\\d{2}\\)?[-.\\s]?[2-9]\\d{2}[-.\\s]?\\d{4})\\b",
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("1-800-841-3000", phone)
    }

    @Test
    fun veteran_id_extracts_member_id_and_branch_of_service() {
        val sampleOcr = """
            DEPARTMENT OF VETERANS AFFAIRS
            VETERAN HEALTH IDENTIFICATION CARD
            MEMBER ID: 9876543210
            BRANCH: AIR FORCE
            EXPIRES: 11/15/2031
        """.trimIndent()

        val memberId = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(pattern = "\\b(\\d{9,10})\\b", captureGroup = 1)
        ).firstOrNull()
        assertEquals("9876543210", memberId)

        val branch = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b(ARMY|NAVY|AIR FORCE|MARINE CORPS|COAST GUARD|SPACE FORCE)\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("AIR FORCE", branch)
    }

    @Test
    fun dental_vision_insurance_extracts_carrier_and_rejects_member_id_as_group_number() {
        val sampleOcr = """
            Delta Dental PPO
            SUBSCRIBER ID: DD90482716
            GROUP NO: GRP-77421
            MEMBER SERVICES: 800-555-0199
        """.trimIndent()

        val provider = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b(Delta Dental|VSP|EyeMed|MetLife|Cigna|Aetna|Guardian|Humana|Davis Vision|UnitedHealthcare)\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("Delta Dental", provider)

        val extracted = mapOf("member_id" to "DD90482716")
        val rejectMemberId = PipelineStep.RejectIf(rule = "equals_field", refField = "member_id")
        assertTrue(RejectIfEvaluator.shouldReject("DD90482716", rejectMemberId, extracted))
        assertFalse(RejectIfEvaluator.shouldReject("GRP-77421", rejectMemberId, extracted))
    }

    @Test
    fun student_id_extracts_institution_name_student_id_and_expiration_date() {
        val sampleOcr = """
            PENNSYLVANIA STATE UNIVERSITY
            CAMPUS ID: A90451238
            ALEXANDER TAYLOR
            VALID THRU 05/31/2028
        """.trimIndent()

        val institution = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b([A-Za-z&.'\\s]{3,45}(?:UNIVERSITY|COLLEGE|INSTITUTE|SCHOOL))\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("PENNSYLVANIA STATE UNIVERSITY", institution)

        val studentId = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b([A-Z]?\\d{6,12})\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("A90451238", studentId)

        val expiry = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b((?:0[1-9]|1[0-2])[/-](?:0[1-9]|[12]\\d|3[01])[/-]\\d{2,4})\\b",
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("05/31/2028", expiry)
    }
}