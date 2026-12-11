---
title: 'Polish scanner permission recovery, search badges, and Welcome summary'
type: feature
ticket: 4
created: '2026-12-07'
status: built
baseline_revision: '00e9096911d0d2ef4d4a94933a8e1e3c0d88c513'
route: full
route_source: auto
risk: low
review: quick
review_source: pinned
lenses_ran: [quick]
review_loop_iteration: 0
context:
  - _bmad-output/ux-system-cardkeeper/EXPERIENCE.md
  - _bmad-output/ux-system-cardkeeper/DESIGN.md
  - app/src/main/java/com/impactflowlabs/cardkeeper/ui/scanner/BarcodeScannerScreen.kt
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/search/SearchScreen.kt
  - app/src/main/java/com/impactflowlabs/cardkeeper/ui/auth/WelcomeScreen.kt
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** REQ-10, REQ-11, INV-2, INV-3, OKR-1

**Problem:** `BarcodeScannerScreen` lacks permanent camera-denial recovery and an `OutlinedButton` manual fallback, `SearchScreen` renders raw/inconsistent type strings without category chips below 2 characters, and `WelcomeScreen` omits the 3-point local-privacy summary.

**Approach:** Add a themed permission-recovery card (`"Grant Camera Access"` / `"Open App Settings"` + `OutlinedButton` `"Enter Manually"`) in `BarcodeScannerScreen`, map `SearchScreen` badges to human-readable `CategoryBadge` labels with quick category chips below 2 characters, and add the 3-point privacy summary to `WelcomeScreen`.

## Boundaries & Constraints

**Always:** `INV-2` (maintain >= `48dp` touch targets and non-null `contentDescription` on interactive icons/buttons); `INV-3` (preserve `SQLCipher` key-clearing on background and zero network calls).

**Never:** Modify Android `BiometricPrompt` enrollment in `AuthActivity.kt`, `ScanResultProcessor` parsing logic, `SearchRepository.kt`, or `KeyManager.kt`.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| REQ-10 | Camera permission temporary vs permanent denial | `hasPermission = false`, `hasRequested = true`, `shouldShowRationale = true` vs `false` | Rationale `true` shows `"Grant Camera Access"`; rationale `false` shows `"Open App Settings"` (`ACTION_APPLICATION_DETAILS_SETTINGS`); both show `OutlinedButton` `"Enter Manually"` (`onDismiss`) | Missing `Activity` context falls back safely to non-permanent denial |
| REQ-11 | Search badge formatting | `result.type` / `originalType` (`"CREDIT_CARD"`, `"Aadhar"`, `"Pan Card"`, `"Finance"`, etc.) | Maps to human-readable `CategoryBadge` labels (`"Credit Card"`, `"Aadhaar Card"`, `"PAN Card"`, `"Finance"`) | Unknown/blank strings fall back to `"Document"` or title-cased text without throwing |
| REQ-11 | Search `< 2` chars & no matches | `searchQuery.length < 2` or empty results | Shows 4 quick category chips (*Finance*, *Identity*, *Passports*, *Rewards*) below 2 chars; shows `"No cards or documents match..."` + `"Clear search"` when empty | Clearing search resets query and active chip |
| REQ-11 | Welcome privacy summary | Render `WelcomeScreen` | Displays 3-point summary (*On-device only*, *Hardware-encrypted*, *Zero cloud*) and `"Stored only on this device with hardware encryption."` | No error expected |
| INV-2 | Scanner & Search accessibility | Scanner buttons & Search chips | All buttons/chips >= `48dp` with explicit `contentDescription` on icons | Never pass `contentDescription = null` on action icons |

</frozen-after-approval>

## Code Map

