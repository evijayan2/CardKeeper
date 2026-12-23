---
name: CardKeeper (Kards)
status: final
created: "2026-12-07"
updated: "2026-12-07"
sources:
  - ../ux-audit-cardkeeper/ux-audit-cardkeeper.md
  - ../../docs/project_spec.md
---

# CardKeeper (Kards) — Experience Spine

## Foundation

CardKeeper (**Kards**) is an offline-first encrypted personal document vault for Android / Kotlin Multiplatform Mobile (`Min SDK 26`, `Target SDK 36`), built with Jetpack Compose Material 3, `SQLCipher`, and Android Keystore.

- `DESIGN.md` owns visual tokens, colors, typography, shapes, and component styling; this spine owns navigation, behavioral rules, state handling, and user flows.
- Both Light and Dark modes are supported and follow the user's **Appearance** setting (`System Default`, `Light`, `Dark`).
- All sensitive keys clear from memory when the app is backgrounded, requiring biometric or device-credential re-authentication on return.

## Information Architecture

| Surface | Reached From | Purpose |
|---|---|---|
| Welcome / Biometric Gate | Cold launch (first-run or locked) | Explain local-only encryption and verify Biometric / Device Lock |
| Home — Finance | Bottom/Top Tab 1 (default) | Credit/Debit cards and Bank accounts |
| Home — Identity | Tab 2 | Government IDs (Driver License, Green Card, Aadhaar, PAN) and Health & Insurance cards |
| Home — Passports | Tab 3 | Passports with MRZ summary and expiry status |
| Home — Rewards | Tab 4 | Rewards cards and Gift cards |
| Add / Scan Sheet | `+` FAB on Home | 2-step `ModalBottomSheet`: primary **Scan Document** CTA + 4 grouped category tiles |
| Add / Edit Item | Add Sheet selection or Detail `Edit` | Single-type form (hides 9-tab `ScrollableTabRow` when launched with a selected type) |
| Item Detail | Any `VaultListItem` tap | Masked-by-default sensitive fields, copy actions, and Front/Back `CardImagePair` |
| Barcode / MRZ / QR Scanner | Add Sheet `Scan Document` or form scan icon | CameraX + ML Kit capture with permission recovery |
| Search | Home top-bar Search icon | Instant search across all stored types with human-readable category badges |
| Settings | Home top-bar Settings icon | Theme, Date Format, Expiry Reminders, and Encrypted Backup/Restore |

- **Modal stacking limit:** Maximum 1 sheet or dialog over a screen (`AddItemSheet` -> navigates to full-screen `AddItemScreen`, never sheet-over-sheet).
- **Insurance card placement:** Insurance cards (Medical, Dental, Eye) live under **Identity** in a dedicated *Health & Insurance* section rather than `Rewards`.

## Voice and Tone

Microcopy is **calm, factual, and privacy-reassuring** — never alarmist, playful, or jargon-heavy.

| Do | Don't |
|---|---|
| `"Stored only on this device with hardware encryption."` | `"Military-grade unhackable vault!"` |
| `"No financial cards yet. Scan or add a card to get started."` | Blank screen or `"List is empty"` |
| `"Camera access is needed to scan cards. You can still enter details manually."` | `"Permission denied! Error 403"` |
| `"Credit Card"` / `"Medical Insurance"` | `"CREDIT_CARD"` / `"INSURANCE_MEDICAL"` |
| `"Copied to clipboard"` | `"Successfully copied card number to system clipboard!"` |

## Component Patterns

Behavioral rules for shared `ui/common/` composables; visual tokens live in `DESIGN.md#components`.

| Component | Surface | Behavioral Rules |
|---|---|---|
| `VaultListItem` | Home tabs, Search | Tap opens Item Detail. Displays masked last-4 (`•••• 1234`) when applicable; never exposes full number in list view. |
| `MaskedFieldRow` | All 9 Item Detail views | Renders masked by default (`•••• •••• •••• 1234`). Tap Eye icon toggles reveal for that field; auto-re-masks when leaving screen or backgrounding. Tap Copy copies raw unformatted value and triggers subtle confirmation. |
| `CardImagePair` | Item Detail, Add/Edit | Tap image opens a per-item full-screen gallery at the tapped image (Detail) or camera/gallery picker (Edit). Navigate only that item's images by horizontal swipe or previous/next buttons; order Front, Back, then passport visa/stamping pages; stop at either end. Empty slot shows capture prompt in Edit, hidden in Detail if neither image exists. |
| `AddItemSheet` | Home `+` FAB | Opens `ModalBottomSheet`. Top button launches smart scanner/type picker; category tiles navigate directly to `AddItemScreen(preselectedType)` without showing the 9-tab `ScrollableTabRow`. |
| `ExpiringSoonBanner` | Home tabs | Appears when `>= 1` items expire within 30 days. Tap filters or opens the soonest-expiring item. |
| `CardKeeperTextField` | All 9 `*Form` screens | Uses `OutlinedTextField` with explicit `label`, inline `supportingText` error state, and type-appropriate `keyboardOptions` (numeric for card/PIN, date picker for expiry). |

## State Patterns

