package com.impactflowlabs.cardkeeper.pipeline

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Zero-PII synthetic golden test suite for rewards_card, wholesale_club, and gift_card pipelines.
 * Verifies regex extraction, normalizeMap, topological dependency order, and cross-field
 * reject_if hygiene (phone-as-member-number and last-4-as-PIN traps) in :shared (kotlin.test).
 */
class RewardsPackExtractionGoldenTest {

    // --- Rewards & Membership Cards ---

    @Test
    fun rewards_card_extracts_priority_pass_member_number_expiry_and_rejects_support_phone() {
        val sampleOcr = """
            PRIORITY PASS
            MEMBER NO: 7049 8821 3340 1928
            JANE M SAMPLE
            VALID THRU 08/29
            SUPPORT: 1-800-352-2834
        """.trimIndent()

        val program = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b(Priority\\s+Pass|CVS\\s*ExtraCare|Walgreens|Kroger|Giant|Wegmans|Safeway|Publix|Target\\s+Circle|Starbucks|Panera|AMC\\s+Stubs|Regal\\s+Crown|Planet\\s+Fitness|YMCA|Marriott\\s+Bonvoy|Hilton\\s+Honors|World\\s+of\\s+Hyatt|AAA|Public\\s+Library|County\\s+Library|Free\\s+Library)\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("PRIORITY PASS", program)

        val phone = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b((?:1[-.\\s]?)?\\(?[2-9]\\d{2}\\)?[-.\\s]?[2-9]\\d{2}[-.\\s]?\\d{4})\\b",
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("1-800-352-2834", phone)

        val memberNum = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b([A-Z0-9][A-Z0-9 -]{5,23}[0-9])\\b",
                strip = "[ -]",
                caseInsensitive = true,
                minDigits = 6,
                maxDigits = 22,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("7049882133401928", memberNum)

        val extracted = mapOf("linked_phone_number" to phone!!)
        val rejectPhone = PipelineStep.RejectIf(rule = "equals_field", refField = "linked_phone_number")
        assertTrue(RejectIfEvaluator.shouldReject("1-800-352-2834", rejectPhone, extracted))
        assertFalse(RejectIfEvaluator.shouldReject("7049882133401928", rejectPhone, extracted))

        val expiry = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                patterns = listOf(
                    "\\b((?:0[1-9]|1[0-2])[/-](?:0[1-9]|[12]\\d|3[01])[/-]\\d{2,4})\\b",
                    "\\b((?:0[1-9]|1[0-2])[/-](?:20)?\\d{2})\\b"
                ),
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("08/29", expiry)
    }

    @Test
    fun rewards_card_extracts_library_card_program_and_barcode_number() {
        val sampleOcr = """
            CHESTER COUNTY LIBRARY
            LIBRARY CARD # 21894005671234
            EXPIRES 12/31/2028
        """.trimIndent()

        val program = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b(Priority\\s+Pass|CVS\\s*ExtraCare|Walgreens|Kroger|Giant|Wegmans|Safeway|Publix|Target\\s+Circle|Starbucks|Panera|AMC\\s+Stubs|Regal\\s+Crown|Planet\\s+Fitness|YMCA|Marriott\\s+Bonvoy|Hilton\\s+Honors|World\\s+of\\s+Hyatt|AAA|Public\\s+Library|County\\s+Library|Free\\s+Library)\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("COUNTY LIBRARY", program)

        val cardNo = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b([A-Z0-9][A-Z0-9 -]{5,23}[0-9])\\b",
                strip = "[ -]",
                caseInsensitive = true,
                minDigits = 6,
                maxDigits = 22,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("21894005671234", cardNo)
    }

    // --- Wholesale Clubs ---

