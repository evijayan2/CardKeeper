# Kards (CardKeeper) — Code Review

**Date:** 2026-12-30
**Scope:** Read-only audit of the Android/KMP app at `/Users/vijayanathanelangovan/dev/CardKeeper` (working tree at `4315f15` plus uncommitted Pro-UI edits). No source files were changed by this audit.
**Build status observed:**
- `CI=true ./gradlew :app:testDebugUnitTest :shared:test` → **BUILD SUCCESSFUL** (3m 21s).
- Early in the audit, an intermediate working-tree state of `SettingsComponents.kt` did not compile (missing `priceLine` and `selectable` imports). The owner fixed it in the working tree during the audit; the current tree compiles and tests pass.
- I did **not** boot an emulator, run instrumented UI tests, or walk the flows. Only physical devices were attached, and AGENTS.md forbids automated UI checks on physical devices. **All UX and accessibility findings are code-based only.**
- Not run: `lintDebug`, `assembleRelease`, R8/ProGuard verification, dependency/CVE scan, golden-image OCR suite.

---

## 1. Verdict

### Ship with fixes

The core security architecture is strong and matches the project's invariants: SQLCipher with an Android Keystore-wrapped vault key, biometric/device-credential gate, `FLAG_SECURE`, `allowBackup=false` with data-extraction exclusions, cleartext traffic denied, no WebView or deep links, single exported launcher activity, no hardcoded secrets, PBKDF2 600k + AES-256-GCM backups with size limits, encrypted entitlement cache, and region-pack SHA-256 verification. Unit tests are extensive and pass.

However, three **High** issues should be fixed before this build reaches users or Play:
1. A release-build log statement can write a raw Aadhaar QR payload (name, DOB, address) to logcat.
2. PDF export silently adds GPS coordinates and requests location permission without explicit opt-in.
3. The new Pro paywall UI advertises "Custom templates", which AGENTS.md says is deferred to Wave 3.1 and is not in this release.

There are also confirmed medium issues in onboarding/auth recovery dead-ends, notification handling, accessibility touch targets/contrast, and unfinished "pending KMP implementation" text in the Aadhaar form. None of these is a data-breach-level defect, but they are release-quality defects.

---

## 2. Top 5 Issues

1. **Raw Aadhaar QR PII can be logged in release builds** — `AadharQrScanner.kt:116-122,191`. `BigInteger(cleanData)` throws a `NumberFormatException` whose message contains the QR string, and the catch block calls `Log.e(..., "${e.message}", e)` unconditionally. Logcat is readable on many devices/builds; this violates AGENTS.md §2.4 ("never log extracted values"). — **High, Confirmed**
2. **PDF export embeds GPS location by default and asks for location permission without explanation** — `ExportOptionsDialog.kt:183`, `ItemShareUtils.kt:94-97,114,137`, `ViewDocumentRoute.kt:274-276`, `AndroidManifest.xml:9-10`. Every PDF export sets `includeLocation = true`; the legacy flow fires `requestPermissions` as soon as the password dialog opens. Users export location metadata they never opted into. — **High, Confirmed**
3. **Pro paywall advertises an unshipped feature ("Custom templates")** — `ProFeatureParagraph.kt:181` (and duplicate `ProParagraph.kt`). AGENTS.md §2.5 and §5 state custom templates are deferred to Wave 3.1. Also shows an always-enabled "Upgrade to Kards Pro (one-time)" button that ignores `proState.canBuy` (`ProFeatureParagraph.kt:209-219`), duplicate CTA beside the existing "Unlock Kards Pro" button (`SettingsComponents.kt:106-115`), a Pro paragraph rendered behind the export dialog (`ViewDocumentRoute.kt:259-263`), and lowercase/inaccurate copy ("pins up to 10 'Active Trip' decks"). — **High (store/payment accuracy), Confirmed**
4. **First-run auth/permissions flow can dead-end and asks for permissions out of context** — `AuthActivity.kt:92-105` (only cancel/negative finishes; lockout/timeout errors leave "Verifying Security..." with no retry), `AuthActivity.kt:281-303` (requests CAMERA and POST_NOTIFICATIONS immediately after first biometric, before any user action), `AuthActivity.kt:244-245` (`else -> unlockAndProceed()` falls through without authentication on unknown `canAuthenticate` status). — **Medium, Confirmed**
5. **Accessibility floor is not met in several screens** — 28dp touch targets for delete-page buttons (`PassportForm.kt:175-179`, `CustomCardForm.kt:190-194`, `DynamicDocumentForm.kt:307-318`); light-theme contrast of the Scan CTA (`#059669` with white ≈ 3.8:1, `Color.kt:14`, `AddItemSheet.kt:275-276`) and expiry banner (`#D97706` on `#FEF3C7` ≈ 2.9:1, `Color.kt:24`, `HomeBannersAndEmptyState.kt:107-110`) is below WCAG AA 4.5:1 for normal text. — **Medium, Confirmed (code-based)**

