---
title: 'Add About row and dialog in Settings'
type: feature
ticket: '1'
created: '2026-12-07'
status: built
baseline_revision: 'd95ec88a3fd68ab28a5bb539683c7637b22590f3'
route: oneshot
route_source: auto
risk: low
review: quick
review_source: pinned
lenses_ran: [quick]
review_loop_iteration: 0
followup_review_recommended: false
context:
  - _bmad-output/ux-system-cardkeeper/DESIGN.md
warnings: []
deferred: []
---

<intent-contract>

## Intent

**Traces:** REQ-01, REQ-02, REQ-03, REQ-04

**Problem:** Settings (`shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/settings/SettingsScreen.kt`) currently ends at Data Management with no About section, version display, or ImpactFlow Labs LLC attribution.

**Approach:** Add an `appVersion: String = ""` parameter to `SettingsScreen`, resolve `versionName` safely in `app/src/main/java/com/impactflowlabs/cardkeeper/ui/settings/SettingsRoute.kt` via `PackageManager`, render an `About` section with a tappable `"About Kards"` row at the bottom of `SettingsScreen`, and open a Material 3 `AboutDialog` (`AlertDialog`) displaying `Kards`, the formatted version (or `"Version —"` when blank/unavailable), `"Offline-first encrypted personal document vault."`, and `"Developed by ImpactFlow Labs LLC"`, with a `"Close"` button and `onDismissRequest` dismissal.

</intent-contract>

## Implementation Notes

Selected `oneshot` route (`auto`): localized UI addition (~90 lines across `SettingsScreen.kt`, `SettingsRoute.kt`, and a unit test file) with low risk and no architectural or data-layer changes.

- Added `appVersion: String = ""`, `About` section with tappable `"About Kards"` row, `formatAboutRowVersion`/`formatAboutDialogVersion` helpers, and `AboutDialog` (`AlertDialog`) in `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/settings/SettingsScreen.kt`.
- Resolved `versionName` via `PackageManager` in `app/src/main/java/com/impactflowlabs/cardkeeper/ui/settings/SettingsRoute.kt` and passed it to `SettingsScreen`.
- Added `shared/src/commonTest/kotlin/com/impactflowlabs/cardkeeper/ui/settings/SettingsAboutTest.kt` covering version formatting and blank/null fallback (`:app:testDebugUnitTest` has a pre-existing Gradle 9.6.0 `junit-platform-launcher` gap in `app/build.gradle.kts`, so unit tests for `shared` live in `shared/src/commonTest`).

## Plan Change Log

## Review Triage Log

### 2026-12-07 — Review pass
- verdicts: 2 findings — high 0, medium 1, low 1, false 0, maybe-false 0
- findings:
  - `medium` `patch` Missing Compose UI tests for `REQ-01`, `REQ-02`, `REQ-03` — Added `app/src/androidTest/java/com/impactflowlabs/cardkeeper/ui/settings/SettingsAboutUiTest.kt` covering `AboutSection` and `AboutDialog` (`REQ-01`–`REQ-04`).
  - `low` `patch` Typography token mismatch with `DESIGN.md` (`titleSmall` on `"About Kards"` and `bodyMedium` in `AboutDialog`) — Updated `AboutSection` row title and `AboutDialog` body copy in `SettingsScreen.kt` to `MaterialTheme.typography.bodyLarge`.

## Auto Run Result

Status: built

### Summary
Added an `About` section with a tappable `"About Kards"` row at the bottom of `SettingsScreen`, wired Android `versionName` resolution in `SettingsRoute`, implemented `AboutDialog` (`AlertDialog`) displaying `Kards`, formatted version (with `"Version —"` fallback when blank/unavailable), and `"Developed by ImpactFlow Labs LLC"`, and added unit and Compose UI tests.

### Files Changed
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/settings/SettingsScreen.kt` — Added `appVersion` parameter, `AboutSection`, `AboutDialog`, `formatAboutRowVersion`, and `formatAboutDialogVersion`.
- `app/src/main/java/com/impactflowlabs/cardkeeper/ui/settings/SettingsRoute.kt` — Resolved `versionName` via `PackageManager` safely and passed `appVersion` to `SettingsScreen`.
- `shared/src/commonTest/kotlin/com/impactflowlabs/cardkeeper/ui/settings/SettingsAboutTest.kt` — Added unit tests for version formatting and blank/null fallback (`REQ-01`–`REQ-04`).
- `app/src/androidTest/java/com/impactflowlabs/cardkeeper/ui/settings/SettingsAboutUiTest.kt` — Added Compose UI tests for `AboutSection` and `AboutDialog` (`REQ-01`–`REQ-04`).

### Review Findings Breakdown
- Patched: 2 (`medium`: missing Compose UI tests; `low`: `DESIGN.md` `bodyLarge` typography token alignment)
- Deferred: 0
- Rejected: 0

### Follow-up Review Recommendation
- `followup_review_recommended`: `false` (patched counts: high 0, medium 1, low 1)

### Verification Performed
- `.\gradlew.bat :shared:testDebugUnitTest --tests "com.impactflowlabs.cardkeeper.ui.settings.SettingsAboutTest" :app:compileDebugKotlin --offline --no-daemon` — passed (`BUILD SUCCESSFUL`).

### Residual Risks
- `SettingsAboutUiTest.kt` could not be executed on an Android emulator/device in this environment, and `:app:compileDebugAndroidTestKotlin` has pre-existing compilation errors in `app/src/androidTest/java/com/impactflowlabs/cardkeeper/data/dao/IdentityDocumentDaoTest.kt` (unrelated to this change).
- `:app:testDebugUnitTest` has a pre-existing Gradle 9.6.0 `junit-platform-launcher` dependency gap in `app/build.gradle.kts`, so unit tests for the new helpers were placed in `shared/src/commonTest` and verified via `:shared:testDebugUnitTest`.

## Verification

**Commands:**
- `./gradlew :shared:testDebugUnitTest --tests "com.impactflowlabs.cardkeeper.ui.settings.SettingsAboutTest"` -- expected: all unit tests for version formatting and fallback (`REQ-01`–`REQ-04`) pass.
- `./gradlew :app:compileDebugKotlin` -- expected: Android app and shared KMM module compile cleanly.
