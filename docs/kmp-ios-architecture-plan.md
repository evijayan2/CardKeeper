# KMP & iOS Architecture Plan

> **Goal:** Share Kards' business logic between Android and iOS while keeping the iOS UI choice open (**SwiftUI** vs. **Compose Multiplatform**) without premature lock-in or runtime bloat.

---

## 1. Verified Current State (`wave-2` @ `ec750f7`)

Contrary to the earlier architecture review, `:shared/src/commonMain` is **already KMP-clean** in its core domain packages:

- **Zero** `android.*`, `java.*`, or `javax.*` imports or qualified calls exist in `shared/src/commonMain`.
- **Zero** UI/Compose imports exist in `data/`, `pack/`, `pipeline/`, `capture/`, or `security/`.
- Only **two** `expect`/`actual` boundaries exist today:
  - `pack/Sha256.kt` → `androidMain/.../pack/Sha256.android.kt`
  - `util/PlatformDateLocaleProvider.kt` → `androidMain/.../util/PlatformDateLocaleProvider.android.kt`
- Only **two** minor boundary leaks exist:
  - `util/DateNormalizer.kt` and `util/DateUtils.kt` import `com.impactflowlabs.cardkeeper.ui.common.DateFormatType` (9-line enum).
  - `ui/document/FieldMaskFormatter.kt` is pure Kotlin with no Compose imports, just placed under `ui/document/`.

### Actual Blockers to iOS Sharing

| # | Blocker | Location | Impact |
| :--- | :--- | :--- | :--- |
| 1 | JVM-only dependency in `commonMain` | `shared/build.gradle.kts` (`io.coil-kt.coil3:coil-network-okhttp:3.0.0`) | Fails Kotlin/Native compilation on iOS; not even imported in `commonMain`. |
| 2 | Kotlin plugin version skew | Root `build.gradle.kts`: `kotlin.android` / `kotlin.plugin.compose` at **`2.2.10`**, `kotlin.multiplatform` / `kotlin.plugin.serialization` at **`2.0.0`**, Compose MP at **`1.7.0`** | Breaks KMP metadata / Compose compiler compatibility once iOS targets are enabled. |
| 3 | No iOS target or `iosMain` actuals | `shared/build.gradle.kts` | Missing `iosArm64()` / `iosSimulatorArm64()`, `sqldelight:native-driver:2.0.2`, and `iosMain` actuals for `Sha256` & `PlatformDateLocaleProvider`. |
| 4 | Business logic coupled with Compose UI | Single `:shared` module hosts both domain + `ui/` + `composeResources/` | Exporting `:shared` directly to SwiftUI pulls in Compose runtime & resources unnecessarily. |

> **Platform constraint:** On Windows, you can keep `commonMain` and `iosMain` cleanly structured and verify JVM/Android builds, but compiling/linking iOS `.framework` / `.xcframework` artifacts and running iOS unit tests require **macOS + Xcode** (local Mac or macOS CI runner).

---

## 2. Target Module Topology (Recommended)

Split `:shared` into two modules so **both** SwiftUI and Compose Multiplatform stay equally viable:

```text
Kards/
├── :shared        (Pure KMP business logic — NO Compose dependency)
│   ├── data/      (models, repositories, mappers, SQLDelight .sq & migrations)
│   ├── pack/      (RegionPack schema, parser, integrity verifier, loader, manager, health)
│   ├── pipeline/  (schema v2, topological sorter, validators, regex/anchor scoring)
│   ├── capture/   (AAMVA PDF417, ICAO MRZ, SmartScanClassifier, router interfaces)
│   ├── security/  (password policy, lockout state, zero-PII contracts)
│   ├── util/      (canonical dates, DateFormatType, FieldMaskFormatter, PlatformDateLocaleProvider)
│   └── targets:   androidTarget(), iosArm64(), iosSimulatorArm64() (xcframework: "CardKeeperCore")
│
├── :shared-ui     (Optional Compose Multiplatform UI — depends on :shared)
│   ├── ui/        (HomeScreen, forms, dialogs, theme, ViewModels)
│   ├── composeResources/
│   └── targets:   androidTarget() [+ ios* only if you choose Compose MP for iOS]
│
├── :app           (Android shell — CameraX, ML Kit, SQLCipher, Android Keystore, Biometric, Play Billing)
└── iosApp/        (Future iOS shell — SwiftUI OR ComposeViewController wrapper + Vision/VisionKit, Keychain, SQLCipher)
```

### Why This Keeps Both Options Open

| If iOS UI is… | Modules iOS links | Result |
| :--- | :--- | :--- |
| **SwiftUI** | `:shared` (`CardKeeperCore.xcframework`) only | Small binary, native SwiftUI feel, zero Compose overhead. |
| **Compose Multiplatform** | `:shared` + `:shared-ui` | Shared screens + theme + resources while keeping business logic cleanly isolated. |

---

## 3. Phased Migration Plan

