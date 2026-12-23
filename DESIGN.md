---
name: CardKeeper (Kards)
description: Offline-first encrypted personal document vault for Android/KMM. Calm, high-trust, Material 3 token delta.
status: final
created: "2026-12-07"
updated: "2026-12-07"
sources:
  - ../ux-audit-cardkeeper/ux-audit-cardkeeper.md
  - ../../docs/project_spec.md
  - ../../shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Color.kt
  - ../../shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Theme.kt
  - ../../shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Type.kt
colors:
  surface-base: "#F6F8FA"
  surface-raised: "#FFFFFF"
  surface-sunken: "#EBEEF2"
  ink-primary: "#0F172A"
  ink-secondary: "#475569"
  ink-disabled: "#94A3B8"
  primary: "#1E3A5F"
  on-primary: "#FFFFFF"
  accent: "#0D7A5F"
  on-accent: "#FFFFFF"
  warning: "#B45309"
  warning-surface: "#FEF3C7"
  danger: "#B91C1C"
  border-hairline: "#E2E8F0"
  surface-base-dark: "#0B0F17"
  surface-raised-dark: "#151C28"
  surface-sunken-dark: "#1E2736"
  ink-primary-dark: "#F1F5F9"
  ink-secondary-dark: "#94A3B8"
  ink-disabled-dark: "#475569"
  primary-dark: "#7DD3FC"
  on-primary-dark: "#082F49"
  accent-dark: "#34D399"
  on-accent-dark: "#064E3B"
  warning-dark: "#FBBF24"
  warning-surface-dark: "#451A03"
  danger-dark: "#F87171"
  border-hairline-dark: "#263244"
typography:
  display:
    note: "Material 3 Headline Medium (28sp/36sp) — reserved for Welcome hero and unlocked vault header"
  title:
    note: "Material 3 Title Large (22sp/28sp, SemiBold) — top app bar and detail header titles"
  section:
    note: "Material 3 Title Small (14sp/20sp, SemiBold, +0.1sp) — tab group headers and form sections"
  body:
    note: "Material 3 Body Large (16sp/24sp, Normal) — primary list titles, form inputs, and helper copy"
  meta:
    note: "Material 3 Body Small (12sp/16sp, Normal) — expiry dates, issuer subtitles, and status captions"
  label:
    note: "Material 3 Label Medium (12sp/16sp, Medium) — category chips, badges, and button labels"
  card-number:
    fontFamily: "Monospace"
    fontSize: "20sp"
    fontWeight: "600"
    lineHeight: "28sp"
    letterSpacing: "1.5sp"
rounded:
  sm: "8dp"
  md: "12dp"
  lg: "16dp"
  xl: "24dp"
  full: "9999dp"
spacing:
  "1": "4dp"
  "2": "8dp"
  "3": "12dp"
  "4": "16dp"
  "5": "24dp"
  "6": "32dp"
components:
  vault-list-item:
    background: "{colors.surface-raised}"
    border: "{colors.border-hairline}"
    radius: "{rounded.md}"
    padding: "{spacing.4}"
    title-color: "{colors.ink-primary}"
    subtitle-color: "{colors.ink-secondary}"
  masked-field-row:
    background: "{colors.surface-sunken}"
    radius: "{rounded.sm}"
    padding: "{spacing.3}"
    value-color: "{colors.ink-primary}"
    label-color: "{colors.ink-secondary}"
    action-color: "{colors.primary}"
  expiring-banner:
    background: "{colors.warning-surface}"
    ink: "{colors.warning}"
    radius: "{rounded.md}"
    padding: "{spacing.3}"
  add-sheet:
    background: "{colors.surface-raised}"
    radius: "{rounded.xl}"
    scan-cta-bg: "{colors.accent}"
    scan-cta-ink: "{colors.on-accent}"
  category-badge:
    background: "{colors.surface-sunken}"
    ink: "{colors.ink-secondary}"
    radius: "{rounded.sm}"
---

# CardKeeper (Kards) — Design System

## Brand & Style

