---
id: 3
type: story
title: "Replace 10-item FAB menu with 2-step Add Sheet and direct forms"
parent: epic-ux-modernization
covers: [REQ-08, REQ-09]
okrs: [OKR-1]
invariants: [INV-2, INV-3]
context: [_bmad-output/ux-system-cardkeeper/DESIGN.md, _bmad-output/ux-system-cardkeeper/EXPERIENCE.md, shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/home/HomeScreen.kt, shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/AddItemScreen.kt, app/src/main/java/com/impactflowlabs/cardkeeper/ui/item/AddItemRoute.kt]
after: [2]
refined: true
hitl: false
risk: medium
---

# Replace 10-item FAB menu with 2-step Add Sheet and direct forms

## Description

Replace the flat 10-item FAB `DropdownMenu` with a grouped `ModalBottomSheet` (`AddItemSheet`) featuring a primary `"Scan Document"` CTA, and hide the 9-tab `ScrollableTabRow` in `AddItemScreen` when launched with a pre-selected type.

## Requirements

- **REQ-08 — Two-step Add Sheet:** Tapping `+` on `HomeScreen` shall open `AddItemSheet` (`ModalBottomSheet`) featuring a primary `"Scan Document"` CTA and four grouped category tiles.
- **REQ-09 — Direct pre-selected Add form:** `AddItemScreen` shall hide the 9-tab `ScrollableTabRow` when opened with a pre-selected document type from `AddItemSheet`.

## Invariants & Boundaries

- Binding invariants: `INV-2` (Accessible touch targets), `INV-3` (Offline encryption preserved)
- Must not change: Existing 9 `*Form.kt` field validation and `AddItemViewModel` save contracts.

## Verification

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| REQ-08 | Tap `+` FAB on `HomeScreen` | `AddItemSheet` opens with `"Scan Document"` + 4 category groups | Compose UI test |
| REQ-09 | Select a card type from `AddItemSheet` | `AddItemScreen` opens directly on that form without `ScrollableTabRow` | Compose UI test |

Verify: Tapping `+` opens `AddItemSheet` with `"Scan Document"` and 4 category tiles, and selecting any type opens `AddItemScreen` directly on that form without the 9-tab scroller.

## References

- parent — _bmad-output/epic-ux-modernization/epic-ux-modernization.md, section Requirements
- design — _bmad-output/ux-system-cardkeeper/DESIGN.md#components
- design — _bmad-output/ux-system-cardkeeper/EXPERIENCE.md#key-flows
