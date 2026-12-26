package com.impactflowlabs.cardkeeper.pipeline

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChecksumValidatorsTest {

    private val defaultCharMap = mapOf(
        "O" to "0",
        "o" to "0",
        "I" to "1",
        "l" to "1",
        "S" to "5",
        "B" to "8"
    )

    private fun syntheticVerhoeffId(payload11: String): String =
        payload11 + VerhoeffValidator.computeCheckDigit(payload11)

    @Test
    fun `verhoeff accepts valid synthetic IDs and rejects invalid check digit or transposition`() {
        val valid = syntheticVerhoeffId("23456789012")
        assertTrue(VerhoeffValidator.isValid(valid))

        // Flip check digit
        val wrongLast = valid.dropLast(1) + if (valid.last() == '0') '1' else '0'
        assertFalse(VerhoeffValidator.isValid(wrongLast))

        // Swap two adjacent differing digits (Verhoeff catches all adjacent transpositions)
        val swapped = valid.substring(0, 2) + valid[3] + valid[2] + valid.substring(4)
        assertFalse(VerhoeffValidator.isValid(swapped))

        assertFalse(VerhoeffValidator.isValid("2"))
        assertFalse(VerhoeffValidator.isValid("23456789012A"))
        assertFalse(VerhoeffValidator.isValid(""))
    }

    @Test
    fun `ocrRepair recovers single and double substitutions only when checksum passes`() {
        val valid = syntheticVerhoeffId("23456789012")
        val noisyOne = valid.replaceFirst('0', 'O')
        val repairedOne = OcrRepairEngine.repairAndValidate(
            rawCandidate = noisyOne,
            config = OcrRepairConfig(enabled = true, maxEdits = 1, charMap = defaultCharMap),
            validator = VerhoeffValidator::isValid
        )
        assertEquals(valid, repairedOne)

        // Two confusable chars: '5' -> 'S', '8' -> 'B'
        val base = syntheticVerhoeffId("25891234670")
        val noisyTwo = base.replaceFirst('5', 'S').replaceFirst('8', 'B')
        // maxEdits = 1 must reject because 2 edits are needed
        assertNull(
            OcrRepairEngine.repairAndValidate(
                rawCandidate = noisyTwo,
                config = OcrRepairConfig(enabled = true, maxEdits = 1, charMap = defaultCharMap),
                validator = VerhoeffValidator::isValid
            )
        )
        // maxEdits = 2 must recover the exact valid ID
        assertEquals(
            base,
            OcrRepairEngine.repairAndValidate(
                rawCandidate = noisyTwo,
                config = OcrRepairConfig(enabled = true, maxEdits = 2, charMap = defaultCharMap),
                validator = VerhoeffValidator::isValid
            )
        )
    }

    @Test
    fun `ocrRepair rejects disabled config, invalid repair, excessive confusables, and multi-char map`() {
        val valid = syntheticVerhoeffId("23456789012")
        val noisy = valid.replaceFirst('2', '2') // valid already -> fast path returns as-is
        assertEquals(
            valid,
            OcrRepairEngine.repairAndValidate(
                noisy,
                OcrRepairConfig(enabled = false, charMap = defaultCharMap),
                VerhoeffValidator::isValid
            )
        )

        val broken = (valid.dropLast(1) + if (valid.last() == '0') '1' else '0').replaceFirst('5', 'S')
        assertNull(
            OcrRepairEngine.repairAndValidate(
                broken,
                OcrRepairConfig(enabled = false, charMap = defaultCharMap),
                VerhoeffValidator::isValid
            )
        )
        assertNull(
            OcrRepairEngine.repairAndValidate(
                broken,
                OcrRepairConfig(enabled = true, maxEdits = 2, charMap = defaultCharMap),
                VerhoeffValidator::isValid
            )
        )

        // Over MAX_CONFUSABLE_POSITIONS (8) returns null safely without combinatorial blowup
        assertNull(
            OcrRepairEngine.repairAndValidate(
                "OOOOOOOOOOOO",
                OcrRepairConfig(enabled = true, maxEdits = 2, charMap = defaultCharMap),
                VerhoeffValidator::isValid
            )
        )

        assertFailsWith<UnsupportedPipelineException> {
            OcrRepairEngine.parseCharMap(mapOf("OO" to "0"))
        }
    }

    @Test
    fun `validate evaluator supports verhoeff with repair and fails closed on unknown rule`() {
        val valid = syntheticVerhoeffId("23456789012")
        val step = PipelineStep.Validate(
            rule = "verhoeff",
            ocrRepair = OcrRepairConfig(enabled = true, maxEdits = 2, charMap = defaultCharMap)
        )
        assertEquals(valid, ValidateEvaluator.evaluateWithRepair(valid.replaceFirst('5', 'S'), step))
        assertTrue(ValidateEvaluator.isValid(valid, step))

        val unknown = PipelineStep.Validate(rule = "nonexistent_checksum")
        assertFailsWith<UnsupportedPipelineException> {
            ValidateEvaluator.isValid(valid, unknown)
        }
    }

    @Test
    fun `isChecksumRule and ocrRepair gate repair to checksum rules only`() {
        assertTrue(ValidateEvaluator.isChecksumRule("luhn"))
        assertTrue(ValidateEvaluator.isChecksumRule("ABA_ROUTING"))
        assertTrue(ValidateEvaluator.isChecksumRule("verhoeff"))
        assertFalse(ValidateEvaluator.isChecksumRule("regex"))
        assertFalse(ValidateEvaluator.isChecksumRule("length_by_type"))
        assertFalse(ValidateEvaluator.isChecksumRule("text_constraints"))

        val enabledRepair = OcrRepairConfig(enabled = true, maxEdits = 1, charMap = defaultCharMap)
        assertFailsWith<UnsupportedPipelineException> {
            ValidateEvaluator.evaluateWithRepair(
                "Aarav Sharma",
                PipelineStep.Validate(rule = "text_constraints", minWords = 2, ocrRepair = enabledRepair)
            )
        }
        assertFailsWith<UnsupportedPipelineException> {
            ValidateEvaluator.evaluateWithRepair(
                "12O",
                PipelineStep.Validate(rule = "regex", pattern = "\\d{3}", ocrRepair = enabledRepair)
            )
        }
        assertFailsWith<UnsupportedPipelineException> {
            ValidateEvaluator.evaluateWithRepair(
                "12O",
                PipelineStep.Validate(rule = "length_by_type", defaultLength = 3, ocrRepair = enabledRepair)
            )
        }

        val disabledRepair = OcrRepairConfig(enabled = false, maxEdits = 1, charMap = defaultCharMap)
        assertTrue(
            ValidateEvaluator.isValid(
                "Aarav Sharma",
                PipelineStep.Validate(rule = "text_constraints", minWords = 2, ocrRepair = disabledRepair)
            )
        )
    }

    @Test
    fun `validate verhoeff enforces default minimum length and honors explicit min and max length`() {
        val shortValid = "2" + VerhoeffValidator.computeCheckDigit("2")
        assertTrue(VerhoeffValidator.isValid(shortValid))
        assertFalse(ValidateEvaluator.isValid(shortValid, PipelineStep.Validate(rule = "verhoeff")))
        assertTrue(ValidateEvaluator.isValid(shortValid, PipelineStep.Validate(rule = "verhoeff", minLength = 2, maxLength = 4)))

        val twelveDigitValid = syntheticVerhoeffId("23456789012")
        assertTrue(ValidateEvaluator.isValid(twelveDigitValid, PipelineStep.Validate(rule = "verhoeff")))
        assertFalse(ValidateEvaluator.isValid(twelveDigitValid, PipelineStep.Validate(rule = "verhoeff", maxLength = 11)))
    }
}
