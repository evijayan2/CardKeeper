---
id: 1
type: story
title: "Add About row and dialog in Settings"
okrs: []
invariants: []
context:
  - _bmad-output/ux-system-cardkeeper/DESIGN.md
after: []
refined: true
hitl: false
risk: low
---

# Add About row and dialog in Settings

## Description

Add an `About` section at the bottom of Settings with a tappable row that opens a Material 3 `AlertDialog` displaying **Kards**, the app version, and **ImpactFlow Labs LLC** attribution.

## Requirements

- **REQ-01 — About row in Settings:** WHEN the user opens Settings, the Settings screen shall display an About row showing `"Developed by ImpactFlow Labs LLC"` and the app version.
- **REQ-02 — Open About dialog:** WHEN the user taps the About row, the Settings screen shall open an About dialog displaying `Kards`, the version, and `"Developed by ImpactFlow Labs LLC"`.
- **REQ-03 — Dismiss About dialog:** WHEN the user taps `Close` or outside the About dialog, the Settings screen shall dismiss the About dialog.
- **REQ-04 — Unavailable version fallback:** IF the app version string is blank or unavailable, THEN the About UI shall display `"Version —"` without crashing.

## Invariants & Boundaries

- Must not change: Existing Settings sections (`Appearance`, `General`, `Notifications`, `Data Management`) or `PasswordDialog` behavior.
- Visual tokens must follow `_bmad-output/ux-system-cardkeeper/DESIGN.md`.

## Verification

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| REQ-01 | Open Settings | `About` section row displays `"About Kards"`, `"Developed by ImpactFlow Labs LLC"`, and `v<versionName>` | Compose UI test |
| REQ-02 | Tap `About Kards` row | `AlertDialog` opens showing `Kards`, `Version <versionName>`, `"Offline-first encrypted personal document vault."`, and `ImpactFlow Labs LLC` | Compose UI test |
| REQ-03 | Tap `Close` or outside dialog | `AlertDialog` closes and Settings remains intact | Compose UI test |
| REQ-04 | Blank/missing version string | Displays `"Version —"` with no crash | Unit / Compose UI test |

Verify: Open Settings, scroll to `About`, tap `About Kards`, and confirm the dialog shows `Kards`, the current app version, and `Developed by ImpactFlow Labs LLC`.

## References

- design — _bmad-output/ux-system-cardkeeper/DESIGN.md
