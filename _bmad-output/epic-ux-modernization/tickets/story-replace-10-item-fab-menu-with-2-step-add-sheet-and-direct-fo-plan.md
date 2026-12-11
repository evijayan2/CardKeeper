---
title: 'Replace 10-item FAB menu with 2-step Add Sheet and direct forms'
type: feature
ticket: 3
created: '2026-12-07'
status: built
baseline_revision: '71ba0bcd6a854191602e86041671f292c23cb3c3'
route: full
route_source: auto
risk: medium
review: quick
review_source: pinned
lenses_ran: [quick]
review_loop_iteration: 0
context:
  - _bmad-output/ux-system-cardkeeper/DESIGN.md
  - _bmad-output/ux-system-cardkeeper/EXPERIENCE.md
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/home/HomeScreen.kt
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/AddItemScreen.kt
  - app/src/main/java/com/impactflowlabs/cardkeeper/ui/item/AddItemRoute.kt
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** REQ-08, REQ-09, INV-2, INV-3, OKR-1

**Problem:** Tapping `+` on `HomeScreen` opens a flat 10-item `DropdownMenu` with no prominent scan action, and `AddItemScreen` needs to cleanly support direct pre-selected entry without exposing the 9-tab `ScrollableTabRow`.

**Approach:** Replace the 10-item FAB `DropdownMenu` with a grouped `ModalBottomSheet` (`AddItemSheet`) featuring a primary `"Scan Document"` CTA and four grouped category sections, and ensure pre-selected navigation opens `AddItemScreen` directly on the target form without the 9-tab scroller.

## Boundaries & Constraints

**Always:** `INV-2` (maintain >= `48dp` touch targets and non-null `contentDescription` on interactive icons/tiles); `INV-3` (preserve `SQLCipher` key-clearing on background and zero network calls).

**Never:** Modify field validation or save contracts in the 9 `*Form.kt` files or `AddItemViewModel.kt`; do not split `HomeScreen.kt` into multiple files (deferred to Story 5 / ref `5`).

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| REQ-08 | Open `AddItemSheet` | Tap `+` FAB or `EmptyTabState` `"Add or Scan"` | Opens `ModalBottomSheet` with `"Scan Document"` CTA and 4 grouped sections (*Finance*, *Identity*, *Health & Insurance*, *Gift & Rewards*) covering all 10 types | Dismissing sheet resets `showAddSheet = false` without navigating |
| REQ-08 | Tap `"Scan Document"` | Tap primary CTA in `AddItemSheet` | Dismisses sheet and navigates to `AddItemRoute` with `documentType = "SCAN_DOCUMENT"`, launching document scan directly without 9-tab scroller | Cancel/failure in scanner leaves user on direct form |
| REQ-09 | Pre-selected type entry | Select any of the 10 category tiles in `AddItemSheet` | Dismisses sheet and opens `AddItemScreen` on that category/type with `showCategoryTabs = false` (no `ScrollableTabRow`) | Unrecognized `documentType` falls back safely to default category `0` |
| INV-2 | Sheet touch targets | `AddItemSheet` CTA and category tiles | All tiles and CTA >= `48dp` height with explicit `contentDescription` on icons | Never pass `contentDescription = null` on informative icons |

</frozen-after-approval>

## Code Map

- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/home/HomeScreen.kt` -- `showMenu` state (L112), `+` `FloatingActionButton` + 10-item `DropdownMenu` (L138-247), and 4 `EmptyTabState` `onAddClick` callbacks (L304, L320, L342, L353) calling `navigateToItemEntry: (Int, String?) -> Unit`.
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/AddItemSheet.kt` -- New shared `ModalBottomSheet` composable (and pure `AddSheetCategory` / `addSheetGroups` data model for unit testing) with `{colors.accent}` `"Scan Document"` CTA and 4 grouped 2-column category tile sections.
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/AddItemScreen.kt` -- `showCategoryTabs` controls `ScrollableTabRow` (L57-68); ensure `!showCategoryTabs` hides the 9-tab scroller cleanly for both edit and pre-selected add flows.
- `app/src/main/java/com/impactflowlabs/cardkeeper/ui/item/AddItemRoute.kt` -- `showCategoryTabs = documentId == null && documentType.isNullOrEmpty()` (L506); `initialAccountType` maps `documentType` (L98-106); `scannerLauncher` launches ML Kit `GmsDocumentScanning` (L156-163). Add `"SCAN_DOCUMENT"` handling to auto-trigger document scan once on entry.
- `app/src/androidTest/java/com/impactflowlabs/cardkeeper/ui/AppNavigationTest.kt` -- `addItem_opensAddItemScreen` (L51-64) clicks `"Add Item"` FAB and selects Credit Card; update selector to match `AddItemSheet`.
- `app/src/test/java/com/impactflowlabs/cardkeeper/ui/home/AddItemSheetTest.kt` -- New JUnit 5 test verifying all 4 groups, 10 category tile mappings, and `"SCAN_DOCUMENT"` route contract.

## Tasks & Acceptance

**Execution:**
- [x] `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/AddItemSheet.kt` -- Create `AddSheetItem`, `AddSheetGroup`, `addSheetGroups()` (4 groups: *Finance*, *Identity*, *Health & Insurance*, *Gift & Rewards* covering all 10 `(category, type)` pairs), and `AddItemSheet` (`ModalBottomSheet` with `24.dp` top corners, `{colors.accent}` `"Scan Document"` CTA, 2-column category tiles >= `48dp` with `contentDescription`) -- Satisfies `REQ-08`, `INV-2`.
- [x] `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/home/HomeScreen.kt` -- Replace the 10-item `DropdownMenu` and `showMenu` with `showAddSheet` + `AddItemSheet`, routing `"Scan Document"` to `navigateToItemEntry(0, "SCAN_DOCUMENT")` and category tiles to `navigateToItemEntry(item.category, item.type)` -- Satisfies `REQ-08`.
- [x] `app/src/main/java/com/impactflowlabs/cardkeeper/ui/item/AddItemRoute.kt` & `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/AddItemScreen.kt` -- Map `"SCAN_DOCUMENT"` in `AddItemRoute` to `AccountType.CREDIT_CARD` and launch `GmsDocumentScanning` once via `LaunchedEffect` when `documentType == "SCAN_DOCUMENT"`, while keeping `showCategoryTabs = false` for all non-empty `documentType` launches -- Satisfies `REQ-08`, `REQ-09`.
- [x] `app/src/androidTest/java/com/impactflowlabs/cardkeeper/ui/AppNavigationTest.kt` -- Update `addItem_opensAddItemScreen` to tap `"Credit / Debit Card"` in `AddItemSheet` -- Keeps instrumented navigation test aligned with `REQ-08`.
- [x] `app/src/test/java/com/impactflowlabs/cardkeeper/ui/home/AddItemSheetTest.kt` -- Add JUnit 5 tests verifying `addSheetGroups()` has all 4 groups, all 10 item `(category, type)` mappings, unique types, and non-empty labels -- Proves `REQ-08`, `REQ-09`.

**Acceptance Criteria:**
- REQ-08: WHEN `+` or `EmptyTabState` `"Add or Scan"` is tapped on `HomeScreen`, the system shall open `AddItemSheet` (`ModalBottomSheet`) with a primary `"Scan Document"` CTA and 4 grouped category sections instead of the 10-item `DropdownMenu`.
- REQ-09: WHEN a user selects any category tile or `"Scan Document"` in `AddItemSheet`, `AddItemScreen` shall open directly on that form with `showCategoryTabs = false` (no 9-tab `ScrollableTabRow`).
- INV-3: WHEN Story 3 changes are applied, `KeyManager.kt`, `SQLCipher`, and `*Form.kt` validation/save contracts shall remain untouched.

## Implementation Notes

## Plan Change Log

## Review Triage Log

### Pass 1 (`quick`)
- **Counts:** high: 0, medium: 0, low: 1, false: 0, maybe-false: 0
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/AddItemSheet.kt:247` — **low** | **patch** — `AddSheetTile` uses `Arrangement.spacedBy(10.dp)` instead of the `4dp` base grid (`8.dp` / `12.dp`) in `DESIGN.md:140`.

### Pass 1 (`quick`)
- **Counts:** high: 0, medium: 0, low: 1, false: 0, maybe-false: 0
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/AddItemSheet.kt:247` — **low** | **patch** — `AddSheetTile` used `Arrangement.spacedBy(10.dp)`, deviating from `DESIGN.md`'s `4dp` base grid (`8.dp`).

## Design Notes

- **Reuse `navigateToItemEntry(0, "SCAN_DOCUMENT")`:** Routing `"Scan Document"` through the existing `ADD_ITEM_ROUTE` with `initialType = "SCAN_DOCUMENT"` avoids adding new NavGraph routes and automatically hides the 9-tab `ScrollableTabRow` (`documentType.isNullOrEmpty() == false`), while letting `AddItemRoute` trigger `GmsDocumentScanning` immediately on entry.
- **2-column tile grid without nested scrolling:** `AddItemSheet` lays out each group's 2-column rows using `Row`s inside a `Column` (with `verticalScroll` if needed on small viewports) so it never nests `LazyVerticalGrid` inside `ModalBottomSheet`.

## Verification

**Commands:**
- `.\gradlew.bat :app:testDebugUnitTest --no-daemon --console=plain "-Dorg.gradle.java.home=C:\Program Files\Android\Android Studio\jbr"` -- expected: all unit tests pass, including `AddItemSheetTest`.
- `.\gradlew.bat :app:compileDebugAndroidTestKotlin --no-daemon --console=plain "-Dorg.gradle.java.home=C:\Program Files\Android\Android Studio\jbr"` -- expected: `AppNavigationTest` compiles cleanly.

**Manual checks (if no CLI):**
- Tap `+` on `HomeScreen` to confirm `AddItemSheet` opens with `"Scan Document"` and 4 grouped sections, and tap a tile to confirm `AddItemScreen` opens without the 9-tab `ScrollableTabRow`.