---

## 3. Findings Table

| ID | Severity | Area | Lens(es) | Evidence | User Impact | Suggested Fix | Effort |
|---|---|---|---|---|---|---|---|
| SEC-1 | **High** | Security / Privacy (MASVS-PLATFORM, PRIVACY) | Principal Engineer, Architect | `AadharQrScanner.kt:116-123` (`BigInteger(cleanData)` can throw with the raw string in the message), `AadharQrScanner.kt:191` (`Log.e("AadharQrScanner", "Failed to parse QR: ${e.message}", e)`), not gated by `BuildConfig.DEBUG`. | A malformed/non-XML Aadhaar QR can leak the decoded payload (name, DOB, reference ID, address) to logcat in release builds. Violates AGENTS.md §2.4. | Log only `e.javaClass.simpleName` and QR length; never include `e.message` or the throwable from parsing untrusted payloads. Apply the same pattern to the XML parse catch (`line ~390`). | S |
| SEC-2 | **High** | Security / Privacy (MASVS-STORAGE) | Product Owner, Architect, Layman | `ExportOptionsDialog.kt:183` (`includeLocation = true` hardcoded; no toggle in dialog), `ItemShareUtils.kt:94-97` (requests `ACCESS_COARSE/FINE_LOCATION` as soon as the export password dialog opens), `ItemShareUtils.kt:114,137` (`includeLocation = true`), `ViewDocumentRoute.kt:271-276`. | Every exported PDF includes GPS coordinates if location was ever granted; the system gives the user no in-product reason for the location prompt, and the legacy export path asks even if the user never wants location. Shared PDFs reveal where/when a document was exported. | Default `includeLocation = false`; add an explicit checkbox "Include location metadata" with rationale before requesting permission. Remove the automatic `ActivityCompat.requestPermissions` from `ItemShareUtils.showPasswordPromptAndExport`. Never add location silently. | S |
| SEC-3 | Medium | Security / Permissions | Architect, Product Owner | `AndroidManifest.xml:9-10` requests both `ACCESS_FINE_LOCATION` and `ACCESS_COARSE_LOCATION`; the only consumer (`ExportLocationProvider.kt:42-65`) reads last-known fixes and formats to 4 decimals, which coarse location satisfies. | Over-broad sensitive permission; Play Data Safety declarations and user trust cost for a feature that is optional and currently automatic. | Request only `ACCESS_COARSE_LOCATION` for optional metadata, or drop location metadata entirely. Remove unused FINE permission. | S |
| UX-1 | Medium | UX / Notifications | Layman, Product Owner | `ExpirationCheckWorker.kt:83-126` builds a notification with title/body and no `setContentIntent`; `AuthActivity.kt:281-303` asks POST_NOTIFICATIONS at first unlock before any expiry exists. No notification channel description or lock-screen visibility setting. | Tapping the "Expiration Alert" notification does nothing. Users are asked for notification permission before they know what it is for, and the default importance plus no `VISIBILITY_PRIVATE`/content intent is unpolished. | Add a `PendingIntent` to open Home/Expirations; request POST_NOTIFICATIONS contextually when the user enables reminders or adds a document with expiry; add `setVisibility(NotificationCompat.VISIBILITY_PRIVATE)`. | M |
| UX-2 | Medium | UX / Authentication / Process death | Layman, Principal Engineer | `AuthActivity.kt:92-105` (only `ERROR_USER_CANCELED`/`ERROR_NEGATIVE_BUTTON` finish; `ERROR_LOCKOUT`, `ERROR_TIMEOUT`, etc. only show a toast and leave the "Verifying Security..." screen); `AuthActivity.kt:244-245` (`else -> unlockAndProceed()`); `AuthActivity.kt:145-180` state (`fallbackDialogState`) is not `rememberSaveable`. | A fingerprint lockout or timeout can leave a user stuck on a spinner with no retry/exit. On unknown `canAuthenticate` status the prompt is skipped (KeyStore will likely still reject, but the control flow is unsafe). Rotation during the first-run dialog restarts auth. | On any `onAuthenticationError` show a retry/exit action (or re-launch the prompt) instead of only toasting; replace `else -> unlockAndProceed()` with fail-closed error handling; persist dialog state across rotation. | M |
| UX-3 | Medium | UX / Onboarding | Layman, Product Owner | `WelcomeScreen.kt:153-157` primary button says **"Register Biometrics"** while EXPERIENCE.md Flow 1 requires "Unlock with Biometrics"; immediately after first auth the app requests CAMERA + POST_NOTIFICATIONS (`AuthActivity.kt:281-303`) and then shows the "Set Fallback Master Password" dialog with "Later" (`AuthActivity.kt:170-180`, `FallbackPasswordDialog.kt:100-106`). | A no-account, local vault reads like account sign-up at the first tap. New users face permission prompts and a second password dialog before seeing the home screen, with no explanation. | Rename to "Unlock with Biometrics"; defer camera permission to first scan (already handled in scanner code); show a short explanation card before each system prompt; let the user defer the fallback password from an informational card rather than an immediate modal. | S |
| PRD-1 | **High** | AI slop / Monetization | Product Owner, Layman, Principal Engineer | `ProFeatureParagraph.kt:45` (lowercase/inaccurate copy), `ProFeatureParagraph.kt:181-198` ("Custom templates: Cap 3 / Unlimited", feature deferred per AGENTS.md §5), `ProFeatureParagraph.kt:209-219` (button always enabled, ignores `proState.canBuy`), `SettingsComponents.kt:47-50,106-115` (renders `ProFeatureParagraph` plus a second "Unlock Kards Pro" button), `ViewDocumentRoute.kt:259-263` (Pro paragraph drawn in the screen behind the export `AlertDialog`; Pro users get an empty padded `Column`). | Users are shown and can be asked to pay for a feature that does not exist in this release. Two competing upgrade buttons (one disabled, one active) confuse the store state. Privacy/Play compliance risk for misleading purchase UI. | Remove the "Custom templates" row and any deferred Wave 3.1 claims; render one CTA driven by `proState.canBuy`; remove duplicate `ProFeatureParagraph` / `ProParagraph` implementations and place a compact Pro note inside `ExportOptionsDialog` text, not behind it; fix copy ("Kards Pro unlocks…", "pinned cards", not "decks"). | S |
| AI-1 | Medium | AI slop / UX | Layman, Product Owner | `AadharCardForm.kt:162-163` shows user-visible text `"Photo available from QR (Display pending KMP implementation)"` with commented-out bitmap code. | Users see unfinished developer placeholder text on a government-ID form and lose the QR photo feature. | Implement the base64 photo decode (or remove the placeholder text and the commented-out block) before release. | S |
| A11Y-1 | Medium | Accessibility / Touch targets | Layman, Principal Engineer | `PassportForm.kt:175-179` (`IconButton` modifier `.size(28.dp)`), `CustomCardForm.kt:190-194` (same), `DynamicDocumentForm.kt:307-318` (same). | Delete-page controls are 28dp, well below the 48dp minimum; hard to tap accurately, fails switch access/accessibility scanners. | Remove explicit `.size(28.dp)` from the `IconButton` and use `Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)`; keep only the inner `Icon` at 16-20dp. | S |
| A11Y-2 | Medium | Accessibility / Contrast (WCAG AA) | Layman, Product Owner | `Color.kt:14` `LightAccent = #059669`, `Color.kt:24` `LightWarning = #D97706`; `AddItemSheet.kt:273-279` renders Scan CTA with white on `secondary` (`#059669`) ≈ 3.8:1; `HomeBannersAndEmptyState.kt:107-124` renders `LightWarning` text on `LightWarningSurface` (`#D97706` on `#FEF3C7`) ≈ 2.9:1 at 14sp label size. | Low-vision users cannot read the primary "Scan Document" CTA and the expiring-documents banner in light mode; fails WCAG AA 4.5:1 for normal text. (Code-based calculation, not device-measured.) | Darken light-theme accent (e.g. ≤ `#047857`, ~4.9:1 with white) and warning ink (≤ `#92400E`, ~5.1:1 on `#FEF3C7`), or use dark ink on the warning surface. Verify with a contrast checker for every token pair. | S |
| A11Y-3 | Low | Accessibility / Labels & layout | Layman | `WelcomeScreen.kt:75-79` logo `contentDescription = "App Logo"`; `WelcomeScreen.kt:132-139` checkbox row: only the `Checkbox` toggles, the row is not clickable; `SettingsSections.kt:173-212` three `OutlinedTextField`s in one `Row` with no font-scale handling; `AddItemSheet.kt` primary tabs use `labelSmall` + `maxLines = 1`. | TalkBack users hear a meaningless "App Logo"; the suggested-pack row requires hitting the small checkbox only; long labels and 200% font scale may clip three side-by-side reminder fields. Not device-verified. | Use `contentDescription = null` for the decorative logo (app name follows); make the checkbox row toggle on tap with `Role.Checkbox`; stack reminder fields or use smaller adaptive layout; test at 200% font scale. | S |
| UX-4 | Medium | UX / Localization & copy | Layman, Product Owner | `app/src/main/res/values/strings.xml:1-4` has only `app_name`; all UI strings are hardcoded in Kotlin (e.g. `HomeScreen.kt`, `SearchScreen.kt`, `SettingsSections.kt`). Region pack index declares `hi` labels (`pack-index.json`), but UI is English-only. | Indian users (a primary target given the India pack) cannot use the app in Hindi; accessibility services and RTL/localisation are limited. | Move user-facing strings to resources and provide at least `hi` translations; lint for hardcoded text (`HardcodedText`) and add it to CI. | L |
| ENG-1 | Low | AI slop / Duplication / Maintainability | Principal Engineer, Architect | New near-identical 240-line files `app/.../ui/document/ProParagraph.kt` and `shared/.../ui/settings/ProFeatureParagraph.kt` (differ only in label style); unused `Box`/`height` imports; `LogoUtils.getInstitutionLogoUrl` is dead code; `AndroidBackupManager.kt` is 1054 lines (account style limit is 300) with export/import/zip/crypto helpers in one file. | Copy-paste UI doubles future fixes and already drifted; dead code obscures the real network surface; large files raise regression risk in the most destructive data path (backup restore). | Keep one shared `ProFeature` composable in `:shared`; delete the app copy and dead logo helper; split backup manager into codec/zip/staging/manager files. | M |
| ENG-2 | Low (Suspected) | Correctness / Auto-lock | Principal Engineer, Architect | `MainActivity.kt:108-165`: `onResume` renders vault content immediately via `setContent`, then `lifecycleScope.launch { ...autoLockTimeout.first() }` decides to lock; `checkAutoLock` runs only in `onResume`, and `isExternalActionActive` clears `lastBackgroundTime` for one resume. | With "Immediately (on background)" a locked user may see a brief frame of vault UI before `AuthActivity` opens; if the DataStore read fails, a debug build swallows the error and the timeout falls back to 1 minute. | Resolve auto-lock synchronously from cached prefs (or gate rendering behind an `Unlocked` state before composing vault UI); fail closed on timeout read errors; do not clear the background timestamp when skipping one auto-lock check. | M |
| SEC-4 | Low (Suspected) | Dependencies | Principal Engineer | `app/build.gradle.kts` pins Bouncy Castle `bcpkix-jdk15to18:1.70` (2021) and `pdfbox-android:2.0.27.0`; no dependency/CVE scan in the repo. | Potentially outdated crypto/PDF parsing libraries with published advisories (not verified here). | Run a CVE/dependency scan; upgrade BC to a current 1.8x release if compatible with AGENTS.md; keep `-dontwarn` narrow. | S |
| UX-5 | Low | UX / Error handling | Layman, Principal Engineer | `ItemShareUtils.kt:146-208`: PDF generation failure shows raw `result.exceptionOrNull()?.message` in a toast; generation runs in a `CoroutineScope(Dispatchers.Main).launch` with no lifecycle tie; `SettingsScreen.kt` export/import password dialogs use `remember` not `rememberSaveable`. | Raw exception text can confuse users or expose internals; a cancelled/rotated screen leaves an orphan export coroutine. | Map failures to user-safe messages; launch from `lifecycleScope`/ViewModel; mark dialogs with saveable state or accept dismissal explicitly. | S |

