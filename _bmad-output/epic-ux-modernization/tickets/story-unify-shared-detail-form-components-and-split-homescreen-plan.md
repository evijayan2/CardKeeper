---
title: 'Unify shared detail/form components and split HomeScreen'
type: feature
ticket: 5
created: '2026-12-07'
status: built
baseline_revision: 'caf6ec74dd422be027598a9433f0f0a9c0ede102'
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
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/CardKeeperTextField.kt
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** REQ-12, REQ-13, INV-1, INV-2, INV-3, OKR-1, OKR-2

**Problem:** Eight of the nine `View*Screen` files duplicate inline masking/image blocks, `VaultListItem` and `CardImagePair` are missing from `ui/common/`, and `HomeScreen.kt` is 1,294 lines with `println` calls inside `@Composable` code.

**Approach:** Add `CardImagePair` and `VaultListItem` to `ui/common/`, adopt `MaskedFieldRow` and `CardImagePair` across all 9 `View*Screen` files, adopt `VaultListItem` in Home list items, split `HomeScreen.kt` into `< 300`-line modules under `ui/home/`, and remove all `println` calls from `@Composable` functions.

## Boundaries & Constraints

**Always:** `INV-1` (mask sensitive numbers on initial render across all 9 `View*Screen` files until reveal is tapped); `INV-2` (maintain >= `48dp` touch targets and non-null `contentDescription` on interactive icons/thumbnails); `INV-3` (preserve `SQLCipher` key-clearing on background and zero network calls).

**Never:** Change navigation routes in `CardKeeperNavGraph.kt`, ViewModel `StateFlow` contracts, or `KeyManager.kt`.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| REQ-12 | `CardImagePair` visibility | `(null, null)` vs `("front.jpg", null)` vs `("f.jpg", "b.jpg")` | Returns `shouldShowCardImagePair = false` when both blank/null; renders available side(s) with `12.dp` radius and non-null `contentDescription` | Missing/blank path omits that slot without crash |
| REQ-12 | All 9 `View*Screen` masking | Open any of the 9 `View*Screen` composables | Sensitive numbers (`number`, `cvv`, `cardPin`, `uid`, `vid`, `cardNumber`, `pin`, `uscisNumber`, `docNumber`, `policyNumber`, `groupNumber`, `memberId`, `panNumber`, `passportNumber`, `barcode`) render masked via `MaskedFieldRow` / `formatMaskedValue` | Blank/null fields are omitted safely |
| REQ-12 | `VaultListItem` rendering | Card item with title, subtitle, optional thumbnail/icon | Renders `12.dp` card with `1.dp` `outline` border, `48dp x 32dp` visual slot, and `>= 48dp` tap target | Null thumbnail falls back to domain vector icon (never `Icons.Default.Face`) |
| REQ-13 | Modular `ui/home/` files | Line count & grep on `ui/home/*.kt` | Every `.kt` file in `ui/home/` is `< 300` lines; zero `println` calls in `@Composable` functions | No error expected |

</frozen-after-approval>

## Code Map

- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/MaskedFieldRow.kt` -- Existing shared `MaskedFieldRow`, `formatMaskedValue`, `selectContrastInk` (129 lines).
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/CardImagePair.kt` -- New shared Front/Back thumbnail pair composable + `shouldShowCardImagePair` pure helper.
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/VaultListItem.kt` -- New shared list item card composable (`48dp x 32dp` visual slot, `12.dp` radius, `outline` hairline border, optional trailing badge).
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/` -- 9 `View*Screen.kt` files (`ViewAadharCardScreen.kt`, `ViewGiftCardScreen.kt`, `ViewGreenCardScreen.kt`, `ViewIdentityScreen.kt`, `ViewInsuranceCardScreen.kt`, `ViewItemScreen.kt`, `ViewPanCardScreen.kt`, `ViewPassportScreen.kt`, `ViewRewardsScreen.kt`).
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/home/HomeScreen.kt` -- 1,294 lines containing `HomeScreen`, tab lists, 7 item composables, `ExpirationBadge`, `DashboardImageThumbnail`, `getAccountColor`, `getCardLogoResId`, and `println` calls at L100, L1173, L1179–1181.
- `app/src/test/java/com/impactflowlabs/cardkeeper/ui/common/Story5ComponentsTest.kt` -- New JUnit 5 tests for `shouldShowCardImagePair` and `VaultListItem` helpers.

## Tasks & Acceptance

**Execution:**
- [x] `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/CardImagePair.kt` -- Create `shouldShowCardImagePair(frontImagePath, backImagePath)` and `CardImagePair` composable (`12.dp` rounded thumbnails, `contentDescription`, `>= 48dp` clickable target) -- Satisfies `REQ-12`, `INV-2`.
- [x] `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/VaultListItem.kt` -- Create `VaultListItem` composable (`12.dp` radius, `1.dp` `outline` border, `48dp x 32dp` thumbnail/icon slot, 2-line title + subtitle, optional trailing badge, `>= 48dp` tap target) -- Satisfies `REQ-12`, `INV-2`.
- [x] `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/View*.kt` (all 9 files) -- Adopt `MaskedFieldRow` + `formatMaskedValue` for all sensitive numbers and `CardImagePair` for Front/Back images across all 9 `View*Screen` files (preserving existing screen signatures and ViewModel contracts) -- Satisfies `REQ-12`, `INV-1`, `INV-2`.
- [x] `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/home/` -- Split `HomeScreen.kt` into `< 300`-line modules (`HomeScreen.kt`, `HomeCommonComponents.kt`, `FinancialAccountItem.kt`, `RewardsListItems.kt`, `IdentityListItems.kt`, `IndianIdentityListItems.kt`), adopt `VaultListItem`, and remove all `println` calls in `@Composable` code -- Satisfies `REQ-12`, `REQ-13`, `INV-2`.
- [x] `app/src/test/java/com/impactflowlabs/cardkeeper/ui/common/Story5ComponentsTest.kt` -- Add JUnit 5 tests for `shouldShowCardImagePair` and `CardImagePair`/`VaultListItem` edge cases -- Proves `REQ-12`.

**Acceptance Criteria:**
- REQ-12: WHEN any of the 9 `View*Screen` files or `HomeScreen` renders sensitive numbers, front/back images, or vault list items, the system shall reuse `MaskedFieldRow`, `CardImagePair`, and `VaultListItem` from `ui/common/`.
- REQ-13: WHEN `ui/home/*.kt` files are measured, every file shall be under `300` lines with zero `println` calls in `@Composable` functions.
- INV-3: WHEN Story 5 changes are applied, `CardKeeperNavGraph.kt`, ViewModel `StateFlow`s, `KeyManager.kt`, and `SQLCipher` initialization shall remain untouched.

## Implementation Notes

## Plan Change Log

## Review Triage Log

### Pass 1 (`quick`)
- **Counts:** high: 0, medium: 2, low: 2, false: 0, maybe-false: 0
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewItemScreen.kt:290-298` — **medium** | **patch** — `acc.barcode` (`barcodeVal`) rendered unmasked in `Text` instead of `MaskedFieldRow` (`REQ-12`, `INV-1`).
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewGiftCardScreen.kt:184-204, 219-240` — **medium** | **patch** — `card.qrCode` and `card.barcode` rendered unmasked with `24.dp` copy `IconButton`s instead of `MaskedFieldRow` (`REQ-12`, `INV-1`, `INV-2`).
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewGiftCardScreen.kt:277-284`, `ViewPanCardScreen.kt:187-209`, `ViewRewardsScreen.kt:194-201` — **low** | **patch** — Image section headers/cards guarded with `!= null` instead of `shouldShowCardImagePair(...)`, risking orphaned headers on blank paths (`REQ-12`).
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewAadharCardScreen.kt:202` — **low** | **patch** — `card.uid ?: card.maskedAadhaarNumber` did not guard against blank `card.uid` (`takeIf { it.isNotBlank() }`).

## Design Notes

- **Preserve screen signatures:** Screens without `onCopyContent` (`ViewIdentityScreen`, `ViewRewardsScreen`) pass `onCopy = null` to `MaskedFieldRow` so `CardKeeperNavGraph.kt` stays untouched.
- **Keep `DetailRow` accessible:** Keep `DetailRow` in `ViewItemScreen.kt` (or move to `ui/common/`) so existing callers across `View*Screen` continue to compile without churn.

## Verification

**Commands:**
- `.\gradlew.bat :app:testDebugUnitTest --no-daemon --console=plain "-Dorg.gradle.java.home=C:\Users\evija\.jdks\jbr-21.0.11"` -- expected: all unit tests pass, including `Story5ComponentsTest`.
- Line count & `println` check on `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/home/*.kt` -- expected: all files `< 300` lines and 0 `println` matches.
- `MaskedFieldRow` / `CardImagePair` usage check across all 9 `View*Screen.kt` files -- expected: 9/9 files use both.
