---
title: 'Add tab empty states, expiry banner, and move Insurance to Identity'
type: feature
ticket: 2
created: '2026-12-07'
status: built
baseline_revision: '00e9096911d0d2ef4d4a94933a8e1e3c0d88c513'
route: full
route_source: auto
risk: medium
review: quick
review_source: pinned
lenses_ran: [quick]
review_loop_iteration: 0
context:
  - _bmad-output/ux-system-cardkeeper/EXPERIENCE.md
  - _bmad-output/ux-system-cardkeeper/DESIGN.md
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/home/HomeScreen.kt
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/viewmodel/HomeViewModel.kt
  - docs/project_spec.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** REQ-05, REQ-06, REQ-07, INV-2, INV-3, OKR-1

**Problem:** Empty Home tabs render blank whitespace, Insurance cards are misplaced under `Rewards` instead of `Identity`, and users have no top-level alert on Home when stored documents expire within 30 days.

**Approach:** Add centered empty-state cards with an `"Add or Scan"` CTA to all four Home tabs, move Insurance cards into `Identity` under a `Health & Insurance` section (and sync `docs/project_spec.md`), and surface `ExpiringSoonBanner` driven by `HomeViewModel` for items expiring within 30 days.

## Boundaries & Constraints

**Always:** `INV-2` (maintain >= `48dp` touch targets and non-null `contentDescription` on interactive icons/buttons); `INV-3` (preserve `SQLCipher` key-clearing on background and zero network calls).

**Never:** Modify `ExpirationCheckWorker.kt`, `ExpirationScheduler.kt`, or `WorkManager` background scheduling; do not replace the `+` FAB `DropdownMenu` with `AddItemSheet` (deferred to Story 3 / ref `3`); do not split `HomeScreen.kt` into multiple files (deferred to Story 5 / ref `5`).

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| REQ-05 | Empty Home tab | `Finance`, `Identity`, `Passports`, or `Rewards` has 0 items | Renders centered `EmptyTabState` card with domain icon, 1-line copy, and `"Add or Scan"` CTA (`>= 48dp`) | Tapping CTA opens the add flow without crash |
| REQ-06 | Insurance IA placement | `insuranceCards` has >= 1 item | Renders inside `Identity` under `Health & Insurance` section; `Rewards` shows only rewards/gift cards | Empty `Rewards` with only Insurance in DB shows `Rewards` empty state |
| REQ-07 | Expiring-soon detection | Item expiry `0..30` days from `today` (`MM/yy` or `DateNormalizer` formats) | `HomeViewModel` emits sorted `ExpiringItem` list; `ExpiringSoonBanner` shows count and navigates to soonest item on tap | Invalid/blank/null/past (`< 0` days) or `> 30` days dates are excluded without throwing |
| INV-2 | Banner & CTA accessibility | `ExpiringSoonBanner` & `EmptyTabState` buttons | All interactive targets >= `48dp` with explicit `contentDescription` | Never pass `contentDescription = null` on action icons |

</frozen-after-approval>

## Code Map

- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/viewmodel/HomeViewModel.kt` -- Holds `bankAccounts`, `identityDocuments`, `passports`, `greenCards`, `insuranceCards`, `rewardsCards`, `giftCards`, `aadharCards`, `panCards` `StateFlow`s; add `ExpiringItem` model, pure `parseExpiryDate`/`findExpiringSoonItems` helpers, and `expiringSoonItems: StateFlow<List<ExpiringItem>>`.
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/home/HomeScreen.kt` -- `PrimaryTabRow` with 4 tabs (lines 98, 242-286); `RewardsList` currently renders `InsuranceCardItem` (lines 327-338); `IdentityList` (lines 753-772), `FinancialList` (lines 294-299), `PassportList` (lines 745-750) lack empty states; `ExpirationBadge` (lines 1111-1162) shows existing `MM/yy` + `DateNormalizer.parseStrict` pattern.
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/` -- Shared UI components (`MaskedFieldRow.kt`, etc.); add `ExpiringSoonBanner.kt` (or keep `EmptyTabState` + `ExpiringSoonBanner` in `ui/common/` for Story 5 reuse).
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/util/DateNormalizer.kt` -- `parseStrict(input: String): LocalDate?` (lines 70-77) for standard date formats.
- `docs/project_spec.md` -- Section 2.2 (lines 17-33) has truncated tab list missing `Finance`, `Identity`, `Passports`, and `Insurance`.
- `app/src/test/java/com/impactflowlabs/cardkeeper/ui/viewmodel/HomeViewModelTest.kt` -- JUnit 5 + `UnconfinedTestDispatcher` + `mockk` + `turbine` + `Truth` test suite.

## Tasks & Acceptance