---

## 4. Lens Summaries

### Principal Engineer (correctness, maintainability, performance, testing)
Strengths: the pipeline schema/interpreter separation, topological dependency sorting, encrypted backup size limits, PBKDF2 600k with zeroization, billing state machine with throttling/timeouts, region-pack checksum tests, and a large JUnit 5 suite that passes. `testDebugUnitTest` + `shared:test` completed successfully.

Concerns: the uncommitted Pro UI work was briefly uncompilable and duplicates a 240-line composable across modules; `AndroidBackupManager.kt` (1054 lines) concentrates the most destructive logic in the app; `AadharQrScanner` logs exception messages on untrusted input; auto-lock is evaluated asynchronously after rendering. The unit test suite is broad but I could not verify the golden-image ≥95% threshold or R8 release smoke test without an emulator/AAB run.

### Architect (boundaries, data flow, coupling, scalability, failure handling)
Boundaries are mostly clean: `:shared` holds models, SQLDelight, policy, UI; `:app` holds Android/Keystore/CameraX/Billing. Long-lived `AppContainer` is well documented. Region pack data flow verifies SHA-256 on load (`RegionPackRegistry.kt:111,133`) and backup restore validates snapshots before persistence (`KardsBackupV2.kt:200-260`). Failure handling is fail-closed in backup, billing cache, and entitlement decode.

