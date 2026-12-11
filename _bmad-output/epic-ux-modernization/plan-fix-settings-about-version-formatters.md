---
title: 'Fix Settings About version formatter compilation'
type: bugfix
ticket: ''
created: '2026-12-10'
status: built
baseline_revision: 'd9a2cfaa1159a47baa3a643ebdd878b09ce84c3d'
route: oneshot
route_source: auto
risk: low
review: quick
review_source: pinned
lenses_ran: [quick]
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** REQ-04

**Problem:** `SettingsAboutTest` references the About version formatting functions, but they are missing from the shared settings source, preventing Android unit-test Kotlin compilation.

**Approach:** Restore shared formatting helpers that trim nonblank versions, apply the expected row/dialog labels, and return `"Version —"` for null or blank versions.

</frozen-after-approval>

## Implementation Notes

Restored `formatAboutRowVersion` and `formatAboutDialogVersion` as internal top-level helpers in `SettingsScreen.kt`. Both normalize whitespace and use the `"Version —"` fallback for null or blank versions.

## Verification

**Commands:**
- `.\gradlew.bat :shared:testDebugUnitTest --tests "com.impactflowlabs.cardkeeper.ui.settings.SettingsAboutTest" --offline --no-daemon` -- expected: the About version-formatting tests pass.
