---
tracker_id: ""
type: epic
title: "CardKeeper UX Modernization & IA Cleanup"
okrs: [OKR-1, OKR-2]
invariants: [INV-1, INV-2, INV-3]
sources:
  - _bmad-output/ux-audit-cardkeeper/ux-audit-cardkeeper.md
  - _bmad-output/ux-system-cardkeeper/ux-system-cardkeeper.md
companions:
  - _bmad-output/ux-system-cardkeeper/DESIGN.md
  - _bmad-output/ux-system-cardkeeper/EXPERIENCE.md
refined: true
risk: medium
---

# CardKeeper UX Modernization & IA Cleanup

## Description

Modernize CardKeeper's (Kards') visual identity, information architecture, and edge-state coverage across Android/KMM Jetpack Compose screens in alignment with [DESIGN.md](../ux-system-cardkeeper/DESIGN.md) and [EXPERIENCE.md](../ux-system-cardkeeper/EXPERIENCE.md), resolving all five remediation slices (`REM-1`–`REM-5`) from [ux-audit-cardkeeper.md](../ux-audit-cardkeeper/ux-audit-cardkeeper.md).

## Outcome

Users navigate a calm, trustworthy vault with Light/Dark Deep Slate & Emerald tokens, masked-by-default sensitive numbers, helpful empty/permission states, and a streamlined 2-step add flow.

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OKR-1 | Audit remediation & state coverage | 5 open `REM` slices, 0 empty states | All `Critical` & `High` (`REM-1`–`REM-3`) shipped | All 5 `REM` slices shipped + verified in Light & Dark | Zero `Purple80`/`Pink80` tokens & all 9 views unified | Automated Compose/unit tests + manual Light/Dark check | 1, 2, 3, 4, 5 |
| OKR-2 | Sensitive-number privacy & contrast safety | Numbers unmasked on open; naive color check | `ViewItemScreen` masked by default | All 9 `View*Screen` files use `MaskedFieldRow` + luminance contrast | Auto-re-mask on background verified | Unit/UI tests on `MaskedFieldRow` & contrast helper | 1, 5 |

## Invariants

- **INV-1 — Default number masking:** `View*Screen` composables shall mask card, account, passport, and ID numbers on initial render until the user taps reveal.
- **INV-2 — Accessible touch targets:** Interactive buttons, reveal/copy icons, and list items shall maintain a minimum `48dp` touch target with non-null `contentDescription` labels.
- **INV-3 — Offline encryption preserved:** UI modernization stories shall not alter `SQLCipher` key-clearing on background or introduce network calls.

## Requirements

- **REQ-01 (OKR-1) — Vault color tokens:** `CardKeeperTheme` shall apply the Light and Dark `Deep Slate & Emerald Trust` tokens from `DESIGN.md` and remove all `Purple80`/`Pink80` starter colors.
- **REQ-02 — Complete typography scale:** `Type.kt` shall define `display`, `title`, `section`, `body`, `meta`, and monospace `card-number` styles matching `DESIGN.md#typography`.
- **REQ-03 — Luminance-safe card headers:** `ViewItemScreen` and sibling detail headers shall select dark or light foreground ink from background luminance rather than `cardColor != surface`.
- **REQ-04 (OKR-2) — Masked detail row:** `MaskedFieldRow` shall render sensitive numbers masked (`•••• •••• •••• 1234`), toggle visibility on eye-icon tap, and copy unformatted values on copy-icon tap.
- **REQ-05 — Tab empty states:** `HomeScreen` tabs (`Finance`, `Identity`, `Passports`, `Rewards`) shall render an empty-state card with an `"Add or Scan"` CTA when zero items exist.
- **REQ-06 — Insurance IA relocation:** `HomeScreen` shall render Insurance cards inside the `Identity` tab under a `Health & Insurance` section instead of the `Rewards` tab.
- **REQ-07 — Expiring-soon banner:** `HomeScreen` shall display `ExpiringSoonBanner` when one or more stored items expire within 30 days.
- **REQ-08 — Two-step Add Sheet:** Tapping `+` on `HomeScreen` shall open `AddItemSheet` (`ModalBottomSheet`) featuring a primary `"Scan Document"` CTA and four grouped category tiles.
- **REQ-09 — Direct pre-selected Add form:** `AddItemScreen` shall hide the 9-tab `ScrollableTabRow` when opened with a pre-selected document type from `AddItemSheet`.
- **REQ-10 — Scanner permission recovery:** `BarcodeScannerScreen` shall render a themed permission card with an `"Open App Settings"` action on permanent denial and an `OutlinedButton` `"Enter Manually"` fallback.
- **REQ-11 — Search & Welcome polish:** `SearchScreen` shall map `result.type` to human-readable `CategoryBadge` labels and show category chips below 2 characters, while `WelcomeScreen` displays the 3-point local-privacy summary.
- **REQ-12 (OKR-2) — Shared detail & list components:** All 9 `View*Screen` files and `HomeScreen` shall reuse `MaskedFieldRow`, `CardImagePair`, and `VaultListItem` from `ui/common/`.
- **REQ-13 (OKR-1) — Modular HomeScreen cleanup:** `HomeScreen.kt` shall split into modules under 300 lines with zero `println` calls in `@Composable` functions.