Gaps: two parallel legacy and document-record data models still coexist with migrations, increasing coupling and risk; location data flows into PDF metadata without an explicit product decision; the Pro UI leaks product claims across module boundaries (shared UI advertising Wave 3.1 features); notification worker is disconnected from the app (no navigation intent). Auto-lock relies on a single boolean flag for external actions, which is fragile.

### Product Owner (does it solve the problem, missing/unnecessary, release blockers)
The core promise — local-first encrypted vault with biometric lock, OCR/barcode scanning, expiry reminders, encrypted backup, and offline Pro entitlement — is coherent and differentiated for Indian and US documents. The four fixed categories and region packs are sound. Tests cover policy gates and encryption well.

Release blockers from product view: the paywall must not sell "Custom templates" (not shipped), must convey accurate limits ("pinned cards", not "Active Trip decks"), and should have one coherent CTA. UX onboarding wording ("Register Biometrics") undermines the zero-account promise, and the permission/failure flows need human-friendly recovery. The Aadhaar placeholder text is a visible unfinished feature. Not having run the flows on a device means I cannot verify visual polish or TalkBack behaviour.

### Layman user (first-time use with no technical knowledge)
On first open, the app asks me to "Register Biometrics" — that sounds like creating an account for an app advertised as no-account. The next thing I see is a camera permission and a notification permission before I have any cards, then a "Set Fallback Master Password" popup with "Later". If my fingerprint times out, I may be stuck on "Verifying Security...".

