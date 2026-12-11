---
title: 'Fix restored scanned images not displaying'
type: bugfix
ticket: ''
created: '2026-12-10'
status: built
baseline_revision: 'a87d1078562dd1fea88f8d5ff71fbe454bb1352e'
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

**Problem:** After importing a backup on a different installation, scanned images are restored into the app's private `card_images` directory, but database records retain the original installation's absolute image paths. The view screens pass those stale paths to Coil and cannot load the images, while PDF export succeeds because it already falls back to the private directory by filename.

**Approach:** Make encrypted-image loading resolve a missing `.enc` path by filename in the app-private image directory, preserving valid existing paths and matching PDF export's behavior. Success means restored scanned images render in view screens without changing backup data or image encryption.

</frozen-after-approval>

## Implementation Notes

Oneshot route: added a private-directory filename fallback to encrypted image fetching while retaining valid existing paths. Wired the fetcher factory with the application context and added focused tests for both path-selection cases. Targeted unit tests passed; the quick review found no issues.

## Verification

**Commands:**
- `.\gradlew.bat :app:testDebugUnitTest --tests "com.impactflowlabs.cardkeeper.util.EncryptedFileFetcherTest"` -- expected: targeted tests pass.
