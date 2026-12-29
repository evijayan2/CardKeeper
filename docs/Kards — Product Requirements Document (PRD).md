# **Kards — Product Requirements Document (PRD)**

**Document Metadata**

* Product: Kards (CardKeeper)  
* Owner: ImpactFlow Labs LLC (Vijay Elangovan)  
* Date: December 23, 2026  
* Status: Active — Wave 1.5 Complete / Wave 2 Architecture & Option A Monetization Locked  
* Platform: Kotlin Multiplatform (:shared \+ Android), Jetpack Compose, SQLDelight \+ SQLCipher, Bouncy Castle, CameraX, ML Kit, Biometric Auth (Note: SqlDelightDatabase in :shared is active at migration 34.sqm; unused legacy Room dependencies in app/build.gradle.kts will be removed)  
* Architecture Principle: Local-first, offline-capable, zero-account, declarative JSON extensibility

# **1\. Executive Summary & Vision**

Kards is a local-first, encrypted digital card and document vault for Android. Unlike proprietary wallets that hardcode card types and gate security behind subscriptions, Kards separates universal security/category boundaries from extensible, region-aware document schemas. All OCR logic, field schemas, expiry rules, and regional document types live in declarative JSON bundles—allowing Kards to add countries, improve OCR accuracy, and support community-contributed card types without requiring backend servers, user accounts, or constant Java/Kotlin code changes.

**Core Goals:**

1. Fix capture reliability on existing supported cards (specifically CVV and card number extraction) via a generic, declarative extraction pipeline interpreter.  
2. Enable global reach without app bloat through modular Region Packs (India, US, Germany, and others) that users opt into locally.  
3. Empower users and the community to create, export, and share custom card types as static JSON templates.  
4. Establish a trust-first Freemium monetization model: all security and offline privacy features are free forever; growth and power-user features unlock via a single one-time Pro purchase.

# **2\. Category Architecture & Custom Card Type Plan**

## **2.1 Fixed Top-Level Categories (4 Universal Boundaries)**

The app maintains **four fixed top-level categories**. These categories define security posture, default icons, and sensitive-field rules:

