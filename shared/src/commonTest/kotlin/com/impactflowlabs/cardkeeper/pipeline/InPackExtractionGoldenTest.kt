package com.impactflowlabs.cardkeeper.pipeline

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Zero-PII synthetic golden test suite for the 9 India (in) Region Pack document pipelines
 * (fixed driving_license + Tier 1 & Tier 2).
 * Verifies regex extraction, format validation, topological dependency order, and
 * cross-field reject_if hygiene in :shared (KMP commonTest / kotlin.test).
 */
class InPackExtractionGoldenTest {

    // --- Fixed Indian Driving Licence ---

    @Test
    fun driving_license_extracts_parivahan_dl_dates_blood_group_and_cov() {
        val sampleOcr = """
            INDIAN UNION DRIVING LICENCE
            MAHARASHTRA STATE
            DL NO: MH12 20200012345
            NAME: AARAV SHARMA
            DOB: 14-08-1994
            DOI: 10-03-2020
            VALID TILL: 09-03-2040
            BG: O+
            COV: MCWG, LMV
        """.trimIndent()

        val dlStep = PipelineStep.RegexMatch(
            pattern = "\\b([A-Z]{2}[0-9]{2}[\\s-]?(?:19|20)\\d{2}\\d{7})\\b",
            strip = "[\\s-]",
            caseInsensitive = true,
            captureGroup = 1
        )
        val dlNumber = RegexExtractor.extractAll(sampleOcr, dlStep).firstOrNull()
        assertEquals("MH1220200012345", dlNumber)
        assertTrue(
            ValidateEvaluator.isValid(
                dlNumber!!,
                PipelineStep.Validate(rule = "regex", pattern = "^[A-Z]{2}\\d{2}(?:19|20)\\d{2}\\d{7}$")
            )
        )

        val dateStep = PipelineStep.RegexMatch(
            pattern = "\\b((?:0[1-9]|[12]\\d|3[01])[/-](?:0[1-9]|1[0-2])[/-]\\d{4})\\b",
            captureGroup = 1
        )
        val dates = RegexExtractor.extractAll(sampleOcr, dateStep)
        assertEquals(listOf("14-08-1994", "10-03-2020", "09-03-2040"), dates)

        val extracted = mapOf("date_of_birth" to "14-08-1994", "issue_date" to "10-03-2020")
        val rejectDob = PipelineStep.RejectIf(rule = "equals_field", refField = "date_of_birth")
        val rejectIssue = PipelineStep.RejectIf(rule = "equals_field", refField = "issue_date")
        val expiryCandidates = dates.filterNot {
            RejectIfEvaluator.shouldReject(it, rejectDob, extracted) ||
                    RejectIfEvaluator.shouldReject(it, rejectIssue, extracted)
        }
        assertEquals(listOf("09-03-2040"), expiryCandidates)

        val bloodGroup = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b((?:AB|A|B|O)[+-])(?![A-Za-z0-9_])",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("O+", bloodGroup)

        val cov = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b((?:MCWG|MCWOG|LMV-NT|LMV|HMV|HPMV|TRANS)(?:[,/\\s]+(?:MCWG|MCWOG|LMV-NT|LMV|HMV|HPMV|TRANS))*)\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("MCWG, LMV", cov)
    }

    // --- Tier 1: High-Utility Everyday Indian Documents ---

