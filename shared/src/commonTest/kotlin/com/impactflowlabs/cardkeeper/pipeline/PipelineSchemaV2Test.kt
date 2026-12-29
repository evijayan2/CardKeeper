package com.impactflowlabs.cardkeeper.pipeline

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PipelineSchemaV2Test {

    private val binRanges = mapOf(
        "Visa" to listOf("4"),
        "Mastercard" to listOf("51-55", "2221-2720"),
        "Amex" to listOf("34", "37"),
        "Discover" to listOf("6011", "622126-622925", "644-649", "65"),
        "RuPay" to listOf("60", "65", "81", "82", "508"),
        "JCB" to listOf("3528-3589"),
        "Diners" to listOf("300-305", "36", "38-39"),
        "UnionPay" to listOf("62", "81")
    )

    @Test
    fun `longest prefix BIN lookup resolves Discover vs RuPay vs UnionPay overlaps deterministically`() {
        assertEquals("Visa", BinLookupEvaluator.resolve("4532015112830366", binRanges))
        assertEquals("Mastercard", BinLookupEvaluator.resolve("2221001234567890", binRanges))
        assertEquals("Amex", BinLookupEvaluator.resolve("378282246310005", binRanges))
        // 6011 (len 4) beats RuPay 60 (len 2)
        assertEquals("Discover", BinLookupEvaluator.resolve("6011111111111117", binRanges))
        // 622126 (len 6) beats UnionPay 62 (len 2)
        assertEquals("Discover", BinLookupEvaluator.resolve("6221260000000001", binRanges))
        // 6070 matches RuPay 60
        assertEquals("RuPay", BinLookupEvaluator.resolve("6070931234567890", binRanges))
        // 6210 matches UnionPay 62
        assertEquals("UnionPay", BinLookupEvaluator.resolve("6210000000000001", binRanges))
        // 3528 matches JCB
        assertEquals("JCB", BinLookupEvaluator.resolve("3528000000000007", binRanges))
    }

    @Test
    fun `topological sort executes card_number before card_scheme before cvv`() {
        val extractions = mapOf(
            "cvv" to FieldPipeline(
                steps = listOf(
                    PipelineStep.Validate(rule = "length_by_type", refField = "card_scheme", lengths = mapOf("Amex" to 4), defaultLength = 3),
                    PipelineStep.RejectIf(rule = "equals_suffix", refField = "card_number", length = 4)
                )
            ),
            "card_scheme" to FieldPipeline(
                steps = listOf(PipelineStep.BinLookup(refField = "card_number", ranges = binRanges))
            ),
            "card_number" to FieldPipeline(
                steps = listOf(PipelineStep.Ocr(scope = "full"))
            )
        )

        val order = PipelineDependencySorter.sort(extractions)
        assertEquals(listOf("card_number", "card_scheme", "cvv"), order)
    }

    @Test
    fun `length_by_type enforces 4 digits for Amex and 3 digits for Visa`() {
        val validateStep = PipelineStep.Validate(
            rule = "length_by_type",
            refField = "card_scheme",
            lengths = mapOf("Amex" to 4),
            defaultLength = 3
        )

        assertTrue(ValidateEvaluator.isValid("7391", validateStep, mapOf("card_scheme" to "Amex")))
        assertFalse(ValidateEvaluator.isValid("712", validateStep, mapOf("card_scheme" to "Amex")))
        assertTrue(ValidateEvaluator.isValid("712", validateStep, mapOf("card_scheme" to "Visa")))
        assertFalse(ValidateEvaluator.isValid("7391", validateStep, mapOf("card_scheme" to "Visa")))
    }

    @Test
    fun `mixed line with Valid Thru and Security Code extracts 712 without false rejection`() {
        val mixedLine = "Valid Thru 09/30 Security Code 712"
        val regexStep = PipelineStep.RegexMatch(
            patterns = listOf("(?:CVV2?|CVC2?|CID|SECURITY\\s+CODE)[:\\s#]*(\\d{3,4})\\b"),
            caseInsensitive = true,
            captureGroup = 1
        )
        val candidates = RegexExtractor.extractAll(mixedLine, regexStep)
        assertEquals(listOf("712"), candidates)

        val rejectStep = PipelineStep.RejectIf(
            rule = "matches_any",
            patterns = listOf("valid\\s+thru", "security\\s+code")
        )
        // Candidate-level rejection must NOT reject "712"
        assertFalse(RejectIfEvaluator.shouldReject("712", rejectStep, emptyMap()))
    }

    @Test
    fun `handles ALL-CAPS cardholder name, US Bank issuer normalization, and ALL-CAPS corporate name`() {
        val nameStep = PipelineStep.RegexMatch(
            patterns = listOf("^[A-Za-z]+(?:[ '\\.-][A-Za-z]+){1,4}$"),
            caseInsensitive = true
        )
        val nameValidate = PipelineStep.Validate(
            rule = "text_constraints",
            minWords = 2,
            maxWords = 5,
            maxLength = 40,
            noDigits = true
        )
        val extractedNames = RegexExtractor.extractAll("JANE MARIE DOE", nameStep)
        assertEquals(listOf("JANE MARIE DOE"), extractedNames)
        assertTrue(ValidateEvaluator.isValid("JANE MARIE DOE", nameValidate))

        val issuerStep = PipelineStep.RegexMatch(
            patterns = listOf("\\b(?:U\\.?S\\.?\\s*Bank|usbank(?:\\.com)?)\\b"),
            caseInsensitive = true,
            normalizeMap = mapOf("USBANK.COM" to "U.S. Bank", "USBANK" to "U.S. Bank")
        )
        assertEquals(
            listOf("U.S. Bank"),
            RegexExtractor.extractAll("usbank.com | US 800-285-8585", issuerStep)
        )

        val corpStep = PipelineStep.RegexMatch(
            patterns = listOf("\\b[A-Za-z][A-Za-z0-9&'-]*(?:\\s+[A-Za-z][A-Za-z0-9&'-]*){0,4}\\s+(?:Inc\\.?|LLC|Corp\\.?|Ltd\\.?)\\b"),
            caseInsensitive = true
        )
        assertEquals(
            listOf("IMPACTFLOW LABS LLC"),
            RegexExtractor.extractAll("IMPACTFLOW LABS LLC", corpStep)
        )
    }

    @Test
    fun `aba_routing validator verifies standard 9-digit US routing checksum`() {
        assertTrue(AbaRoutingValidator.isValid("021000021"))   // JPMorgan Chase NY
        assertTrue(AbaRoutingValidator.isValid("121000358"))   // Bank of America CA
        assertFalse(AbaRoutingValidator.isValid("021000022"))  // Invalid check digit
        assertFalse(AbaRoutingValidator.isValid("400002015"))  // Indian MICR (not ABA)
        assertFalse(AbaRoutingValidator.isValid("12345678"))   // Too short
        assertFalse(AbaRoutingValidator.isValid("02100002A"))  // Non-digit

        val step = PipelineStep.Validate(rule = "aba_routing")
        assertTrue(ValidateEvaluator.isValid("021000021", step))
        assertFalse(ValidateEvaluator.isValid("021000022", step))
    }

    @Test
    fun `parses anchor_score, ocrRepair, and StepOverride extensions while staying v2 compatible`() {
        val raw = """
            {
              "schemaVersion": 2,
              "extractions": {
                "uid": {
                  "steps": [
                    { "op": "ocr", "engine": "mlkit_text", "scope": "full" },
                    { "op": "regex", "pattern": "\\b([2-9]\\d{11})\\b", "captureGroup": 1 },
                    {
                      "op": "validate",
                      "rule": "verhoeff",
                      "ocrRepair": {
                        "enabled": true,
                        "maxEdits": 2,
                        "charMap": { "O": "0", "I": "1" }
                      }
                    },
                    {
                      "op": "anchor_score",
                      "keywords": ["aadhaar", "uidai"],
                      "preferredDirections": ["ABOVE", "LEFT"],
                      "maxDistanceRatio": 2.5,
                      "scoring": {
                        "regexWeight": 0.30,
                        "checksumWeight": 0.45,
                        "anchorWeight": 0.25,
                        "minAutoFillScore": 0.75
                      }
                    }
                  ],
                  "fallback": {
                    "onStepFail": "anchor_score",
                    "override": {
                      "stepIndex": 3,
                      "maxDistanceRatio": 4.0,
                      "minAutoFillScore": 0.70
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val spec = PipelineJsonParser.parse(raw)
        val pipeline = spec.extractions.getValue("uid")
        val validateStep = pipeline.steps[2] as PipelineStep.Validate
        val anchorStep = pipeline.steps[3] as PipelineStep.AnchorScore
        val override = pipeline.fallback!!.override!!

        assertEquals("verhoeff", validateStep.rule)
        assertTrue(validateStep.ocrRepair!!.enabled)
        assertEquals(2, validateStep.ocrRepair.maxEdits)
        assertEquals(listOf("aadhaar", "uidai"), anchorStep.keywords)
        assertEquals(4.0, override.maxDistanceRatio)
        assertEquals(0.70, override.minAutoFillScore)
    }

    @Test
    fun `rejects invalid anchor_score, ocrRepair, and fallback override at runtime`() {
        fun expectUnsupported(rawJson: String) {
            var threw = false
            try {
                PipelineJsonParser.parse(rawJson)
            } catch (_: UnsupportedPipelineException) {
                threw = true
            }
            assertTrue(threw, "Expected UnsupportedPipelineException for:\n$rawJson")
        }

        // Empty keywords
        expectUnsupported(
            """
            {"schemaVersion":2,"extractions":{"f":{"steps":[{"op":"anchor_score","keywords":[]}]}}}
            """.trimIndent()
        )
        // Invalid direction
        expectUnsupported(
            """
            {"schemaVersion":2,"extractions":{"f":{"steps":[{"op":"anchor_score","keywords":["id"],"preferredDirections":["RIGHT"]}]}}}
            """.trimIndent()
        )
        // Non-positive maxDistanceRatio
        expectUnsupported(
            """
            {"schemaVersion":2,"extractions":{"f":{"steps":[{"op":"anchor_score","keywords":["id"],"maxDistanceRatio":0.0}]}}}
            """.trimIndent()
        )
        // Out-of-range weight
        expectUnsupported(
            """
            {"schemaVersion":2,"extractions":{"f":{"steps":[{"op":"anchor_score","keywords":["id"],"scoring":{"anchorWeight":1.5}}]}}}
            """.trimIndent()
        )
        // ocrRepair on non-checksum rule
        expectUnsupported(
            """
            {"schemaVersion":2,"extractions":{"f":{"steps":[{"op":"validate","rule":"text_constraints","ocrRepair":{"enabled":true,"maxEdits":1,"charMap":{"O":"0"}}}]}}}
            """.trimIndent()
        )
        // ocrRepair maxEdits > 2
        expectUnsupported(
            """
            {"schemaVersion":2,"extractions":{"f":{"steps":[{"op":"validate","rule":"verhoeff","ocrRepair":{"enabled":true,"maxEdits":3,"charMap":{"O":"0"}}}]}}}
            """.trimIndent()
        )
        // ocrRepair multi-char charMap entry
        expectUnsupported(
            """
            {"schemaVersion":2,"extractions":{"f":{"steps":[{"op":"validate","rule":"verhoeff","ocrRepair":{"enabled":true,"maxEdits":1,"charMap":{"OO":"0"}}}]}}}
            """.trimIndent()
        )
        // override stepIndex out of bounds
        expectUnsupported(
            """
            {"schemaVersion":2,"extractions":{"f":{"steps":[{"op":"ocr","scope":"full"}],"fallback":{"onStepFail":"ocr","override":{"stepIndex":2,"paddingPx":4}}}}}
            """.trimIndent()
        )
        // override targets unsupported op
        expectUnsupported(
            """
            {"schemaVersion":2,"extractions":{"f":{"steps":[{"op":"ocr","scope":"full"}],"fallback":{"onStepFail":"ocr","override":{"stepIndex":0,"paddingPx":4}}}}}
            """.trimIndent()
        )
        // override field mismatch for crop
        expectUnsupported(
            """
            {"schemaVersion":2,"extractions":{"f":{"steps":[{"op":"crop","anchor":"cvv"}],"fallback":{"onStepFail":"crop","override":{"stepIndex":0,"maxDistanceRatio":4.0}}}}}
            """.trimIndent()
        )
        // override invalid value for threshold
        expectUnsupported(
            """
            {"schemaVersion":2,"extractions":{"f":{"steps":[{"op":"threshold","value":180}],"fallback":{"onStepFail":"threshold","override":{"stepIndex":0,"value":300}}}}}
            """.trimIndent()
        )
        // override field mismatch for anchor_score
        expectUnsupported(
            """
            {"schemaVersion":2,"extractions":{"f":{"steps":[{"op":"anchor_score","keywords":["id"]}],"fallback":{"onStepFail":"anchor_score","override":{"stepIndex":0,"paddingPx":8}}}}}
            """.trimIndent()
        )
        // invalid ocr scope and engine
        expectUnsupported(
            """
            {"schemaVersion":2,"extractions":{"f":{"steps":[{"op":"ocr","engine":"mlkit_text","scope":"paragraph"}]}}}
            """.trimIndent()
        )
        expectUnsupported(
            """
            {"schemaVersion":2,"extractions":{"f":{"steps":[{"op":"ocr","engine":"tesseract","scope":"full"}]}}}
            """.trimIndent()
        )
        // valid block scope parses cleanly
        val blockSpec = PipelineJsonParser.parse(
            """
            {"schemaVersion":2,"extractions":{"f":{"steps":[{"op":"ocr","engine":"mlkit_text","scope":"block"}]}}}
            """.trimIndent()
        )
        assertEquals("block", (blockSpec.extractions.getValue("f").steps[0] as PipelineStep.Ocr).scope)
    }
}
