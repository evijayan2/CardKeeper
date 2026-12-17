# Implementation Plan - Custom Card & Manual Entry Support

Enable users to add custom cards and documents (such as India Ration Card, Postal Card, India Voter Card, Membership cards, etc.) with custom titles, custom categories, scanning, and manual entry.

## User Review Required

> [!IMPORTANT]
> - **Custom Card Entity & Storage**: We will introduce a new `CustomCard` entity and SQLDelight table (`CustomCard.sq`) alongside its repository (`CustomCardRepository`).
> - **UI & Navigation**: We will add a new "Custom" / "Other" card option in the `AddItemSheet`, a dedicated `CustomCardForm`, and a view/edit screen (`ViewCustomCardScreen`) with full camera scanning and manual entry support.

## Open Questions

- Should categories be free-text or selected from preset categories (e.g., Government, Membership, Personal, Custom) with the ability to type a custom category? We will support both (preset suggestions + free-text typing).

## Proposed Changes

### Database & Repository Layer

#### [NEW] [CustomCard.sq](file:///C:/dev/CardKeeper/shared/src/commonMain/sqldelight/com/impactflowlabs/cardkeeper/CustomCard.sq)
- Define SQLDelight table schema for custom cards: `id`, `title`, `category`, `cardNumber`, `expiryDate`, `notes`, `frontImagePath`, `backImagePath`, `barcode`, `barcodeFormat`, `createdAt`, `updatedAt`.
- Provide queries: `selectAll`, `selectById`, `insert`, `update`, `delete`.

#### [NEW] [CustomCard.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/data/entity/CustomCard.kt)
- Kotlin data class representing a custom card entity.

#### [NEW] [CustomCardRepository.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/data/repository/CustomCardRepository.kt)
- Repository handling CRUD operations for `CustomCard` using SQLDelight and Coroutines Flow.

### ViewModels & Add/View Flow

#### [MODIFY] [AddItemViewModel.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/viewmodel/AddItemViewModel.kt)
- Integrate `CustomCardRepository` and add `saveCustomCard` / `getCustomCard` methods.

#### [NEW] [CustomCardForm.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/forms/CustomCardForm.kt)
- Compose form for custom title, custom category, card number, expiry date, notes, front/back images, and scanning action buttons.

#### [MODIFY] [AddItemScreen.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/AddItemScreen.kt)
- Add "Custom Card" tab / option in `AddItemScreen` and wire up `CustomCardFormState`.

#### [MODIFY] [AddItemSheet.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/AddItemSheet.kt)
- Add "Custom / Other Card" item tile under a new or existing section (e.g. "Other" or "Custom").

#### [NEW] [ViewCustomCardScreen.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewCustomCardScreen.kt)
- Detail view screen for custom cards with actions to edit, delete, share, view front/back card images, copy card number.

#### [MODIFY] [CardKeeperNavGraph.kt](file:///C:/dev/CardKeeper/app/src/main/java/com/impactflowlabs/cardkeeper/ui/navigation/CardKeeperNavGraph.kt)
- Add navigation destinations for adding and viewing custom cards (`view_custom_card/{customCardId}`).

#### [MODIFY] [HomeViewModel.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/viewmodel/HomeViewModel.kt) & [SearchViewModel.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/viewmodel/SearchViewModel.kt)
- Include custom cards in home listings and search indexing.

## Verification Plan

### Automated Tests
- Unit tests for `CustomCardRepository` and `AddItemViewModel` handling custom card creation and retrieval.
- Robolectric / UI tests for `CustomCardForm` and `AddItemScreen`.

### Manual Verification
- Deploy app to emulator/device.
- Tap `+` FAB, select "Custom / Other Card".
- Enter custom title ("India Voter Card") and custom category ("Government").
- Fill card number, add front/back photo via camera scan / gallery, and save.
- Verify card appears correctly on Home screen and can be viewed, edited, and searched.
