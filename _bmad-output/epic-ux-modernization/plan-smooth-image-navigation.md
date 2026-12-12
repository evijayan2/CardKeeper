---
title: 'Navigate item images smoothly'
type: feature
ticket: ''
created: '2026-12-12'
status: built
review: 'quick'
review_source: 'pinned'
baseline_revision: 'c204fb63fc5a43a574c9c70732f9a2ca34bdf447'
route: full
route_source: auto
risk: medium
lenses_ran: [quick]
review_loop_iteration: 0
context:
  - _bmad-output/ux-system-cardkeeper/EXPERIENCE.md
  - _bmad-output/ux-system-cardkeeper/DESIGN.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** Opening an item image shows only that image, so users must close the viewer and reopen another image to move between the front, back, and other stored pages. This is especially cumbersome for passports with several visa/stamping images.

**Approach:** Make the full-screen image viewer navigate through only the current item's available images, opening at the image the user tapped. Use swipe gestures and visible previous/next buttons, stop at the first and last image, and keep page changes smooth. Success means users can move through all passport images in order and navigate between front/back images on other item types without leaving the viewer.

## Boundaries & Constraints

**Always:** Limit navigation to images belonging to the currently viewed item; never mix images from different items. Keep the clicked image as the initial page; order images Front, Back, then any additional images in their stored order; use swipe plus visible previous/next buttons and stop at list boundaries; retain current single-image viewing and dismissal behavior; preserve existing QR/barcode viewing behavior.

**Never:** Change image storage, encryption, or loading; add a new dependency; or change image editing and capture flows.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| REQ-01 | Open an item image | Item has multiple nonblank image paths; user opens any one | Viewer opens at the tapped image and exposes the item's ordered image set | Missing/blank paths are excluded |
| REQ-02 | Navigate item images | Viewer has multiple images | User moves to adjacent images with swipe or visible buttons and a smooth transition | Previous/next is unavailable at the first/last image |
| REQ-03 | Single image and generated codes | Item has one stored image, or user opens QR/barcode content | Single image remains viewable; QR/barcode keeps its existing dedicated rendering | No gallery navigation is required |

</frozen-after-approval>

## Code Map

- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/viewmodel/ViewItemViewModel.kt` -- holds the current full-screen image as `String?`; add the current item's filtered image set while preserving the existing string state used by QR/barcode content.
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/CardImagePair.kt` -- emits the tapped front/back path; callers already know the complete item paths and should supply them when opening the viewer.
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewPassportScreen.kt` -- owns passport Front/Back thumbnails and the Visa & Stamping Pages row; include all nonblank extra paths after Front/Back.
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewItemScreen.kt`, `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewIdentityScreen.kt`, `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewGreenCardScreen.kt`, `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewAadharCardScreen.kt`, `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewPanCardScreen.kt`, `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewInsuranceCardScreen.kt`, `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewGiftCardScreen.kt`, and `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewRewardsScreen.kt` -- each wires image clicks to the view model and currently renders an inline full-screen dialog; reuse one gallery viewer while preserving the custom QR/barcode branches in ViewItem, Gift Card, and Rewards.
- `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/FullScreenImageViewer.kt` -- add a reusable full-screen image gallery using existing Compose Foundation and Coil; use the tapped image as its initial page.
- `app/src/test/java/com/impactflowlabs/cardkeeper/ui/viewmodel/ViewItemViewModelTest.kt` -- existing tests cover `setFullScreenImage`; extend them for gallery path state and clicked-image selection.
- `shared/src/commonTest/kotlin/com/impactflowlabs/cardkeeper/ui/common/FullScreenImageViewerTest.kt` -- test adjacent-page selection and that navigation stops at list boundaries.
- `_bmad-output/ux-system-cardkeeper/EXPERIENCE.md` -- establishes full-screen viewing on tap; document per-item gallery scope, ordering, and navigation behavior.
- `_bmad-output/ux-system-cardkeeper/DESIGN.md` -- document the viewer's button, counter, and transition treatment.

## Tasks & Acceptance

**Execution:**
- [x] `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/FullScreenImageViewer.kt` -- build a reusable full-screen pager with page feedback, smooth transitions, and accessible previous/next actions.
- [x] `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/viewmodel/ViewItemViewModel.kt` and `app/src/test/java/com/impactflowlabs/cardkeeper/ui/viewmodel/ViewItemViewModelTest.kt` -- retain the selected image and the current item's ordered image set, preserving single-image and barcode callers, and test the state.
- [x] `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewItemScreen.kt`, `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewIdentityScreen.kt`, `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewPassportScreen.kt`, `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewGreenCardScreen.kt`, `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewAadharCardScreen.kt`, `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewPanCardScreen.kt`, `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewInsuranceCardScreen.kt`, `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewGiftCardScreen.kt`, and `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/item/ViewRewardsScreen.kt` -- supply only the current item's nonblank paths and use the shared viewer for stored images while preserving QR/barcode rendering.
- [x] `_bmad-output/ux-system-cardkeeper/EXPERIENCE.md` and `_bmad-output/ux-system-cardkeeper/DESIGN.md` -- document the per-item navigation interaction and the shared viewer's controls.
- [x] Run the targeted ViewItemViewModel and image-navigation unit tests, then compile the shared Android source set.

**Acceptance Criteria:**
- REQ-01: WHEN the user opens any stored item image, the system shall show that image first and make only the other available images belonging to that item reachable in Front, Back, then stored-extra order.
- REQ-02: WHEN the viewer contains multiple images, the system shall provide swipe and visible previous/next controls with a smooth transition and shall stop at the first and last image.
- REQ-03: WHEN the viewer contains one stored image or a QR/barcode is opened, the system shall preserve existing viewing and dismissal behavior.

## Implementation Notes

Added the shared paged image viewer, per-item ordered path state, and image-list wiring across all nine detail screens; passport extras follow Front and Back. The viewer includes swipe, animated previous/next actions, a page counter, and boundary disabling. Existing QR/barcode dialogs remain on their dedicated rendering path. Added state and page-boundary tests; targeted app/shared tests and shared Android compilation pass. Compilation reports an existing deprecated `Icons.Filled.Notes` warning in `ViewRewardsScreen.kt`.

## Plan Change Log

## Review Triage Log

- low — patch: blank visa-page paths could appear as empty passport thumbnails and inflate the section count. Filter extra paths before rendering and use that list for gallery navigation; targeted tests and shared compilation pass.

## Design Notes

Use the existing Compose Foundation pager and Coil image loading rather than adding dependencies. Make page changes animated and keep navigation actions at least 48dp with meaningful content descriptions; disable previous/next at the ends, and leave QR/barcode content on its current dedicated rendering path.

## Verification

**Commands:**
- `.\gradlew.bat :app:testDebugUnitTest --tests "com.impactflowlabs.cardkeeper.ui.viewmodel.ViewItemViewModelTest"` -- expected: ViewItemViewModel tests pass, including gallery image-set state.
- `.\gradlew.bat :shared:testDebugUnitTest --tests "com.impactflowlabs.cardkeeper.ui.common.FullScreenImageViewerTest"` -- expected: adjacent-page and first/last boundary tests pass.
- `.\gradlew.bat :shared:compileDebugKotlinAndroid` -- expected: common image gallery and all item detail screens compile.
