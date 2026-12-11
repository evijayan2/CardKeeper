---
id: 1
type: story
title: "Modernize brand palette, typography, and default detail masking"
parent: epic-ux-modernization
covers: [REQ-01, REQ-02, REQ-03, REQ-04]
okrs: [OKR-1, OKR-2]
invariants: [INV-1, INV-2, INV-3]
context: [_bmad-output/ux-system-cardkeeper/DESIGN.md, _bmad-output/ux-system-cardkeeper/EXPERIENCE.md, shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Color.kt, shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Theme.kt, shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Type.kt, shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewItemScreen.kt]
after: []
refined: true
hitl: false
risk: medium
---

# Modernize brand palette, typography, and default detail masking

## Description

Replace Material 3 starter `Purple80`/`Pink80` tokens with the Deep Slate & Emerald Trust Light/Dark palette, complete `Typography`, and introduce `MaskedFieldRow` with luminance-safe headers on `ViewItemScreen`.

## Requirements

- **REQ-01 (OKR-1) — Vault color tokens:** `CardKeeperTheme` shall apply the Light and Dark `Deep Slate & Emerald Trust` tokens from `DESIGN.md` and remove all `Purple80`/`Pink80` starter colors.
- **REQ-02 (OKR-1) — Complete typography scale:** `Type.kt` shall define `display`, `title`, `section`, `body`, `meta`, and monospace `card-number` styles matching `DESIGN.md#typography`.
- **REQ-03 (OKR-2) — Luminance-safe card headers:** `ViewItemScreen` shall select dark or light foreground ink from background luminance rather than `cardColor != surface`.
- **REQ-04 (OKR-2) — Masked detail row:** `MaskedFieldRow` shall render sensitive numbers masked (`•••• •••• •••• 1234`), toggle visibility on eye-icon tap, and copy unformatted values on copy-icon tap.

## Invariants & Boundaries

- Binding invariants: `INV-1` (Default number masking), `INV-2` (Accessible touch targets), `INV-3` (Offline encryption preserved)
- Must not change: `SQLCipher` key-clearing on background or existing database schema.

## Verification

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| REQ-01 | Render `CardKeeperTheme` in Light and Dark modes | Deep Slate & Emerald hex values applied; zero `Purple80`/`Pink80` refs | Unit test + grep check |
| REQ-02 | Inspect `Typography` in `Type.kt` | All 6 type roles including `card-number` monospace defined | Unit test |
| REQ-03 | Light vs dark custom card background tint | Luminance helper picks high-contrast ink | Unit test |
| REQ-04 | Open `ViewItemScreen`, tap Eye, tap Copy | Masked on open; Eye toggles full value; Copy copies raw digits | Compose / unit test |

Verify: Light and Dark themes render Deep Slate & Emerald tokens with zero `Purple80`/`Pink80` references, and `ViewItemScreen` masks account numbers until reveal is tapped.

## References

- parent — _bmad-output/epic-ux-modernization/epic-ux-modernization.md, section Requirements
- design — _bmad-output/ux-system-cardkeeper/DESIGN.md#colors
- design — _bmad-output/ux-system-cardkeeper/DESIGN.md#typography
- design — _bmad-output/ux-system-cardkeeper/EXPERIENCE.md#component-patterns