When I export a PDF, I am asked for location access without being told why, and my exported file quietly contains my location. If the notification for an expiring passport appears, tapping it does nothing. On a document form, I see "Photo available from QR (Display pending KMP implementation)" — that reads like broken software. In light mode the green "Scan Document" button and the amber expiry banner are harder to read than they should be, and tiny delete buttons on photo pages are easy to miss with a thumb. On the positive side, masking, copy auto-clear, and the biometric gate feel trustworthy and clear.

### Where lenses disagree
- **Engineer vs. Product Owner:** The engineer sees the Pro UI as an incomplete, duplicated WIP branch with minor compile risk; the product owner treats shipping a paywall that names an unshipped feature as a release blocker.
- **Architect vs. Product Owner on location:** The architect notes location metadata is "optional" in code comments; the product owner and layman see it as hidden-by-default data collection that contradicts the privacy promise.
- **Layman vs. Engineer on security:** The layman trusts the app ("stored only on this device"); the engineer accepts that trust only after fixing SEC-1, SEC-2, and SEC-3. The engineer also notes the local-only Play Billing verification model is an accepted threat-model trade-off for a serverless app, not a defect.

---

## 5. Fix Plan

### Before release (blocking)
1. **SEC-1:** Remove raw exception/QR data from `AadharQrScanner` logs in release; add a unit test using a malformed non-XML QR that asserts no payload in log output (or verify via code review).
2. **SEC-2 / SEC-3:** Default `includeLocation=false`, add an explicit opt-in checkbox with rationale, remove automatic permission request from `ItemShareUtils`, and drop unused `ACCESS_FINE_LOCATION` if only coarse is needed.
3. **PRD-1:** Remove the unshipped "Custom templates" row and fix copy; keep one Pro CTA wired to `proState.canBuy`; remove duplicate `ProParagraph`/`ProFeatureParagraph` and move the export upsell inside the export dialog; delete the stray `ProParagraph` behind `ExportOptionsDialog`.
4. **AI-1:** Implement or remove the Aadhaar QR photo placeholder and commented-out code.
5. **A11Y-1 / A11Y-2:** Restore ≥48dp delete buttons; darken light-theme accent/warning tokens to reach 4.5:1 or use proper foreground ink.
6. **UX-2:** Add error recovery to `AuthActivity` biometric errors; fail closed on unknown `canAuthenticate` status; save dialog state across rotation.

