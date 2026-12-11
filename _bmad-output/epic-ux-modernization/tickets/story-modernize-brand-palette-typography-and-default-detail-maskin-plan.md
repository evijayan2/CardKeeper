---
title: 'Modernize brand palette, typography, and default detail masking'
type: feature
ticket: 1
created: '2026-12-07'
status: built
baseline_revision: '5dc4e8e7230cf4c7758f6378f95e5e4b825cb04e'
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
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Color.kt
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Theme.kt
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Type.kt
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewItemScreen.kt
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** REQ-01, REQ-02, REQ-03, REQ-04, INV-1, INV-2, INV-3, OKR-1, OKR-2

**Problem:** CardKeeper uses Material 3 starter `Purple80`/`Pink80` colors, an incomplete `Typography` scale, naive `cardColor != surface` header contrast, and unmasked sensitive account numbers on `ViewItemScreen`.

**Approach:** Apply the Light/Dark Deep Slate & Emerald Trust palette and complete typography scale from `DESIGN.md`, add luminance-based header ink selection, and introduce a shared `MaskedFieldRow` (masked by default with reveal and raw-value copy) on `ViewItemScreen`.

## Boundaries & Constraints

**Always:** `INV-1` (mask card, account, passport, and ID numbers on initial render until reveal is tapped); `INV-2` (maintain >= `48dp` touch targets and non-null `contentDescription` on interactive icons); `INV-3` (preserve `SQLCipher` key-clearing on background and zero network calls).

**Never:** Modify `SQLCipher` passphrase handling (`KeyManager.kt`), database schema, or `Purple80`/`Pink80` reintroduction; do not refactor the other 8 `View*Screen` files or split `HomeScreen.kt` (deferred to Story 5 / ref `5`).

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| REQ-01 | Light & Dark theme palettes | `darkTheme = false` / `true` | Applies Deep Slate & Emerald tokens (`#F6F8FA`/`#1E3A5F`/`#0D7A5F` Light; `#0B0F17`/`#7DD3FC`/`#34D399` Dark); zero `Purple*`/`Pink*` refs | No error expected |
| REQ-02 | Typography scale & card number | `Typography` + `CardNumberTextStyle` | Defines `headlineMedium`, `titleLarge`, `titleSmall`, `bodyLarge`, `bodySmall`, `labelMedium`, and monospace `CardNumberTextStyle` (`20.sp`, SemiBold, `1.5.sp` spacing) | No error expected |
| REQ-03 | Luminance-safe header ink | Dark tint (`#1E3A5F`) vs Light tint (`#F8F9FA`) | `luminance > 0.5f` selects `#0F172A`; `luminance <= 0.5f` selects `#FFFFFF` | Fallback to `#0F172A` on transparent/unset tint |
| REQ-04 | `MaskedFieldRow` mask/reveal/copy | `"4111222233334444"` (default, Reveal, Copy) | Default renders `"•••• •••• •••• 4444"`; Reveal shows full formatted value; Copy sends raw `"4111222233334444"` | Strings `<= 4` chars or blank mask safely without out-of-bounds |
| INV-1 | `ViewItemScreen` initial render | Account with non-empty `number` | Header and Details number render masked until Reveal is tapped | Empty `number` renders safely without crash |
| INV-2 | Accessible targets & labels | `MaskedFieldRow` Reveal/Copy `IconButton`s | Each button >= `48dp` with explicit `contentDescription` | Never pass `contentDescription = null` |

</frozen-after-approval>

## Code Map

- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Color.kt` -- Replace legacy `Purple*`/`Pink*` and generic surface constants with `DESIGN.md` Light/Dark tokens (only referenced by `Theme.kt`).
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Theme.kt` -- Update `LightColorScheme` and `DarkColorScheme` inside `CardKeeperTheme` (invoked in `MainActivity.kt:65` and `AuthActivity.kt:88`).
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Type.kt` -- Complete `Typography` roles and export `CardNumberTextStyle` (`Monospace`, `20.sp`, SemiBold, `28.sp` lineHeight, `1.5.sp` letterSpacing).
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/` -- Shared Compose UI package (`CardKeeperTextField.kt`, `CardKeeperTopBar.kt`, etc.); add `MaskedFieldRow.kt` and `ColorContrast.kt` (or keep `selectContrastInk` in `ui/common/`).
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewItemScreen.kt` -- Replace `val isDark = cardColor != MaterialTheme.colorScheme.surface` (line 108), unmasked header number (lines 178-185), unmasked `DetailRow("Number", ...)` (lines 318-325), and `SecureDetailRow` (lines 327-328, 464-486); keep `onCopyContent: (String, String) -> Unit` wired to `ViewItemRoute.kt:42-47`.
- `app/src/test/java/com/impactflowlabs/cardkeeper/` -- JUnit 5 test suite (`tasks.withType<Test> { useJUnitPlatform() }` in `app/build.gradle.kts`).

## Tasks & Acceptance

**Execution:**
- [x] `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Color.kt` -- Replace `Purple*`/`Pink*` and old surface tokens with Deep Slate & Emerald Trust Light/Dark `Color` constants from `DESIGN.md` -- Satisfies `REQ-01`.
- [x] `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Theme.kt` -- Wire Light/Dark color tokens into `LightColorScheme` and `DarkColorScheme` (`primary`, `onPrimary`, `secondary`/`tertiary` accent, `background`, `surface`, `surfaceVariant`, `onBackground`, `onSurface`, `onSurfaceVariant`, `error`, `outline`) -- Satisfies `REQ-01`.
- [x] `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Type.kt` -- Define `headlineMedium`, `titleLarge`, `titleSmall`, `bodyLarge`, `bodySmall`, `labelMedium`, and `CardNumberTextStyle` matching `DESIGN.md#typography` -- Satisfies `REQ-02`.
- [x] `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/MaskedFieldRow.kt` -- Implement `MaskedFieldRow` composable (`surfaceVariant` sunken background, `8.dp` radius, `CardNumberTextStyle`, `48.dp` Reveal/Copy `IconButton`s with `contentDescription`), `formatMaskedValue`, and `selectContrastInk` luminance helper -- Satisfies `REQ-03`, `REQ-04`, `INV-1`, `INV-2`.
- [x] `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewItemScreen.kt` -- Switch header ink selection to `selectContrastInk`, mask the header number by default (`formatMaskedValue`), and replace `DetailRow("Number")` and `SecureDetailRow` (CVV/PIN) with `MaskedFieldRow` passing raw unformatted values to `onCopyContent` -- Satisfies `REQ-03`, `REQ-04`, `INV-1`, `INV-2`.
- [x] `app/src/test/java/com/impactflowlabs/cardkeeper/ui/theme/ThemeAndMaskingTest.kt` -- Add JUnit 5 unit tests verifying Light/Dark `ColorScheme` hex values, `Typography` + `CardNumberTextStyle` attributes, `selectContrastInk` luminance threshold, and `formatMaskedValue` edge cases -- Proves `REQ-01`–`REQ-04`, `INV-1`.

**Acceptance Criteria:**
- REQ-01: WHEN `CardKeeperTheme` renders in Light or Dark mode, the system shall apply the Deep Slate & Emerald Trust palette with zero `Purple80`/`Pink80` references remaining.
- REQ-02: WHEN `Typography` and `CardNumberTextStyle` are inspected, the system shall expose all 6 Material 3 text roles plus the `Monospace` `20.sp` card-number style.
- REQ-03: WHEN `ViewItemScreen` renders a custom card header color, the system shall select dark or light foreground ink from `Color.luminance()`.
- REQ-04: WHEN `ViewItemScreen` opens an account item, the system shall mask sensitive numbers by default, toggle reveal per field on eye-icon tap, and copy the unformatted value on copy-icon tap.
- INV-3: WHEN Story 1 changes are applied, `KeyManager.kt` and `SQLCipher` initialization shall remain untouched.

## Implementation Notes

## Plan Change Log

## Review Triage Log

### Pass 1 (`quick`)
- **Counts:** high: 0, medium: 1, low: 1, false: 0, maybe-false: 0
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewItemScreen.kt:183-187, 346` — **medium** | **patch** — `formatMaskedValue` strips whitespace before chunking, whereas revealed formatting used `chunked(4).joinToString(" ")` directly; numbers stored with spaces (`"4111 2222 3333 4444"`) would render mis-spaced on Reveal (`REQ-04`).
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewItemScreen.kt:28` — **low** | **patch** — `import androidx.compose.ui.unit.sp` is unused after replacing inline `letterSpacing = 2.sp` with `CardNumberTextStyle`.

## Design Notes

- **Pure helpers for unit testability:** Placing `formatMaskedValue(value: String): String` and `selectContrastInk(background: Color): Color` as top-level functions in `MaskedFieldRow.kt` (in `commonMain`) allows JUnit 5 tests in `app/src/test/` to verify masking and luminance contrast directly without requiring Robolectric or an instrumented Compose test harness.
- **Shared `ui/common/` placement:** Putting `MaskedFieldRow` in `shared/src/commonMain/.../ui/common/` establishes the reusable component for Story 5 (`REQ-12`), which will adopt it across the remaining 8 `View*Screen` files.
- **Masking format:** For strings longer than 4 characters, `formatMaskedValue` preserves the last 4 characters and groups preceding digits into 4-dot chunks (`•••• •••• •••• 1234` for 16-digit numbers, or `••••` for short secrets like 3-4 digit CVV/PIN).

## Verification

**Commands:**
- `.\gradlew.bat :app:testDebugUnitTest` -- expected: all unit tests pass, including `ThemeAndMaskingTest`.
- `Get-ChildItem -Path shared, app -Recurse -Include *.kt | Select-String -Pattern "Purple80|Purple40|Pink80|Pink40"` -- expected: 0 matches.

**Manual checks (if no CLI):**
- Inspect Light and Dark mode rendering of `CardKeeperTheme` and verify `ViewItemScreen` masks card number/CVV/PIN on open, reveals on eye tap, and copies raw digits on copy tap.
