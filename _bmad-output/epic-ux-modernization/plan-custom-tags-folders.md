---
title: 'Custom Tags and Folders'
type: feature
ticket: ''
created: '2026-12-10'
status: built
baseline_revision: 'e546b5abf91617777576b3daad7ccd25ccf34fef'
route: full
route_source: auto
risk: medium
review: quick
review_source: pinned
lenses_ran: [quick]
review_loop_iteration: 0
context:
  - docs/new_requirement.md
  - docs/project_spec.md
  - _bmad-output/ux-system-cardkeeper/DESIGN.md
  - _bmad-output/ux-system-cardkeeper/EXPERIENCE.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** Users cannot group vault items by personal context or quickly filter to a useful subset.

**Approach:** Let each item have one optional custom folder and multiple custom tags, and provide Home filter chips for available folders and tags. Keep organization metadata separate from the existing item records and include it in encrypted backups.

## Boundaries & Constraints

**Always:** Preserve offline storage and SQLCipher protection. Adding organization metadata must not require existing backup files to change format or fail to restore.

**Never:** Change existing document fields, remove or rename item categories, add nested folders, or introduce network access.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| REQ-01 | Assign metadata | Add or edit any supported item with a folder and tags | The item retains its folder and tags after save and app restart | Surface save errors using the existing item-save error path |
| REQ-02 | Filter items | Select a folder or tag chip on Home | Only matching items in the active tab remain visible; All clears the filter | An empty match shows a clear empty-filter state and can be cleared |
| REQ-03 | Restore a legacy backup | Restore a valid backup made before organization metadata existed | Restore succeeds; imported items remain available and have no custom metadata; stale metadata from replaced items is removed | Preserve existing invalid-password/invalid-file error behavior |
| REQ-04 | Restore a current backup | Restore a backup containing organization metadata | Imported items and their folder/tag assignments are restored together | Do not leave partially associated metadata after restore |

</frozen-after-approval>

## Code Map

- `shared/src/commonMain/sqldelight/com/impactflowlabs/cardkeeper/*.sq` and `28.sqm` -- existing item queries and migration sequence; add an additive organization table and its queries without changing the nine item tables.
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/data/model/BackupData.kt` and `app/src/main/java/com/impactflowlabs/cardkeeper/data/backup/AndroidBackupManager.kt` -- serializable backup payload, encrypted export, and full-replacement restore. `BackupData` uses kotlinx.serialization and the importer ignores unknown keys; default the new field so older payloads decode.
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/data/repository/` and `app/src/main/java/com/impactflowlabs/cardkeeper/di/AppContainer.kt` -- persistence and manual dependency wiring.
- `app/src/main/java/com/impactflowlabs/cardkeeper/ui/item/AddItemRoute.kt` and `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/AddItemScreen.kt` -- common save callback for all nine item types; add reusable folder/tag inputs here rather than to each card form.
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/viewmodel/HomeViewModel.kt`, `ui/home/HomeScreen.kt`, and `ui/home/HomeCommonComponents.kt` -- observed item lists and active-tab list rendering; apply organization filters without changing item details or search behavior.
- `app/src/test/java/com/impactflowlabs/cardkeeper/ui/viewmodel/AddItemViewModelTest.kt` and `shared/src/commonTest/` -- existing unit-test patterns and location for focused save/filter/legacy-serialization coverage.

## Tasks & Acceptance

**Execution:**
- [x] Add an additive SQLDelight migration, query surface, organization model, and repository keyed by item type plus item ID; keep metadata inside the encrypted database.
- [x] Wire the repository into app DI and item add/edit flow. Persist folder/tags for all nine item types, including a reliable ID for newly inserted records.
- [x] Add Home chips for folders and tags; filter only the active tab and preserve existing list navigation and empty-state behavior.
- [x] Extend encrypted backup export/restore with an optional default-empty metadata field. Clear replaced metadata before restore, then import assignments; this makes old backups restore cleanly without orphaned metadata.
- [x] Add focused tests for assignment/update, filtering, and decoding a legacy backup payload without the new field.

**Acceptance Criteria:**
- REQ-01: WHEN a user saves a new or edited item with a folder or tags, THE system shall persist and show those assignments for every supported item type.
- REQ-02: WHEN a user selects a folder or tag filter chip, THE system shall show only matching items in the current Home tab and allow the filter to be cleared.
- REQ-03: WHEN a valid pre-feature backup is restored, THE system shall restore its items without error and treat missing organization metadata as empty.
- REQ-04: WHEN a backup with organization metadata is restored, THE system shall restore item data and assignments together without retaining metadata for replaced items.
- REQ-05: WHEN an existing encrypted database is opened after upgrade, THE system shall preserve existing records and create organization storage through an additive migration.

## Implementation Notes

Added SQLDelight-backed assignments, input on add/edit, Home filter chips, backup export/restore compatibility, and metadata cleanup on item deletion. Generated IDs are used for new records; add/edit failures propagate to the existing error UI, and restore batches metadata atomically after item restoration while ignoring assignments not linked to a backup item.

## Review Triage Log

- Pass 1 — medium / patch: `AndroidBackupManager` wrote restored organization assignments one at a time, so a failed insert could leave partial metadata. Assignment replacement now runs in one SQLDelight transaction, making the batch all-or-nothing.
- Pass 1 — medium / patch: restore accepted assignments without a matching item in the backup, leaving orphan filter chips. Assignments are now checked against IDs in their item-type collection, and the restore test covers a dangling ID.
- Pass 2 — medium / patch: metadata-aware add/edit saves returned `Job`s that the route only joined, so repository failures were not rethrown into its existing error handler. Save methods are now suspending and awaited by the route; a focused test verifies metadata-write failures propagate.
- Pass 2 — medium / defer: full restore is not atomic across all item repositories and organization metadata. The baseline already replaced item collections sequentially without a spanning transaction; metadata replacement is now atomic and happens only after item restoration. A cross-repository restore transaction remains a pre-existing limitation.

## Design Notes

Use one optional folder name and a list of free-form tag names per item; avoid a separate folder-management screen and nested folder hierarchy. Keep metadata in a separate table so legacy item schemas and their serialization remain unchanged. The new backup property must have a default empty value; restore is a full replacement, so it must clear the old organization rows before inserting whatever the backup contains, including none for a legacy backup.

## Verification

**Commands:**
- `.\gradlew.bat :shared:testDebugUnitTest --offline --no-daemon` -- expected: shared tests pass, including legacy backup decoding and filter behavior.
- `.\gradlew.bat :app:testDebugUnitTest --offline --no-daemon` -- expected: app tests pass, including organization save/restore wiring.
