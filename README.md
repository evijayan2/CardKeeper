# Kards (CardKeeper)

**Your Secure, Local-First Digital Vault for Personal Documents & Cards.**

[Documentation](https://evijayan2.github.io/CardKeeper/) | [Releases](https://github.com/evijayan2/CardKeeper/releases) | [Privacy Policy](https://www.impactflowlabs.com/kards/privacy-policy) | [Terms](https://www.impactflowlabs.com/kards/terms) | [Third-Party Notices](https://www.impactflowlabs.com/kards/licenses)

---

## About Kards

**Kards** (`com.impactflowlabs.cardkeeper`) is a local-first, zero-knowledge Android vault designed to securely store, organize, and manage your sensitive personal documents, identity cards, financial accounts, and travel records. In a world where sensitive personal information is fragmented across photo galleries, emails, and cloud storage, Kards provides an isolated, encrypted secure enclave on your device.

Digitize and access your **Financial Accounts** (Credit/Debit/Bank Cards), **Identity Documents** (Driver Licenses, Aadhar, PAN, Voter IDs), **Travel Records** (Passports, Visas, Green Cards), and **Rewards/Loyalty Cards** with instant OCR scanning, masked field display, and offline privacy.

---

## Why Kards? (Core Architecture & Benefits)

> [!IMPORTANT]
> **Zero-Knowledge Privacy Promise**: Your personal information **never** leaves your device. Kards operates 100% offline without user accounts, cloud telemetry, analytics, or remote data transmission. Optional network access is used strictly for loading static UI/verification assets (e.g., institution flags/logos) and verifying optional Google Play Billing purchases.

* **🔒 Hardware-Backed Encryption**: Entire database is encrypted at rest using **SQLCipher (AES-256)** with Master Encryption Keys derived and stored in the **Android Keystore System**.
* **🧠 Declarative OCR Pipeline**: Powered by CameraX and ML Kit with JSON-driven extraction pipelines (`crop`, `threshold`, `ocr`, `regex`, `validate`, `reject_if`, `fallback`) and topological dependency ordering.
* **🛡️ Hardened Security**: Biometric (Fingerprint/Face) or Device Credential authentication flow with runtime `FLAG_SECURE` screenshot prevention and strict lock enforcement.
* **⚡ Unified Global Search**: Deep field-based search across all document attributes and instant category key filtering.
* **💾 Encrypted Backup & Restore**: Export your entire vault and document image attachments to a password-protected **AES-256-GCM** ZIP archive.

---

## Release Notes

View the full history of changes in the [`releases/`](releases/) directory:

- `v2.0.1-beta` (Wave 3, current on `wave-3`) - Zero-PII FTS5 search, pinned Active Trip deck & quick actions, EMV NFC contactless reader, Region Pack preview sheet, and optional one-time Kards Pro unlock (`kards_pro_lifetime`) via Google Play Billing.
- [v1.0.7](releases/v1.0.7.md) - Photo viewer swipe controls & Passport visa/stamp export improvements.
- [v1.0.6](releases/v1.0.6.md) - Custom card grouping, travel page support, and auto-lock lifecycle fixes.
- [v1.0.0](releases/v1.0.0.md) - Initial Major Release: Encrypted vault, biometric lock, smart OCR scanning, and secure backup/restore.

---

## Four Top-Level Categories & Supported Documents

Kards structures document security under **4 fixed top-level categories**:

| Category | Icon & Security Posture | Supported Document Formats |
| :--- | :--- | :--- |
| **Financial Accounts** (`finance`) | High Sensitivity, Auto-Masked Numbers | Debit/Credit Cards (Visa, MasterCard, Amex, RuPay), Bank Accounts, Wire Details |
| **Identity Documents** (`identity`) | Medium Sensitivity, Masked Identifiers | Driver Licenses (US PDF417), Aadhar Cards (QR decoding & UIDAI verification), PAN Cards (India), Voter IDs |
| **Travel & Immigration** (`travel`) | High Sensitivity, Expiration Alerts | Passports (Global MRZ), US Green Cards (Permanent Resident MRZ), Stamping Pages & Visas |
| **Rewards & Loyalty** (`rewards`) | Quick Access, Barcode Copy | Retail Loyalty Cards, Library Cards, Store Gift Cards & PINs |

---

## Key Features

- **Biometric & Credential Protection**: Biometric lock (Fingerprint, Face Unlock) or Device PIN/Pattern fallback with strict root/device security checks.
- **Smart Scanning & OCR**:
  - **MRZ Scanner**: Reads Machine Readable Zones on Passports and Green Cards.
  - **Barcode & QR Scanner**: Decodes PDF417 barcodes on Driver Licenses, secure QR codes on Aadhar cards, and retail barcodes.
  - **PAN & Text Analysis**: Extract names, numbers, and dates accurately via ML Kit Text Recognition.
- **Photo Viewer & Multi-Page Attachments**: Interactive image gallery with swipe gestures, zoom controls, and multi-page document attachment support.
- **Expiration Reminders & Badges**: Proactive notifications for document expiration (30 days, 7 days, 1 day) and app icon badge counts.
- **Sensitive Field Masking**: Shoulder-surfing protection with one-tap toggle to reveal/mask sensitive card numbers or PINs.
- **Free Forever vs. Optional Kards Pro**: Security, SQLCipher encryption, biometric lock, offline storage, 30s clipboard auto-clear, full-item password-protected PDF export, single-region offboarding export, and all backup restores are always free. An optional one-time **Kards Pro** purchase (`kards_pro_lifetime`, no subscription) unlocks unlimited saved cards (Free = 10; v1.0.7 users with >10 are grandfathered), multiple concurrent region packs (Free = `global` + 1), up to 10 pinned Active Trip cards (Free = 4), selective PDF page/image export, and multi-region selective `.kards` backup export.
- **Zero-PII Offline Search (FTS5)**: SQLDelight FTS5 search over non-sensitive metadata (`displayTitle`, `issuer`, `category`, `folderName`, `tags`) — sensitive numbers are never indexed.
- **Card Quick Actions & Pinned Deck**: One-tap Copy (30s auto-clear), fullscreen barcode, encrypted PDF export, and a pinned Active Trip strip on Home.
- **Contactless EMV NFC Reading**: Optional on-device NFC reading for supported cards (no network transmission).
- **Encrypted Local Backup**: Export/Import password-protected AES-256-GCM encrypted backup archives across devices.

---

## System Requirements & Technical Stack

- **Target SDK**: `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26` (Android 8.0+).
- **Toolchain**: JDK 17+, Kotlin 2.0+, KSP enabled.
- **Architecture**: `:app` (Android UI, CameraX 1.5.2, ML Kit) + `:shared` (KMP Domain, SQLDelight 2.0.2, SQLCipher 4.12.0, Room Schemas, DataStore Preferences).
- **UI Framework**: Jetpack Compose (`compose-bom:2025.12.01`), Material 3, Navigation Compose `2.9.6`, Coil 3 (`3.0.4`).
- **Billing**: Google Play Billing (`billing-ktx:9.2.1`) with encrypted offline entitlement cache.
- **Page Size Compatibility**: Fully compliant with Android 15+ 16KB memory page sizes.

---

## Building and Verification

### Prerequisites
- **JDK 17** or higher.
- **Android Studio** (Ladybug / Koala or newer).
- **Android SDK** (API 36).

### Command Line Build
Use `CI=true` to build cleanly in local and CI environments:

```bash
# macOS / Linux
CI=true ./gradlew :app:assembleDebug :shared:build

# Windows PowerShell
$env:CI="true"; ./gradlew :app:assembleDebug :shared:build
```

### Running Tests & Lint
```bash
# Unit Tests (JUnit 5 + MockK + Google Truth)
CI=true ./gradlew :app:testDebugUnitTest :shared:test

# Android Lint
CI=true ./gradlew :app:lintDebug
```

### Emulator UI Tests

Run the instrumented UI tests on an emulator only. The script builds the APKs, boots an AVD when no emulator is running, selects only an emulator serial, and stops an emulator that it started. It never targets a physical device. The tests reset Kards vault state on that emulator before they run, so you do not need to wipe app data first. This erases any Kards vault data on the test emulator. On a physical device the tests fail before they reset anything. The script dismisses a default swipe keyguard, but it cannot unlock an AVD with a secure PIN or pattern.

```bash
# macOS / Linux / Git Bash: boot AVD "myEmu" when no emulator is running
./scripts/run-emulator-ui-tests.sh -a myEmu

# Or target a running emulator
./scripts/run-emulator-ui-tests.sh -s emulator-5558

# Run only SearchUiTest + SQLCipher FTS5 benchmark and print benchmark timing before teardown
UI_TEST_HEADLESS=1 UI_TEST_EXPECTED_COUNT=4 UI_TEST_LOGCAT_PATTERN="KARDS-308 SQLCipher" \
  ./scripts/run-emulator-ui-tests.sh -a kards_bench_test \
  -c com.impactflowlabs.cardkeeper.data.repository.DocumentSearchFtsInstrumentedTest,com.impactflowlabs.cardkeeper.ui.SearchUiTest
```

```powershell
# Windows PowerShell (runs via Git Bash)
$env:UI_TEST_HEADLESS = '1'
$env:UI_TEST_EXPECTED_COUNT = '4'
$env:UI_TEST_LOGCAT_PATTERN = 'KARDS-308 SQLCipher'
& "C:\Program Files\Git\bin\bash.exe" ./scripts/run-emulator-ui-tests.sh `
  -a kards_bench_test `
  -c com.impactflowlabs.cardkeeper.data.repository.DocumentSearchFtsInstrumentedTest,com.impactflowlabs.cardkeeper.ui.SearchUiTest
```

Options: `-a NAME` (or `CARDKEEPER_AVD`), `-s SERIAL` (or `ANDROID_SERIAL`), and `-c CLASSES` (or `UI_TEST_CLASSES`). The script starts the emulator itself when none is running. If several AVDs exist, it uses the first one and logs which; pass `-a NAME` to choose another. The script boots the emulator headless by default; set `UI_TEST_HEADLESS=0` to show the emulator window. Set `UI_TEST_SKIP_BUILD=1` to reuse built APKs, and `UI_TEST_LOGCAT_PATTERN=REGEX` to clear logcat before running tests and print matching lines before the script stops any emulator it started. The default suite runs all 15 emulator UI test classes (including dynamic card flows, startup retry, navigation, export options, pinned quick actions, Pro title badge and paywall sheet, FTS5 search and benchmark, encrypted entitlement cache, NFC scan button, region pack preview sheet, language and auto-lock settings, auto-lock behavior, and document deep links). Expect `OK (44 tests)`.

The `.github/workflows/emulator-ui-tests.yml` workflow runs the same script on an Ubuntu emulator for pull requests and pushes to `main` and `wave-3`.

### Generating Release APK & AAB
```bash
CI=true ./gradlew :app:assembleRelease :app:bundleRelease
```
Outputs:
- APK: `app/build/outputs/apk/release/app-release.apk`
- AAB: `app/build/outputs/bundle/release/app-release.aab`

---

## Running and Debugging

### Physical Device (e.g. Pixel 9 Pro / Pixel 10)
1. Enable **Developer Options** (`Settings > About Phone > Tap Build Number 7 times`).
2. Enable **USB Debugging** (`Settings > System > Developer Options`).
3. Connect your device via USB and approve the ADB debugging prompt.
4. Select your connected device in Android Studio and click **Run** (`Shift + F10`).

### Attaching Debugger
To attach to an existing process:
1. In Android Studio, click **Attach Debugger to Android Process**.
2. Select your device and process name `com.impactflowlabs.cardkeeper`.

### Testing Pro Access

#### Opt-in Debug Override (`src/debug/` only)
Debug builds stay **Free** by default so QA and UI tests continue to exercise Free-tier limits. `ProTestOverride` lives in `app/src/debug/` with a hardcoded `false` stub in `app/src/release/` (stripped from release bytecode by R8).

```powershell
# Normal debug build (Free by default)
./gradlew.bat :app:installDebug

# Debug build with Pro enabled for manual testing
./gradlew.bat :app:installDebug -PforcePro=true
```

This does not write a fake entitlement into the encrypted `secure_prefs` cache.

#### Google Play License Testing (Recommended for Billing Verification)
To test real Play Billing flows end-to-end with no code overrides:

1. **Create the one-time product in Play Console:** Go to **Monetize with Play → Products → In-app products**, create **`kards_pro_lifetime`**, set a price, and **Activate** it.
2. **Add License Testers:** Go to **Setup → License testing**, add the tester Gmail address(es) (or Google Group), set **License response** to `RESPOND_NORMALLY`, and save.
3. **Upload to Internal Testing:** Go to **Testing → Internal testing → Create new release**, upload a signed `.aab` with a higher `versionCode`, roll it out, and add the same tester(s) to the tester list.
4. **Test the purchase:** Install via the Internal Testing opt-in link, open Settings / Paywall → **Upgrade to Pro**, and use **Test card, always approves** (or slow/declined test cards to verify `PENDING` / failure handling). Verify instant unlock, offline launch from the encrypted cache, and **Restore Purchases** after reinstall.

---

## Search Functionality

Search documents instantly using the global search bar:

### Field-Based Search
Searches holder names, document numbers, institution names, and issuing authorities across all records.

### Type-Based Search
Filter items instantly by type keyword:

| Keyword / Filter | Matching Documents |
| :--- | :--- |
| `green card`, `greencard`, `gc` | US Permanent Resident Cards |
| `passport`, `passports` | Passports & Visas |
| `id`, `driver`, `license`, `dl`, `aadhar`, `pan` | Identity Documents & Driver Licenses |
| `finance`, `bank`, `credit`, `debit`, `card` | Credit/Debit & Bank Accounts |
| `rewards`, `gift card`, `gift` | Loyalty Cards, Gift Cards & PINs |

---

## Backup & Restore

Manage your vault under **Settings > Data Management**:

* **Export**: Generates `kards_backup_YYYYMMDD_HHmmss.zip` encrypted with **AES-256-GCM** using your custom backup password.
* **Import**: Restores vault database and image assets from a Kards backup file.

> [!CAUTION]
> Restoring a backup overwrites existing data on the device. Keep your backup password safe; it cannot be recovered if lost.

---

## Project Structure

```text
CardKeeper/
├── app/                  # Android application module (UI, CameraX, ML Kit, Scanning)
│   ├── src/main/java/    # Android Activities, Scanning Analyzers, Workers
│   └── src/main/res/     # Resources, Drawables, Themes, Icons
├── shared/               # Shared KMP module (Core Domain, ViewModels, Compose UI, SQLDelight DB)
│   ├── src/commonMain/   # KMP Composables, Repositories, Database Schema
│   └── src/commonTest/   # Shared Unit Tests (JUnit 5, MockK, Truth)
├── distribution/         # Play Store release notes & metadata
├── releases/             # Version release notes (v1.0.0, v1.0.6, v1.0.7, etc.)
├── docs/                 # Project documentation and specs
├── PLAY_STORE_CHECKLIST.md # Play Store compliance & store listing checklist
└── RELEASING.md          # Release process and step-by-step instructions guide
```

---

## License & Commercial Licensing

Kards is published under the **ImpactFlow Labs Source-Available License (Non-Commercial) 1.0**.

- **Personal & Non-Commercial Use**: You are free to inspect, view, compile, and run the code for personal evaluation and security auditing.
- **Commercial & App Store Distribution Rights**: Reserved exclusively to **ImpactFlow Labs LLC**. You may not distribute, host, or publish forks/derivative works on any app store or commercial platform.
- **Licensing Enquiries**: For commercial or enterprise licensing, contact ImpactFlow Labs LLC at `support@impactflowlabs.com`.

---
## What's New (v2.0.1-beta Wave 3)

### Language Support
- In-app language selection in **Settings → Appearance**: System default, English, हिन्दी (Hindi), and தமிழ் (Tamil)
- Hindi and Tamil translations cover the app and shared Compose UI strings
- The language is applied per app with AppCompat and stored on the device; it is not part of backups
- Region pack labels follow the selected app language
- Supported tags are read from `res/xml/locales_config.xml`; unknown tags fall back to System default
- To add a language later: add the locale entry, the translated string files, and a selector option

### Region Export & Backup
- **One Export button** in **Settings → Data Backup**: opens the region picker when regions are available
- **Filtered Region List**: the export picker shows only regions that have saved cards; regions with 0 cards are hidden
- **Entitlement Logic Preserved**: Free users can export 1 region; Pro users can export multiple regions
- **Backup v2 preferences**: v2 backup saves user preferences and restores them on import
- Preferences are restored only when at least one region from the archive is imported; if all regions are skipped, local settings stay unchanged
- Default selection pre-selects regions with data

### Security & Privacy
- **Zero-Knowledge Privacy**: All data remains on-device; no cloud telemetry or analytics
- **Hardware‑Backed Encryption**: SQLCipher AES‑256 with Android Keystore‑backed master keys
- **Biometric/Device Credential Protection**: Strict lock enforcement with `FLAG_SECURE`
- **Sensitive Field Masking**: One‑tap reveal/mask for card numbers/PINs
- **Zero-PII FTS5 Search**: Search over metadata only; sensitive numbers never indexed
- **Encrypted Backup**: AES‑256-GCM encrypted ZIP archives with user password

---
*For full change history, see [releases/](releases/) directory.*
