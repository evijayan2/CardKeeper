# **Kards: Global ID & Passport OCR Validation Guide**

> **Schema Alignment Note (Wave 2 Core — `#60`/`#62`/`#61`):** The canonical pack format in this repo is defined by [document-type.schema.json](schemas/document-type.schema.json) (`typeId`, `displayName`, `fields[].key`, integer `CURRENT_SCHEMA_VERSION = 2`, `additionalProperties: false`). Unknown `validate.rule` values **fail closed** by throwing `UnsupportedPipelineException`. Wave 2 implements `verhoeff`, bounded checksum-gated `ocrRepair`, `OcrLineBox`, and `anchor_score` (Latin/English keywords while ML Kit uses `TextRecognizerOptions.DEFAULT_OPTIONS`). Extra checksums (`damm`, `es_dni_mod23`, `br_cpf_mod11`, `mod97`), ReDoS linting/timeouts (`#42`), community registry CI (`#52`), and weekly upstream monitoring (`#56`) are scheduled for Waves 3–4.

# **1\. Executive Summary & Pipeline Architecture**

Kards already handles machine-readable standards offline via ICAO 9303 MRZ parsing (passports and modern ID cards) and AAMVA PDF417 barcode scanning (US/Canada driver's licenses). For visual-inspection-zone (VIZ) documents that rely on ML Kit OCR and regex extraction inside CardTextAnalyzer.kt, raw regex alone produces false positives on noisy captures and requires ongoing manual maintenance as countries change document formats.

This guide outlines a three-layer offline architecture for Kards JSON region packs:

* **Curated Open-Source Rule Sourcing:** Pull format specifications, check-digit algorithms, and localized anchor keywords from maintained open-source and official registries.  
* **Checksum Validation & OCR Self-Healing:** Pair regex matches with deterministic Kotlin checksum validators (Luhn, Verhoeff, Damm, Mod-11, Mod-97) and controlled OCR character-confusion repair.  
* **Spatial Bounding-Box Anchor Scoring:** Use ML Kit Text.Line bounding boxes to verify that a candidate regex match sits spatially adjacent (right-of or below) to a localized field label before auto-filling.

# **2\. Authoritative Sources for Global ID Rules**

Use the following four sources to populate and maintain Kards offline JSON region packs without paying for cloud DLP APIs:

| Source | Primary Value for Kards | Coverage & Highlights |
| :---- | :---- | :---- |
| [python-stdnum](https://github.com/arthurdejong/python-stdnum) | Gold-standard regexes and check-digit math | 100+ countries across national IDs, passports, tax IDs, and VAT numbers. Includes generic implementations of Verhoeff, Damm, Luhn, Luhn mod N, and ISO/IEC 7064 (Mod 11,2; Mod 37,2; Mod 97,10; Mod 11,10; Mod 37,36). |
| [nationid](https://github.com/lu1tr0n/nationid) | Cross-validated specs with confidence tiers | 54 countries (\~145 document codes) across LATAM, Europe, and Asia (including India, Japan, Singapore). Tags every spec with confidence tiers (high, moderate, low, unconfirmed) and supports extracting embedded fields (DOB, gender, region). |
| [EU PRADO](https://www.consilium.europa.eu/prado/en/prado-glossary/prado-glossary.pdf) | Official document layouts & VIZ field labels | European Union Public Register of Authentic Identity and Travel Documents Online. Categorizes documents by standardized codes (A: Passport, B: Identity card, C: Visa, F: Driving licence, H: Residence permit) and shows exact printed labels for building anchor keyword lists. |
| [Microsoft Presidio](https://github.com/microsoft/presidio) | Corroborative context keywords | Its predefined\_recognizers/country\_specific/ directory pairs regex patterns with localized context words (e.g., "Aadhaar", "PAN", "Driver License", "NRIC") that map directly to Kards anchor keywords. |

# **3\. Merged Kards Schema v2.1 Format (Fields \+ Declarative Extraction Pipelines)**

In Kards Schema v2.1, document templates separate **UI / storage / masking metadata** (`fields`) from **declarative extraction pipelines** (`extractions.<fieldId>.steps[]`), with top-level `qualifiedTypeId`, fixed `category` (`finance` \| `identity` \| `travel` \| `rewards`), `captureModes`, and `requiredCapabilities`.

To add global ID checksums, OCR self-healing, and spatial anchor scoring without breaking backward compatibility with Schema v1/v2, extend `PipelineStep` with two clean additions:

* **validate step extensions:** Add `rule` values `"verhoeff"`, `"damm"`, `"es_dni_mod23"`, `"br_cpf_mod11"`, and `"mod97"` alongside existing `"luhn"` and `"regex"`, plus an optional `ocrRepair` block (`enabled`, `maxEdits`, `charMap`) that only accepts character substitutions if the repaired string passes the checksum.  
* **anchor\_score (or position\_filter with region: "near\_anchor") step:** Scores candidate lines by normalized line-height distance to localized keywords (`ABOVE`, `LEFT`, or same line) and combines `regexWeight` \+ `checksumWeight` \+ `anchorWeight` against `minAutoFillScore`.

### **Schema Mapping Summary**

| Kards Schema v2.1 Section | Existing Fields Preserved | New Global ID Validation Additions |
| :---- | :---- | :---- |
| Top-Level Metadata | `schemaVersion: "2.1"`, `packId`, `qualifiedTypeId`, `category`, `cardColorToken`, `captureModes`, `requiredCapabilities` | `sourceRef` (upstream `python-stdnum` / `nationid` / EU PRADO reference) |
| `fields[]` | `fieldId`, `label`, `labels` (i18n), `sensitive`, `maskPattern`, `displayOrder`, `cardFaceSlot`, `inputType`, `quickCopy` | Unchanged (100% compatible with `DocumentRecord` & `schemaSnapshotJson`) |
| `extractions.<fieldId>.steps[]` | `ocr`, `crop`, `threshold`, `position_filter`, `regex`, `bin_lookup`, `validate`, `reject_if`, `fallback` | Extended `validate.rule` checksums \+ `ocrRepair`; `anchor_score` step with localized keywords & confidence threshold |

## **Example A: India Aadhaar (in:aadhaar — Secure QR Primary \+ Verhoeff OCR Fallback)**

```json
{
  "schemaVersion": "2.1",
  "packId": "in",
  "qualifiedTypeId": "in:aadhaar",
  "category": "identity",
  "cardColorToken": "indigo_gov",
  "sourceRef": "python-stdnum:in.aadhaar / nationid:IN_AADHAAR",
  "requiredCapabilities": ["aadhaar_secure_qr", "mlkit_text"],
  "captureModes": ["aadhaar_secure_qr", "mlkit_text"],
  "fields": [
    {
      "fieldId": "aadhaar_number",
      "label": "Aadhaar Number",
      "labels": { "hi": "आधार संख्या" },
      "sensitive": true,
      "maskPattern": "XXXX-XXXX-####",
      "displayOrder": 1,
      "cardFaceSlot": "primary",
      "inputType": "masked_id",
      "quickCopy": true
    }
  ],
  "extractions": {
    "aadhaar_number": {
      "steps": [
        { "op": "ocr", "engine": "mlkit_text", "scope": "full" },
        {
          "op": "regex",
          "pattern": "\\b([2-9][0-9]{3}[\\s-]?[0-9]{4}[\\s-]?[0-9]{4})\\b",
          "strip": "[\\s-]"
        },
        {
          "op": "validate",
          "rule": "verhoeff",
          "ocrRepair": {
            "enabled": true,
            "maxEdits": 2,
            "charMap": { "O": "0", "o": "0", "I": "1", "l": "1", "S": "5", "B": "8" }
          }
        },
        {
          "op": "anchor_score",
          "keywords": ["aadhaar", "uidai", "unique identification", "government of india", "आधार"],
          "preferredDirections": ["ABOVE", "LEFT"],
          "maxDistanceRatio": 2.5,
          "scoring": {
            "regexWeight": 0.30,
            "checksumWeight": 0.45,
            "anchorWeight": 0.25,
            "minAutoFillScore": 0.75
          }
        },
        {
          "op": "reject_if",
          "rule": "matches_any",
          "patterns": ["^1800", "^1947$"]
        }
      ],
      "fallback": {
        "onStepFail": "anchor_score",
        "override": { "stepIndex": 3, "maxDistanceRatio": 4.0 }
      }
    }
  }
}
```

## **Example B: Spain DNI / NIE (es:dni — Mod-23 Letter Table \+ EU PRADO Anchors)**

```json
{
  "schemaVersion": "2.1",
  "packId": "es",
  "qualifiedTypeId": "es:dni",
  "category": "identity",
  "cardColorToken": "blue_eu",
  "sourceRef": "EU PRADO ESP-BO / python-stdnum:es.dni",
  "requiredCapabilities": ["icao_mrz", "mlkit_text"],
  "captureModes": ["icao_mrz", "mlkit_text"],
  "fields": [
    {
      "fieldId": "dni_number",
      "label": "DNI / NIE",
      "labels": { "es": "DNI / NIE" },
      "sensitive": true,
      "maskPattern": "*****####",
      "displayOrder": 1,
      "cardFaceSlot": "primary",
      "inputType": "masked_id",
      "quickCopy": true
    }
  ],
  "extractions": {
    "dni_number": {
      "steps": [
        { "op": "ocr", "engine": "mlkit_text", "scope": "full" },
        {
          "op": "regex",
          "pattern": "\\b([XYZ]?[0-9]{7,8}[\\s-]?[A-HJ-NP-TV-Z])\\b",
          "strip": "[\\s-]"
        },
        {
          "op": "validate",
          "rule": "es_dni_mod23",
          "ocrRepair": {
            "enabled": true,
            "maxEdits": 1,
            "charMap": { "O": "0", "I": "1", "l": "1" }
          }
        },
        {
          "op": "anchor_score",
          "keywords": ["dni", "nie", "num", "documento nacional", "identidad"],
          "preferredDirections": ["LEFT", "ABOVE"],
          "maxDistanceRatio": 1.8,
          "scoring": {
            "regexWeight": 0.30,
            "checksumWeight": 0.50,
            "anchorWeight": 0.20,
            "minAutoFillScore": 0.80
          }
        }
      ]
    }
  }
}
```

## **Example C: Brazil CPF (br:cpf — Dual Mod-11 Check Digits)**

```json
{
  "schemaVersion": "2.1",
  "packId": "br",
  "qualifiedTypeId": "br:cpf",
  "category": "finance",
  "cardColorToken": "emerald_tax",
  "sourceRef": "nationid:BR_CPF / python-stdnum:br.cpf",
  "requiredCapabilities": ["mlkit_text"],
  "captureModes": ["mlkit_text"],
  "fields": [
    {
      "fieldId": "cpf_number",
      "label": "CPF",
      "labels": { "pt": "CPF" },
      "sensitive": true,
      "maskPattern": "***.***.###-##",
      "displayOrder": 1,
      "cardFaceSlot": "primary",
      "inputType": "masked_id",
      "quickCopy": true
    }
  ],
  "extractions": {
    "cpf_number": {
      "steps": [
        { "op": "ocr", "engine": "mlkit_text", "scope": "full" },
        {
          "op": "regex",
          "pattern": "\\b([0-9]{3}\\.?[0-9]{3}\\.?[0-9]{3}-?[0-9]{2})\\b",
          "strip": "[.\\-\\s]"
        },
        { "op": "validate", "rule": "br_cpf_mod11" },
        {
          "op": "anchor_score",
          "keywords": ["cpf", "cadastro de pessoas", "receita federal"],
          "preferredDirections": ["LEFT", "ABOVE"],
          "maxDistanceRatio": 2.0
        }
      ]
    }
  }
}
```

# **4\. KMP :shared Checksum Validator & OCR Self-Healing Implementation**

To preserve Kards' Kotlin Multiplatform (:shared iOS readiness) architecture, place `ChecksumValidator.kt` inside `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/pipeline/` with zero Android SDK imports.

```kotlin
package com.impactflowlabs.cardkeeper.pipeline

object ChecksumValidator {

    fun validate(rule: String?, rawValue: String): Boolean {
        val clean = rawValue.replace(Regex("[\\s.-]"), "").uppercase()
        return when (rule?.lowercase()) {
            null, "", "none" -> true
            "luhn" -> isValidLuhn(clean)
            "verhoeff" -> isValidVerhoeff(clean)
            "es_dni_mod23" -> isValidSpanishDni(clean)
            "br_cpf_mod11" -> isValidBrazilCpf(clean)
            "mod97" -> isValidMod97(clean)
            else -> true
        }
    }

    /** Standard Luhn (Payment cards, Canadian SIN, South African ID) */
    fun isValidLuhn(digits: String): Boolean {
        if (digits.isEmpty() || !digits.all { it.isDigit() }) return false
        var sum = 0
        var alternate = false
        for (i in digits.length - 1 downTo 0) {
            var n = digits[i] - '0'
            if (alternate) {
                n *= 2
                if (n > 9) n -= 9
            }
            sum += n
            alternate = !alternate
        }
        return sum % 10 == 0
    }

    /** Verhoeff algorithm (India Aadhaar, VID) */
    private val dTable = arrayOf(
        intArrayOf(0,1,2,3,4,5,6,7,8,9), intArrayOf(1,2,3,4,0,6,7,8,9,5),
        intArrayOf(2,3,4,0,1,7,8,9,5,6), intArrayOf(3,4,0,1,2,8,9,5,6,7),
        intArrayOf(4,0,1,2,3,9,5,6,7,8), intArrayOf(5,9,8,7,6,0,4,3,2,1),
        intArrayOf(6,5,9,8,7,1,0,4,3,2), intArrayOf(7,6,5,9,8,2,1,0,4,3),
        intArrayOf(8,7,6,5,9,3,2,1,0,4), intArrayOf(9,8,7,6,5,4,3,2,1,0)
    )
    private val pTable = arrayOf(
        intArrayOf(0,1,2,3,4,5,6,7,8,9), intArrayOf(1,5,7,6,2,8,3,0,9,4),
        intArrayOf(5,8,0,3,7,9,6,1,4,2), intArrayOf(8,9,1,6,0,4,3,5,2,7),
        intArrayOf(9,4,5,3,1,2,6,8,7,0), intArrayOf(4,2,8,6,5,7,3,9,0,1),
        intArrayOf(2,7,9,3,8,0,6,4,1,5), intArrayOf(7,0,4,6,9,1,3,2,5,8)
    )

    fun isValidVerhoeff(digits: String): Boolean {
        if (digits.length < 2 || !digits.all { it.isDigit() }) return false
        var c = 0
        val reversed = digits.reversed()
        for (i in reversed.indices) {
            c = dTable[c][pTable[i % 8][reversed[i] - '0']]
        }
        return c == 0
    }

    /** Spain DNI / NIE Mod-23 letter verification */
    fun isValidSpanishDni(value: String): Boolean {
        if (value.length != 9) return false
        val prefix = when (value[0]) {
            'X' -> "0"
            'Y' -> "1"
            'Z' -> "2"
            else -> value[0].toString()
        }
        val numPart = (prefix + value.substring(1, 8)).toIntOrNull() ?: return false
        val letters = "TRWAGMYFPDXBNJZSQVHLCKE"
        return letters[numPart % 23] == value[8]
    }

    /** Brazil CPF Dual Mod-11 verification */
    fun isValidBrazilCpf(digits: String): Boolean {
        if (digits.length != 11 || !digits.all { it.isDigit() }) return false
        if (digits.all { it == digits[0] }) return false
        fun calcDigit(slice: String, startWeight: Int): Int {
            var sum = 0
            for (i in slice.indices) {
                sum += (slice[i] - '0') * (startWeight - i)
            }
            val rem = (sum * 10) % 11
            return if (rem == 10) 0 else rem
        }
        val d1 = calcDigit(digits.substring(0, 9), 10)
        val d2 = calcDigit(digits.substring(0, 10), 11)
        return d1 == (digits[9] - '0') && d2 == (digits[10] - '0')
    }

    /** Generic ISO 7064 Mod 97-10 (IBAN, EU identifiers) */
    fun isValidMod97(value: String): Boolean {
        if (value.isEmpty() || !value.all { it.isDigit() }) return false
        var remainder = 0
        for (ch in value) {
            remainder = (remainder * 10 + (ch - '0')) % 97
        }
        return remainder == 1
    }

    /**
     * Safe OCR self-healing: applies charMap substitutions (up to maxEdits)
     * and only accepts the repaired value if it passes the target checksum.
     */
    fun repairAndValidate(
        rule: String,
        rawCandidate: String,
        charMap: Map<Char, Char>,
        maxEdits: Int = 2
    ): String? {
        if (validate(rule, rawCandidate)) return rawCandidate
        var edits = 0
        val repaired = buildString {
            for (ch in rawCandidate) {
                val mapped = charMap[ch]
                if (mapped != null && mapped != ch && edits < maxEdits) {
                    append(mapped)
                    edits++
                } else {
                    append(ch)
                }
            }
        }
        return if (edits > 0 && validate(rule, repaired)) repaired else null
    }
}
```

# **5\. KMP :shared Spatial Bounding-Box Anchor Scorer**

Keep `SpatialAnchorScorer.kt` platform-agnostic in `:shared` by accepting a lightweight `OcrLineBox` data class (mapped from ML Kit `Text.Line.boundingBox` on Android, or Vision `VNRecognizedTextObservation` on iOS later).

```kotlin
package com.impactflowlabs.cardkeeper.pipeline

import kotlin.math.abs

data class OcrLineBox(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val height: Int get() = (bottom - top).coerceAtLeast(1)
    val centerY: Double get() = (top + bottom) / 2.0
}

object SpatialAnchorScorer {

    fun scoreCandidate(
        candidateLine: OcrLineBox,
        allLines: List<OcrLineBox>,
        anchorKeywords: List<String>,
        maxDistanceRatio: Double = 2.5
    ): Pair<Double, String?> {
        val lineHeight = candidateLine.height.toDouble()
        var bestScore = 0.0
        var bestAnchor: String? = null

        for (line in allLines) {
            val textLower = line.text.lowercase()
            val hitKeyword = anchorKeywords.firstOrNull { textLower.contains(it) } ?: continue

            // Case 1: Same line (e.g., "DNI: 12345678Z")
            if (line === candidateLine) return 1.0 to hitKeyword

            // Case 2: Anchor immediately to the LEFT on the same row
            val isSameRow = abs(line.centerY - candidateLine.centerY) <= lineHeight * 0.8
            val isLeftOf = line.right <= candidateLine.left + (lineHeight * 0.5)

            // Case 3: Anchor immediately ABOVE and X-aligned
            val isAlignedX = abs(line.left - candidateLine.left) <= lineHeight * 3.0
            val isAbove = line.bottom <= candidateLine.top + (lineHeight * 0.5)

            val gap = when {
                isSameRow && isLeftOf -> (candidateLine.left - line.right).coerceAtLeast(0) / lineHeight
                isAlignedX && isAbove -> (candidateLine.top - line.bottom).coerceAtLeast(0) / lineHeight
                else -> Double.MAX_VALUE
            }

            if (gap <= maxDistanceRatio) {
                val score = (1.0 - (gap / maxDistanceRatio)).coerceIn(0.2, 1.0)
                if (score > bestScore) {
                    bestScore = score
                    bestAnchor = hitKeyword
                }
            }
        }
        return bestScore to bestAnchor
    }
}
```

# **6\. Automated Rule Maintenance & Community JSON Governance**

To keep Kards region packs accurate across dozens of countries without manual research overhead:

## **A. Scheduled Upstream Diffing (GitHub Actions)**

Run a weekly GitHub Actions workflow that checks the latest git tags of `arthurdejong/python-stdnum` and `lu1tr0n/nationid`. When a tracked country file changes (e.g., `stdnum/sg/nric.py` or nationid/src/sg/), the workflow automatically opens a GitHub Issue with the upstream diff linked to the corresponding Kards region pack JSON file.

```
name: Upstream ID Rules Monitor
on:
  schedule:
    - cron: '0 9 * * 1' # Every Monday at 09:00 UTC
  workflow_dispatch:

jobs:
  check-upstream:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - name: Check python-stdnum & nationid releases
        run: |
          python3 scripts/check_upstream_id_rules.py \
            --manifest region-packs/upstream-manifest.json \
            --create-issue-on-diff
```

## **B. Community JSON PR Validation Gate**

For community-submitted country templates in the Kards repository, enforce three automated CI checks before merge:

* **JSON Schema Validation:** Verify required fields (`templateId`, `countryCode`, `category`, `fields`, `scoring`) and ensure `checksum` references a supported algorithm in `:shared`'s `ChecksumValidator.kt`.  
* **ReDoS Safety Check:** Run a regex complexity linter (e.g., `recheck` or `safe-regex`) so a community regex cannot freeze `CardTextAnalyzer.kt` / shared pipeline interpreter on-device.  
* **Synthetic Test Fixtures (Zero Real PII):** Require every PR to include a `tests/<templateId>.test.json` file containing at least 3 **mathematically valid synthetic/dummy IDs** (generated via the checksum algorithm) and 3 **invalid negative cases** (e.g., wrong check digit, phone number lookalike) that execute in JUnit against `:shared`'s `ChecksumValidator` and the regex engine.

# **7\. Recommended Implementation Sequence for Kards**

* Add `ChecksumValidator.kt` and `SpatialAnchorScorer.kt` to `shared/commonMain` (pure Kotlin, zero Android imports) with JUnit tests using synthetic IDs.  
* Extend `PipelineStep` in `:shared` `PipelineSchema` to support the new `validate.rule` checksums (`verhoeff`, `es_dni_mod23`, `br_cpf_mod11`, `mod97`), optional `ocrRepair`, and the `anchor_score` step (100% backward-compatible with existing Schema v2/v2.1 JSON assets).  
* Map ML Kit `Text.Line.boundingBox` to `OcrLineBox` inside Android's `CardTextAnalyzer.kt` / `DocumentCaptureRouter` and feed it into the shared pipeline interpreter.  
* Enable the weekly GitHub Actions upstream watcher against `python-stdnum` and `nationid` alongside the existing Wave 4 `kards-community-registry` CI checks (Schema v2.1 \+ ReDoS linter \+ detached SHA-256 `registry-index.json`).

