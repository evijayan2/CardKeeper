# Adding a New Document Type

Kards uses declarative Region Pack JSON files so new card and document types appear automatically in the UI without adding Kotlin `if/else` parsing branches.

## Quick Checklist

1. Create `app/src/main/assets/packs/<packId>/<typeId>.json` (with `"$schema": "../../../../../../docs/schemas/document-type.schema.json"`)
2. Register it in `app/src/main/assets/packs/<packId>.pack.json` (keep `version` at `1.0.0` while unreleased; bump after release)
3. Mirror any `version` change in `app/src/main/assets/packs/pack-index.json`
4. Run `:app:updatePackChecksums` to refresh detached SHA-256 hashes
5. Run `:app:validatePacks` to verify structure, regexes, dependencies, and checksums
6. Update expected document type count in [BundledRegionPacksTest.kt](../app/src/test/java/com/impactflowlabs/cardkeeper/pack/BundledRegionPacksTest.kt)
7. Add a synthetic OCR fixture test (no real PII) modeled on [SsnPipelineAssetTest.kt](../app/src/test/java/com/impactflowlabs/cardkeeper/util/pipeline/SsnPipelineAssetTest.kt)
8. Run unit tests

---

## JSON Schemas (IDE Autocomplete & Validation)

Formal Draft 2020-12 JSON Schemas live in `docs/schemas/`:

- [document-type.schema.json](schemas/document-type.schema.json) — single document type file (`assets/packs/<packId>/<typeId>.json`)
- [region-pack.schema.json](schemas/region-pack.schema.json) — pack manifest (`assets/packs/<packId>.pack.json`)
- [pack-index.schema.json](schemas/pack-index.schema.json) — top-level index (`assets/packs/pack-index.json`)

> **Note:** You can map these schemas in Android Studio (**Settings → Languages & Frameworks → Schemas and DTDs → JSON Schema Mappings**) without modifying the asset JSON bytes. If you add `"$schema"`, remember to re-run `:app:updatePackChecksums` because checksums are computed byte-for-byte.

---

## Step-by-Step Guide

### 1. Create the Document Type JSON

Add `app/src/main/assets/packs/<packId>/<typeId>.json` (for example, `us/ssn.json`).

Minimal manual/barcode template:

```json
{
  "typeId": "library_card",
  "category": "rewards",
  "displayName": "Library Card",
  "cardColorToken": "emerald",
  "captureModes": ["barcode_passthrough", "photo", "manual"],
  "supportedScans": ["photo", "barcode"],
  "hasBackSide": false,
  "fields": [
    {
      "key": "member_number",
      "label": "Member Number",
      "sensitive": false,
      "required": true,
      "displayOrder": 1,
      "cardFaceSlot": "primary",
      "inputType": "text",
      "quickCopy": true
    }
  ]
}
```

#### Core Rules

- **`typeId`**: lowercase `snake_case` (`^[a-z][a-z0-9_]*$`), unique within the pack, never contains `:`. At runtime it is namespaced as `<packId>:<typeId>`.
- **`category`**: must be one of the **4 immutable categories**: `finance`, `identity`, `travel`, `rewards`.
- **`fields`**:
  - Trim and title-case every `label` (e.g., `"Date of Issue"`, not `" date of issue"`).
  - Mark private identifiers `"sensitive": true` and set `"maskPattern"` (e.g., `"***-**-####"`).
  - `cardFaceSlot`: `"primary"` or `"secondary"`.
  - `inputType`: `"text"`, `"multiline"`, `"date"`, `"phone"`, or `"masked_id"`.
  - `scanAction` (optional): `"barcode"`, `"qr"`, or `"pdf417"` to show a field-level scanner icon button in the dynamic form.
  - `quickCopy` (optional): `true` marks the field as the card-face "Copy Number" target; the first quickCopy field with a value wins.
  - `searchIssuer` (optional): `true` indexes this non-sensitive field value as the search issuer; sensitive fields must not set it.
