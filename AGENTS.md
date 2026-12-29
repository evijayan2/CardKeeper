# AGENTS.md — Kards (CardKeeper)

> **Purpose:** Authoritative operating manual for AI coding agents (Claude Code, Codex, Gemini CLI, Cursor, Copilot) and human contributors working on **Kards (`com.impactflowlabs.cardkeeper`)**. Read this file completely before planning, editing, or generating code.

---

## 1. Project Identity & Verified Build Stack

- **Product:** Kards (CardKeeper) — Local-first, encrypted Android card & document vault.
- **Owner:** ImpactFlow Labs LLC
- **Repository:** `https://github.com/evijayan2/Cardkeeper/`
- **Namespace / Application ID:** `com.impactflowlabs.cardkeeper`
- **Modules:** `:app` (Android UI/CameraX/ML Kit/Billing) + `:shared` (shared domain/logic — check `:shared` before duplicating pure Kotlin models or parsers).
- **SDK & Toolchain:** `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`, JVM target `17`, KSP enabled.
- **Verified Libraries (Do NOT add duplicates):**
  - **UI:** Jetpack Compose (`compose-bom:2025.12.01`), Material 3, Navigation Compose `2.9.6`, Coil 3 (`3.0.4`).
  - **Serialization:** `kotlinx-serialization-json:1.7.0` (`kotlin("plugin.serialization")`) — **use this exclusively**; do not add Gson or Moshi.
  - **Coroutines & Time:** `kotlinx-coroutines-play-services:1.7.3` (use `.await()` for ML Kit tasks), `kotlinx-datetime:0.6.1`.
  - **Storage & Security:** SQLDelight `2.0.2`, SQLCipher `4.12.0`, Bouncy Castle `1.70`, AndroidX Biometric `1.1.0`, DataStore Preferences `1.1.7`, WorkManager `2.10.0` (pulls in `androidx.room:room-runtime:2.6.1` transitively for its internal `WorkDatabase`).
  - **Scanning & OCR:** CameraX `1.5.2`, ML Kit Text Recognition `19.0.1`, ML Kit Document Scanner `16.0.0`, ML Kit Barcode Scanning `18.3.1`, Play Services Code Scanner `16.1.0`, ZXing Core `3.5.4`.
  - **Testing:** **JUnit 5** (`junit-jupiter:5.10.0` via `useJUnitPlatform()`), **MockK** `1.14.7`, **Google Truth** `1.4.5`, `kotlinx-coroutines-test:1.10.2`, **Turbine** `1.2.1`.
  - **Play Billing:** `com.android.billingclient:billing-ktx:9.2.1` (added in Wave 3 / `KARDS-303`; 7.x is no longer accepted by Google Play for updates).

---

## 2. Non-Negotiable Architectural Invariants

Violating any rule below is a blocking PR defect:

1. **Four Fixed Top-Level Categories Only**
   - The app defines exactly **4 immutable top-level categories**: `finance`, `identity`, `travel`, `rewards`.
   - Do **not** add, rename, or remove top-level categories. They define security posture, default icons, and sensitive-field masking rules.
   - All extensibility lives in the **card type** layer underneath via JSON templates declaring one of these 4 categories.

2. **Declarative JSON Over Hardcoded OCR Branches**
   - **Never** add card-type-specific `if/else` or `when` OCR parsing branches in Kotlin/Java (e.g., no `if (type == "voter_id")` or hardcoded CVV parsing).
   - All extraction logic must be expressed as ordered pipeline steps in JSON and executed by the generic `PipelineInterpreter`.

3. **Zero-Account, Local-First Privacy**
   - **Never** introduce user accounts, cloud telemetry, analytics on card contents, or mandatory runtime network calls.
   - Region packs and community templates are static JSON files downloaded once over HTTPS, verified by SHA-256 checksum, and cached locally for 100% offline use.

4. **Strict PII & Secret Hygiene**
   - All card records and sensitive fields (`"sensitive": true`) must be encrypted at rest using SQLDelight + SQLCipher with Android Keystore-backed keys.
   - **Never** log, print, or include in exception messages any extracted field values (card numbers, CVVs, PANs, Aadhaar, EPIC numbers, names).
   - Debug traces (strictly gated behind `BuildConfig.DEBUG`) may record only step names, pass/fail booleans, and latency in milliseconds—**never raw OCR text or extracted values**.
   - **Never** commit real personal IDs, credit card photos, `.jks` keystores, or `key_pass.txt` files. Use synthetic/masked fixtures only.

