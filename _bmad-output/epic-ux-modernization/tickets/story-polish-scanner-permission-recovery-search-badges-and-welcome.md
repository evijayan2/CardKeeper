---
id: 4
type: story
title: "Polish scanner permission recovery, search badges, and Welcome summary"
parent: epic-ux-modernization
covers: [REQ-10, REQ-11]
okrs: [OKR-1]
invariants: [INV-2, INV-3]
context: [_bmad-output/ux-system-cardkeeper/EXPERIENCE.md, app/src/main/java/com/impactflowlabs/cardkeeper/ui/scanner/BarcodeScannerScreen.kt, shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/search/SearchScreen.kt, app/src/main/java/com/impactflowlabs/cardkeeper/ui/auth/WelcomeScreen.kt]
after: [1]
refined: true
hitl: false
risk: low
---

# Polish scanner permission recovery, search badges, and Welcome summary

## Description

Upgrade `BarcodeScannerScreen` permission denial with a themed card, `"Open App Settings"` recovery, and `OutlinedButton` manual fallback; map `SearchScreen` type badges to human-readable labels; and add the 3-point privacy summary to `WelcomeScreen`.

## Requirements

- **REQ-10 — Scanner permission recovery:** `BarcodeScannerScreen` shall render a themed permission card with an `"Open App Settings"` action on permanent denial and an `OutlinedButton` `"Enter Manually"` fallback.
- **REQ-11 — Search & Welcome polish:** `SearchScreen` shall map `result.type` to human-readable `CategoryBadge` labels and show category chips below 2 characters, while `WelcomeScreen` displays the 3-point local-privacy summary.

## Invariants & Boundaries

- Binding invariants: `INV-2` (Accessible touch targets), `INV-3` (Offline encryption preserved)
- Must not change: Android `BiometricPrompt` enrollment or `ScanResultProcessor` parsing logic.

## Verification

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| REQ-10 | Deny camera permission permanently | Themed card shows `"Open App Settings"` + `OutlinedButton` `"Enter Manually"` | Compose UI test |
| REQ-11 | Search `"vi"` or `< 2` chars; open `WelcomeScreen` | `"Credit Card"` badge + category chips; 3-point privacy summary visible | Compose / unit test |

Verify: Permanent camera denial offers `"Open App Settings"`, `SearchScreen` displays human-readable badges and quick chips, and `WelcomeScreen` shows the 3-point local encryption summary.

## References

- parent — _bmad-output/epic-ux-modernization/epic-ux-modernization.md, section Requirements
- design — _bmad-output/ux-system-cardkeeper/EXPERIENCE.md#state-patterns
- design — _bmad-output/ux-system-cardkeeper/EXPERIENCE.md#voice-and-tone