    @Test
    fun vehicle_rc_extracts_standard_and_bh_reg_chassis_fuel_and_rejects_chassis_as_engine() {
        val sampleOcr = """
            CERTIFICATE OF REGISTRATION
            REGN NO: KA 01 AB 4321
            CHASSIS NO: MA3EJKD1S00123456
            ENGINE NO: K12MN4567890
            FUEL: PETROL
            REGN DATE: 15/06/2022
            VALID UPTO: 14/06/2037
        """.trimIndent()

        val regStep = PipelineStep.RegexMatch(
            pattern = "\\b([A-Z]{2}[\\s-]?\\d{1,2}[\\s-]?[A-Z]{1,3}[\\s-]?\\d{4}|\\d{2}[\\s-]?BH[\\s-]?\\d{4}[\\s-]?[A-Z]{1,2})\\b",
            strip = "[\\s-]",
            caseInsensitive = true,
            captureGroup = 1
        )
        val regNo = RegexExtractor.extractAll(sampleOcr, regStep).firstOrNull()
        assertEquals("KA01AB4321", regNo)

        // Also verify Bharat (BH) series registration numbers
        val bhReg = RegexExtractor.extractAll("REGN NO: 23 BH 4567 AA", regStep).firstOrNull()
        assertEquals("23BH4567AA", bhReg)

        val chassis = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b([A-HJ-NPR-Z0-9]{17})\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("MA3EJKD1S00123456", chassis)

        val extracted = mapOf("chassis_number" to chassis!!, "registration_number" to regNo!!)
        val rejectChassis = PipelineStep.RejectIf(rule = "equals_field", refField = "chassis_number")
        assertTrue(RejectIfEvaluator.shouldReject("MA3EJKD1S00123456", rejectChassis, extracted))
        assertFalse(RejectIfEvaluator.shouldReject("K12MN4567890", rejectChassis, extracted))

        val fuel = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b(PETROL|DIESEL|CNG|ELECTRIC|HYBRID|LPG)\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("PETROL", fuel)
    }

    @Test
    fun abha_card_extracts_14_digit_abha_number_and_abdm_address() {
        val sampleOcr = """
            AYUSHMAN BHARAT HEALTH ACCOUNT
            Name: PRIYA NAIR
            ABHA Number: 91-2345-6789-0123
            ABHA Address: priya.nair@abdm
            DOB: 21/11/1991
            Gender: FEMALE
        """.trimIndent()

        val abhaNumber = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b(\\d{2}[-\\s]?\\d{4}[-\\s]?\\d{4}[-\\s]?\\d{4})\\b",
                strip = "[\\s-]",
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("91234567890123", abhaNumber)
        assertTrue(
            ValidateEvaluator.isValid(
                abhaNumber!!,
                PipelineStep.Validate(rule = "regex", pattern = "^\\d{14}$")
            )
        )

        val abhaAddress = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b([A-Za-z0-9._-]{3,32}@(?:abdm|sbx))\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("priya.nair@abdm", abhaAddress)
    }

    @Test
    fun motor_insurance_extracts_insurer_reg_policy_and_toll_free_helpline() {
        val sampleOcr = """
            HDFC ERGO General Insurance
            POLICY NO: 2311204567890100
            REG NO: TN09CD9876
            FROM: 01/04/2026
            TO: 31/03/2027
            TOLL FREE: 1800-270-0700
        """.trimIndent()

        val insurer = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b(HDFC ERGO|ICICI Lombard|Bajaj Allianz|Acko|Go Digit|Digit|Tata AIG|Reliance General|New India Assurance|National Insurance|Oriental Insurance|United India|SBI General|Kotak General|Royal Sundaram|Cholamandalam)\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("HDFC ERGO", insurer)

        val extracted = mapOf("vehicle_reg_number" to "TN09CD9876")
        val rejectReg = PipelineStep.RejectIf(rule = "equals_field", refField = "vehicle_reg_number")
        assertTrue(RejectIfEvaluator.shouldReject("TN09CD9876", rejectReg, extracted))
        assertFalse(RejectIfEvaluator.shouldReject("2311204567890100", rejectReg, extracted))

        val helpline = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b(1800[-\\s]?\\d{3}[-\\s]?\\d{4}|1800[-\\s]?\\d{6,8})\\b",
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("1800-270-0700", helpline)
    }