**Execution:**
- [x] `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/viewmodel/HomeViewModel.kt` -- Add `ExpiringItem` (id, title, category, daysRemaining), pure `parseExpiryDate` (`MM/yy` end-of-month + `DateNormalizer.parseStrict`) and `findExpiringSoonItems(..., today)` helpers, and `expiringSoonItems: StateFlow<List<ExpiringItem>>` combining the 5 expiring entity flows -- Satisfies `REQ-07`.
- [x] `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/HomeBannersAndEmptyState.kt` -- Add `EmptyTabState` (centered card, domain icon, 1-line copy, `"Add or Scan"` primary button `>= 48dp`) and `ExpiringSoonBanner` (warning-surface/warning tokens from `DESIGN.md`, item count text, tap-to-open action, `>= 48dp` dismiss button with `contentDescription`) -- Satisfies `REQ-05`, `REQ-07`, `INV-2`.
- [x] `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/home/HomeScreen.kt` -- Move `insuranceCards` and `InsuranceCardItem` from `RewardsList` into `IdentityList` under a `"Health & Insurance"` section header (`titleSmall`); render `EmptyTabState` when any of the 4 tabs has 0 items (`"Add or Scan"` opens `showMenu = true`); render `ExpiringSoonBanner` above tab content when `expiringSoonItems` is non-empty and route banner tap to the soonest item's detail screen -- Satisfies `REQ-05`, `REQ-06`, `REQ-07`, `INV-2`.
- [x] `docs/project_spec.md` -- Update Section 2.2 to list all 4 live Home tabs (`Finance`, `Identity` with `Health & Insurance`, `Passports`, `Rewards`) and `Insurance` in the add options -- Satisfies `REQ-06`.
- [x] `app/src/test/java/com/impactflowlabs/cardkeeper/ui/viewmodel/HomeViewModelTest.kt` -- Add JUnit 5 tests for `parseExpiryDate` (`MM/yy`, ISO/slash formats, invalid strings), `findExpiringSoonItems` (`0..30` day window, `< 0` and `> 30` exclusion, sorting), `expiringSoonItems` `StateFlow` emission, and Insurance-in-Identity vs Rewards emptiness logic -- Proves `REQ-05`–`REQ-07`.

**Acceptance Criteria:**
- REQ-05: WHEN any of the 4 Home tabs (`Finance`, `Identity`, `Passports`, `Rewards`) has 0 items, the system shall display a centered `EmptyTabState` card with an `"Add or Scan"` button.
- REQ-06: WHEN an Insurance card is stored, the system shall display it inside `Identity` under `Health & Insurance` and omit it from `Rewards`.
- REQ-07: WHEN one or more stored items expire within `0..30` days, `HomeViewModel` shall emit them sorted by soonest expiry and `HomeScreen` shall display `ExpiringSoonBanner` with the item count.
- INV-3: WHEN Story 2 changes are applied, `ExpirationCheckWorker.kt`, `ExpirationScheduler.kt`, and `SQLCipher` initialization shall remain untouched.

## Implementation Notes

## Plan Change Log

## Review Triage Log

### Pass 1 (`quick`)
- **Counts:** high: 0, medium: 1, low: 0, false: 0, maybe-false: 0
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/HomeBannersAndEmptyState.kt:62` — **medium** | **patch** — `EmptyTabState` used `MaterialTheme.colorScheme.outlineVariant`, which is unset in `Theme.kt` and falls back to Material 3's default purple-tinted `#CAC4D0`/`#49454F` instead of `MaterialTheme.colorScheme.outline` (`LightBorderHairline`/`DarkBorderHairline`).

## Design Notes

- **Injected `today` for deterministic expiry tests:** `findExpiringSoonItems(..., today: LocalDate)` takes `today` as a parameter (defaulting to `Clock.System.todayIn(TimeZone.currentSystemDefault())` in `HomeViewModel`) so `HomeViewModelTest` can test boundary dates (`0`, `30`, `31`, `-1` days) deterministically.
- **Keep `showMenu = true` for `"Add or Scan"`:** Until Story 3 replaces the FAB `DropdownMenu` with `AddItemSheet`, tapping `"Add or Scan"` opens the existing `showMenu` so users can add any item type without breaking navigation.
- **Light/Dark warning tokens:** `ExpiringSoonBanner` uses `LightWarningSurface`/`LightWarning` in light mode and `DarkWarningSurface`/`DarkWarning` in dark mode (via `isSystemInDarkTheme()` or a helper checking `MaterialTheme.colorScheme.background.luminance() <= 0.5f` so it respects the user's in-app theme override in `MainActivity`).

## Verification

**Commands:**
- `.\gradlew.bat :app:testDebugUnitTest --no-daemon --console=plain` -- expected: all unit tests pass, including `HomeViewModelTest`.

**Manual checks (if no CLI):**
- Inspect all 4 empty tabs, verify Insurance appears under `Identity -> Health & Insurance`, and verify `ExpiringSoonBanner` appears and navigates to the expiring item in Light and Dark themes.