    @Test
    fun wholesale_club_extracts_costco_membership_number_and_executive_tier() {
        val sampleOcr = """
            COSTCO WHOLESALE
            EXECUTIVE MEMBER
            MEMBERSHIP # 1118 4502 9931
            EXP 11/2027
        """.trimIndent()

        val club = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b(Costco(?:\\s+Wholesale)?|BJ'?s(?:\\s+Wholesale\\s+Club)?|Sam'?s\\s+Club)\\b",
                caseInsensitive = true,
                captureGroup = 1,
                normalizeMap = mapOf(
                    "COSTCO" to "Costco",
                    "COSTCO WHOLESALE" to "Costco",
                    "COSTCOWHOLESALE" to "Costco",
                    "BJS" to "BJ's Wholesale Club",
                    "BJ'S" to "BJ's Wholesale Club",
                    "BJ'S WHOLESALE CLUB" to "BJ's Wholesale Club",
                    "BJSWHOLESALECLUB" to "BJ's Wholesale Club",
                    "SAM'S CLUB" to "Sam's Club",
                    "SAMSCLUB" to "Sam's Club"
                )
            )
        ).firstOrNull()
        assertEquals("Costco", club)

        val membershipNo = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b((?:\\d[\\s-]?){11,17})\\b",
                strip = "[\\s-]",
                minDigits = 11,
                maxDigits = 17,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("111845029931", membershipNo)

        val tier = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b(Executive|Gold\\s+Star|Business|Club\\+|The\\s+Club\\+?\\s+Card|Inner\\s+Circle|Perks\\s+Rewards|Plus)\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("EXECUTIVE", tier)
    }

    @Test
    fun wholesale_club_extracts_bjs_membership_number_and_tier() {
        val sampleOcr = """
            BJ's Wholesale Club
            The Club+ Card
            MEMBER NO: 50421987341
            RENEW 04/15/2027
        """.trimIndent()

        val club = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b(Costco(?:\\s+Wholesale)?|BJ'?s(?:\\s+Wholesale\\s+Club)?|Sam'?s\\s+Club)\\b",
                caseInsensitive = true,
                captureGroup = 1,
                normalizeMap = mapOf(
                    "COSTCO" to "Costco",
                    "COSTCOWHOLESALE" to "Costco",
                    "BJS" to "BJ's Wholesale Club",
                    "BJSWHOLESALECLUB" to "BJ's Wholesale Club",
                    "SAMSCLUB" to "Sam's Club"
                )
            )
        ).firstOrNull()
        assertEquals("BJ's Wholesale Club", club)

        val membershipNo = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b((?:\\d[\\s-]?){11,17})\\b",
                strip = "[\\s-]",
                minDigits = 11,
                maxDigits = 17,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("50421987341", membershipNo)

        val tier = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b(Executive|Gold\\s+Star|Business|Club\\+|The\\s+Club\\+?\\s+Card|Inner\\s+Circle|Perks\\s+Rewards|Plus)\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("The Club+ Card", tier)
    }

    // --- Gift Cards ---

    @Test
    fun gift_card_extracts_merchant_card_number_pin_and_rejects_last_4_suffix_as_pin() {
        val sampleOcr = """
            Target GiftCard
            CARD NUMBER: 0412 8890 1234 5678
            ACCESS CODE: 9402
        """.trimIndent()

        val merchant = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b(Amazon|Target|Walmart|Starbucks|Apple|Best\\s+Buy|Home\\s+Depot|Lowe'?s|Uber(?:\\s+Eats)?|DoorDash|Chipotle|Panera|Nike|Sephora|Ulta|Macy'?s|Nordstrom|Costco|Whole\\s+Foods|Trader\\s+Joe'?s|Chick-fil-A|Dunkin'?|Netflix|Disney|Steam|PlayStation|Xbox|Instacart)\\b",
                caseInsensitive = true,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("Target", merchant)

        val cardNumber = RegexExtractor.extractAll(
            sampleOcr,
            PipelineStep.RegexMatch(
                pattern = "\\b((?:\\d[\\s-]?){12,24})\\b",
                strip = "[\\s-]",
                minDigits = 12,
                maxDigits = 24,
                captureGroup = 1
            )
        ).firstOrNull()
        assertEquals("0412889012345678", cardNumber)

        // Ensure card_number runs before pin in topological dependency order
        val extractions = mapOf(
            "pin" to FieldPipeline(
                steps = listOf(
                    PipelineStep.RejectIf(rule = "equals_suffix", refField = "card_number", length = 4),
                    PipelineStep.RejectIf(rule = "equals_field", refField = "card_number")
                )
            ),
            "card_number" to FieldPipeline(
                steps = listOf(PipelineStep.Ocr(scope = "full"))
            )
        )
        assertEquals(listOf("card_number", "pin"), PipelineDependencySorter.sort(extractions))

        // Last 4 digits ("5678") must be rejected as PIN; real PIN ("9402") must pass
        val extracted = mapOf("card_number" to cardNumber!!)
        val rejectSuffix = PipelineStep.RejectIf(rule = "equals_suffix", refField = "card_number", length = 4)
        assertTrue(RejectIfEvaluator.shouldReject("5678", rejectSuffix, extracted))
        assertFalse(RejectIfEvaluator.shouldReject("9402", rejectSuffix, extracted))
    }
}