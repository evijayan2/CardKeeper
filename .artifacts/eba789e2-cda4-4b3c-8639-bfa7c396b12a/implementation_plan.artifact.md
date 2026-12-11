# Export Scanned Documents as Authenticated PDF Share

## Overview

Implement a feature to aggregate all scanned document images across all categories (Passport, Credit/Financial Accounts, Identity Documents, Aadhar Cards, PAN Cards, Green Cards, Insurance Cards, Reward Cards, Gift Cards), decrypt them, combine them into a single PDF document, require biometric / device credential authentication when sharing, and share the PDF via Android Share Sheet.

## User Review Required

- **Authentication**: BiometricPrompt (Biometric Strong + Device Credential) will be prompted upon clicking "Share Scanned Documents as PDF" in Settings.
- **File Sharing**: Uses `FileProvider` to securely share the generated PDF file cache URI with external apps.

## Proposed Changes

### Android Manifest & Resources
#### [MODIFY] [AndroidManifest.xml](file:///C:/dev/CardKeeper/app/src/main/AndroidManifest.xml)
- Add `FileProvider` definition to allow secure sharing of exported PDF files.

#### [NEW] [file_paths.xml](file:///C:/dev/CardKeeper/app/src/main/res/xml/file_paths.xml)
- Define cache path for exported PDF sharing.

### Utilities & Managers
#### [NEW] [PdfExportManager.kt](file:///C:/dev/CardKeeper/app/src/main/java/com/impactflowlabs/cardkeeper/util/PdfExportManager.kt)
- Collects all items from all 9 repositories.
- Decrypts encrypted image files (`.enc`) using `KeyManager.cachedPassphrase`.
- Generates a PDF document using `android.graphics.pdf.PdfDocument`.
- Saves PDF to `cacheDir` and returns the file.

#### [NEW] [BiometricAuthHelper.kt](file:///C:/dev/CardKeeper/app/src/main/java/com/impactflowlabs/cardkeeper/util/BiometricAuthHelper.kt)
- Helper wrapping `BiometricPrompt` with BIOMETRIC_STRONG and DEVICE_CREDENTIAL for authentication before sharing.

### UI & Settings Integration
#### [MODIFY] [SettingsScreen.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/settings/SettingsScreen.kt)
- Add "Export & Share Scanned Documents as PDF" option in Settings.

#### [MODIFY] [SettingsRoute.kt](file:///C:/dev/CardKeeper/app/src/main/java/com/impactflowlabs/cardkeeper/ui/settings/SettingsRoute.kt)
- Wire up the share PDF action, invoking `BiometricAuthHelper`, then `PdfExportManager`, and launching the Android Share Sheet via `FileProvider`.

## Verification Plan

### Automated Tests
- Run `app:assembleDebug` and unit tests to ensure no compilation regression.

### Manual Verification
- Deploy app to connected device/emulator.
- Navigate to Settings -> Export & Share Scanned Documents as PDF.
- Verify Biometric / Device Credential authentication prompt appears.
- Upon successful authentication, verify PDF is generated and Android Share Sheet opens with the PDF file.
