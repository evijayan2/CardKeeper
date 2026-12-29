# **Kards — Architecture, UX, Community & Monetization Deep Dive**

**Document Metadata**

* **Product:** Kards (CardKeeper)  
* **Owner:** ImpactFlow Labs LLC (Vijay Elangovan)  
* **Date:** December 24, 2026  
* **Companion Document:** [Kards — Product Requirements Document (PRD)](https://docs.google.com/document/d/1yItyINIXjfBtJKzP4OBfDyu6Tc-2eISKLxWgJTLUAWQ/edit)  
* **Purpose:** Consolidates codebase audit findings and locked product, UX, principal engineering, security, community, and monetization architecture across Waves 1–4 (KARDS-101 to KARDS-408).

# **1\. Product Positioning, Target Personas & Core Invariants**

* **Core Differentiator:** Zero-account, 100% offline-first SQLCipher vault paired with a declarative JSON extraction engine—scaling globally without backend infrastructure or constant APK releases.  
* **Target Personas:**  
  * **Privacy-First Everyday Users:** Want credit cards, IDs, and memberships digitized on-device without cloud accounts or recurring subscriptions.  
  * **Expats & Multi-Nationals:** Manage documents across multiple countries (e.g., India PAN/Aadhaar/Voter ID \+ US Driver's License/Credit Cards); highest-intent buyers for multi-region packs.  
  * **Household Organizers:** Manage passports, IDs, and insurance for spouses, children, and parents; primary buyers for Family Profiles and multi-region encrypted backup/restore.  
* **Non-Negotiable Invariants:**  
  * 4 immutable top-level categories (`Finance`, `Identity`, `Travel`, `Rewards`) define security posture and policy boundaries; card types underneath are extensible JSON data.  
  * Never paywall security, encryption, vault recovery, or offline access.  
  * Zero PII in logs, crash reports, WorkManager notifications, or Pack Health telemetry.  
  * Tight R8/ProGuard hygiene (no blanket keeps on `androidx.compose.**` or `org.bouncycastle.**`).

# **2\. Effortless UX & Daily Utility Architecture**

* **Universal "Smart Scan" Auto-Router (Wave 2 — KARDS-203):** Replaces 5-tap manual category/type selection with a single floating Smart Scan camera entry point running a lightweight on-device pre-classifier across active packs:  
  * PDF417 with `ANSI`  / `AAMVA` header \-\> `us:drivers_license`  
  * 2-line `P<` TD3 MRZ \-\> `global:passport`  
  * 3-line `C1` / `C2` TD1 MRZ \-\> `us:green_card`  
  * 3-line `IDD<<` German TD1 MRZ \-\> `de:personalausweis`  
  * Numeric BigInteger QR (\>500 digits) \-\> `in:aadhaar`  
  * 13–19 digit Luhn match \-\> `global:credit_card`  
  * 10-char `[A-Z]{5}[0-9]{4}[A-Z]` match \-\> `in:pan`  
* **Category-Aware Friction:** Biometric unlock at app launch; re-prompt only when revealing or copying sensitive `Identity`/`Finance` fields. `Rewards` cards open in 1 tap to fullscreen auto-max-brightness barcodes for checkout speed.  
* **Card-Face Quick Actions:** Surface primary actions (Copy Number with 30s auto-clear, Show Barcode, Share Encrypted PDF) directly on the card tile.  
* **Pinned "Active Trip" Deck:** Pin up to 4 travel documents on Free (Passport, Global Entry KTN, Travel Insurance, Primary Card) and up to 10 on Pro to the top of Home.  
* **Zero-PII Offline Search (KARDS-308):** SQLDelight FTS5 (`document_search_fts`, added on the next free `.sqm`; `34.sqm` is already used; spike FTS5 support in SQLCipher 4.12.0 first and fall back to FTS4 or a plain index table if unsupported) inside `:shared`, replacing the current in-memory `combine()` across the legacy, custom-card and document-record repositories in `SearchRepository.kt` and removing `CustomCard.sq`'s sensitive `cardNumber LIKE` query. Index is restricted strictly to non-sensitive metadata (`displayTitle`, `issuer`, `category`, `profileName` (empty until Wave 3.1 Family Profiles), tags)—never indexing PANs, CVVs, or UIDs.

# **3\. Principal Engineering & Future-Proof Extensibility**

* **Schema v2.1 Unification:** Legacy `ocrProfile.patterns` is deprecated. All document types use declarative `extractions` \+ `captureModes` dispatched by `DocumentCaptureRouter` across 5 native zero-new-dependency engines (`mlkit_text`, `aadhaar_secure_qr`, `aamva_pdf417`, `icao_mrz`, `barcode_passthrough`).  
* **Declarative UI Layout Hints (Wave 2 — KARDS-201):** Extend Pack JSON with optional presentation hints per field (`displayOrder`, `cardFaceSlot: "primary" | "secondary"`, `inputType: "text" | "date" | "phone" | "masked_id"`, `quickCopy: true`) and `cardColorToken` per document type so new regional and community cards render natively with zero Compose code changes.  
* **Capability-Based Graceful Degradation (Wave 2 — KARDS-201):** Packs declare `requiredCapabilities` (e.g., `["icao_mrz"]`, `["nfc_epassport"]`). Older clients lacking a capability degrade gracefully to Photo \+ Manual Entry rather than rejecting the pack.  
* **Zero-Migration Family Profiles Prep (Wave 2 — KARDS-202):** Bake `profileId: String = "self"` into `DocumentRecord` in Wave 2 so Wave 3.1 Family Profiles ship as a clean UI filter chip with zero changes to `document_records` (Family Profiles add `VaultProfile.sq` on the next free `.sqm`).  
* **KMP `:shared` iOS Readiness:** Keep `PipelineSchema`, `PipelineDependencySorter`, `BinLookupEvaluator`, `AamvaParser`, `IcaoMrzParser`, `DateNormalizer`, and `.kards` crypto envelope strictly inside `shared/commonMain` so \~70% of core logic and 100% of packs/templates port directly to iOS later.  
* **Per-Pack Golden Regression & ReDoS Linter:** Pair every official pack with synthetic golden fixtures in CI and run a static regex complexity / ReDoS linter so malformed community regexes cannot stall CameraX.

## **3.1 Codebase Audit Findings & Zero-Kotlin Community Architecture**

* **SQLDelight \+ SQLCipher (Not Room):** Active database is `SqlDelightDatabase` in `:shared` (12 `.sq` tables, currently at migration `34.sqm`) backed by SQLCipher `4.12.0`. `DocumentRecord.sq` targets SQLDelight (`33.sqm`), migrating 10 legacy tables while preserving `OrganizationMetadata` (`folderName`, `tags`), and removing unused Room `2.8.4` / KSP declarations from `app/build.gradle.kts`.  
* **Zero-Kotlin Dynamic Community Path:** Existing `DocumentPipelineRunner` already accepts `extractionSpec: ExtractionSpec?` and returns `Map<String, String>`. Making `assetPath: String? = null` nullable, wrapping existing native scanners (`AadharQrScanner`, `DriverLicenseScanner`, `PassportScanner`, `GreenCardScanner`) and 5 existing Schema v2 JSONs (`credit_card.json`, `aadhaar.json`, `pan_card.json`, `insurance_card.json`, `cheque.json`) behind `DocumentCaptureRouter`, and migrating per-card tables/forms to `DocumentRecord` \+ dynamic Compose rendering enables 95% of community card additions to be 100% JSON-only with zero Kotlin code or APK releases.  
* **Critical Codebase Audit Security & Reliability Fixes:**  
  * `ExpirationCheckWorker.kt` process-death failure (`KeyManager.cachedPassphrase == null`) fixed via a **zero-PII local expiry schedule index in DataStore** (`documentId`, `packId`, generic `displayLabel`, `expiryEpochMs`, `reminderDays` — `KARDS-209`).  
  * `AndroidBackupManager.kt` plaintext `cacheDir/restore_temp_*` extraction during import fixed by streaming decryption/re-encryption **strictly in memory** in `.kards` v2 while preserving backward-compatible v1 restore (`KARDS-207`).  
  * `KeyManager.kt` already generates a random 256-bit VMK wrapped by Android Keystore AES-GCM, simplifying `KARDS-213` to adding only the second password-wrapped copy (`vmk_password_wrapped`) with zero DB or `.enc` image re-encryption.

# **4\. Wave 2 Scope Additions & Strict Data-Isolation Lifecycle**

## **4.1 Exact Wave 2 Ticket Enhancements (KARDS-201 to KARDS-203)**

| Ticket | Original Scope | Wave 2 Deep-Dive Addition |
| :---- | :---- | :---- |
| `KARDS-201` | Region Pack Schema v2.1, `packId:typeId` namespacing, detached SHA-256 loader (\<100ms) | Add optional UI layout hints (`displayOrder`, `cardFaceSlot`, `inputType`, `quickCopy`, `cardColorToken`) and `requiredCapabilities` graceful degradation |
| `KARDS-202` | Generic encrypted `DocumentRecord` entity & credit card migration | Target SQLDelight `DocumentRecord.sq` (migration `33.sqm`) \+ `profileId: String = "self"` column \+ remove unused Room 2.8.4/KSP dependencies |
| `KARDS-203` | `DocumentCaptureRouter` (`mlkit_text`, `aadhaar_secure_qr`, `aamva_pdf417`, `icao_mrz`, `barcode_passthrough`) | Wrap existing native scanners, extract pure-Kotlin AAMVA/MRZ parsers to `:shared`, and add Universal "Smart Scan" lightweight pre-classifier (5 pts) |
| `KARDS-204` | Region Packs (Global, US, India) | Consolidate into 14-document roster preserving `us:green_card`, `global:gift_card`, and `global:cheque` |
| `KARDS-207` | Encrypted `.kards` Backup & Restore | Streaming in-memory `.kards` v2 restore eliminating `cacheDir` plaintext temporary files while preserving backward-compatible v1 restore |
| `KARDS-209` | Card Expiry Reminders | Zero-PII DataStore expiry schedule index fixing `ExpirationCheckWorker.kt` background process-death failure |

## **4.2 Destructive Pack Disable & Zero-Leakage `.kards` Backup/Import**

* **Strict Pack Ownership:** Disabling a Region Pack permanently purges its `DocumentRecord` rows (`PRAGMA secure_delete = ON`), encrypted front/back image files, WorkManager expiry reminders, and Pack Health entries.  
* **Backup Guardrail:** If \>= 1 document exists in the pack being disabled, block toggle and present: (1) **"Backup \[Region\] & Disable"** (purges only after backup file is written and verified non-empty), (2) biometric-confirmed **"Delete Without Backup"**, or (3) **Cancel**.  
* **Zero-Leakage `.kards` Format:** Outer unencrypted header holds strictly `backupVersion`, KDF (`PBKDF2-HMAC-SHA256` / `Argon2id`), `salt`, `iv`, `cipher` (`AES-256-GCM`)—zero plaintext region names. Inner encrypted payload partitions records by `packId` plus attachments.  
* **Region-Gated Selective Import:** Decrypts in memory; unlocks checkboxes only for currently enabled packs. Disabled regions are locked with inline guidance (*"India region is disabled. Enable India in Region Settings to import."*). Partial restores skip disabled regions cleanly, and UUID deduplication makes re-importing the same file later idempotent.

# **5\. Wave 2.1 Security, Vault Recovery & Locale Hardening (KARDS-211 to KARDS-215)**

| Ticket | Proposal | Tier | Locked Technical Architecture |
| :---- | :---- | :---- | :---- |
| `KARDS-211` | Locale-Aware Date Formatting | Base (Free) | 3-layer separation: document-region OCR parsing \-\> ISO-8601 (`yyyy-MM-dd`) storage \-\> dynamic system-locale UI display via KMP `PlatformDateLocaleProvider` (`en_IN`/`hi_IN`, `en_US`, `de_DE`, `ja_JP`; fixes `in_IN` bug; `MM/YY` exempt) |
| `KARDS-212` | Clipboard Auto-Clear (30s) | Base (Free) | `ClipDescription.EXTRA_IS_SENSITIVE = true` (API 33+) \+ 30s Application-scoped coroutine \+ `OnPrimaryClipChangedListener` (avoids blocked Android 10+ background `primaryClip` reads); foreground-only clear toast |
| `KARDS-213` | App Fallback Master Password | Base (Free) | Mandatory onboarding & update setup (\>=8 chars, letter+number+special, zero-server warning). `KeyManager.kt` already has the 256-bit VMK Keystore wrap, so implementation adds only the second password-wrapped copy (`vmk_password_wrapped` via PBKDF2 \>=310k / Argon2id \+ AES-256-GCM) \+ `AuthActivity` recovery flow (5 pts). Zero DB or `.enc` image re-encryption; progressive lockout |
| `KARDS-214` | PDF Export Password Protection | Base (Free) | Default-on AES encryption rendered strictly in memory (`ByteArrayOutputStream`, zero plaintext temp files in `cacheDir`), random 32-byte owner password, R8-safe Android encryption library |
| `KARDS-215` | Selective PDF Image/Page Export | Pro | Generic `ExportableImage` \+ reusable `DocumentExportController` powering `ExportOptionsDialog` across all 10 legacy routes and Wave 2's dynamic `DocumentRecord` screen |

# **6\. Self-Sustaining Community Ecosystem (Zero-Server, High Trust)**

* **Zero-Code Contribution Loop:**  
  * **In-App:** "Share Template" strips personal values into `.kards-template.json` \+ one-tap "Submit to Community".  
  * **Static Web Template Studio (GitHub Pages):** Zero-backend visual template builder with live synthetic OCR regex testing and one-click GitHub PR generation.  
* **Three-Tier Trust Model:**

| Trust Tier | Source | Allowed Capabilities | UI Experience |
| :---- | :---- | :---- | :---- |
| **Official** | ImpactFlow Labs (`global`, `in`, `us`, `de`) | All engines (`mlkit_text`, QR, PDF417, MRZ) | Green verified shield; bundled or SHA-256 verified |
| **Community Verified** | GitHub Registry (CI schema \+ ReDoS-checked \+ reviewed) | `mlkit_text`, `barcode_passthrough`, custom fields | Blue community badge; one-tap Pro import |
| **Local / Unverified** | Side-loaded `.json` (WhatsApp/Telegram) | Manual entry \+ `barcode_passthrough` \+ timeout-guarded regex | Amber notice (*"Unverified template — inspect fields before saving"*) |

* **Pack Health \-\> Community QA Loop:** When `consecutiveFailures >= 3` (`Needs Update`), surface a one-tap "Report Layout Change" button generating a pre-filled zero-PII GitHub issue (`packId`, `qualifiedTypeId`, `packVersion`, failed step names).

## **6.1 Wave 3.1 \-\> Wave 4 Custom Template & OCR Progression**

* **Wave 3.1 (Option A — KARDS-301, KARDS-302):** 3-step Visual Template Builder (Manual \+ Photo \+ `barcode_passthrough`) with legacy `CustomCard` migration, zero-PII `.kards-template.json` Share/Import, 3-Tier Trust Badges, capability sandboxing, static ReDoS linter (no nested quantifiers, backreferences, or \>250-char patterns), 150ms per-step coroutine timeout, and 10KB OCR input cap.  
* **Wave 4 (Option C — KARDS-401, KARDS-402, Community-First Pricing Split):** Tap-to-Fill OCR chip picker (**Free** on all custom cards, zero schema changes), No-Code Smart Presets (*After Label*, *Fixed-Length Digits*, *Date*, *Phone* via `:shared` `SmartPresetCompiler` compiling to ReDoS-safe Schema v2.1 JSON — **Free** up to 3-template cap to fuel high-quality community shares), and collapsed Advanced Regex \+ Live Tester (**Pro**).  
* **Wave 4 Community Infrastructure & Germany Pack (KARDS-403 to KARDS-407):** Public `kards-community-registry` repo \+ GitHub Actions CI (Schema v2.1, ReDoS linter, synthetic fixtures, PII guard, detached `.sha256`, `registry-index.json` on GitHub Pages/jsDelivr), in-app Community Registry Browser (Preview-Before-Pay Free / one-tap SHA-256 verified import Pro), Static Web Template Studio, official **Germany (`de`) Region Pack** (`de:personalausweis` TD1 MRZ, `de:fuehrerschein`, `de:gesundheitskarte`, `de:bahncard`; `de:steuer_id` excluded; `de`/`en` i18n \+ `dd.MM.yyyy`), and OTA static semver pack updates \+ zero-PII "Report Layout Change" loop.

# **7\. Trust-First Monetization & Go-to-Market Strategy (Option A)**

* **Option A Split:**  
  * **Free Forever:** All security/encryption/offline features, `global` \+ **1 active Region Pack**, **up to 10 cards total**, **up to 4 pinned "Active Trip" cards**, up to 3 custom templates, local expiry reminders, full-item password-protected PDF export, and single-region offboarding `.kards` export when disabling/switching a pack.  
  * **One-Time Pro Unlock:** Unlimited cards, **up to 10 pinned "Active Trip" cards**, unlimited/multi-region packs, selective PDF image/page export, and full multi-region selective `.kards` export (restore/import is never gated; with encrypted offline Play Billing entitlement caching). `kards_pro_lifetime` also unlocks unlimited custom templates, Community Registry one-tap import, and Family Profiles once **Wave 3.1** ships.  
* **Preview-Before-You-Pay:** Free users browse all Region Packs with field previews (Community Templates previews arrive with Wave 3.1); Pro gates activation and one-tap import.  
* **Ranked Intent-Based Conversion Triggers (No Timed Pop-Ups):** Wave 3 live triggers: (1) 2nd concurrent Region Pack, (2) 11th saved card, (3) selective PDF image/page export, (4) multi-region selective `.kards` export. Wave 3.1 adds Family Profiles (ranked #2) and the 4th custom template / Community one-tap import (ranked #5).  
* **v1.0.7 Grandfathering Rule (KARDS-304):** Existing users upgrading with \>10 saved cards retain full view, edit, export, and delete access; the 10-card Free cap gates only creating new cards while `totalCards >= 10`.  
* **Play Billing Offline & India UPI Resilience (KARDS-303):** `kards_pro_lifetime` via `billing-ktx` 9.2.1 (or 8.3.0; Google Play stopped accepting Billing Library 7.x for new apps and updates on Aug 31, 2026, and the extension ended Nov 1, 2026) with AES-256-GCM encrypted offline entitlement cache (wrapped by `KeyManager`'s VMK) so Pro works indefinitely in Airplane Mode, plus clean `PurchaseState.PENDING` handling for India UPI payments (never unlocking until `PURCHASED` \+ `acknowledgePurchase`).  
* **Wave 3 Launch Scope (deferred features):** Wave 3 ships Play Billing (`KARDS-303`), `EntitlementManager` + paywall (`KARDS-304`), preview catalog & pricing (`KARDS-306`), Card-Face Quick Actions + Pinned deck (`KARDS-307`), zero-PII FTS5 search (`KARDS-308`) and staged rollout (`KARDS-309`). Custom card templates (`KARDS-301`, `KARDS-302`) and Family Profiles (`KARDS-305`) are deferred to **Wave 3.1**; at launch Pro unlocks unlimited cards, up to 10 pinned cards (Free = 4), multi-region packs, selective PDF export and multi-region selective `.kards` export (restore/import is never gated). `KARDS-305b` will move Home rendering to `document_records` (Option C).  
* **Pricing & Staged Launch:** Anchor at **\$9.99–\$12.99 USD** (US/EU/UK) and **₹299–₹499 INR** (India PPP), with a 30-day **"Founding Supporter"** launch offer (\$6.99 USD / ₹199 INR). Staged Play Store rollout (10% \-\> 25% \-\> 50% \-\> 100%).  
* **Post-Wave 4 Sustainable Revenue:**  
  * Optional annual **E2EE Multi-Device Sync Add-On** (\$9.99–\$14.99/yr) clearly tied to cross-device sync infrastructure while local Pro stays one-time forever.  
  * Optional **"Supporter / Tip Jar"** in Settings for privacy-community patrons.  
* **Privacy-Safe KPIs:** Play Console install-to-Pro conversion (target 3%–6%), regional conversion split (US vs. India), 24-hour uninstall rate, crash-free rate (\>99.5%), and local opt-in Pack Health match rates.

# **8\. Prioritized Execution Matrix (Waves 2–4)**

| Priority | Initiative | Pillar | Target Wave |
| :---- | :---- | :---- | :---- |
| 1 | `profileId` \+ SQLDelight `DocumentRecord.sq` (33.sqm) \+ Room cleanup \+ UI layout hints \+ `requiredCapabilities` | Extensibility | Wave 2 (`KARDS-201`, `KARDS-202`) |
| 2 | Universal "Smart Scan" auto-router, pure-Kotlin parsers to `:shared`, 14-doc roster, in-memory `.kards` v2 restore, and DataStore expiry index | Ease of Use & Reliability | Wave 2 (`KARDS-203`–`KARDS-210`) |
| 3 | App Fallback Master Password (`vmk_password_wrapped`), 30s Clipboard Auto-Clear, In-Memory PDF Encryption, Locale Dates & Selective PDF Export | Security & UX | Wave 2.1 (`KARDS-211`–`KARDS-215`) |
| 4a | Play Billing 9.2.1 \+ Offline Cache \+ UPI Pending, Grandfathering Rule, Preview-Before-Pay Catalog & Pricing, Card-Face Quick Actions, Pinned \"Active Trip\" Deck (`isPinned`, next free `.sqm`), SQLDelight FTS5 Search (`document_search_fts`, next free `.sqm`) & Selective `.kards` Export | UX & Monetization | Wave 3 (`KARDS-303`, `304`, `306`–`309`) |
| 4b | Visual Template Builder (Option A), `.kards-template.json` Share/Import & 3-Tier Trust Badges, Family Profiles (`VaultProfile.sq`, next free `.sqm`) with Option C Home refactor | Extensibility & Households | Wave 3.1 (`KARDS-301`, `302`, `305`) |
| 5 | Tap-to-Fill OCR Chip Picker (Free), No-Code Smart Presets (Free) \+ Pro Regex, Public Registry CI \+ App Browser, Static Web Template Studio, Germany (`de`) Pack & OTA Semver Updates | Community & Expansion | Wave 4 (`KARDS-401`–`KARDS-408`, 34 pts) |
| 6 | Optional Annual E2EE Multi-Device Sync Add-On (\$9.99–\$14.99/yr) & Supporter Tip Jar | Sustainable Revenue | Post-Wave 4 |
| 7 | Kards for iOS via KMP `:shared` reuse (\~70% logic \+ 100% packs/templates) | Platform Expansion | Wave 5 |

