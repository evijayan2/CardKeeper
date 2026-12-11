---
title: 'Repair paths for restored scanned images'
type: bugfix
ticket: ''
created: '2026-12-10'
status: built
baseline_revision: 'dbc0791dc1e08ed7933923bc8566c12dc149fdec'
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

**Problem:** The latest release already contains encrypted-image filename fallback, but restored images remain invisible. Records imported by an earlier release can still retain absolute paths from the source installation.

**Approach:** Rebase image references to files restored in the current app directory during import, and repair stale references from existing imports during startup migration. Success means view screens load restored images from current-install paths without requiring another import.

</frozen-after-approval>

## Implementation Notes

Added a shared restored-image path resolver, applied it during backup restore, and extended startup migration to rebase stale image references for previously imported backups. The quick review caught that startup repair omitted insurance cards; the migration and regression coverage now include them. Both targeted unit-test classes pass, and the final quick review found no issues.

## Verification

**Commands:**
- `.\gradlew.bat :app:testDebugUnitTest --tests "com.impactflowlabs.cardkeeper.util.EncryptedFileFetcherTest" --tests "com.impactflowlabs.cardkeeper.data.backup.AndroidBackupManagerTest"` -- expected: targeted tests pass.