5. **Trust-First Freemium Boundary**
   - **Never** paywall security, biometric lock, SQLCipher encryption, offline local storage, or built-in region packs.
   - Pro (one-time unlock via Google Play Billing, introduced in Wave 3 / `KARDS-303`) gates only the Option A limits: unlimited saved cards (Free = up to 10 total), pinned "Active Trip" cards (Free = up to 4, Pro = up to 10), multi-region packs (Free = `global` + 1 active pack), selective PDF image/page export, and multi-region selective `.kards` export. Restore/import is never gated. Custom card templates (Free cap = 3), community registry imports and Family Profiles are outside the Wave 3 release; templates and Family Profiles are deferred to Wave 3.1.
   - Verified Play Billing entitlements must be cached encrypted locally (e.g., DataStore/encrypted prefs) so Pro users never lose access offline.

---

## 3. Declarative OCR & Extraction Pipeline Contract (Wave 1)

### 3.1 Schema & Versioning
- Every extraction definition must carry an integer `schemaVersion`.
- Model pipeline steps as `@Serializable` Kotlin sealed classes using `kotlinx.serialization` (`@SerialName` per `op`). Pure Kotlin schema models and dependency sorting should live in `:shared` if platform-agnostic, while `Bitmap` / ML Kit executors live in `:app`.
- Unknown `op` types or unsupported `schemaVersion` values must throw a typed `UnsupportedPipelineException` and degrade gracefully in the UI—never crash.

### 3.2 Supported Pipeline Operations
| Operation (`op`) | Behavior & Implementation Requirements |
| :--- | :--- |
| `crop` | Locate `anchor` text (case-insensitive) from cached full-frame ML Kit `Text`, expand by `paddingPx`, and **clamp safely** to bitmap bounds. |
| `threshold` | Convert working bitmap to grayscale and apply binary thresholding at `value` (e.g., `180`). |
| `ocr` | Execute `mlkit_text` (via `kotlinx-coroutines-play-services` `.await()`) on `scope: "full"` (reusing cached `Text` from `ExtractionContext`) or on the current working bitmap. |
| `regex` | Extract candidate substring matching `pattern`, applying optional `strip` character removal (e.g., `"[ -]"`). |
| `validate` | Run built-in validators: `rule: "luhn"` (standard Luhn checksum) or `rule: "regex"`. |
| `reject_if` | Cross-field negative check (e.g., `rule: "equals_suffix"`, `refField: "card_number"`, `length: 4`). |
| `fallback` | Declarative retry block (`onStepFail`, `override` with `stepIndex` + updated params). Enforce a **hard max retry guard** (default: 1 pass) to prevent infinite loops. |

### 3.3 Execution & Memory Rules
- **Topological Dependency Sorting:** Inspect `refField` references and execute referenced pipelines before dependent ones (e.g., `card_number` before `cvv`) regardless of JSON key order. Detect and reject dependency cycles before execution.
- **Multi-Frame / Two-Sided Sessions:** `ExtractionContext` must survive across front-and-back card capture sessions so back-side CVV validation can reference front-side `card_number`.
- **Bitmap Memory Discipline:** Recycle every intermediate cropped/thresholded `Bitmap` immediately after its step completes to prevent OOM crashes on mid-range Android devices.
- **Latency Budget:** End-to-end credit card scan (card number + CVV) must stay under **400ms** on mid-tier hardware.

### 3.4 Capture & Scanner Fallback Chains
Keep both capture pipelines aligned with this explicit offline-safe fallback hierarchy:

1. **Document Photo Capture (`AddItemRoute` / `DynamicAddDocumentRoute`):**
   - **Primary:** Google Play Services ML Kit Document Scanner (`GmsDocumentScanning`).
   - **Fallback 1:** In-app CameraX capture (`DocumentCameraCaptureScreen`), saving frames in memory (no unencrypted temp files) with centered card cropping and immediate recycling of intermediate bitmaps.
   - **Fallback 2:** System gallery image picker (`ActivityResultContracts.GetContent("image/*")`), invoked both from the CameraX HUD and from the `CameraUnavailableFallback` card when camera binding fails.
2. **QR / Barcode Capture (`BarcodeScannerScreen`):**
   - **Live Primary:** CameraX (`1920x1080` target, `STRATEGY_KEEP_ONLY_LATEST`) + ML Kit Barcode Scanning (`enableAllPotentialBarcodes()`, `ZoomSuggestionOptions` auto-zoom), plus pinch-to-zoom, zoom preset toggle, tap-to-focus, and torch toggle.
   - **Live Fallback (dense QR):** ZXing (`TRY_HARDER`) on the raw Y-plane luminance buffer when ML Kit misses in `QR_CODE` mode (throttled to `1000ms` to protect frame latency).
   - **Camera Unavailable Fallback:** When `bindToLifecycle(...)` fails, show a `CameraUnavailableFallback` card with direct `"Choose from Gallery"` and `"Enter Manually"` actions.
   - **Gallery Fallback:** Photo picker icon on the scanner HUD (and unavailable card) decodes images up to `2048px` max side (`computeInSampleSize`), runs ML Kit Barcode first, then falls back to ZXing (`TRY_HARDER`) on the decoded bitmap.
   - **Last Resort:** Dismiss scanner for manual entry.