### Next release
7. **UX-1:** Add notification `contentIntent` and private visibility; defer notification permission request to contextual settings action.
8. **UX-3:** Rename "Register Biometrics", explain the permission prompts, and make the fallback-password setup deferrable/informational.
9. **UX-4:** Extract UI strings to resources and add Hindi translations (plus disable lint hardcoded-text warnings in CI).
10. **ENG-2:** Make auto-lock decision before composing vault UI; do not swallow timeout-read failures.
11. **ENG-1:** Consolidate shared Pro UI; split `AndroidBackupManager`; remove dead logo helper; run lint with `CI=true ./gradlew :app:lintDebug` and fix new findings.
12. **SEC-4 / UX-5:** Run dependency scan; upgrade Bouncy Castle if compatible; stop showing raw exception messages in export toasts; tie PDF export coroutine to lifecycle.

### Later
13. Implement Aadhaar QR photo decoding properly (and add golden tests for it) rather than leaving a placeholder.
14. Add automated accessibility checks (Compose semantics tests for touch targets and labels) and contrast token tests.
15. Keep `:shared` Compose dependency versions aligned with `:app` to reduce binary skew (currently 3.0.0/0.6.0/1.8.0 in shared vs 3.0.4/0.6.1/1.7.3/2.10 in app).
16. Add release-build verification (R8 APK + emulator scan smoke test) to the audit checklist for future releases.

**Release-build verification commands** (run with `CI=true` in headless/sandbox):
```bash
# 1. Release build with R8 minification & resource shrinking
CI=true ./gradlew :app:assembleRelease

# 2. Verify release APK exists and is not debuggable
jarsigner -verify -verbose /app/build/outputs/apk/release/app-release-unsigned.apk

# 3. Run R8/ProGuard verification (check for kept rules, no blanket keeps)
#    Review app/proguard-rules.pro for targeted @Keep only

# 4. Emulator UI smoke test (CameraX scan, list interaction)
#    - Boot AVD, install debug APK, verify vault list opens
#    - Primary capture: ML Kit Document Scanner
#    - Fallback: CameraX capture + centered crop
#    - Gallery picker: image up to 2048px max side
#    - Verify: no raw PII in logcat, masks display correctly

# 5. Post-release checks
#    - Google Play Console: release notes ≤ 500 chars
#    - Verify Pro entitlement cache persists offline
#    - Run unit tests: CI=true ./gradlew :app:testDebugUnitTest :shared:test
```

**R8 hygiene rules** (from AGENTS.md §6.1):
- Never add blanket keep rules (`-keep class androidx.compose.** { *; }`)
- Only targeted `@Keep` if reflective lookup is ever introduced
- Release builds: `isMinifyEnabled = true` + `isShrinkResources = true`

**Emulator-only constraint**: UI smoke tests always use an AVD; physical devices are reserved for manual QA only.

---

## 6. What I Could Not Check

- On-emulator/device walkthrough of every flow and screenshots (no emulator boot performed; only physical devices attached; AGENTS.md forbids automated physical-device UI tests). All UX and accessibility items are code-based.
- TalkBack focus order, real 200% font scaling, narrow/landscape layouts, and actual color contrast measurements on screen.
- `lintDebug`, `assembleRelease`, R8/ProGuard output, release-debuggable flag, and DEX keep-rule effects.
- Golden-image OCR suite and the ≥95% accuracy / zero last-4-as-CVV promise.
- Vulnerable-dependency scan (no CVE database or OWASP dependency-check run).
- Backup/restore round-trip, billing purchase flow on Play Billing test track, and NFC EMV interaction on hardware.
- Full security review of all 170 shared + 96 app Kotlin files line-by-line; findings are based on targeted reads of manifest, Gradle, crypto, backup, auth, billing, UI/accessibility surfaces, and tests. Evidence is cited above; assumptions are marked Suspected.
