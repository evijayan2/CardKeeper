---
id: 2
type: story
title: "Add tab empty states, expiry banner, and move Insurance to Identity"
parent: epic-ux-modernization
covers: [REQ-05, REQ-06, REQ-07]
okrs: [OKR-1]
invariants: [INV-2, INV-3]
context: [_bmad-output/ux-system-cardkeeper/EXPERIENCE.md, shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/home/HomeScreen.kt, shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/viewmodel/HomeViewModel.kt, docs/project_spec.md]
after: [1]
refined: true
hitl: false
risk: medium
---

# Add tab empty states, expiry banner, and move Insurance to Identity

## Description

Add helpful empty-state cards with an `"Add or Scan"` CTA on all four `HomeScreen` tabs, relocate Insurance cards out of `Rewards` into `Identity` (*Health & Insurance*), and show `ExpiringSoonBanner` for items expiring within 30 days.

## Requirements

- **REQ-05 — Tab empty states:** `HomeScreen` tabs (`Finance`, `Identity`, `Passports`, `Rewards`) shall render an empty-state card with an `"Add or Scan"` CTA when zero items exist.
- **REQ-06 — Insurance IA relocation:** `HomeScreen` shall render Insurance cards inside the `Identity` tab under a `Health & Insurance` section instead of the `Rewards` tab.
- **REQ-07 — Expiring-soon banner:** `HomeScreen` shall display `ExpiringSoonBanner` when one or more stored items expire within 30 days.

## Invariants & Boundaries

- Binding invariants: `INV-2` (Accessible touch targets), `INV-3` (Offline encryption preserved)
- Must not change: `WorkManager` background expiration scheduling logic.

## Verification

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| REQ-05 | Open any Home tab with 0 items | Centered empty-state card + `"Add or Scan"` button | Compose UI test |
| REQ-06 | Store an Insurance card and view Home | Card appears under `Identity` -> `Health & Insurance`, not `Rewards` | Compose / unit test |
| REQ-07 | Store an item expiring in `<= 30` days | `ExpiringSoonBanner` renders with item count | Compose / unit test |

Verify: Empty tabs display a centered CTA instead of blank space, Insurance cards appear under `Identity`, and `ExpiringSoonBanner` surfaces items expiring within 30 days.

## References

- parent — _bmad-output/epic-ux-modernization/epic-ux-modernization.md, section Requirements
- design — _bmad-output/ux-system-cardkeeper/EXPERIENCE.md#information-architecture
- design — _bmad-output/ux-system-cardkeeper/EXPERIENCE.md#state-patterns