3. **Privacy & Biometric Hygiene:**
   - Set `(context.applicationContext as? CardKeeperApplication)?.isExternalActionActive = true` before launching external pickers/scanners so biometric lock does not interrupt returning users.
   - Never log raw barcode/QR payloads or extracted field values (log format and length only).
   - Guard single-shot emission with `AtomicBoolean` across live analyzer and gallery threads.

---

## 4. Region Pack & Custom Template Contract (Waves 2–4)

### 4.1 Manifest Requirements
Every Region Pack JSON must declare:
- `packId` (slug: `"in"`, `"us"`, `"de"`), `displayName`, `version` (semver), `countryCode` (ISO 3166-1 alpha-2), `languages` (array), `checksum` (`"sha256-..."`), and `documentTypes`.
- **Integrity Verification:** Strip the `sha256-` prefix and verify SHA-256 against the raw JSON payload (excluding the `checksum` field) or a detached `.sha256` file before loading or importing. Reject tampered/invalid packs cleanly.
- **Runtime Registry:** Merge enabled packs into a unified runtime type registry in **<100ms** on cold start. Disabled packs must not appear in category lists.
- **Pack Health Indicator:** Record the last successful OCR match timestamp per `typeId` locally (e.g., in DataStore/SQLDelight) so Settings can surface stale/brittle patterns.
- **Aadhaar Offline QR Certs:** UIDAI public certificates are fetched by the `downloadUidaiCertificates` Gradle task into `app/src/main/assets/certs` during local `preBuild` (skipped automatically when `CI=true`). Do not break or hardcode network calls around this task.

