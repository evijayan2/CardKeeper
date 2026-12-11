---
title: "CardKeeper (Kards) — UX Audit"
template: ux-audit
label: "UX Audit"
version: 1.0.0
category: ux-audit
status: final
created: "2026-12-07"
updated: "2026-12-07"
sources:
  - README.md
  - docs/project_spec.md
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Color.kt
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Theme.kt
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Type.kt
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/home/HomeScreen.kt
  - app/src/main/java/com/impactflowlabs/cardkeeper/ui/auth/WelcomeScreen.kt
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/AddItemScreen.kt
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewItemScreen.kt
  - app/src/main/java/com/impactflowlabs/cardkeeper/ui/scanner/BarcodeScannerScreen.kt
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/search/SearchScreen.kt
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/settings/SettingsScreen.kt
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/CardKeeperTextField.kt
---

# CardKeeper (Kards) — UX Audit

## Table of Contents

- [Executive scorecard](#executive-scorecard)
- [Audit scope and baseline](#audit-scope-and-baseline)
- [Usability and task clarity](#usability-and-task-clarity)
- [Visual hierarchy and craft](#visual-hierarchy-and-craft)
- [State and edge coverage](#state-and-edge-coverage)
- [Accessibility and keyboard](#accessibility-and-keyboard)
- [Responsive and consistency](#responsive-and-consistency)
- [Remediation backlog](#remediation-backlog)

## Executive scorecard

- **Overall UX Verdict:** **Needs Modernization & IA Cleanup (`Friction`)** — CardKeeper's security and scanning capabilities are strong, but default Material 3 starter colors, missing empty/permission states, unmasked sensitive numbers on detail views, and a 10-item flat add flow make the app feel dated and harder to scan than it should be.

| Dimension | Rating | Primary Blocker |
| :--- | :--- | :--- |
| Usability and task clarity | **Friction** | Insurance cards hidden under `Rewards` tab; 10-item flat FAB menu + redundant 9-tab `ScrollableTabRow` in `AddItemScreen` |
| Visual hierarchy and craft | **Friction** | Default M3 `Purple80`/`Pink80` starter palette (`Color.kt`), incomplete `Type.kt`, unmasked account numbers in `ViewItemScreen` |
| State and edge coverage | **Broken** | Missing empty states in `HomeScreen` (`FinancialList`, `RewardsList` literally has `// Empty state?`); dead-end camera permission UI in `BarcodeScannerScreen` |
| Accessibility and keyboard | **Adequate** | Good `contentDescription` on top-bar/action icons, but placeholder `null` descriptions on card thumbnails and no contrast/touch-target verification against custom brand tokens |
| Responsive and consistency | **Friction** | 1,294-line `HomeScreen.kt` + 9 separate `View*Screen` / `*Form` files with duplicated card layouts; `docs/project_spec.md` out of sync with actual tabs and types |

- **Top 3 High-Impact User Blockers:**
  1. **Blank Empty States (`HomeScreen.kt`):** First-time or empty tabs render blank space instead of a clear CTA to scan or add a card.
  2. **Unmasked Account Numbers (`ViewItemScreen.kt`):** Full card/account numbers render unmasked in `headlineMedium` on open, contradicting the privacy masking promise in `README.md`.
  3. **Dated Default Theme & Overloaded Add Flow (`Color.kt`, `HomeScreen.kt`, `AddItemScreen.kt`):** Starter purple/pink tokens and a 10-item dropdown + 9-tab horizontal scroller hurt modern polish and ease of use.
- **First Remediation Slice to Build Next:** **REM-1 — Brand Palette, Typography Scale & Masking-by-Default** (gives immediate "pleasant to the eyes and modern" lift + fixes the shoulder-surfing gap).

## Audit scope and baseline

- **Product:** CardKeeper (user-facing name: **Kards**), offline-first encrypted Android/KMP personal document vault.
- **Audit Goal:** Evaluate and improve clarity (*easy to understand*), visual craft (*pleasant to the eyes and modern*), and day-to-day ergonomics (*easy to use*), with practical Android usability and readability checks.
- **Inspected Surfaces:**
  - Auth / Onboarding: `app/src/main/java/com/impactflowlabs/cardkeeper/ui/auth/WelcomeScreen.kt`
  - Dashboard: `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/home/HomeScreen.kt` (4 tabs: Finance, Identity, Passports, Rewards; `+` FAB menu)
  - Add / Edit / Scan: `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/AddItemScreen.kt`, `app/src/main/java/com/impactflowlabs/cardkeeper/ui/scanner/BarcodeScannerScreen.kt`, 9 form screens
  - Detail Views: 9 view screens (`ViewItemScreen.kt`, `ViewIdentityScreen.kt`, `ViewPassportScreen.kt`, `ViewGreenCardScreen.kt`, `ViewAadharCardScreen.kt`, `ViewPanCardScreen.kt`, `ViewInsuranceCardScreen.kt`, `ViewGiftCardScreen.kt`, `ViewRewardsScreen.kt`)
  - Search & Settings: `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/search/SearchScreen.kt`, `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/settings/SettingsScreen.kt`
  - Theme Baseline: `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Color.kt`, `Theme.kt`, `Type.kt` (no `DESIGN.md` or `EXPERIENCE.md` exists yet)
- **Primary User Tasks:**
  1. First-time biometric setup (`WelcomeScreen`)
  2. Scanning or manually adding a card/document (`AddItemScreen` + camera scanners)
  3. Finding & copying/showing a card at checkout, airport, or form-fill (`HomeScreen`, `SearchScreen`, `View*Screen`)
  4. Configuring theme, date format, expiry reminders, and encrypted backup/restore (`SettingsScreen`)

## Usability and task clarity

- **Score:** `Friction`
- **Evidence:**
  1. **Confusing Tab Placement (`HomeScreen.kt:98`, `285`, `327–338`):** Insurance Cards are rendered inside the `Rewards` tab alongside Gift Cards and Rewards Cards. Users will not look under "Rewards" for medical, dental, or vision insurance.
  2. **10-Item `+` FAB Dropdown Overload (`HomeScreen.kt:135–237`):** Tapping `+` opens a flat 10-item `DropdownMenu` with repeated placeholder icons (`Icons.Filled.Face` for Green Card and Aadhaar; `Icons.Filled.CreditCard` for Credit Card and Insurance) and no primary *"Scan Document"* action.
  3. **Redundant 9-Tab `ScrollableTabRow` (`AddItemScreen.kt:58–68`):** After choosing a type in the FAB, `AddItemScreen` still renders a 9-tab horizontal `ScrollableTabRow`, adding visual noise and requiring horizontal scrolling to reach `Gift Card`, `PAN Card`, or `Insurance`.
  4. **Raw Type Badges in Search (`SearchScreen.kt:147–157`):** Search result pills display `result.type` directly (raw internal type identifiers) instead of human-readable labels, and require 2+ characters before showing any results (`SearchScreen.kt:90–96`).
  5. **Minimal Onboarding Context (`WelcomeScreen.kt:55–79`):** Shows only *"Secure your personal data"*, *"Register Biometrics"*, and *"Quit"*—missing a 1-line explanation of local hardware encryption and why device lock is required.

## Visual hierarchy and craft

- **Score:** `Friction`
- **Evidence:**
  1. **Default Material 3 Template Colors (`Color.kt:5–18`, `Theme.kt:15–32`):** Uses unmodified Android Studio template tokens (`Purple80`, `PurpleGrey80`, `Pink80`, `Purple40`, `PurpleGrey40`, `Pink40`) with `#121212` dark background. For a security-first personal vault, default purple/pink lacks brand trust and modern visual identity.
  2. **Incomplete Typography Scale (`Type.kt:10–34`):** Only `bodyLarge` is customized; `titleLarge` and `labelSmall` remain commented-out template boilerplate, leaving screens to apply ad-hoc `fontWeight = FontWeight.Bold` and `letterSpacing = 2.sp` inline (`ViewItemScreen.kt:180–183`).
  3. **Unmasked Sensitive Numbers on Detail Open (`ViewItemScreen.kt:178–194`):** The header card displays `acc.number.chunked(4).joinToString(" ")` in large `headlineMedium` monospace immediately on open, rather than masking by default with a tap-to-reveal toggle as stated in `README.md`.
  4. **Placeholder Icons on Cards (`HomeScreen.kt:384–394`):** Insurance cards without a front photo fall back to `Icons.Default.Face` for Medical, Dental, and Eye, which looks unfinished.

## State and edge coverage

- **Score:** `Broken`
- **Evidence:**
  1. **Missing Empty States (`HomeScreen.kt:294–299`, `351–353`):** `FinancialList` has no empty-state check at all, and `RewardsList` literally ends with `else if (giftCards.isEmpty() && insuranceCards.isEmpty()) { // Empty state? }`. New users see a blank screen instead of a helpful prompt + "Add Card" CTA.
  2. **Camera Permission Dead-End (`BarcodeScannerScreen.kt:93–113`):** When camera permission is denied, the screen shows two equal-weight solid `Button`s (`Grant Permission` and `Cancel`) on a harsh `Color.Black` background, with no handling for permanent denial ("Don't ask again" -> Open App Settings).
  3. **No Expiring-Soon Dashboard Surface:** Expiration alerts exist via `WorkManager` (`ExpirationCheckWorker.kt`), but `HomeScreen` has no visual indicator or banner for cards expiring within 30 days.
  4. **Search Query < 2 Characters (`SearchScreen.kt:90–97`):** Shows a static centered prompt (*"Enter at least 2 characters to search"*); misses recent searches or quick category filter chips.

## Accessibility and keyboard

- **Score:** `Adequate`
- **Evidence:**
  1. **Action Icon Labels Present:** Top-bar and detail actions have clear `contentDescription` strings (`"Search"`, `"Settings"`, `"Back"`, `"Edit"`, `"Delete"`, `"Copy"` in `HomeScreen.kt:121–125`, `ViewItemScreen.kt:65–74`, `191`).
  2. **Consistent Form Inputs (`CardKeeperTextField.kt:13–48`):** Uses `OutlinedTextField` with explicit `label`, `supportingText`, `isError`, and `keyboardOptions`.
  3. **Gaps to Tighten:** Card thumbnails and category icons pass `contentDescription = null` (`HomeScreen.kt:372`, `391`), and `ViewItemScreen.kt:107–109` uses a simplistic `cardColor != MaterialTheme.colorScheme.surface` check to pick `Color.White` text, which can fail contrast on lighter custom card colors.

## Responsive and consistency

- **Score:** `Friction`
- **Evidence:**
  1. **Monolithic & Duplicated UI Files:** `HomeScreen.kt` is 1,294 lines, and there are 9 separate `View*Screen.kt` files plus 9 `*Form.kt` files. Shared card-header, masked-field, and front/back-image patterns are duplicated across files rather than unified in `ui/common/`.
  2. **Spec Drift (`docs/project_spec.md:17–21`):** Lists *"four main tabs"* but only documents `4. Rewards` and `5. Accounts`, and omits Insurance Cards, Backup/Restore, Quick Copy, and Masking.
  3. **Debug Logging in Composition (`HomeScreen.kt:100`):** `println("CardKeeperUI: HomeScreen Composing...")` runs directly inside `@Composable HomeScreen`.

## Remediation backlog

### REM-1 — Modern Brand Palette, Typography Scale & Detail Masking
- **Severity:** `Critical`
- **Target surfaces/files:** `Color.kt`, `Theme.kt`, `Type.kt`, `ViewItemScreen.kt` (and sibling `View*Screen.kt` files)
- **Fix:** Replace M3 default purple/pink tokens with a cohesive vault palette (e.g., deep slate/indigo primary, muted teal/emerald trust accent, amber expiry warning, clean neutral surfaces); complete `Typography` in `Type.kt`; mask account/card numbers by default (`•••• •••• •••• 1234`) with a single tap-to-reveal eye icon beside Copy.
- **Verification check:** Visual check in Light and Dark mode; opening `ViewItemScreen` shows masked number until user taps reveal; zero `Purple80`/`Pink80` references remain.

### REM-2 — Empty States & Dashboard IA Cleanup
- **Severity:** `Critical`
- **Target surfaces/files:** `HomeScreen.kt`, `docs/project_spec.md`
- **Fix:** Add clean empty-state cards with a primary *"Add / Scan"* CTA for every tab (`FinancialList`, `IdentityList`, `PassportList`, `RewardsList`); move Insurance Cards out of `Rewards` into `Identity` (or a dedicated `Health & Insurance` section/tab); replace placeholder `Icons.Default.Face` with domain-appropriate icons; remove `println` in composition.
- **Verification check:** Fresh install with 0 items shows friendly empty state + CTA on every tab; Insurance Cards appear in their logical category; `docs/project_spec.md` matches the live tabs.

### REM-3 — Streamlined 2-Step Add Sheet & `AddItemScreen` Cleanup
- **Severity:** `High`
- **Target surfaces/files:** `HomeScreen.kt`, `AddItemScreen.kt`
- **Fix:** Replace the 10-item `DropdownMenu` on `+` FAB with a modern `ModalBottomSheet` featuring a prominent **"Scan Document"** action at the top and 4 grouped category tiles (*Finance*, *Identity & Travel*, *Insurance*, *Gift & Rewards*); hide the 9-tab `ScrollableTabRow` in `AddItemScreen` when launched with a pre-selected category.
- **Verification check:** Tapping `+` opens the grouped bottom sheet; selecting any type opens `AddItemScreen` directly on that form without the 9-tab horizontal scroller.

### REM-4 — Scanner Permission & Search Polish
- **Severity:** `Medium`
- **Target surfaces/files:** `BarcodeScannerScreen.kt`, `SearchScreen.kt`, `WelcomeScreen.kt`
- **Fix:** In `BarcodeScannerScreen`, use `OutlinedButton` for `Cancel`, add an *"Open Settings"* fallback when permission is permanently denied, and match app theme surface instead of raw `Color.Black` for the permission state. In `SearchScreen`, map `result.type` to human-readable labels. In `WelcomeScreen`, add a 3-point local-privacy summary (*On-device only • Hardware-encrypted • Zero cloud*).
- **Verification check:** Denying camera permission twice offers "Open Settings"; Search shows `"Credit Card"` instead of `"CREDIT_CARD"`; Welcome screen explains local encryption before biometric prompt.

### REM-5 — Shared Detail & Form Components + `DESIGN.md`
- **Severity:** `Medium`
- **Target surfaces/files:** `shared/.../ui/common/`, `HomeScreen.kt` (split into tab/item files), `_bmad-output/ux-system/`
- **Fix:** Extract shared `MaskedFieldRow`, `CardImagePair`, and `VaultListItem` composables so all 9 document types share consistent spacing, typography, and contrast-safe card headers; document the resulting tokens in `DESIGN.md` and `EXPERIENCE.md`.
- **Verification check:** All 9 `View*Screen` screens use the shared `MaskedFieldRow` and `CardImagePair`; `HomeScreen.kt` is split under 300 lines per module.
