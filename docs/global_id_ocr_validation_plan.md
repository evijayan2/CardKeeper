# Global ID & Passport OCR Validation — Fit Analysis & Implementation Plan

## Goal Description

Evaluate [Kards - Global ID & Passport OCR Validation Guide.md](file:///C:/dev/CardKeeper/docs/Kards%20-%20Global%20ID%20%26%20Passport%20OCR%20Validation%20Guide.md) against the actual Kards (`:shared` + `:app`) codebase and [GitHub Issues #11–#59](https://github.com/evijayan2/CardKeeper/issues), answer how it fits and whether it enables JSON-only development, and propose a minimal, wave-scoped implementation plan.

---

## 1. Strategic Fit, Value & JSON-Only Assessment

### How It Helps Kards
- **Eliminates false positives on numeric IDs:** [in/aadhaar.json](file:///C:/dev/CardKeeper/app/src/main/assets/packs/in/aadhaar.json#L82-L106) currently accepts *any* 12-digit number except `000000000000` (could match tracking/order/phone numbers). Adding `verhoeff` + `reject_if` patterns cuts random-match false positives dramatically.
- **Recovers noisy OCR captures safely:** Checksum-gated `ocrRepair` fixes common glare/font confusions (`O`↔`0`, `I`↔`1`, `S`↔`5`, `B`↔`8`) and *only* accepts a repaired value if the mathematical checksum passes.
- **Replaces brittle position/blacklist heuristics:** `anchor_score` uses ML Kit `Text.Line` bounding boxes (`LEFT` / `ABOVE` / same-line) instead of coarse `upper_portion`/`lower_portion` slicing and large `reject_if` word blacklists (e.g., 17 words in `in/aadhaar.json`).
- **Stays 100% offline, zero-PII, and KMP-ready:** Pure Kotlin validators and spatial scoring live in `shared/src/commonMain` with zero Android imports, ready for future iOS Vision integration and zero cloud DLP dependency.
- **Lowers rule-research overhead:** Anchoring pack JSONs to `python-stdnum`, `nationid`, EU PRADO, and Microsoft Presidio turns ad-hoc research into repeatable, versioned specs.

### Does It Reduce Complexity & Enable JSON-Only Future Development?

**Yes for ~80% of future document types — no for brand-new primitives.**

| Scenario | JSON-Only? | What's Needed |
| :--- | :--- | :--- |
| New country ID/tax card reusing existing checksum (`luhn`, `verhoeff`, `aba_routing`, etc.) + `anchor_score` + `reject_if` | **Yes** | Add `<packId>/<typeId>.json`, register in `<packId>.pack.json` + `pack-index.json`, run `:app:updatePackChecksums :app:validatePacks`, add synthetic test |
| New card using an existing capture engine (`icao_mrz`, `aamva_pdf417`, `barcode_passthrough`) | **Yes** | Same JSON-only pack workflow |
| Tuning noisy VIZ extraction (padding, anchor words, distance ratio, score weights) | **Yes** | Edit JSON only; no Kotlin change or rebuild of interpreter |
| New checksum algorithm (e.g., `es_dni_mod23`, `br_cpf_mod11`, `mod97`, `damm`, NHS Mod-11) | **No** | One-time pure Kotlin function in `:shared` + allowlist update in `document-type.schema.json` & `gradle/pack-tasks.gradle` |
| New barcode/QR/NFC binary format | **No** | New `CaptureEngine` in `:shared` / `:app` |
| Non-Latin printed labels (e.g., Hindi `"आधार"`, Arabic, CJK, Cyrillic) | **No** | ML Kit currently uses `TextRecognizerOptions.DEFAULT_OPTIONS` (Latin-only); matching non-Latin keywords requires script-specific recognizer or English/transliterated anchors |

**Net complexity impact:** Adds ~250–350 lines of focused, pure-Kotlin logic in `:shared` and ~40 lines of bounding-box tracking in `:app`, which **replaces** growing per-card Kotlin analyzers like [IdentityTextAnalyzer.kt](file:///C:/dev/CardKeeper/app/src/main/java/com/impactflowlabs/cardkeeper/util/IdentityTextAnalyzer.kt) and shrinks JSON `reject_if` lists. Complexity drops steadily as the pack catalog grows from 15 → 50+ types.

---

## 2. Wave Mapping (GitHub Issues #11–#59)

Wave 1 (`#11`–`#18`) and Wave 1.5 (`#19`–`#24`) are **CLOSED**. Wave 2 (`#26`–`#40`, `#58`–`#59`) is **in progress** in the repo.

```mermaid
flowchart LR
    W1["Wave 1 & 1.5 (Closed)\n#11-#24: Pipeline v1/v2,\nCredit Card, Golden Suite"] --> W2["Wave 2 (Active)\n#26-#40, #59:\nChecksum + ocrRepair +\nanchor_score + in:aadhaar"]
    W2 --> W3["Wave 3 (Planned)\n#41-#49:\n#42 ReDoS linter/timeout\n& template import"]
    W3 --> W4["Wave 4 (Planned)\n#50-#57:\n#51 'After Label' preset\n#52 Registry CI gate\n#55 DE pack + EU checksums\n#56 Upstream diff watcher"]
```

| Guide Component | Target Wave | Matching GitHub Issue(s) | Rationale |
| :--- | :--- | :--- | :--- |
| `ChecksumValidators.kt` (`verhoeff` + checksum-gated `ocrRepair`) | **Wave 2** | `#28` (`KARDS-203`), `#29` (`KARDS-204`) | Directly hardens bundled `in:aadhaar` right now |
| `SpatialAnchorScorer.kt` (`OcrLineBox`) + `anchor_score` op + `ExtractionContext` line boxes | **Wave 2** | `#28` (`KARDS-203`), `#29` (`KARDS-204`) | Upgrades VIZ fallback OCR across `in:aadhaar`, `in:pan`, `in:voter_id`, `in:driving_license`, `us:ssn`, `us:health_insurance` |
| Synthetic valid/invalid ID test fixtures for bundled packs | **Wave 2** | `#35` (`KARDS-210`) | Natural fit for multi-country golden regression suite |
| ReDoS static linter + runtime timeout guard | **Wave 3** | `#42` (`KARDS-302`) | Reuse Wave 3's KMP ReDoS linter instead of building two |
| No-code "After Label" smart preset powered by `anchor_score` | **Wave 4** | `#51` (`KARDS-402`) | Direct UI consumer of `anchor_score` JSON step |
| Community JSON PR gate (Schema + ReDoS + synthetic test fixtures + PII scan) | **Wave 4** | `#52` (`KARDS-403`) | Belongs in `kards-community-registry` repo CI |
| Additional country checksums (`damm`, `es_dni_mod23`, `br_cpf_mod11`, `mod97`) | **Wave 4** (or on demand) | `#55` (`KARDS-406`), `#57` (`KARDS-408`) | Author alongside country packs that actually use them (zero dead code) |
| Weekly GitHub Actions upstream monitor (`python-stdnum`, `nationid` → Issue) | **Wave 4** | `#56` (`KARDS-407`) | Feeds OTA region pack updates & layout-change loop |

---

## 3. Critical Codebase vs. Guide Discrepancies

> [!WARNING]
> **Do not copy the guide's sample JSON or Kotlin verbatim.** Six mismatches would break builds, bypass security rules, or silently pass invalid rules:

1. **JSON schema mismatch (`additionalProperties: false`):**
   - Guide examples use `schemaVersion: "2.1"` (string), `packId`, `qualifiedTypeId`, `fieldId`, and `fallback` inside `extractions.<fieldId>`.
   - Actual [RegionPackSchema.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/pack/RegionPackSchema.kt) and [document-type.schema.json](file:///C:/dev/CardKeeper/docs/schemas/document-type.schema.json) use `typeId`, `displayName`, `fields[].key`, integer `CURRENT_SCHEMA_VERSION = 2`, and `PipelineJsonParser` uses `ignoreUnknownKeys = false`.
   - **Fix:** Keep the existing `DocumentTypeDefinition` & `PipelineStep` format. Adding optional step properties (`ocrRepair`) and a new sealed subclass (`@SerialName("anchor_score")`) keeps existing v2 packs 100% compatible.
2. **Fail-open bug in guide's `ChecksumValidator`:**
   - Guide has `else -> true` for unknown rules, violating AGENTS.md §3.1 (unknown/unsupported rules must fail closed).
   - **Fix:** Throw `UnsupportedPipelineException` for unknown `validate.rule` values, matching [ValidateEvaluator](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/pipeline/PipelineValidators.kt#L171-L216).
3. **Runtime entry point & bounding-box loss:**
   - Guide mentions only `CardTextAnalyzer.kt` / `DocumentCaptureRouter`. In reality, `CardTextAnalyzer.kt` is credit-card-only (`global:credit_card`), while all other declarative OCR runs through [DynamicDocumentScanner.kt](file:///C:/dev/CardKeeper/app/src/main/java/com/impactflowlabs/cardkeeper/scanning/DynamicDocumentScanner.kt) (and legacy `IdentityTextAnalyzer.kt`).
   - [ExtractionContext.kt](file:///C:/dev/CardKeeper/app/src/main/java/com/impactflowlabs/cardkeeper/util/pipeline/ExtractionContext.kt) discards bounding boxes when storing `cachedOrderedLines: List<String>`, and [AndroidPipelineInterpreter.kt](file:///C:/dev/CardKeeper/app/src/main/java/com/impactflowlabs/cardkeeper/util/pipeline/AndroidPipelineInterpreter.kt) passes `candidates: List<String>` without linking each match back to its source line box.
   - **Fix:** Cache `OcrLineBox` alongside `cachedOrderedLines` in `ExtractionContext` (zero extra ML Kit call) and track candidate → `OcrLineBox` provenance inside `runSteps`.
4. **Greedy `ocrRepair` & incomplete `damm` / `mod97`:**
   - Guide's `repairAndValidate` applies only the *first* `maxEdits` mapped characters left-to-right; it misses valid repairs if an earlier character didn't need changing.
   - `damm` is promised in Sections 1 & 3 but omitted from Section 4; `isValidMod97` only accepts digits (missing ISO 7064 alphanumeric `A=10..Z=35` conversion needed for IBAN/EU IDs).
   - **Fix:** Use bounded combinatorial edit search (hard-capped, e.g., ≤ 8 confusable positions, `maxEdits` ≤ 2) so latency stays negligible. Implement `luhn_any` separately from payment-card `luhn` (which enforces `13..19` digits in [LuhnValidator](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/pipeline/PipelineValidators.kt#L31-L48)).
5. **Devanagari anchor keyword won't match Latin ML Kit:**
   - `DynamicDocumentScanner` and `CardTextAnalyzer` use `TextRecognizerOptions.DEFAULT_OPTIONS` (Latin script only). `"आधार"` in Example A will never appear in OCR output; keep Latin/English anchors (`"aadhaar"`, `"uidai"`, `"unique identification"`, `"government of india"`, `"dob"`, `"year of birth"`) until multi-script OCR is explicitly added.
6. **`StepOverride` & `validatePacks` lockstep:**
   - [StepOverride](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/pipeline/PipelineSchema.kt#L131-L135) currently supports only `paddingPx` and `value`. To support `anchor_score` fallbacks like `maxDistanceRatio: 4.0`, extend `StepOverride` and `AndroidPipelineInterpreter.applyOverride`.
   - [gradle/pack-tasks.gradle](file:///C:/dev/CardKeeper/gradle/pack-tasks.gradle#L39-L43) hardcodes `allowedOps` and `allowedValidateRules`; update it alongside `document-type.schema.json`.

---

## User Review Required

> [!IMPORTANT]
> **Scope Recommendation:** Implement only the **Wave 2 core** in this repo now (`verhoeff` + `ocrRepair` + `anchor_score` + `OcrLineBox` plumbing + `in/aadhaar.json` hardening + schema/Gradle parity + synthetic tests). Defer ReDoS linting/timeouts to Wave 3 (`#42`), and defer `kards-community-registry` CI, weekly `python-stdnum`/`nationid` monitoring, and EU/LATAM checksums to Wave 4 (`#52`, `#55`, `#56`).

> [!IMPORTANT]
> **Modularization:** [PipelineValidators.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/pipeline/PipelineValidators.kt) is already 274 lines. To keep every file under 300 lines, new checksums and spatial scoring will live in dedicated files (`ChecksumValidators.kt` and `SpatialAnchorScorer.kt`).

---

## Open Questions

> [!IMPORTANT]
> Please confirm these 3 decisions before implementation starts:
> 1. **Checksum scope in Wave 2:** Ship only `verhoeff` now (used by `in:aadhaar`), OR include all global algorithms upfront (`verhoeff`, `damm`, `es_dni_mod23`, `br_cpf_mod11`, `mod97`, `luhn_any`)? *(Recommendation: `verhoeff` only now — avoids unused code and keeps Wave 2 minimal; add others when their country packs land in Wave 4.)*
> 2. **`sourceRef` metadata field:** Add an optional `sourceRef: String?` field to `DocumentTypeDefinition` + `document-type.schema.json` now, OR wait until Wave 4's `upstream-manifest.json`? *(Recommendation: add optional `sourceRef` later in Wave 4 or now only if you want immediate provenance tracking, since adding it to existing JSONs changes their SHA-256 checksums.)*
> 3. **Pack rollout in Wave 2:** Start by upgrading `in/aadhaar.json` only (minimal PR), OR also add `anchor_score` to `in/pan.json`, `in/voter_id.json`, and `us/ssn.json` in the same/follow-up PR? *(Recommendation: `in/aadhaar.json` first to validate the engine end-to-end, then tune other packs separately.)*

---

## Proposed Changes (Wave 2 Core)

### `:shared` — Pure Kotlin Pipeline Extensions (Zero Android Imports)

#### [NEW] [ChecksumValidators.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/pipeline/ChecksumValidators.kt)
Pure Kotlin checksum & OCR self-healing module (KMP-ready, zero logging of candidate values):
- `VerhoeffValidator.isValid(digits: String): Boolean` (uses standard `d`/`p` tables; validates `length >= 2` and all digits; `regex` step enforces exact length such as 12 for Aadhaar).
- `OcrRepairEngine.repairAndValidate(rawCandidate, ocrRepair, validator): String?`
  - Fast path: returns `rawCandidate` immediately if valid.
  - Bounded combinatorial substitution over indices present in `ocrRepair.charMap` (hard-capped at `maxEdits.coerceIn(0, 2)` and max `8` candidate positions to prevent combinatorial blowup).
  - Returns repaired string *only* if `validator(repaired)` passes.
- *(If Q1 chooses "all upfront", also include `DammValidator`, `SpanishDniValidator`, `BrazilCpfValidator`, alphanumeric ISO 7064 `Mod97Validator`, and `LuhnAnyValidator`.)*

#### [NEW] [SpatialAnchorScorer.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/pipeline/SpatialAnchorScorer.kt)
Pure Kotlin spatial scoring module:
- `data class OcrLineBox(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int)`
- `data class AnchorScoreConfig(val keywords: List<String>, val preferredDirections: List<String>, val maxDistanceRatio: Double, val regexWeight: Double, val checksumWeight: Double, val anchorWeight: Double, val minAutoFillScore: Double)`
- `SpatialAnchorScorer.scoreCandidate(...)`: checks same-line, `LEFT` on same row, and `ABOVE` X-aligned using normalized line-height gap; respects `preferredDirections`; combines weighted score (`regexWeight + checksumWeight + anchorWeight`) against `minAutoFillScore`.
- **Never logs** candidate text or matched anchor text.

#### [MODIFY] [PipelineSchema.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/pipeline/PipelineSchema.kt)
Additive, backward-compatible extensions (existing v1/v2 JSONs remain valid):
```kotlin
@Serializable
data class OcrRepairConfig(
    val enabled: Boolean = true,
    val maxEdits: Int = 2,
    val charMap: Map<String, String> = emptyMap() // single-char keys/values validated at runtime
)

@Serializable
data class AnchorScoringWeights(
    val regexWeight: Double = 0.30,
    val checksumWeight: Double = 0.45,
    val anchorWeight: Double = 0.25,
    val minAutoFillScore: Double = 0.75
)

// Add optional field to PipelineStep.Validate:
val ocrRepair: OcrRepairConfig? = null

// Add new sealed subclass:
@Serializable
@SerialName("anchor_score")
data class AnchorScore(
    val keywords: List<String>,
    val preferredDirections: List<String> = listOf("ABOVE", "LEFT"),
    val maxDistanceRatio: Double = 2.5,
    val scoring: AnchorScoringWeights = AnchorScoringWeights()
) : PipelineStep() {
    override val opName: String get() = "anchor_score"
}

// Extend StepOverride:
val maxDistanceRatio: Double? = null,
val minAutoFillScore: Double? = null
```

#### [MODIFY] [PipelineValidators.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/pipeline/PipelineValidators.kt)
- Wire `"verhoeff"` into `ValidateEvaluator.isValid` (keeping fail-closed `throw UnsupportedPipelineException` for unknown rules).
- Add `ValidateEvaluator.evaluateWithRepair(candidate, step, extractedFields): String?` so `AndroidPipelineInterpreter` can accept the repaired value when `step.ocrRepair?.enabled == true`.

---

### `:app` — Line-Box Plumbing & Interpreter Integration

#### [MODIFY] [OcrTextLayoutOp.kt](file:///C:/dev/CardKeeper/app/src/main/java/com/impactflowlabs/cardkeeper/util/pipeline/OcrTextLayoutOp.kt)
- Add `orderedLineBoxes(fullText: Text): List<OcrLineBox>` reusing the existing row-merging logic (computes union `left`/`top`/`right`/`bottom` per merged row). Keep `orderedLines(...)` delegating to it to avoid duplication.

#### [MODIFY] [ExtractionContext.kt](file:///C:/dev/CardKeeper/app/src/main/java/com/impactflowlabs/cardkeeper/util/pipeline/ExtractionContext.kt)
- Store `var cachedLineBoxes: List<OcrLineBox> = emptyList() private set`, populated in `updateFrame(...)` and cleared in `clearFrame()`. Zero extra ML Kit calls.
- Keep `StepTrace` metadata-only (`fieldId`, `stepOp`, `passed`, `durationMs`, `isFallback`) — never store OCR text or repaired values.

#### [MODIFY] [AndroidPipelineInterpreter.kt](file:///C:/dev/CardKeeper/app/src/main/java/com/impactflowlabs/cardkeeper/util/pipeline/AndroidPipelineInterpreter.kt)
- Track lightweight `data class Candidate(val value: String, val lineBox: OcrLineBox? = null, val checksumPassed: Boolean = false)` internally inside `runSteps`.
- Update `RegexMatch` to preserve each match's `OcrLineBox` (from line-by-line evaluation, falling back to `null` for multi-line matches).
- Update `Validate` to use `ValidateEvaluator.evaluateWithRepair(...)` (replacing `candidate.value` with repaired string and setting `checksumPassed = true`).
- Add `is PipelineStep.AnchorScore` branch:
  - Scores each candidate via `SpatialAnchorScorer` against `context.cachedLineBoxes`.
  - If `cachedLineBoxes` is empty (e.g., cropped/synthetic text-only test), gracefully degrades by evaluating `regex + checksum` score without crashing.
  - Filters by `totalScore >= step.scoring.minAutoFillScore` and sorts candidates **descending by score** so the highest-confidence match wins.
- Update `applyOverride` to support `maxDistanceRatio` and `minAutoFillScore` overrides on `PipelineStep.AnchorScore`.
- Keep `DynamicDocumentScanner` and `CardTextAnalyzer` thin — both automatically inherit `anchor_score` and `ocrRepair` with zero per-card branching.

---

### Schema, Gradle Validation & Pack Updates

#### [MODIFY] [document-type.schema.json](file:///C:/dev/CardKeeper/docs/schemas/document-type.schema.json)
- Add `anchorScoreStep` to `pipelineStep.oneOf`.
- Add `"verhoeff"` (and any Q1-approved rules) to `validateStep.properties.rule.enum`.
- Add optional `ocrRepair` object schema to `validateStep.properties`.
- Add optional `maxDistanceRatio` and `minAutoFillScore` to `stepOverride.properties`.

#### [MODIFY] [pack-tasks.gradle](file:///C:/dev/CardKeeper/gradle/pack-tasks.gradle)
- Add `'anchor_score'` to `allowedOps`.
- Add `'verhoeff'` to `allowedValidateRules`.
- Validate `anchor_score` requires non-empty `keywords`, `maxDistanceRatio > 0`, and valid weights (`0.0..1.0`).
- Validate `ocrRepair.maxEdits` (`0..2`) and single-character `charMap` entries.

#### [MODIFY] [aadhaar.json](file:///C:/dev/CardKeeper/app/src/main/assets/packs/in/aadhaar.json)
- Add `validate` (`rule: "verhoeff"`, `ocrRepair` for `O/0`, `I/1`, `S/5`, `B/8`, `maxEdits: 2`), `anchor_score` (Latin/English keywords only — see Devanagari caveat), and toll-free/year `reject_if` patterns (`^1800`, `^1947$`, `^0{12}$`).
- Run `:app:updatePackChecksums` to refresh `in.pack.json` and `pack-index.json`.

*(Note: Never commit real Aadhaar numbers; use Verhoeff-valid synthetic IDs only.)*

---

### Documentation Alignment (Optional Follow-Up)
- Update [adding-a-document-type.md](file:///C:/dev/CardKeeper/docs/adding-a-document-type.md) with `anchor_score`, `verhoeff`, and `ocrRepair`.
- Add a brief alignment note at the top of [Kards - Global ID & Passport OCR Validation Guide.md](file:///C:/dev/CardKeeper/docs/Kards%20-%20Global%20ID%20%26%20Passport%20OCR%20Validation%20Guide.md) linking to the canonical `document-type.schema.json` field names (`typeId`, `key`, integer `schemaVersion`).

---

## Verification Plan

### Automated Tests
1. **New JUnit 5 unit tests in `:shared/src/commonTest`:**
   - `ChecksumValidatorsTest.kt`: Verhoeff valid/invalid synthetic 12-digit IDs, transposition errors, non-digits, short strings; `OcrRepairEngine` happy path, single/double substitution repair, rejecting repair that fails checksum, `maxEdits` cap enforcement, bounded position cap (no exponential blowup).
   - `SpatialAnchorScorerTest.kt`: same-line match, `LEFT` same-row match, `ABOVE` X-aligned match, too-far line rejection, multiple-candidate ranking (closest anchor wins), empty `allLines` graceful handling.
   - `PipelineSchemaV2Test.kt`: extend to verify `anchor_score`, `ocrRepair`, `StepOverride` extensions, and backward compatibility with existing v2 JSON.
   - Verify unknown `validate.rule` still throws `UnsupportedPipelineException`.
2. **Pack asset tests in `:app/src/test`:**
   - Update [AadhaarPipelineAssetTest.kt](file:///C:/dev/CardKeeper/app/src/test/java/com/impactflowlabs/cardkeeper/util/pipeline/AadhaarPipelineAssetTest.kt) with synthetic Verhoeff-valid IDs, 1-char OCR noise (`O`/`I`) recovery, Verhoeff-invalid 12-digit lookalikes (rejected), and `1800...` toll-free rejection.
3. **Run Gradle verification suite:**
   ```bash
   CI=true ./gradlew :app:updatePackChecksums :app:validatePacks
   CI=true ./gradlew :app:testDebugUnitTest :shared:test
   CI=true ./gradlew :app:lintDebug
   CI=true ./gradlew :app:assembleRelease
   ```
   Confirm existing credit card golden suite keeps ≥95% accuracy, 0 last-4-as-CVV false positives, and <400ms scan budget.

### Manual Verification
- On-device smoke test of Aadhaar OCR capture (synthetic/printed test card only) verifying `verhoeff` + `anchor_score` auto-fill and masked display (`XXXX-XXXX-####`).
- Verify release-minified APK launches and executes `DynamicDocumentScanner` with zero `SerializationException` / R8 stripping issues.
- Confirm debug traces contain only `fieldId`, `stepOp`, `passed`, `durationMs`, `isFallback` (zero raw OCR text or extracted ID digits).