### Phase 1 — Clean Up KMP Hygiene (Zero Module Moves, Windows-Safe)
1. Move `io.coil-kt.coil3:coil-network-okhttp:3.0.0` out of `:shared` `commonMain` (remove if unused in `:shared`; `:app` already declares `3.0.4`).
2. Align Kotlin plugins in root `build.gradle.kts` (`kotlin.android`, `kotlin.multiplatform`, `kotlin.plugin.compose`, `kotlin.plugin.serialization`) to a single matching version, and verify compatibility with Compose Multiplatform & SQLDelight (`2.0.2`+).
3. Move `DateFormatType` into `com.impactflowlabs.cardkeeper.util` (or `data.model`) and `FieldMaskFormatter` out of `ui/document/` into `com.impactflowlabs.cardkeeper.document` (or `util`) so domain packages have zero imports from `ui/`.
4. Keep `CI=true ./gradlew :app:testDebugUnitTest :shared:test :app:lintDebug :app:assembleRelease` green.

### Phase 2 — Extract `:shared-ui` (Keeps `:shared` Compose-Free)
1. Create `:shared-ui` with `org.jetbrains.compose`, `compose.components.resources`, `coil-compose`, and `api(project(":shared"))`.
2. Move `shared/src/commonMain/kotlin/.../ui/` (screens, components, forms, theme) and `shared/src/commonMain/composeResources/` into `:shared-ui`.
3. Decide ViewModel placement:
   - Keep `androidx.lifecycle.ViewModel` classes in `:shared-ui` for Compose consumers, **or** expose pure coroutine/StateFlow store classes in `:shared` (e.g., `HomeStore`) if SwiftUI will drive the same state machines directly.
4. Confirm `:shared/build.gradle.kts` has **no** `org.jetbrains.compose` plugin and **no** `androidx.compose.*` or `coil3` dependencies.

### Phase 3 — Add iOS Targets & `iosMain` Actuals (Verify on macOS / CI)
1. Declare `iosArm64()` and `iosSimulatorArm64()` in `:shared/build.gradle.kts` exporting static/dynamic framework `CardKeeperCore` (only configure Xcode embedding on macOS).
2. Add `iosMain.dependencies`:
   - `app.cash.sqldelight:native-driver:2.0.2`
3. Implement `iosMain` actuals:
   - `Sha256.ios.kt`: `platform.CoreCrypto.CC_SHA256` (avoid external crypto deps).
   - `PlatformDateLocaleProvider.ios.kt`: `platform.Foundation.NSLocale.currentLocale`.
4. Add platform-agnostic contracts in `:shared` for capabilities that stay native per platform:
   - **Database encryption & driver factory:** Android uses SQLCipher (`net.zetetic:sqlcipher-android`) + Android Keystore (`KeyManager`); iOS uses SQLCipher CocoaPod/SPM + iOS Keychain (Secure Enclave).
   - **OCR / Barcode scanning:** Android uses CameraX + ML Kit + ZXing; iOS uses AVFoundation + Apple Vision (`VNRecognizeTextRequest`, `VNDetectBarcodesRequest`) feeding text/payloads into the **shared** `PipelineSchema`, `DocumentCaptureRouter`, `AamvaPdf417Parser`, and `IcaoMrzParser`.
   - **Biometric lock:** Android uses `androidx.biometric`; iOS uses `LocalAuthentication` (`LAContext`).
   - **Region pack file I/O:** Android reads from `assets/packs/`; iOS reads from `NSBundle.mainBundle`, both calling the **shared** `RegionPackLoader` and `PackIntegrityVerifier`.
5. Add a macOS GitHub Actions job (`macos-latest`) running `./gradlew :shared:iosSimulatorArm64Test` and `:shared:linkDebugFrameworkIosSimulatorArm64` so iOS compilation never regresses while developing on Windows.

---

## 4. Non-Goals / What Stays Native

- **Never** push CameraX, ML Kit, ZXing, PDFBox, Bouncy Castle, Android Keystore, BiometricPrompt, or Play Billing into `:shared`.
- **Keep** all four architectural invariants from `AGENTS.md` identical across both platforms (4 immutable categories, declarative JSON pipelines, zero-account local-first privacy, strict zero-PII logging).
- **Recommended interop helper (when SwiftUI starts):** Consider **SKIE** (Touchlab) for ergonomic Swift `async`/`await` and `AsyncSequence` wrappers over Kotlin `suspend` functions and `StateFlow`.

---

## 5. Exit Criteria

- [ ] `:shared` contains zero Compose / Coil / Android-only dependencies.
- [ ] Kotlin plugin versions are unified across root and subprojects.
- [ ] `iosMain` actuals exist for `Sha256` and `PlatformDateLocaleProvider`.
- [ ] macOS CI compiles `CardKeeperCore` framework and passes `:shared:iosSimulatorArm64Test`.
- [ ] Android suite remains green: `CI=true ./gradlew :app:testDebugUnitTest :shared:test :app:lintDebug :app:assembleRelease`.
