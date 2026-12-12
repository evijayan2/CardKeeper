---
title: 'Export all passport images'
type: bugfix
ticket: ''
created: '2026-12-12'
status: built
baseline_revision: '8bac144f7bc032cb548d76d7787accb024057569'
route: oneshot
route_source: auto
risk: low
review: 'quick'
review_source: 'pinned'
lenses_ran: [quick]
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** Passport PDF export currently includes only the front and back image paths, even though visa and stamping page images are stored on the passport. Those additional images are therefore missing from the exported document.

**Approach:** Include every stored visa/stamping page image in the passport's existing PDF export input, labeled in order. Success means exporting a passport includes its front, back, and all stored extra images.

</frozen-after-approval>

## Code Map

- `app/src/main/java/com/impactflowlabs/cardkeeper/ui/item/ViewPassportRoute.kt` -- supplies the front/back paths to `ItemShareUtils`; pass `Passport.extraImagePaths` through here as well.
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/data/entity/Passport.kt` -- `extraImagePaths` stores visa/stamping page paths; reuse this field without changing persistence.
- Add a small pure image-path builder and focused unit test so the complete list and ordering are verifiable without invoking Android sharing or PDF rendering.
- Leave `PdfExportManager` and other item export routes unchanged; they already consume a list of labeled image paths.

## Implementation Notes

Oneshot route: this was a localized omission at the passport export call site. Added a pure helper to produce ordered, labeled paths for all nonblank passport images; wired it into the route and added focused tests for complete ordering and blank paths. Quick review caught noncontiguous labels when a stored extra path is blank; numbering now follows the exported pages. Targeted unit tests pass.

## Review Triage Log

- low — Patched: blank extra-image entries could leave gaps in visa-page labels. Filter blank paths before numbering; regression test now expects the remaining exported page to be labeled 1.

## Verification

**Commands:**
- `.\gradlew.bat :app:testDebugUnitTest --tests "com.impactflowlabs.cardkeeper.util.PassportExportUtilsTest"` -- expected: the focused passport export image-list tests pass.
