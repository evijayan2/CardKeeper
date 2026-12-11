---
title: "CardKeeper (Kards) — System UX Design"
template: ux-system
label: "System UX Design"
version: 1.0.0
category: ux-product
status: final
created: "2026-12-07"
updated: "2026-12-07"
sources:
  - _bmad-output/ux-audit-cardkeeper/ux-audit-cardkeeper.md
  - docs/project_spec.md
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Color.kt
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Theme.kt
  - shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Type.kt
---

# CardKeeper (Kards) — System UX Design

## Table of Contents

- [Design brief and foundation](#design-brief-and-foundation)
- [Visual identity and tokens](#visual-identity-and-tokens)
- [Information architecture](#information-architecture)
- [Component and state patterns](#component-and-state-patterns)
- [Interaction and accessibility](#interaction-and-accessibility)
- [Key system flows](#key-system-flows)
- [Artifacts and handoffs](#artifacts-and-handoffs)
- [Open questions](#open-questions)

## Design brief and foundation

This system UX specification establishes the visual and behavioral contracts for **CardKeeper (Kards)**, an offline-first encrypted Android/KMM document vault (`Min SDK 26`, `Target SDK 36`, Jetpack Compose Material 3), directly addressing the findings in [ux-audit-cardkeeper.md](../ux-audit-cardkeeper/ux-audit-cardkeeper.md) and [project_spec.md](../../docs/project_spec.md).

- **Visual Contract:** [DESIGN.md](DESIGN.md) (Material 3 token delta — Light & Dark modes)
- **Experience Contract:** [EXPERIENCE.md](EXPERIENCE.md) (IA, component behaviors, states, accessibility, and key flows)
- **Posture:** Component-library delta over Material 3, replacing starter `Purple80`/`Pink80` tokens in [Color.kt](../../shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Color.kt) and completing [Type.kt](../../shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Type.kt).

## Visual identity and tokens

Captured in [DESIGN.md](DESIGN.md). Adopts a **Deep Slate & Emerald Trust** palette (`#F6F8FA` Light / `#0B0F17` Dark canvas, `#1E3A5F` / `#7DD3FC` primary, `#0D7A5F` / `#34D399` security/scan accent, `#B45309` / `#FBBF24` expiry warning), `4dp` spacing grid, tonal elevation with `1dp` hairlines, and a dedicated monospace `card-number` token.

## Information architecture

Captured in [EXPERIENCE.md#information-architecture](EXPERIENCE.md#information-architecture). Preserves a 4-tab `Home` structure (`Finance`, `Identity`, `Passports`, `Rewards`) while relocating **Insurance Cards** out of `Rewards` into `Identity` (*Health & Insurance*), replacing the flat 10-item `+` dropdown with a 2-step `AddItemSheet`, and enforcing a 1-level modal stack limit.

## Component and state patterns

Captured in [DESIGN.md#components](DESIGN.md#components), [EXPERIENCE.md#component-patterns](EXPERIENCE.md#component-patterns), and [EXPERIENCE.md#state-patterns](EXPERIENCE.md#state-patterns). Defines `VaultListItem`, `MaskedFieldRow` (masked by default with tap-to-reveal and auto-re-mask), `CardImagePair`, `AddItemSheet`, `ExpiringSoonBanner`, and `CategoryBadge`, plus explicit empty, expiring, search, and camera-permission-denied states.

## Interaction and accessibility

Captured in [EXPERIENCE.md#interaction-primitives](EXPERIENCE.md#interaction-primitives) and [EXPERIENCE.md#accessibility-floor](EXPERIENCE.md#accessibility-floor). Enforces `48dp` touch targets, luminance-based contrast on custom card headers, explicit `contentDescription` on thumbnails and action icons, and dynamic font scaling.

## Key system flows

Captured in [EXPERIENCE.md#key-flows](EXPERIENCE.md#key-flows) across four end-to-end journeys:
1. **First-Time Biometric Setup** (`WelcomeScreen` -> `Home` empty state)
2. **Scan & Save a Card** (`AddItemSheet` -> ML Kit Scanner -> `AddItemScreen` -> `Finance`)
3. **Quick Masked Lookup & Copy** (`Home` / `Search` -> `MaskedFieldRow` -> auto-re-mask)
4. **Expiry Alert & Renewal** (`ExpiringSoonBanner` -> `ViewItem` -> `Edit`)

## Artifacts and handoffs

- [DESIGN.md](DESIGN.md) — Canonical Material 3 token & component visual spec
- [EXPERIENCE.md](EXPERIENCE.md) — Canonical IA, state, & behavioral spec
- [ux-audit-cardkeeper.md](../ux-audit-cardkeeper/ux-audit-cardkeeper.md) — Source UX audit (`REM-1` through `REM-5`)

`DESIGN.md` and `EXPERIENCE.md` win on conflict with any downstream mockup or implementation.

## Open questions

- None blocking v1.0 implementation. `[ASSUMPTION]` items are logged in [EXPERIENCE.md#assumptions](EXPERIENCE.md#assumptions) for confirmation during `REM-1`–`REM-5` implementation.
