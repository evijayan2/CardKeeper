---
id: 5
type: story
title: "Unify shared detail/form components and split HomeScreen"
parent: epic-ux-modernization
covers: [REQ-12, REQ-13]
okrs: [OKR-1, OKR-2]
invariants: [INV-1, INV-2, INV-3]
context: [_bmad-output/ux-system-cardkeeper/DESIGN.md, _bmad-output/ux-system-cardkeeper/EXPERIENCE.md, shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/home/HomeScreen.kt, shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/CardKeeperTextField.kt]
after: [1, 2, 3]
refined: true
hitl: false
risk: medium
---

# Unify shared detail/form components and split HomeScreen

## Description

Extract shared `MaskedFieldRow`, `CardImagePair`, and `VaultListItem` composables across all 9 `View*Screen` files, split `HomeScreen.kt` into modular files under 300 lines, and remove composition `println` calls.

## Requirements

- **REQ-12 (OKR-2) — Shared detail & list components:** All 9 `View*Screen` files and `HomeScreen` shall reuse `MaskedFieldRow`, `CardImagePair`, and `VaultListItem` from `ui/common/`.
- **REQ-13 (OKR-1) — Modular HomeScreen cleanup:** `HomeScreen.kt` shall split into modules under 300 lines with zero `println` calls in `@Composable` functions.

## Invariants & Boundaries

- Binding invariants: `INV-1` (Default number masking), `INV-2` (Accessible touch targets), `INV-3` (Offline encryption preserved)
- Must not change: Navigation routes in `CardKeeperNavGraph.kt` or existing ViewModel state flows.

## Verification

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| REQ-12 | Inspect all 9 `View*Screen.kt` files | Every sensitive-number and front/back image block uses shared `ui/common/` composables | Code + Compose test |
| REQ-13 | Line count & grep on `ui/home/*.kt` | Each file `< 300` lines; zero `println` in `@Composable` | Line count + grep |

Verify: All 9 `View*Screen` files reuse `MaskedFieldRow` and `CardImagePair`, `HomeScreen` modules are each under 300 lines, and zero `println` calls remain in `@Composable` code.

## References

- parent — _bmad-output/epic-ux-modernization/epic-ux-modernization.md, section Requirements
- design — _bmad-output/ux-system-cardkeeper/DESIGN.md#components
- design — _bmad-output/ux-system-cardkeeper/EXPERIENCE.md#component-patterns