* **Finance** — Payment cards, bank identifiers, tax IDs (high sensitivity, masking by default, Luhn/CVV rules).  
* **Identity** — Government-issued IDs, PAN, Aadhaar, Voter ID, Driver's License (high sensitivity, strict masking/biometric gating).  
* **Travel** — Passports, visas, transit passes (expiry tracking focus, MRZ/barcode support).  
* **Rewards** — Loyalty cards, memberships (e.g., BJ's Wholesale membership) (lower default sensitivity, fast barcode/QR display).

## **2.2 Extensible Card Types (JSON Templates)**

Underneath the 4 fixed categories, **card types** are completely extensible via JSON templates:

* **Built-in seeded types:** Credit Card, PAN, Passport, BJ's Membership, etc.  
* **Custom user & community types:** Declared as JSON templates specifying their parent `category`, field definitions, sensitivity flags, expiry rules, and optional extraction rules.  
* **Dynamic Rendering:** The app renders custom templates dynamically under their declared category alongside built-ins (e.g., a custom Voter ID template declares `"category": "identity"`, fields for `epic_number` (marked sensitive), `name`, `constituency`, `issue_date`, and `expiry_date`, and renders automatically inside Identity).  
* **Community Template Registry:** Public static registry hosted as downloadable JSON files on GitHub or a static site. No accounts, no server required. Users can also export any custom card type as a standalone JSON file and share it directly.  
* **Three-Tier Community Trust Model:** Visible UI badges distinguish **Official** packs (ImpactFlow Labs, all capture engines, SHA-256 verified), **Community Verified** templates (GitHub Registry, CI schema \+ ReDoS-checked, `mlkit_text`/`barcode_passthrough`/custom fields, one-tap Pro import), and **Local / Unverified** side-loaded JSONs (manual entry \+ `barcode_passthrough` \+ timeout-guarded regex with amber inspection notice).  
* **Zero-Code Contribution Loop:** Wave 3.1 includes an in-app "Share Template" exporter (stripping all personal values into `.kards-template.json`) paired with a static GitHub Pages Web Template Studio (visual editor \+ synthetic regex tester \+ one-click GitHub PR generator).

# **3\. Region Pack System**

Each **Region Pack** is a self-contained JSON bundle defining a country's document types, field schemas, icons, OCR/barcode extraction pipelines, and localized labels.

## **3.1 Distribution, Activation & Pack Namespacing**

* **Always-On Global Base Pack:** An always-active `global` pack bundles universal card types (`global:credit_card`, `global:passport`, `global:rewards_card`) so core universal documents are never duplicated across regional packs.  
* **Qualified Type Namespacing:** All document types are uniquely namespaced as `packId:typeId` (e.g., `in:driving_license`, `us:drivers_license`) to prevent identifier collisions across active packs.  
* **Activation & Free Tier Limits:** Free users receive the `global` base pack plus exactly **1 active Region Pack**. Enabling 2 or more concurrent region packs requires the one-time Pro unlock.  
* **Cold-Start Performance Budget (\<100ms):** At cold launch, Kards parses only `assets/packs/pack-index.json` alongside enabled pack IDs from DataStore. Full extraction pipelines and document schemas are parsed lazily on demand when a user initiates a scan or opens a card type.  
* **Static Download & Caching:** Additional regional and community packs are fetched once as static JSON over HTTPS and cached locally in app storage—zero runtime network dependencies.  
* **Unified Runtime Registry:** Enabled packs are merged into an in-memory document type registry matching the declared categories (Finance, Identity, Travel, Rewards).  
* **First-Launch Smart Suggestion:** Suggest relevant default pack(s) on initial launch inferred strictly from SIM country code or device locale, while keeping the user in full control.

## **3.2 Detached SHA-256 Manifest Integrity, Localization & Pack Health**

* **Detached SHA-256 Checksums:** Embedded JSON checksums are eliminated. Bundled packs are verified against hashes in `pack-index.json`, whereas downloaded or community packs verify against a detached `.sha256` file or `manifest-index.json` byte-for-byte before writing to cache.  
* **Internationalization (i18n):** Field definitions support an optional `labels` map (e.g., `"hi"`, `"de"`) that resolves according to device locale, falling back automatically to the base English `label`.  
* **Sensitive Field Masking & Clipboard Protection:** Sensitive fields support a `maskPattern` (e.g., Masked Aadhaar `XXXX-XXXX-####`, PAN `XXXXX####X`). On Android 13+, sensitive copies flag `ClipDescription.EXTRA_IS_SENSITIVE` to suppress clipboard previews and trigger a 30-second auto-clear timer.  
* **Pack Health Telemetry (Local-Only):** In Settings, the app tracks `(scanAttempts, scanSuccesses, consecutiveFailures, lastMatchedAt)` per `qualifiedTypeId`. Document types display status badges: **Verified**, **Untested**, or **Needs Update** (when `consecutiveFailures >= 3`), exposing brittle or outdated regex patterns without remote telemetry.  
* **Declarative UI Layout Hints & Graceful Degradation:** Pack JSONs support optional field presentation metadata (`displayOrder`, `cardFaceSlot: "primary" | "secondary"`, `inputType`, `quickCopy`, `cardColorToken`) and `requiredCapabilities` (e.g., `["icao_mrz"]`). If an older client lacks a required engine, Kards degrades gracefully to Photo \+ Manual Entry rather than rejecting the pack.  
* **Community QA Feedback Loop:** When Pack Health reaches **Needs Update** (`consecutiveFailures >= 3`), surface a one-tap "Report Layout Change" action opening a pre-filled GitHub issue containing only `packId`, `qualifiedTypeId`, `packVersion`, and failed step names (zero PII).

## **3.3 Unified Capture Engines (Schema v2.1) & Generic Storage (`DocumentRecord`)**

The legacy `ocrProfile.patterns` construct is fully deprecated. All document types declare Schema v2.1 `extractions` routed via `DocumentCaptureRouter`, which wraps and unifies Kards' already-implemented native scanners (`AadharQrScanner.kt`, `DriverLicenseScanner.kt`, `PassportScanner.kt`, `GreenCardScanner.kt`) and 5 existing Schema v2 pipeline assets (`credit_card.json`, `aadhaar.json`, `pan_card.json`, `insurance_card.json`, `cheque.json`), extracting pure-Kotlin AAMVA/MRZ parsers into `:shared` across 5 built-in native engines (requiring zero new Gradle dependencies):

* **Universal "Smart Scan" Auto-Router (**`KARDS-203`**):** A single-tap camera entry point running a lightweight on-device pre-classifier across active packs (AAMVA PDF417 header \-\> `us:drivers_license`; 2-line `P<` TD3 MRZ \-\> `global:passport`; \>500-digit BigInteger QR \-\> `in:aadhaar`; 13–19 digit Luhn \-\> `global:credit_card`; 10-char PAN regex \-\> `in:pan`).

* `mlkit_text` — ML Kit on-device text recognition pipeline for embossed/printed card text.  
* `aadhaar_secure_qr` — Scans high-density secure Aadhaar QR codes, decompressing raw binary and verifying UIDAI X.509 digital signatures via root certificates bundled in `assets/certs/`.  
* `aamva_pdf417` — Native parser decoding AAMVA DL/ID compliant PDF417 barcodes across all 50 US state driver's licenses.  
* `icao_mrz` — Machine Readable Zone parser for ICAO Doc 9303 TD3 passports with composite check-digit validation.  
* `barcode_passthrough` — Linear/matrix barcode scanner (Code 128, EAN, QR) capturing raw loyalty identifiers for fullscreen checkout rendering.

**Generic Document Storage Architecture:** All captured cards store inside a unified SQLDelight table entity, `DocumentRecord` (`shared/src/commonMain/sqldelight/.../DocumentRecord.sq`, migration `33.sqm`), migrating the 10 existing SQLDelight tables while preserving `OrganizationMetadata` (`folderName`, `tags`):

* `id` (UUID), `profileId` (String, default `"self"` in Wave 2 for Wave 3.1 Family Profiles), `qualifiedTypeId` (e.g., `"in:aadhaar"`), `category` (Universal category enum), `displayTitle` (User-customizable card title)  
* `fieldsJson` (Encrypted JSON blob of all extracted/user-entered field key-value pairs)  
* `barcodePayload` & `barcodeFormat` (Raw barcode data and format for instant on-screen rendering)  
* `expiryEpochMs` & `reminderDaysJson` (Indexed timestamp for daily WorkManager reminder scans)  
* `frontImageRef` & `backImageRef` (Encrypted local file references)  
* `schemaSnapshotJson` (Frozen copy of field schema at creation time, guaranteeing persistent UI rendering even if a template is later revised)

This generic model enables Wave 3.1 custom community templates to install with **zero changes to the existing `document_records` table** (template definitions live in a new encrypted `custom_templates` table on the next free `.sqm`, or DataStore JSON only if a literal zero-migration store is chosen). Daily expiry reminders are scheduled via WorkManager using a **zero-PII local expiry schedule index in DataStore** (`documentId`, `packId`, generic `displayLabel`, `expiryEpochMs`, `reminderDays` — zero sensitive values) so `ExpirationCheckWorker` fires reliably after background process death when `KeyManager.cachedPassphrase` is null and SQLCipher cannot be opened; notifications display only the card title and days remaining.  
**Daily Utility & Zero-PII Search:** Supports category-aware friction (1-tap fullscreen max-brightness Rewards barcodes; biometric re-prompt only on sensitive Identity/Finance reveal/copy), Card-Face Quick Actions (copy number, show barcode, share encrypted PDF), pinned "Active Trip" deck, and offline search via SQLDelight FTS5 (`document_search_fts`, next free `.sqm`; FTS4 or a plain index table if the SQLCipher 4.12.0 FTS5 spike fails) / existing `SearchRepository` \+ `OrganizationMetadata` strictly limited to non-sensitive metadata (`displayTitle`, `issuer`, `category`, `profileName` (populated in Wave 3.1), tags).

## **3.4 Destructive Pack Disable & Region-Scoped Encrypted Backup/Import (.kards)**

**Disabling a Pack Purges Its Data:** In alignment with local-first hygiene, disabling a Region Pack permanently purges all `DocumentRecord` entries belonging to that `packId` within an atomic SQLCipher transaction executing `PRAGMA secure_delete = ON`. Associated encrypted card images are deleted from disk, scheduled WorkManager reminders are canceled, and pack health metrics are reset.  
**Backup Guardrail Confirmation Sheet:** If a disabled pack contains 1 or more saved cards, Kards intercepts the action with a mandatory confirmation bottom sheet:

1. **Primary CTA — "Backup \[Region\] & Disable":** Exports a password-encrypted single-region backup file before executing the purge. The database deletion occurs only after the exported backup file is written and verified non-empty.  
2. **Secondary CTA — "Delete Without Backup":** Requires immediate biometric or device credential confirmation before unrecoverably purging the pack's data.  
3. **Dismissal / Cancel:** Aborts the toggle and keeps the region pack active.

**Zero-Leakage .kards Backup Format:** Backup archives employ a zero-knowledge structure evolving `AndroidBackupManager.kt` (maintaining backward-compatible v1 restore) while eliminating plaintext `cacheDir/restore_temp_*` disk extraction during import by streaming decryption/re-encryption directly in memory. The unencrypted outer file header stores strictly `backupVersion`, KDF parameters (`PBKDF2-HMAC-SHA256` or `Argon2id`), `salt`, `iv`, and cipher specifications (`AES-256-GCM`). No region identifiers or card counts exist in plaintext. The encrypted payload partitions records by `packId` (`global`, `in`, `us`, etc.) alongside associated card images.  
**Selective Region Export & Region-Gated Import:** Pro users can back up all regions or choose specific packs; Free users can export their single active region when switching or disabling. Upon import, Kards decrypts the archive in memory and enables checkboxes **only for currently enabled packs**. Disabled packs are greyed out with an inline badge (e.g., *"India region is disabled. Enable India in Region Settings to import."*). Partial imports skip disabled records cleanly. Stable record UUIDs ensure safe idempotency if a user enables the region later and re-imports the same backup archive.

## **3.5 Finalized Wave 2 Pack Roster (3 Packs, 15 Document Types)**

| Pack ID | Document Type ID | Category | Capture Engine | Notes & Key Features |
| :---- | :---- | :---- | :---- | :---- |
| `global` (Always Active) | `global:credit_card` | Finance | `mlkit_text` | 7-field credit card model with longest-prefix BIN lookup & Luhn validator. |
| `global` | `global:passport` | Travel | `icao_mrz` | ICAO Doc 9303 TD3 standard passport parser with check-digit validation. |
| `global` | `global:rewards_card` | Rewards | `barcode_passthrough` | Scans 1D/2D barcodes with fullscreen high-brightness display mode. |
| `global` | `global:gift_card` | Rewards | `barcode_passthrough` | Linear and 2D barcode scanning with quick-access balance and card info display. |
| `global` | `global:cheque` | Finance | `mlkit_text` | Migrated from existing cheque.json pipeline; extracts routing, account, and cheque numbers. |
| `in` (India) | `in:aadhaar` | Identity | `aadhaar_secure_qr` | Decompresses binary payload, verifies UIDAI X.509 cert; Masked Aadhaar default. |
| `in` | `in:pan` | Identity | `mlkit_text` | Validates 10-character alphanumeric PAN format with mask pattern `XXXXX####X`. |
| `in` | `in:voter_id` | Identity | `mlkit_text` \+ QR | Extracts EPIC number, cardholder name, and constituency. |
| `in` | `in:driving_license` | Identity | `mlkit_text` | Standardized state transport DL format extraction with expiry tracking. |
| `us` (United States) | `us:drivers_license` | Identity | `aamva_pdf417` | Full 50-state AAMVA standard barcode extraction (name, DOB, address, DL\#, expiry). |
| `us` | `us:green_card` | Identity | `icao_mrz` / GreenCardMrz | Preserves existing GreenCardScanner.kt; extracts USCIS\# and expiry from MRZ TD1. |
| `us` | `us:health_insurance` | Finance | `mlkit_text` | Migrated from existing insurance\_card.json; extracts Member ID, Group Number, RxBIN, Carrier. |
| `us` | `us:wholesale_club` | Rewards | `barcode_passthrough` | Costco, Sam's Club, BJ's barcode scanning and fullscreen display. |
| `us` | `us:global_entry` | Travel | `mlkit_text` | Extracts PASSID (Known Traveler Number) and expiration date. |
| `us` | `us:ssn` | Identity | `mlkit_text` | Extracts SSN (masked `***-**-####`), first/last name, and date of issue (`us/ssn.json`). |

## **3.6 Wave 4 Official Germany (de) Pack Roster (4 Document Types)**

| Pack ID | Document Type ID | Category | Capture Engine | Notes & Key Features |
| :---- | :---- | :---- | :---- | :---- |
| `de` (Germany) | `de:personalausweis` | Identity | `icao_mrz` (TD1 3-line 30-char MRZ) | Reuses :shared TD1 check-digit parser; masks Ausweisnummer; de/en labels. |
| `de` | `de:fuehrerschein` | Identity | `mlkit_text` | Parses standard EU numbered fields (1 Surname, 2 Given Name, 3 DOB, 4a/4b Issue/Expiry, 5 License \#) with dd.MM.yyyy date normalization. |
| `de` | `de:gesundheitskarte` | Finance | `mlkit_text` | Extracts Krankenkasse, Versichertennummer, IK-Nummer, and expiry. |
| `de` | `de:bahncard` | Travel / Rewards | `barcode_passthrough` | Aztec/QR/EAN capture with 1-tap fullscreen max-brightness display. (Note: de:steuer\_id is intentionally excluded from the built-in pack for Play Store compliance hygiene; revisit separately if needed). |

# **4\. Declarative OCR & Extraction Pipeline Architecture**

## **4.1 Design Goal**

Move every OCR condition out of hardcoded Java/Kotlin branches and into the region pack / document type JSON as a **declarative extraction pipeline**. The Java/Kotlin code becomes a generic interpreter that executes ordered operations step-by-step against a shared ExtractionContext. Adding or fixing extraction logic (such as CVV capture on a new card layout) becomes a JSON edit with zero new Java branches.

## **4.2 Pipeline Operations**

Each pipeline is an ordered list of named operations with parameters:

* `crop` — Crops the image relative to a text anchor (e.g., `"CVV"`) with configurable `paddingPx`.  
* `threshold` — Applies binarization/thresholding (e.g., `180`) to improve OCR contrast.  
* `ocr` — Executes OCR engine (e.g., `mlkit_text`) on the full image or cropped region.  
* `regex` — Extracts matching candidate substrings with optional character stripping.  
* `validate` — Runs built-in validators (`regex`, `luhn`).  
* `reject_if` — Cross-field negative validation rule (e.g., reject candidate if equal to last 4 digits of `card_number`).  
* `fallback` — Retry policy overriding a previous step parameter when validation fails.

*Dependency Ordering:* The interpreter must execute pipelines in dependency order (e.g., `card_number` before `cvv`) so `refField` values are populated in `ExtractionContext` before `reject_if` executes.

## **4.3 Reference Credit Card Pipelines**

**Card Number Pipeline:**

4. Full image OCR (`mlkit_text`)  
5. Regex match for 16 digits (or 13–19 digits with spaces/hyphens stripped)  
6. Validate via Luhn check

**CVV Pipeline (5 Steps \+ Fallback):**

1. `crop` using label anchor `"CVV"` with `paddingPx: 8`  
2. `threshold` at `180`  
3. `ocr` with `mlkit_text`  
4. `validate` regex for exactly 3 or 4 digits (`^[0-9]{3,4}$`)  
5. `reject_if` rule rejecting any value matching the last 4 digits of the parsed `card_number`  
* **Fallback:** If validation fails, retry starting from Step 1 with `paddingPx: 12`.

```
"extractions": {
  "card_number": {
    "steps": [
      { "op": "ocr", "engine": "mlkit_text", "scope": "full" },
      { "op": "regex", "pattern": "\\b(?:\\d[ -]*?){13,19}\\b", "strip": "[ -]" },
      { "op": "validate", "rule": "luhn" }
    ]
  },
  "cvv": {
    "steps": [
      { "op": "crop", "anchor": "CVV", "paddingPx": 8 },
      { "op": "threshold", "value": 180 },
      { "op": "ocr", "engine": "mlkit_text" },
      { "op": "validate", "rule": "regex", "pattern": "^[0-9]{3,4}$" },
      { "op": "reject_if", "rule": "equals_suffix", "refField": "card_number", "length": 4 }
    ],
    "fallback": {
      "onStepFail": "validate",
      "override": { "stepIndex": 0, "paddingPx": 12 }
    }
  }
}
```

## **4.4 Schema v2 Unification — Full 7-Field Card Extraction Model**

Instead of maintaining a second rule-based JSON parser alongside the Wave 1 step interpreter, `schemaVersion: 2` extends `PipelineStep` (backward-compatible with `schemaVersion: 1`) to declaratively extract all 7+ credit card fields and eliminate all remaining hardcoded regex, bank, and scheme branches from `CardTextAnalyzer.kt`:

* `position_filter` — Filters ML Kit text lines by normalized vertical region (`upper_portion`, `lower_portion`, `anywhere`, `near_anchor`).  
* `bin_lookup` — Derives `card_scheme` (Visa, Mastercard, Amex, Discover, RuPay, JCB, Diners, UnionPay) from `card_number` using **longest-prefix-first** range matching so overlapping BINs (e.g., Discover `6011`/`622126-622925` vs. RuPay `60` / UnionPay `62`) resolve deterministically.  
* `validate` extensions — Adds `length_by_type` (referencing `card_scheme`: `Amex = 4`, `default = 3`), `minWords`/`maxWords`, `minLength`/`maxLength`, `noDigits`, and multi-pattern case-insensitive matching (`(?i)` for ALL-CAPS embossed cardholder and corporate names).  
* `reject_if` extensions — Adds `matches_any` (evaluated at the **extracted candidate level**, never the raw full line, so mixed lines like `Valid Thru 09/30 Security Code 712` do not falsely reject `712`) and `equals_field` (`not_equal_to_card_number` for customer service numbers).

**Anchor Aliases & Fallback:** CVV `crop` anchors include `CVV`, `CVC`, `CID`, `CVV2`, `CVC2`, `SECURITY CODE`, `SEC CODE`, and `SECURITY NO`, with fallback handling for unlabeled front-side Amex CIDs and stacked layouts.

## **4.5 Credit Card Field Specification Table (Schema v2)**

| Field ID | CardDetails Mapping | Extraction Method | Key Validation & Rejection Rules |
| :---- | :---- | :---- | :---- |
| `card_number` | `number` | Full-frame OCR \+ multi-pattern regex (13–19 digits, strip `[ -]`) | Luhn check; reject dummy sequences (`0000...`, `1234...`) |
| `card_scheme` | `scheme` | `bin_lookup` on `card_number` (longest-prefix-first) | Supports Visa, Mastercard, Amex, Discover, RuPay, JCB, Diners, UnionPay |
| `expiry_date` | `expiryDate` | Full-frame OCR \+ `MM/YY` or `MM/YYYY` regex | Valid month `01–12` |
| `cvv` | `securityCode` | Anchor `crop` (`CVV`/`CVC`/`CID`/`SECURITY CODE`) \-\> `threshold` 180 \-\> `ocr` \-\> `regex` | `length_by_type` (Amex=4, default=3); reject last 4 of `card_number`; fallback on crop/validate failure |
| `cardholder_name` | `ownerName` | `position_filter` (`upper_portion`) \+ case-insensitive word regex | 2–5 words, max 40 chars, `noDigits`; reject card/bank/footer keywords |
| `issuer` | `bankName` | Full-frame OCR \+ case-insensitive bank dictionary (US & India, incl. U.S. Bank) | Reject sample/test placeholders; normalize short codes (SBI, BOFA, PNB) |
| `corporate_name` | `corporateName` (new) | Anywhere \+ case-insensitive entity regex (`Inc`, `LLC`, `Corp`, `Ltd`, `Group`, etc.) | 5–60 chars; reject card/expiry keywords |
| `customer_service_number` | `phoneNumber` | `position_filter` (`lower_portion`) \+ US toll-free & 10–11 digit phone regex | 10–11 digits; `not_equal_to_card_number`; reject 12+ digit strings |

# **5\. Monetization Strategy (Trust-First Freemium)**

Mirrors **Travel Document Vault's** one-time-unlock approach to avoid subscription fatigue common in privacy/utility apps.

| Feature / Capability | Free Tier | Pro (One-Time Unlock) | Future Optional Tier |
| :---- | :---- | :---- | :---- |
| Biometric Lock & Encryption (SQLCipher/Keystore) | Included | Included | Included |
| Local Offline Storage & Expiry Reminders | Included | Included | Included |
| App Fallback Master Password & Clipboard Auto-Clear (30s) | Included | Included | Included |
| Password-Protected PDF Export (In-Memory AES) | Included | Included | Included |
| Selective PDF Image/Page Export (ExportOptionsDialog) | — (Free exports full item PDF) | Included | Included |
| Total Saved Cards (across all 4 categories) | **Up to 10 cards total** | **Unlimited** | Unlimited |
| Pinned "Active Trip" Cards (Home deck) | **Up to 4 cards** | **Up to 10 cards** | Up to 10 cards |
| Active Region Packs (global always included) | **1 Region Pack** | **Unlimited / Multi-Region** | Unlimited |
| Custom Card Templates *(Wave 3.1)* | Up to 3 | Unlimited | Unlimited |
| Additional / Downloadable Region Packs | — | Included | Included |
| Community Template Registry Import | Browse/Preview only | One-Tap Import | Included |
| Family Profiles *(Wave 3.1)* | — | Included | Included |
| Encrypted Local Backup & Restore (.kards) | Single-region offboarding export (on pack disable/switch); restore/import never gated | Full Multi-Region Selective `.kards` Export (restore/import never gated) | Included |
| Cloud Sync to User's Own Drive (requires server) | — | — | Separate Paid Tier (TBD) |

**Key Principles:**

* Never paywall security, encryption, or offline access, and never trap a Free user's data when disabling or switching their 1 active region pack.  
* Avoid recurring subscriptions for local-only features.  
* A simple 10-card total vault cap paired with a 1-region Free limit creates clear, honest Google Play Store messaging ("Store up to 10 cards in 1 region free. One-time Pro unlocks unlimited cards & all regions forever.") and drives natural conversion among expats, multi-nationals, power users, and family managers.  
* **v1.0.7 Grandfathering:** Existing users upgrading from v1.0.7 with more than 10 saved cards retain full view, edit, export, and delete access to all existing cards; the 10-card Free cap gates only adding new cards while `totalCards >= 10`.  
* **Custom Template OCR Progression (Wave 3.1 \-\> Wave 4):** Wave 3.1 ships the mobile Template Builder with Manual \+ Photo \+ Barcode/QR capture (while OCR regex pipelines work via imported `.kards-template.json`). Wave 3.1/4 adds **Tap-to-Fill OCR** and **No-Code Smart Presets** (*After Label*, *Fixed Digits*, *Date*, *Phone* compiling to ReDoS-safe Schema v2.1 JSON) in the **Free tier** (within the 3-template Free cap) to fuel high-quality community template sharing, while gating **Advanced Regex** in-app to **Pro**.
* **Wave 3 Launch Scope (deferred features):** Wave 3 ships Play Billing, `EntitlementManager` (10-card cap, 4-pin Free / 10-pin Pro Active Trip cap, 1 active region pack, selective PDF export, multi-region selective `.kards` export — restore/import is never gated), Preview-Before-You-Pay catalog, Card-Face Quick Actions, Pinned "Active Trip" deck and zero-PII FTS5 search (`KARDS-303`, `304`, `306`, `307`, `308`, `309`). Custom card templates (`KARDS-301`, `KARDS-302`) and Family Profiles (`KARDS-305`, including `KARDS-305b`: Home renders from `document_records` — Option C) are deferred to **Wave 3.1** and are not advertised at launch.  

## **5.1 Pricing, Conversion & Post-Wave 4 Sustainability**

* **PPP Pricing & Launch Offer:** Anchor at \$9.99–\$12.99 USD (US/EU/UK) and ₹299–₹499 INR (India) via Google Play regional pricing, with a 30-day "Founding Supporter" launch offer (\$6.99 USD / ₹199 INR).  
* **Preview-Before-You-Pay:** Free users browse the full Region Pack catalog and Community Registry with field previews; Pro gates activation and one-tap import.  
* **Ranked Intent-Based Triggers:** Wave 3 live triggers: (1) 2nd concurrent Region Pack, (2) 11th saved card, (3) selective PDF image/page export, (4) multi-region selective `.kards` export. Wave 3.1 adds Family Profiles (ranked #2) and the 4th custom template / Community one-tap import (ranked #5). Never use timed pop-ups.  
* **Post-Wave 4 Revenue:** Optional annual E2EE Multi-Device Sync add-on (\$9.99–\$14.99/yr, clearly tied to cross-device sync infrastructure while local Pro stays one-time forever) and an optional Settings "Supporter / Tip Jar".  
* **Play Billing & Offline Resilience:** `kards_pro_lifetime` via `billing-ktx` 9.2.1 (or 8.3.0; Google Play stopped accepting Billing Library 7.x for new apps and updates on Aug 31, 2026, and the extension ended Nov 1, 2026) with AES-256-GCM encrypted offline entitlement caching (backed by `KeyManager`'s VMK) so Pro works indefinitely in Airplane Mode, plus clean `PurchaseState.PENDING` handling for India UPI payments.

# **6\. Phased Implementation Roadmap (Waves 1–4 + 3.1)**

| Wave | Focus | Key Deliverables | Strategic Rationale |
| :---- | :---- | :---- | :---- |
| **Wave 1** | Extraction Pipeline Interpreter & CVV Fix | Generic Java/Kotlin pipeline interpreter (`crop`, `threshold`, `ocr`, `regex`, `validate`, `reject_if`, `fallback`), dependency sorting, credit card & CVV pipelines moved to JSON | Highest-value reliability fix on cards already supported in production |
| **Wave 1.5** | Full Card Field Extraction (Schema v2) | `KARDS-109` to `KARDS-114`: `schemaVersion: 2` (`bin_lookup`, `position_filter`, `length_by_type`, candidate-level `reject_if`), longest-prefix BIN resolver, Amex/Security Code CVV hardening, full migration of `CardTextAnalyzer.kt` to `credit_card.json`, expanded 7-field golden benchmark | Eliminates all remaining hardcoded card parsing in `CardTextAnalyzer.kt` before scaling to multi-country Region Packs in Wave 2 |
| **Wave 2** | India & US Region Packs | `KARDS-201` to `KARDS-210`: Schema v2.1 capture router (`aadhaar_secure_qr`, `aamva_pdf417`, `icao_mrz`, `barcode_passthrough`), Universal "Smart Scan" auto-router (`KARDS-203`), generic encrypted `DocumentRecord` entity with `profileId` (`KARDS-202`), declarative UI layout hints & `requiredCapabilities`, detached SHA-256 pack loader (\<100ms), `global`/`in`/`us` packs (11 doc types), destructive pack disable \+ region-scoped `.kards` backup/import, Pack Health indicator, and zero-PII WorkManager expiry reminders | Delivers the core content that makes Kards immediately valuable and worth paying for |
| **Wave 2.1** | Vault Recovery, Secure Export & Locale Hardening | `KARDS-211` to `KARDS-215`: Locale-aware date formatting (document-region OCR parsing \-\> ISO-8601 storage \-\> dynamic system-locale UI display; `MM/YY` exempt), 30s clipboard auto-clear (`EXTRA_IS_SENSITIVE` \+ `OnPrimaryClipChangedListener`), mandatory App Fallback Master Password (2-tier VMK key-wrapping envelope), in-memory password-protected PDF export (Base), and reusable `ExportOptionsDialog` selective PDF image/page export (Pro) | Prevents permanent vault lockout on Android Keystore invalidation, secures shared PDFs and clipboard copies, and delivers locale-native date UX for expats |
| **Wave 3** | Play Billing, Option A Monetization & Vault UX | `KARDS-303`, `304`, `306`, `307`, `308`, `309`: Play Billing 9.2.1 (`kards_pro_lifetime`, `billing-ktx`) with encrypted offline entitlement cache & India UPI pending handling, `EntitlementManager` enforcing Option A with v1.0.7 grandfathering & contextual Pro paywall, Preview-Before-You-Pay region catalog & PPP/Founding Supporter pricing, Card-Face Quick Actions & Pinned \"Active Trip\" deck (`isPinned`, next free `.sqm`), Zero-PII SQLDelight FTS5 search (`document_search_fts`, next free `.sqm`; `34.sqm` is already used by Wave 2's `extraImageRefsJson`), and sandbox QA, R8/DEX audit & staged 10% \-\> 100% production rollout | Establishes one-time Pro revenue and daily-use vault UX |
| **Wave 3.1** | Custom Templates & Family Profiles (Deferred) | `KARDS-301`, `KARDS-302`, `KARDS-305`: Custom Card Template Builder UI (Manual \+ Photo \+ Barcode/QR \+ legacy `CustomCard` migration; `custom_templates` table on the next free `.sqm` if stored in SQLDelight), offline `.kards-template.json` Share/Import with 3-Tier Trust Badges & ReDoS linter/150ms timeout, and Family Profiles (`VaultProfile.sq`, next free `.sqm`, Home filter chips, profile-aware expiry reminders; `KARDS-305b` also moves Home rendering to `document_records` — Option C) | Adds extensibility and household Pro features after billing is live |
| **Wave 4** | Community Registry & 3rd Region Pack | `KARDS-401` to `KARDS-408`: Option C Custom-Template OCR (Tap-to-Fill OCR chip picker Free; No-Code Smart Presets *After Label*/*Digits*/*Date*/*Phone* Free up to 3 templates; collapsed Advanced Regex Pro), public static `kards-community-registry` repo \+ GitHub Actions CI (Schema v2.1 \+ ReDoS linter \+ SHA-256 `registry-index.json`), in-app Community Registry Browser (Preview-Before-Pay Free / one-tap verified import Pro), Static Web Template Studio (GitHub Pages), official Germany (`de`) Region Pack (`de:personalausweis`, `de:fuehrerschein`, `de:gesundheitskarte`, `de:bahncard`), OTA static semver pack updates \+ zero-PII "Report Layout Change" loop, and Wave 4 golden regression & security audit | Expands ecosystem organically with zero backend maintenance |

# **7\. Security, Privacy & Non-Functional Requirements**

* **Zero-Knowledge Local Storage:** All card records and sensitive fields remain encrypted locally on-device using SQLDelight \+ SQLCipher and Android Keystore-backed keys.  
* **No Accounts / No Telemetry on Card Data:** Community registry and region pack downloads use static files over HTTPS with SHA-256 checksum verification; no user account or server-side card storage is required.  
* **R8 / ProGuard Hygiene:** Maintain tight keep rules to stay compliant with Google Play Console DEX optimization thresholds (avoid blanket keeps on `androidx.compose.**` and `org.bouncycastle.**`).  
* **Zero-PII Diagnostics & Logcat Hygiene:** Never log raw OCR text, `CardDetails`, or extracted field values in either debug or release builds; debug traces (gated behind `BuildConfig.DEBUG`) may record only step names, pass/fail booleans, and execution latency in milliseconds.  
* **App Fallback Master Password (2-Tier Key-Wrapping Envelope):** Mandatory setup during onboarding and post-update migration (\>=8 chars with letter, number, and special character, plus explicit zero-server warning). KeyManager.kt already stores a Keystore-wrapped 256-bit DB passphrase (`encrypted_db_passphrase` \+ `iv_db_passphrase` in `secure_prefs`), so KARDS-213 only adds the second password-wrapped copy (`vmk_password_wrapped` via PBKDF2-HMAC-SHA256 \>=310,000 iterations or Argon2id \+ AES-256-GCM) without re-encrypting the SQLCipher database or `.enc` images. On Keystore invalidation, recovery unwraps the VMK and re-wraps it under a fresh Keystore key, protected by progressive lockout after failed attempts.  
* **Clipboard Auto-Clear (Free Baseline Security):** Every copy operation attaches `ClipDescription.EXTRA_IS_SENSITIVE = true` (API 33+) and starts a 30-second Application-scoped coroutine timer paired with `OnPrimaryClipChangedListener` (canceling on external copy without relying on blocked Android 10+ background `primaryClip` reads). Auto-clear toasts display only when Kards is in the foreground.  
* **In-Memory Password-Protected PDF Export:** PDF exports default to password protection enabled, rendering `PdfDocument` into an in-memory `ByteArrayOutputStream` and encrypting directly with a distinct random 32-byte owner password before writing to disk (zero plaintext temporary PDFs in `cacheDir`, R8-safe encryption library). Selective image/page picking (`ExportOptionsDialog` \+ `DocumentExportController`) is gated to Pro.  
* **Locale-Aware Date Separation:** OCR/scanner parsing follows the issuing document's regional standard (e.g., `dd/MM/yyyy` for India, `MM/dd/yyyy` for US), canonical storage normalizes strictly to ISO-8601 (`yyyy-MM-dd`) \+ `expiryEpochMs`, and UI display resolves dynamically from the device system locale via KMP `PlatformDateLocaleProvider` (`en_IN`/`hi_IN`, `en_US`, `de_DE`, `ja_JP`; payment card `MM/YY` exempt).  
* **KMP :shared Portability & ReDoS Protection:** Keep core schema, dependency sorting, BIN/AAMVA/MRZ parsers, date normalization, and `.kards` crypto logic in `shared/commonMain` for future iOS readiness; enforce a static regex complexity / ReDoS linter in CI and execution timeouts on side-loaded community regexes.