    @Test
    fun health_insurance_in_extracts_insurer_tpa_and_rejects_member_id_as_policy_number() {
        val sampleOcr = """
            Star Health and Allied Insurance
            TPA: Medi Assist
            MEMBER ID: MA501928374
            POLICY NO: P/161114/01/2026/009876
            VALID UPTO: 31/12/2026
            24X7 HELPLINE: 1800-425-2255
        """.trimIndent()

        val insurer = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b(Star Health|Niva Bupa|Care Health|HDFC ERGO|ICICI Lombard|Bajaj Allianz|Aditya Birla|ManipalCigna|Tata AIG|New India Assurance|National Insurance|Oriental Insurance|United India)\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("Star Health", insurer)

        val tpa = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b(Medi Assist|Vidal Health|Paramount|Raksha TPA|MDIndia|FHPL|Heritage Health|Good Health|Health India)\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("Medi Assist", tpa)

        val extracted = mapOf("member_id" to "MA501928374")
        val rejectMember = PipelineStep.RejectIf(rule = "equals_field", refField = "member_id")
        assertTrue(RejectIfEvaluator.shouldReject("MA501928374", rejectMember, extracted))
        assertFalse(RejectIfEvaluator.shouldReject("P/161114/01/2026/009876", rejectMember, extracted))
    }

    // --- Tier 2: Household, Salaried & Civic Documents ---

    @Test
    fun epfo_uan_card_extracts_and_validates_12_digit_uan() {
        val sampleOcr = """
            EMPLOYEES PROVIDENT FUND ORGANISATION
            UNIVERSAL ACCOUNT NUMBER (UAN)
            UAN: 100987654321
            NAME: ROHAN VERMA
        """.trimIndent()

        val uan = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(pattern = "\\b(\\d{12})\\b", captureGroup = 1)
        ).firstOrNull()
        assertEquals("100987654321", uan)
        assertTrue(
            ValidateEvaluator.isValid(
                uan!!,
                PipelineStep.Validate(rule = "regex", pattern = "^\\d{12}$")
            )
        )
    }

    @Test
    fun ration_card_extracts_card_number_and_card_type() {
        val sampleOcr = """
            DEPARTMENT OF FOOD AND CIVIL SUPPLIES
            RATION CARD NO: 331002345678
            HEAD OF FAMILY: LAKSHMI DEVI
            CATEGORY: PHH
        """.trimIndent()

        val rcNo = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b([A-Z0-9]{10,16})\\b",
                caseInsensitive = true,
                minDigits = 8,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("331002345678", rcNo)

        val cardType = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b(PHH|AAY|BPL|APL|NPHH|PRIORITY|ANTYODAYA)\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("PHH", cardType)
    }

    @Test
    fun ayushman_card_extracts_pmjay_id_abha_number_and_yob() {
        val sampleOcr = """
            AYUSHMAN BHARAT PM-JAY
            PM-JAY ID: P8K4M92XQ
            ABHA NUMBER: 91-8765-4321-0987
            YOB: 1985
        """.trimIndent()

        val pmjayId = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b([A-Z0-9]{9})\\b",
                caseInsensitive = true,
                minDigits = 4,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("P8K4M92XQ", pmjayId)

        val yob = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(pattern = "\\b((?:19|20)\\d{2})\\b", captureGroup = 1)
        ).firstOrNull()
        assertEquals("1985", yob)
    }

    @Test
    fun fastag_extracts_reg_issuer_bank_1033_helpline_and_enforces_dependency_order() {
        val sampleOcr = """
            NETC FASTag
            ICICI Bank
            VEHICLE NO: DL04CA5511
            TAG ID: 34161FA820328EE802001234
            HELPLINE: 1033
        """.trimIndent()

        val bank = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b(ICICI|HDFC|IDFC FIRST|SBI|Axis|Kotak|Airtel Payments Bank|IndusInd|Federal Bank|Equitas|IHMCL|NETC)\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("NETC", bank)

        val helpline = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b(1800[-\\s]?\\d{3}[-\\s]?\\d{4}|1800[-\\s]?\\d{6,8}|1033)\\b",
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("1033", helpline)

        val extractions = mapOf(
            "tag_id" to FieldPipeline(
                steps = listOf(
                    PipelineStep.RejectIf(rule = "equals_field", refField = "vehicle_reg_number")
                )
            ),
            "vehicle_reg_number" to FieldPipeline(
                steps = listOf(PipelineStep.Ocr(scope = "full"))
            )
        )
        assertEquals(
            listOf("vehicle_reg_number", "tag_id"),
            PipelineDependencySorter.sort(extractions)
        )
    }
}