- **`searchAliases`** (optional): extra lowercase search terms indexed for this type (for example `["aadhar"]`).
- **`supportedScans`**: `"photo"`, `"qr"`, `"barcode"`, `"pdf417"`.
- **`extractions`** (optional, for `mlkit_text` OCR):
  - Supported `op` values: `crop`, `threshold`, `ocr`, `position_filter`, `regex`, `bin_lookup`, `validate`, `anchor_score`, `reject_if`.
  - Supported `position_filter.region`: `anywhere`, `upper_portion`, `lower_portion`.
  - **Schema v2 (v2.1 additive extensions):** `extractionSchemaVersion` remains `2` for backward compatibility; `anchor_score`, `validate.ocrRepair`, `ocr.scope: "block"`, and `StepOverride` anchor fields are supported additively without breaking existing v2 packs.
  - Supported `ocr.scope`: `full`, `working`, `block` (`engine`: `mlkit_text`; `block` keeps ML Kit `TextBlock` boundaries unmerged for multi-column layouts).
  - Supported `validate.rule`: `luhn`, `aba_routing`, `verhoeff`, `regex`, `length_by_type`, `text_constraints`.
  - Optional `validate.ocrRepair`: `{ "enabled": true, "maxEdits": 0..2, "charMap": { "O": "0", ... } }` (checksum rules only: `luhn`, `aba_routing`, `verhoeff`; accepts repairs only when the checksum passes, and throws `UnsupportedPipelineException` if enabled on a non-checksum rule).
  - `regex.minDigits` / `maxDigits` coupling with `ocrRepair`: `minDigits` counts **only ASCII digits** after `strip`, while the regex itself enforces total character length. For example, `aadhaar.json` sets `minDigits: 10` safely only because all three regexes match exactly 12 characters—allowing up to 2 OCR-confused letters (`O`, `I`, `l`, `S`, `B`) to reach `ocrRepair`. Never pair a lower `minDigits` with a `\d{12}`-only or variable-length regex, or shorter false positives will slip through.
  - `anchor_score`: scores candidates by proximity to Latin/English `keywords` (`preferredDirections`: uppercase `ABOVE`, `LEFT`, plus `maxDistanceRatio` and `scoring` weights vs `minAutoFillScore`). Note that if `regexWeight + checksumWeight >= minAutoFillScore`, zero-anchor candidates will still pass—set `minAutoFillScore` above `regexWeight + checksumWeight` when anchor proximity should filter rather than only re-rank. Gracefully degrades when line bounding boxes are unavailable.
  - Supported `reject_if.rule`: `equals_suffix`, `equals_field`, `matches_any`, `substring_of`, `contained_in`.
  - Avoid brittle `^...$` anchors against multi-line ML Kit output; prefer `\b...\b` and `"caseInsensitive": true`.
  - Dependencies declared via `refField` are topologically sorted automatically; cycles and self-references are rejected.
  - `fallback` supports at most one retry pass (`maxRetries`: `0` or `1`) using either `fallbackSteps` or `override` (`paddingPx`, `value`, `maxDistanceRatio`, `minAutoFillScore`).

### 2. Register in `<packId>.pack.json` and `pack-index.json`

Add an entry under `documentTypeFiles` in `app/src/main/assets/packs/<packId>.pack.json` (use a placeholder hash until step 3):

```json
{
  "file": "us/library_card.json",
  "sha256": "sha256-0000000000000000000000000000000000000000000000000000000000000000"
}
```

Bump the semver `version` in **both** `<packId>.pack.json` and the matching entry in `app/src/main/assets/packs/pack-index.json`.

> **Tip:** Keep `"file"` before `"sha256"` in each entry so `:app:updatePackChecksums` can update hashes in place without reformatting the file.

### 3. Refresh Checksums and Validate

```bash
# Recompute detached SHA-256 hashes in <pack>.pack.json and pack-index.json
CI=true ./gradlew :app:updatePackChecksums

# Validate manifest schema, document fields, regex compilation, refField graph, and hashes
CI=true ./gradlew :app:validatePacks
```

### 4. Add Tests & Verify

1. Add the new `<packId>:<typeId>` to the expected list in [BundledRegionPacksTest.kt](../app/src/test/java/com/impactflowlabs/cardkeeper/pack/BundledRegionPacksTest.kt).
2. If your document type defines `extractions`, add a JUnit 5 test in `app/src/test/java/com/impactflowlabs/cardkeeper/util/pipeline/` using **synthetic fixtures only** (never real personal IDs).
3. Run the unit tests:

```bash
CI=true ./gradlew :app:testDebugUnitTest --tests "com.impactflowlabs.cardkeeper.pack.BundledRegionPacksTest"
```

*(Run the full suite before opening a PR: `CI=true ./gradlew :app:testDebugUnitTest :shared:test`.)*

---

## Roadmap Note (Waves 3–4)

These additions cover contributor authoring inside this repo without pulling in later-wave scope:

- **Wave 3 (`KARDS-311` / `#72`)**: Optional declarative `rowGroup` field hint for 2–3 side-by-side inputs in `DynamicDocumentForm` — see [dynamic-form-row-layout.md](dynamic-form-row-layout.md).
- **Wave 3.1 (`#41`, `#42`)**: In-app Custom Card Template Builder UI, `.kards-template.json` import/export, 3-tier trust badges, and KMP static ReDoS linter + 150ms runtime timeout.
- **Wave 4 (`#52`, `#54`)**: Public `kards-community-registry` repo CI (schema + ReDoS + synthetic fixtures + PII scan) and Web Template Studio.
