# Modernize App UI Plan

Provide a modern, sleek, premium visual experience ("Modern Look") across Kards while retaining 100% of existing functionality, data models, workflows, and features.

## User Review Required

> [!IMPORTANT]
> This modernization focuses purely on UI polish, aesthetic elevation, and user experience refinement (Material 3 Expressive/Modern design tokens, refined color richness, subtle card gradients/elevations, sleek badge pills, modern bottom sheets, animated transitions, polished typography styling) without changing any underlying business logic, database entities, navigation routes, or user data.

## Open Questions

- None. The design enhancements build directly upon the existing Material 3 design system in the codebase.

## Proposed Changes

### Theme & Design Tokens (`ui/theme/`)
- **[MODIFY]** [Color.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Color.kt): Refine light and dark color schemes with deeper contrast, modern surface elevation tiers, vibrant accent highlights (emerald/teal and deep slate/ocean tones), and subtle warning/danger semantic colors.
- **[MODIFY]** [Theme.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Theme.kt): Elevate MaterialTheme configuration with modern shape styling, ripple/interaction states, and cohesive color mappings.

### Common UI & Navigation Components (`ui/common/`, `ui/home/`)
- **[MODIFY]** [VaultListItem.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/VaultListItem.kt): Redesign card items with modern rounded containers, subtle tonal borders, refined badge pills, and clean iconography.
- **[MODIFY]** [HomeCommonComponents.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/home/HomeCommonComponents.kt): Upgrade banner, tab, and filter aesthetics with pill chips, smooth shadows, and modern card layouts.
- **[MODIFY]** [AddItemSheet.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/AddItemSheet.kt): Modernize modal bottom sheet styling with clean drag handles, high-contrast category tiles, and smooth hover/press states.
- **[MODIFY]** [HomeScreen.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/home/HomeScreen.kt): Enhance top app bar, tab layout, and layout spacing for a spacious, modern dashboard feel.

### Item Forms & Views (`ui/item/`, `ui/search/`, `ui/settings/`)
- **[MODIFY]** [CardKeeperTextField.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/CardKeeperTextField.kt) & form components: Refine input field styling with modern rounded borders, floating labels, and clean focus states.
- **[MODIFY]** [ViewItemScreen.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewItemScreen.kt): Polish detail views with clean image containers, action buttons, and organized metadata sections.

## Verification Plan

### Automated Tests
- Run existing UI and unit tests to ensure zero regressions:
  - `gradle_build(commandLine = "app:testDebugUnitTest")`
  - `gradle_build(commandLine = "app:assembleDebug")`

### Manual Verification
- Review Compose previews using `render_compose_preview` / `show_in_memory_compose_preview`.
- Verify on device or emulator if connected.