| State | Surface | Required Treatment |
|---|---|---|
| Unauthenticated / Backgrounded | App Gate | Clear sensitive keys from memory; show `WelcomeScreen` / biometric prompt before rendering any vault data. |
| No Device Lock Enrolled | `WelcomeScreen` | Block vault access; show clear dialog explaining Android PIN/Pattern/Biometric requirement with a button to open Device Security Settings. |
| Empty Tab | Home (`Finance`, `Identity`, `Passports`, `Rewards`) | Render centered domain icon, 1-line explanation, and primary **"Add or Scan"** button opening `AddItemSheet`. Never render blank whitespace. |
| Expiring Soon (`<= 30 days`) | Home | Show `ExpiringSoonBanner` with item count and tap-to-review action. |
| Search `< 2` chars | `SearchScreen` | Show quick category filter chips (*Finance*, *Identity*, *Passports*, *Rewards*) and a brief prompt instead of a dead-end message. |
| Search No Matches | `SearchScreen` | Show `"No cards or documents match '{query}'."` with a `"Clear search"` action. |
| Camera Permission Denied | `BarcodeScannerScreen` | Show themed card (`surface-raised`) with primary **"Grant Camera Access"** button and `OutlinedButton` **"Enter Manually"**. |
| Camera Permission Permanently Denied | `BarcodeScannerScreen` | Replace grant action with **"Open App Settings"** (`ACTION_APPLICATION_DETAILS_SETTINGS`) alongside **"Enter Manually"**. |
| Scan Timeout / Unreadable | `BarcodeScannerScreen` | Offer 1-tap **"Switch to Manual Entry"** after failed read without losing already-selected card type. |

## Interaction Primitives

- **Tap to act:** Single tap opens detail, toggles mask reveal, or copies a field.
- **No accidental destructive actions:** Deleting a card or restoring a backup requires an explicit confirmation dialog naming the item or consequence.
- **Banned patterns:**
  - Unmasked sensitive numbers on initial detail-screen open.
  - Flat 10-item `DropdownMenu` on `+` FAB.
  - Redundant 9-tab `ScrollableTabRow` when a card type is already chosen.
  - Raw internal enum strings (`CREDIT_CARD`) in user-facing badges.
  - `println` or debug logging inside `@Composable` functions.

## Accessibility Floor

Practical Android legibility and TalkBack support (no formal regulatory certification assumed):

- **Touch targets:** Minimum `48dp x 48dp` on all buttons, reveal/copy icons, and list rows.
- **Contrast:** All text and interactive icons meet practical Light/Dark legibility (`>= 4.5:1` for body/labels); custom card header text switches between light and dark ink using background luminance.
- **TalkBack labels:** Every action icon (`Search`, `Settings`, `Back`, `Edit`, `Delete`, `Reveal`, `Copy`) and every card thumbnail/domain icon provides a meaningful `contentDescription` (never `null` on informative thumbnails).
- **Dynamic font scaling:** Support Android system font scaling without clipping masked numbers, expiry dates, or button labels.

## Key Flows

### Flow 1 — First-Time Biometric Setup (Priya, new install)

1. Priya opens Kards for the first time.
2. `WelcomeScreen` displays a 3-point local-privacy summary (*On-device only • Hardware-encrypted • Zero cloud*) and **"Unlock with Biometrics"**.
3. She taps **"Unlock with Biometrics"** and authenticates via Android BiometricPrompt.
4. **Climax:** Home opens on `Finance` with a calm empty-state card and **"Scan or Add Card"** CTA — zero blank screens.
5. **Failure path:** Device has no screen lock -> modal explains the requirement and offers **"Open Security Settings"**; *"Quit"* remains secondary.

### Flow 2 — Scan & Save a Card (Priya, adding a credit card)

1. Priya taps the `+` FAB on `Home`.
2. `AddItemSheet` opens with **"Scan Document"** at the top and 4 grouped categories below.
3. She taps **"Scan Document"** (or selects *Credit Card*), grants camera permission, and frames the card.
4. ML Kit populates card number and expiry; `AddItemScreen` opens directly on the Credit Card form (no 9-tab scroller).
5. She confirms details and taps **Save**.
6. **Climax:** Returns to `Finance` tab showing the new `VaultListItem` with masked last-4 (`•••• 4821`).
7. **Failure path:** Camera permission permanently denied -> screen offers **"Open App Settings"** and **"Enter Manually"** without blocking progress.

### Flow 3 — Quick Masked Lookup & Copy (Marcus, at airport or checkout)

1. Marcus opens Kards and passes biometric auth.
2. He taps **Search** (or switches to **Passports** / **Finance**) and taps his card.
3. `ViewItemScreen` opens with the card/passport number masked (`•••• •••• •••• 4821`).
4. He taps **Copy** (copies unformatted number without exposing it on screen) or taps **Reveal** to read it visually.
5. **Climax:** Toast confirms `"Copied to clipboard"`, and switching away re-masks the number automatically.
6. **Failure path:** App is backgrounded mid-lookup -> encryption keys clear and number re-masks before next foreground auth.

### Flow 4 — Expiry Alert & Renewal (Priya, 14 days before passport expiry)

1. `Home` displays `ExpiringSoonBanner` (*"1 document expires within 30 days"*).
2. Priya taps the banner to open the expiring Passport detail view.
3. She taps **Edit**, updates the new expiry date and Front/Back photos, and saves.
4. **Climax:** `ExpiringSoonBanner` clears immediately, confirming the vault is up to date.

## Assumptions

- `[ASSUMPTION: Insurance cards (Medical, Dental, Eye) are placed under the Identity tab in a Health & Insurance section to keep the primary tab bar at 4 tabs; split into a 5th tab only if user feedback shows crowding.]`
- `[ASSUMPTION: Practical Android legibility and luminance-aware WCAG AA text contrast are targeted without formal WCAG AAA or Section 508 audit certification.]`
- `[ASSUMPTION: Deep Slate & Emerald Trust (Light #F6F8FA / Dark #0B0F17) is adopted as the default brand palette replacing Material 3 starter Purple80/Pink80 tokens.]`