## Story Coverage Matrix

| Story | Chunky Vertical Slice | Requirements Covered | Binding Invariants | OKRs Moved |
| --- | --- | --- | --- | --- |
| **1** | Brand palette, typography, luminance contrast & `MaskedFieldRow` (`REM-1`) | REQ-01, REQ-02, REQ-03, REQ-04 | INV-1, INV-2, INV-3 | OKR-1, OKR-2 |
| **2** | Tab empty states, `ExpiringSoonBanner` & Insurance in `Identity` (`REM-2`) | REQ-05, REQ-06, REQ-07 | INV-2, INV-3 | OKR-1 |
| **3** | 2-step `AddItemSheet` & direct `AddItemScreen` form (`REM-3`) | REQ-08, REQ-09 | INV-2, INV-3 | OKR-1 |
| **4** | Scanner permission recovery, Search badges & Welcome summary (`REM-4`) | REQ-10, REQ-11 | INV-2, INV-3 | OKR-1 |
| **5** | Unify `MaskedFieldRow` / `CardImagePair` / `VaultListItem` & split `HomeScreen` (`REM-5`) | REQ-12, REQ-13 | INV-1, INV-2, INV-3 | OKR-1, OKR-2 |

## Done when

- All 13 requirements (`REQ-01`–`REQ-13`) and `INV-1`–`INV-3` pass automated unit/Compose tests (`./gradlew testDebugUnitTest`) and Light/Dark visual verification.
- Zero `Purple80`/`Pink80` references or `println` calls in `@Composable` functions remain.
- `docs/project_spec.md` matches the live 4-tab IA (`Finance`, `Identity`, `Passports`, `Rewards` with Insurance under `Identity`).

## Boundaries

- Non-goal: Cloud sync, account registration, or changing `SQLCipher` database schema/encryption keys.
- Non-goal: Adding new document types beyond the existing 9 supported types.

## References

- [source — _bmad-output/ux-audit-cardkeeper/ux-audit-cardkeeper.md](../../_bmad-output/ux-audit-cardkeeper/ux-audit-cardkeeper.md)
- [source — _bmad-output/ux-system-cardkeeper/ux-system-cardkeeper.md](../../_bmad-output/ux-system-cardkeeper/ux-system-cardkeeper.md)
- [companion — _bmad-output/ux-system-cardkeeper/DESIGN.md](../../_bmad-output/ux-system-cardkeeper/DESIGN.md)
- [companion — _bmad-output/ux-system-cardkeeper/EXPERIENCE.md](../../_bmad-output/ux-system-cardkeeper/EXPERIENCE.md)
- [spec — docs/project_spec.md](../../docs/project_spec.md)

## Notes

- Decision (2026-12-07): Sized as a standalone top-level epic (`epic-ux-modernization`) mapping `REM-1`–`REM-5` directly to 5 ordered stories.
- Assumption: `HomeScreen.kt` (currently 1,294 lines) is split in Story 5 after `REM-2` and `REM-3` settle its tabs and `AddItemSheet` surface.