### 4.2 Schema & Regex Hygiene
- Trim and properly capitalize all UI `label` strings (e.g., `"Constituency"`, not `" constituency"`).
- Avoid brittle full-string `^...$` anchors against multi-line ML Kit text blocks; use word boundaries (`\b...\b`) and case-insensitive flags (`(?i)`) to handle ALL-CAPS printed IDs.
- Match `supportedScans` accurately to real-world document formats (e.g., `["photo", "barcode"]` for Indian Voter ID; `["photo", "qr"]` for Aadhaar; `["photo", "pdf417"]` for US Driver's Licenses).

---

## 5. Phased Implementation Roadmap (Current Scope)

Agents must check which wave an issue belongs to and avoid pulling future-wave scope into earlier PRs:

- **Wave 1 (Active — `KARDS-101` to `KARDS-108`):** Generic extraction pipeline interpreter (`crop`, `threshold`, `ocr`, `regex`, `validate`, `reject_if`, `fallback`), topological dependency sorter, migrate Credit Card & CVV to JSON, delete legacy OCR branches, golden-image regression suite (≥95% accuracy, 0 last-4-as-CVV false positives), R8/ProGuard verification.
- **Wave 2:** Region Pack manifest loader + SHA-256 verification, Settings pack checkboxes, India & US built-in packs (3–5 doc types each), first-launch SIM/locale smart suggestion, Pack Health indicator.
- **Wave 3 (current — `KARDS-303`, `304`, `306`, `307`, `308`, `309`):** Google Play Billing (`billing-ktx:9.2.1` or `8.3.0`) with encrypted offline entitlement cache and India UPI `PENDING` handling (`KARDS-303`), `EntitlementManager` + contextual Pro paywall enforcing Option A with v1.0.7 grandfathering (`KARDS-304`), Preview-Before-You-Pay region catalog and PPP/Founding Supporter pricing setup (`KARDS-306`), Card-Face Quick Actions and Pinned "Active Trip" deck (`KARDS-307`), zero-PII FTS5 search (`KARDS-308`), and sandbox QA, R8/DEX audit and staged rollout (`KARDS-309`). New tables and columns (`isPinned` on `document_records`; `document_search_fts`) add the next free `.sqm` in merge order; `34.sqm` is already used by Wave 2's `extraImageRefsJson`, so do not reserve fixed migration numbers in tickets.
- **Wave 3.1 (deferred — `KARDS-301`, `KARDS-302`, `KARDS-305`):** Custom Template Engine (3-step builder, `.kards-template.json` import/export with 3-tier trust badges and ReDoS guard, 3-template Free cap) and Family Profiles (`VaultProfile.sq`, Home filter chips, profile-aware expiry reminders). `KARDS-305b` also moves Home to render from `document_records` (Option C) and populates the `profileName` FTS column added empty by `KARDS-308`. New tables (`custom_templates` if stored in SQLDelight, `VaultProfile.sq`) add the next free `.sqm` at merge time.
- **Wave 4:** Static GitHub/site Community Template Registry browser + 3rd built-in Region Pack (e.g., Germany).

---

## 6. Build, R8/ProGuard & Verification Commands

### 6.1 R8 / ProGuard Hygiene (Critical)
- Release builds run with `isMinifyEnabled = true` and `isShrinkResources = true`.
- **Never** add blanket keep rules such as `-keep class androidx.compose.** { *; }` or `-keep class org.bouncycastle.** { *; }`. Broad keeps degrade DEX optimization and trigger Google Play Console warnings.
- `kotlinx.serialization` generates compile-time serializers; only add targeted `@Keep` or package-scoped rules if reflective lookup is ever introduced.

### 6.2 Standard Verification Commands
Use `CI=true` in headless/sandbox environments so `preBuild` skips external UIDAI certificate downloads:

```bash
# 1. Unit tests (JUnit 5 + MockK + Truth)
CI=true ./gradlew :app:testDebugUnitTest :shared:test

# 2. Android Lint checks
CI=true ./gradlew :app:lintDebug

# 3. Release build with R8 minification & resource shrinking enabled
CI=true ./gradlew :app:assembleRelease
```

For OCR / pipeline changes (`Wave 1+`), additionally verify:
- Golden-image regression suite achieves **≥95%** combined accuracy.
- **Zero** false positives where the card's last 4 digits are accepted as CVV.
- Release-minified APK passes CameraX scan smoke tests on an emulator.

### 6.3 Emulator UI Testing
- **Always use `scripts/run-emulator-ui-tests.ps1` on Windows** for automated UI testing (use `scripts/run-emulator-ui-tests.sh` only on non-Windows shells/CI). Do not invoke raw `adb install` / `am instrument` commands directly unless debugging the script itself.
- **Use an Android emulator (AVD) for UI testing.** Do not use a physical device for automated UI checks unless the user explicitly asks for it.
- The script picks a running emulator (or boots an AVD via `-Avd NAME`), enforces emulator-only execution, builds and installs the debug/test APKs, runs the suite, and stops any emulator it started.

### 6.4 Play Store Release Notes (`whatsnew-en-US`)
- Keep `distribution/whatsnew/whatsnew-en-US` updated with user-facing highlights before tagging a release or wrapping a release PR (`release.yml` publishes it verbatim when non-empty, falling back to the generated changelog only if blank).
- Stay strictly at **≤ 500 characters** (Google Play's hard limit); match `play-store-assets/play-store-listing.md` and never advertise deferred/unshipped features or internal implementation details (migrations, refactors, R8 rules).
- `beta-release.yml` auto-generates beta notes from commits (capped at 500 characters); GitHub Release bodies always receive the full changelog in both workflows.

---

## 7. Agent Working Guidelines & PR Standards

1. **Always Use CodeGraph First:** When `.codegraph/` exists at the repo root, use CodeGraph for all code search and navigation (`codegraph_explore` MCP tool or `codegraph explore "<symbols or question>"` in the shell). Do **not** use `grep`, `rg`, or `sed` to search or inspect source code when CodeGraph is available. Use plain file reads only for non-code files (for example Gradle, JSON, Markdown) or when CodeGraph reports no coverage.
2. **Read Before Editing:** Inspect `:shared` and existing CameraX/ML Kit analyzers before creating new files. Follow JUnit 5 (`org.junit.jupiter.api.Test`), MockK, and Google Truth conventions in all new unit tests—do **not** introduce JUnit 4 tests in `src/test/`.
3. **Small, Ticket-Scoped Changes:** Keep each PR scoped to a single ticket (e.g., `feat/KARDS-101-pipeline-schema`, `feat/KARDS-105-pipeline-interpreter`). Include the ticket ID in commit messages and PR titles.
4. **Defensive Parsing:** Treat all external JSON (region packs, community templates, imported files) as untrusted input. Validate `schemaVersion`, required fields, regex compilation, and SHA-256 checksums before storing or executing.
5. **Tests Ship With Code:** Every new pipeline operation, validator, or schema change must include JUnit 5 unit tests covering happy paths, malformed JSON, boundary conditions (e.g., image-edge crop clamping), and negative rules.
6. **No Silent Scope Creep:** If a task reveals a missing requirement or architectural conflict (e.g., needing a new pipeline `op` or changing `schemaVersion`), document the trade-off and ask before expanding scope.
