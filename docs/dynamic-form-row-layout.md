# Dynamic Form Side-by-Side Row Layout (`KARDS-311`)

> **Status:** Planned (Wave 3 — `KARDS-311` / [#72](https://github.com/evijayan2/CardKeeper/issues/72))  
> **Scope:** Schema (`:shared` + JSON Schema + Gradle validator), `DynamicDocumentForm` Compose renderer, and bundled Region Pack layouts.

Long document definitions (e.g., `global:cheque` with 18 fields, `global:passport` with 18 fields, `global:credit_card` with 15 fields, `us:drivers_license` with 14 fields) currently render one full-width input per line in `DynamicDocumentForm`, creating very tall Add/Edit forms.

This design introduces an **optional, declarative `rowGroup` field hint** so 2 or 3 related fields can sit side by side on a single row with **zero hardcoded per-card UI branches** and **100% backward compatibility**.

---

## 1. Schema Contract (Additive, Backward-Compatible)

Add one optional property to `DocumentFieldDefinition` in [RegionPackSchema.kt](../shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/pack/RegionPackSchema.kt) and `$defs.documentField` in [document-type.schema.json](schemas/document-type.schema.json) (note `additionalProperties: false`):

```json
{
  "rowGroup": {
    "type": ["string", "null"],
    "minLength": 1,
    "pattern": "^[a-z][a-z0-9_]*$",
    "default": null,
    "description": "Optional grouping slug placing 2–3 consecutive fields side by side in DynamicDocumentForm."
  }
}
```

### Example

```json
{
  "key": "expiry_date",
  "label": "Expiry Date",
  "displayOrder": 3,
  "cardFaceSlot": "primary",
  "inputType": "date",
  "rowGroup": "card_meta"
},
{
  "key": "cvv",
  "label": "CVV",
  "sensitive": true,
  "maskPattern": "•••",
  "displayOrder": 4,
  "cardFaceSlot": "secondary",
  "inputType": "masked_id",
  "quickCopy": true,
  "rowGroup": "card_meta"
}
```

### Why `rowGroup`?

- **vs. `columnSpan` / implicit grid units:** Does not leave awkward half-empty rows when fields are added, removed, or reordered.
- **vs. document-level `formRows: [[key1, key2]]`:** Avoids duplicating field keys that can drift from `fields` and `displayOrder`.
- **No schema version bump needed:** `rowGroup` defaults to `null`, and `RegionPackParser` uses `ignoreUnknownKeys = true`, so existing packs and stored `schemaSnapshotJson` backup records remain fully valid at `extractionSchemaVersion = 2`.
- **Future extensibility:** Unequal splits (e.g., 2:1) can later add an optional `columnWeight: Float = 1f` without breaking `rowGroup`.

---

## 2. Validation Rules

Mirror the same rules in **both**:
1. `RegionPackParser.validateDocumentType` in [RegionPackSchema.kt](../shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/pack/RegionPackSchema.kt)
2. `validateDocument` in [gradle/pack-tasks.gradle](../gradle/pack-tasks.gradle) (`:app:validatePacks`)

Rules (evaluated after sorting `fields` by `displayOrder`):
- `rowGroup == null`: valid (default single-field full-width row).
- Blank or invalid slug (`^[a-z][a-z0-9_]*$`): **reject**.
- More than **3 consecutive fields** sharing the same `rowGroup`: **reject** (`MAX_FIELDS_PER_ROW = 3`).
- `inputType == "multiline"` sharing a `rowGroup` with another field: **reject** (multiline fields stay full width).
- Non-consecutive reuse of the same `rowGroup` slug: **reject** in validator (prevents accidental out-of-order grouping); UI helper still treats non-consecutive occurrences as separate groups defensively.

---

## 3. Grouping Helper & Compose Layout

### Pure Helper (`:shared`)

Add `groupFieldsIntoRows(fields: List<DocumentFieldDefinition>): List<List<DocumentFieldDefinition>>` next to [DynamicDocumentForm.kt](../shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/document/DynamicDocumentForm.kt):

1. Preserves `orderedFields()` order (`sortedBy { it.displayOrder }`).
2. Groups consecutive fields with the same non-null `rowGroup`.
3. Defensively isolates `multiline` fields onto their own row.
4. Defensively chunks any group larger than `3` fields (protects UI even when `ResolvedDocumentType` is constructed directly in Kotlin tests/previews).

### Responsive Rendering (`DynamicDocumentForm`)

Wrap the field list in `BoxWithConstraints` and replace the flat `orderedFields.forEach` loop:

- **1-field row:** existing full-width `DynamicFormFieldInput`.
- **2- or 3-field row:** `Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top)` with `Modifier.weight(1f)` per input.
  - `Alignment.Top` keeps sibling inputs aligned when only one field displays `supportingText` validation errors.
- **Automatic single-column fallback** (prevents clipped labels or crushed text areas):
  - On a 360dp phone (`32.dp` outer + `32.dp` card padding), usable width is `~296.dp` (`~144.dp` per field in 2-col, `~93.dp` in 3-col).
  - Collapse **3-field rows** to stacked single-column (or 2+1) when `maxWidth < 300.dp` or `fontScale > 1.2f`.
  - Collapse **2-field rows** to stacked single-column when `maxWidth < 240.dp`, `fontScale > 1.35f`, or any field in the row has **both** `sensitive = true` and `scanAction != null` (two trailing icons occupy `~96.dp`).
  - Use `maxLines = 1, overflow = TextOverflow.Ellipsis` for labels inside compact multi-column rows (critical for longer localized strings such as Hindi).
- **Read-only view unchanged:** `DynamicDocumentView` keeps full-width rows so reveal/copy/call/open actions remain comfortable to tap.

---

## 4. Bundled Pack Rollout

| Document Type | Proposed Side-by-Side Rows | Form Rows Before → After |
| :--- | :--- | :---: |
| `global/cheque.json` | `(routing_number, account_number)` · `(ifsc_code, cheque_number)` · `(account_name, account_sub_type)` · `(swift_code, wire_number, branch_code)` · `(branch_contact_number, linked_phone_number)` | 18 → 12 |
| `global/passport.json` | `(surname, given_names)` · `(dob, date_of_expiry)` · `(country_code, sex)` · `(date_of_issue, place_of_issue)` · `(father_name, mother_name)` | 18 → 13 |
| `global/credit_card.json` | `(expiry_date, cvv)` · `(issuer, card_scheme)` · `(pin, pin_hint)` · `(linked_phone_number, statement_date)` | 15 → 11 |
| `us/drivers_license.json` | `(dob, expiry_date)` · `(state, license_class)` · `(sex, eye_color, height)` · `(restrictions, endorsements)` | 14 → 9 |
| `us/health_insurance.json` | `(group_number, policy_number)` · `(expiry_date, customer_service_number)` · `(website, insurance_type)` | 11 → 8 |
| `in/aadhaar.json` | `(dob, sex)` · `(pincode, mobile)` · `(enrollment_number, reference_id)` | 12 → 9 |
| `in/pan.json` | `(dob, issue_date)` | 6 → 5 |
| `in/driving_license.json`, `us/green_card.json`, `us/ssn.json`, `in/voter_id.json` | Pair dates and short codes (e.g., `surname`/`given_name`, `dob`/`sex`, `firstname`/`lastname`, `sex`/`state`/`license_class`) | ~2–4 fewer each |

Short 2–4 field cards (`global_entry`, `rewards_card`, `wholesale_club`) stay single-column.

> **Checksum note:** After editing any pack JSON, run `CI=true ./gradlew :app:updatePackChecksums` and `CI=true ./gradlew :app:validatePacks` so detached SHA-256 hashes in `<pack>.pack.json` and `pack-index.json` stay valid.

---

## 5. Verification Plan

- **`:shared` unit tests** ([RegionPackTest.kt](../shared/src/commonTest/kotlin/com/impactflowlabs/cardkeeper/pack/RegionPackTest.kt)): default `null`, valid 2- and 3-field groups, reject blank/invalid slug, reject `> 3` consecutive fields, reject `multiline` in a shared row, reject non-consecutive reuse.
- **`:app` JUnit 5 tests** ([DynamicDocumentFormTest.kt](../app/src/test/java/com/impactflowlabs/cardkeeper/ui/document/DynamicDocumentFormTest.kt)): `groupFieldsIntoRows` ordering, defensive chunking at 3, multiline isolation, non-consecutive separation, and smoke-parsing all bundled packs.
- **Build & pack checks:**
  - `CI=true ./gradlew :app:updatePackChecksums :app:validatePacks`
  - `CI=true ./gradlew :app:testDebugUnitTest :shared:test`
  - `CI=true ./gradlew :app:lintDebug`
- **Emulator UI check:** Inspect `cheque`, `credit_card`, `drivers_license`, and `pan` (including Hindi locale, large font scale fallback, and validation error on one sibling field) to confirm zero label/icon clipping.