- `app/src/main/java/com/impactflowlabs/cardkeeper/ui/scanner/BarcodeScannerScreen.kt` -- `BarcodeScannerScreen` (L67-292): currently shows plain `Color.Black` screen with `"Grant Permission"` and `"Cancel"` buttons on `!hasCameraPermission` (L93-113) and no scrim around the scan frame (L258-291). Add `isCameraPermissionPermanentlyDenied` helper, themed `surface` card over `#CC0B0F17` scrim, `"Open App Settings"` recovery, and `OutlinedButton` `"Enter Manually"`.
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/search/SearchScreen.kt` -- `SearchScreen` (L30-106) and `SearchResultItem` (L125-160): currently renders `result.type` directly in `extraSmall` `Surface` and plain text below 2 characters. Add `formatCategoryBadgeLabel`, `matchesCategoryFilter`, 4 category `FilterChip`s (*Finance*, *Identity*, *Passports*, *Rewards*), `"Clear search"` empty action, and `CategoryBadge` styling.
- `app/src/main/java/com/impactflowlabs/cardkeeper/ui/auth/WelcomeScreen.kt` -- `WelcomeScreen` (L17-81): currently shows logo, app name, `"Secure your personal data"`, `"Register Biometrics"`, and `"Quit"`. Add `WELCOME_PRIVACY_POINTS` 3-point summary and calm local-encryption copy.
- `app/src/test/java/com/impactflowlabs/cardkeeper/ui/polish/Story4PolishTest.kt` -- New JUnit 5 test suite covering `isCameraPermissionPermanentlyDenied`, `formatCategoryBadgeLabel`, `matchesCategoryFilter`, and `WELCOME_PRIVACY_POINTS`.

## Tasks & Acceptance

**Execution:**
- [x] `app/src/main/java/com/impactflowlabs/cardkeeper/ui/scanner/BarcodeScannerScreen.kt` -- Add pure `isCameraPermissionPermanentlyDenied` helper, track `hasRequestedPermission` after `permissionLauncher` callback, render themed `Surface` permission card over `#CC0B0F17` scrim with `"Grant Camera Access"` or `"Open App Settings"` (`ACTION_APPLICATION_DETAILS_SETTINGS`) + `OutlinedButton` `"Enter Manually"` (`>= 48dp`), and add `#CC0B0F17` framing scrim + `48dp` Close button with `contentDescription` -- Satisfies `REQ-10`, `INV-2`.
- [x] `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/search/SearchScreen.kt` -- Add pure `formatCategoryBadgeLabel` and `matchesCategoryFilter` helpers; render human-readable `CategoryBadge` (`surfaceVariant`, `8.dp` radius, `labelMedium`); show 4 category `FilterChip`s (*Finance*, *Identity*, *Passports*, *Rewards*) when `searchQuery.length < 2` and `"Clear search"` when no results match -- Satisfies `REQ-11`, `INV-2`.
- [x] `app/src/main/java/com/impactflowlabs/cardkeeper/ui/auth/WelcomeScreen.kt` -- Add `WELCOME_PRIVACY_POINTS` (`"On-device only"`, `"Hardware-encrypted"`, `"Zero cloud"`) and `"Stored only on this device with hardware encryption."` subtitle while preserving `onRegisterClick` and `onQuitClick` -- Satisfies `REQ-11`.
- [x] `app/src/test/java/com/impactflowlabs/cardkeeper/ui/polish/Story4PolishTest.kt` -- Add JUnit 5 tests for `isCameraPermissionPermanentlyDenied`, `formatCategoryBadgeLabel`, `matchesCategoryFilter`, and `WELCOME_PRIVACY_POINTS` -- Proves `REQ-10`, `REQ-11`.

**Acceptance Criteria:**
- REQ-10: WHEN camera permission is permanently denied in `BarcodeScannerScreen`, the system shall display a themed permission card offering `"Open App Settings"` and an `OutlinedButton` `"Enter Manually"` fallback.
- REQ-11: WHEN `SearchScreen` displays results or `< 2` characters, the system shall render human-readable `CategoryBadge` labels and 4 category filter chips; AND WHEN `WelcomeScreen` renders, the system shall display the 3-point local-privacy summary.
- INV-3: WHEN Story 4 changes are applied, `AuthActivity.kt`, `ScanResultProcessor`, `KeyManager.kt`, and `SQLCipher` initialization shall remain untouched.

## Implementation Notes

## Plan Change Log

## Review Triage Log

### Pass 1 (`quick`)
- **Counts:** high: 0, medium: 2, low: 1, false: 0, maybe-false: 0
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/search/SearchScreen.kt:218-232` — **medium** | **patch** — Tapping `"Identity"` or `"Rewards"` chips passed `category` to `viewModel.onSearchQueryChange(category)`, which in `SearchRepository.search` filters by `searchByType = "identity"`/`"rewards"` and omits Green Card, Aadhaar, PAN, and Gift Card.
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/search/SearchScreen.kt:201-258` — **medium** | **patch** — Setting `searchQuery` to `category` (length >= 2) immediately hid the `FilterChip` row, preventing users from seeing the active chip or switching categories.
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/search/SearchScreen.kt:61, 108` — **low** | **patch** — `formatCategoryBadgeLabel` and `matchesCategoryFilter` checked `"REWARD_CARD"` instead of `"REWARDS_CARD"`.

## Design Notes

- **Pure helpers for JUnit 5 coverage:** Extracting `isCameraPermissionPermanentlyDenied`, `formatCategoryBadgeLabel`, `matchesCategoryFilter`, and `WELCOME_PRIVACY_POINTS` as top-level Kotlin symbols lets `:app:testDebugUnitTest` verify all state transitions and badge mappings without Robolectric.

## Verification

**Commands:**
- `.\gradlew.bat :app:testDebugUnitTest --no-daemon --console=plain "-Dorg.gradle.java.home=C:\Users\evija\.jdks\jbr-21.0.11"` -- expected: all unit tests pass, including `Story4PolishTest`.

**Manual checks (if no CLI):**
- Deny camera permission twice on `BarcodeScannerScreen` to verify `"Open App Settings"` + `"Enter Manually"`, type `< 2` chars and `"vi"` in `SearchScreen`, and inspect `WelcomeScreen` in Light/Dark modes.