CardKeeper (user-facing name: **Kards**) is an offline-first encrypted personal document vault. Its visual posture is **calm, high-trust, and utilitarian** — closer to a physical leather-and-steel cardholder or a modern hardware security key than a flashy consumer fintech app.

The interface avoids decorative gradients, neon accents, and starter-template purples. Clean neutral surfaces let card artwork, scanned document photos, and crisp monospace identifiers take center stage without visual noise.

## Colors

The palette replaces the default Material 3 `Purple80` / `Pink80` starter tokens in [Color.kt](file:///c:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Color.kt) with a restrained slate-and-emerald vault system. Both Light and Dark modes are first-class and switchable in Settings.

- **Surface Base (`{colors.surface-base}` / `{colors.surface-base-dark}`):** Cool crisp paper (`#F6F8FA`) in Light mode and deep obsidian slate (`#0B0F17`) in Dark mode. Used for screen backgrounds.
- **Surface Raised (`{colors.surface-raised}` / `{colors.surface-raised-dark}`):** Pure white (`#FFFFFF`) in Light mode and `#151C28` in Dark mode. Used for card rows, detail cards, and modal sheets.
- **Surface Sunken (`{colors.surface-sunken}` / `{colors.surface-sunken-dark}`):** Tonal recess (`#EBEEF2` / `#1E2736`) for masked field containers, search bars, and category badges.
- **Primary (`{colors.primary}` / `{colors.primary-dark}`):** Deep Vault Navy (`#1E3A5F`) in Light mode and Ice Blue (`#7DD3FC`) in Dark mode. Used for primary buttons, active tab indicators, and interactive icons.
- **Accent (`{colors.accent}` / `{colors.accent-dark}`):** Muted Emerald (`#0D7A5F` / `#34D399`). Reserved exclusively for security-verified indicators, the primary **"Scan Document"** CTA, and biometric lock confirmation.
- **Warning (`{colors.warning}` / `{colors.warning-dark}`):** Amber (`#B45309` / `#FBBF24`) paired with `{colors.warning-surface}` / `{colors.warning-surface-dark}` for expiring-card banners (`<= 30 days`).
- **Danger (`{colors.danger}` / `{colors.danger-dark}`):** Red (`#B91C1C` / `#F87171`) reserved strictly for destructive delete confirmations and validation errors.

**Custom Card Header Contrast Rule:** When a user assigns a custom tint color to a financial or loyalty card, compute relative luminance (`luminance > 0.5f`) to choose `{colors.ink-primary}` vs `#FFFFFF` for header text — never rely on `cardColor != MaterialTheme.colorScheme.surface`.

## Typography

CardKeeper inherits Material 3 type roles and completes the missing definitions in [Type.kt](file:///c:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Type.kt):

- **Display (`{typography.display}`):** `HeadlineMedium` (`28sp / 36sp`) for the `WelcomeScreen` headline and empty-state hero titles.
- **Title (`{typography.title}`):** `TitleLarge` (`22sp / 28sp`, SemiBold) for top app bars and detail screen headers.
- **Section (`{typography.section}`):** `TitleSmall` (`14sp / 20sp`, SemiBold) for category group headers inside `Identity` and `ModalBottomSheet`.
- **Body (`{typography.body}`):** `BodyLarge` (`16sp / 24sp`) for card titles, form fields, and settings rows.
- **Meta (`{typography.meta}`):** `BodySmall` (`12sp / 16sp`) for expiry dates, last-4 digits, and issuer names.
- **Card Number (`{typography.card-number}`):** `Monospace`, `20sp`, SemiBold, `1.5sp` letter spacing — applied consistently in `MaskedFieldRow` instead of ad-hoc inline `TextStyle` overrides.

## Layout & Spacing

CardKeeper uses a strict `4dp` base grid (`4 / 8 / 12 / 16 / 24 / 32 dp`):

- **Screen horizontal margin:** `{spacing.4}` (`16dp`) on all phones.
- **Card-to-card vertical gap:** `{spacing.3}` (`12dp`) in lists.
- **Internal card padding:** `{spacing.4}` (`16dp`) for list items and detail headers; `{spacing.3}` (`12dp`) for compact `MaskedFieldRow` blocks.
- **Section breathing room:** `{spacing.5}` (`24dp`) between distinct form groups or dashboard sections.
- **Single-column layout:** All primary surfaces use single-column vertical scrolling; 2-column grids are permitted only inside the `AddItemSheet` category tiles and `CardImagePair` thumbnails.

## Elevation & Depth

CardKeeper favors **tonal layering and `1dp` hairlines** over drop shadows:

- List cards sit on `{colors.surface-raised}` with a `1dp` `{colors.border-hairline}` stroke and `0dp`–`1dp` elevation.
- Active modal sheets (`AddItemSheet`) use Material 3 `ModalBottomSheet` scrim and `{rounded.xl}` top corners.
- Scanner overlays use a themed dark scrim (`#CC0B0F17`) rather than harsh pure `#000000` for permission and framing states.

## Shapes

- **`{rounded.sm}` (`8dp`):** Text inputs (`CardKeeperTextField`), `MaskedFieldRow` containers, and category badges.
- **`{rounded.md}` (`12dp`):** `VaultListItem` cards, `ExpiringSoonBanner`, and `CardImagePair` thumbnails.
- **`{rounded.lg}` (`16dp`):** Hero detail cards and empty-state containers.
- **`{rounded.xl}` (`24dp`):** Top corners of `ModalBottomSheet` (`AddItemSheet`).
- **`{rounded.full}` (`9999dp`):** Primary pill CTAs and circular icon badges.

## Components

- **`VaultListItem` (`{components.vault-list-item}`):** Left-aligned `48dp x 32dp` card thumbnail or domain vector icon (never placeholder `Icons.Default.Face`), 2-line title + masked last-4/expiry metadata, and optional amber expiry dot.
- **`MaskedFieldRow` (`{components.masked-field-row}`):** Displays sensitive numbers masked by default (`•••• •••• •••• 1234`) in `{typography.card-number}`. Includes two `48dp` trailing icon buttons: **Reveal/Hide** (`Visibility` / `VisibilityOff`) and **Copy** (`ContentCopy`).
- **`CardImagePair`:** Side-by-side Front / Back image slots (`{rounded.md}`), showing a subtle dashed border + *"Add Front"* / *"Add Back"* tap target when empty.
- **`FullScreenImageViewer`:** Full-screen fit image on a dark background with a close button and, for multiple images, a page counter and `48dp` previous/next buttons. Pager transitions are smooth; boundary buttons are disabled.
- **`AddItemSheet` (`{components.add-sheet}`):** `ModalBottomSheet` opened by the `+` FAB. Features one full-width `{colors.accent}` **"Scan Document"** CTA at the top, followed by 4 grouped category sections (*Finance*, *Identity*, *Health & Insurance*, *Gift & Rewards*).
- **`ExpiringSoonBanner` (`{components.expiring-banner}`):** Compact dismissible/tappable banner pinned above list content when 1+ items expire within 30 days.
- **`CategoryBadge` (`{components.category-badge}`):** Human-readable pill (`"Credit Card"`, `"Passport"`, `"Medical Insurance"`) using `{typography.label}` — never raw enum strings.

## Do's and Don'ts

| Do | Don't |
|---|---|
| Mask card, account, SSN/Aadhaar/PAN, and passport numbers by default | Render full sensitive numbers unmasked on detail open |
| Use `{colors.accent}` sparingly for security & Scan CTAs | Use Material 3 starter `Purple80` / `Pink80` tokens |
| Compute text color from background luminance on custom card tints | Hardcode `Color.White` when `cardColor != surface` |
| Use domain-specific vector icons when a card image is absent | Fall back to `Icons.Default.Face` for IDs or Insurance |
| Keep all interactive targets `>= 48dp` with explicit `contentDescription` | Leave clickable card thumbnails with `contentDescription = null` |
