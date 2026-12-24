# Releasing Kards to Google Play Store

This document outlines the step-by-step process for releasing a new version of Kards (`com.impactflowlabs.cardkeeper`) to the Google Play Store and GitHub Releases.

---

## 1. Release Overview

- **App ID**: `com.impactflowlabs.cardkeeper`
- **Build Configurations**: Defined in [`app/build.gradle.kts`](app/build.gradle.kts) (`versionCode` & `versionName`).
- **Target Tracks**:
  - **Internal Testing**: Automated via GitHub Actions on git tag push.
  - **Production / Open / Closed**: Manual promotion in Google Play Console after internal testing pass.

---

## 2. Option A: Automated Release via GitHub Actions (Recommended)

The project includes an automated release pipeline in [`.github/workflows/release.yml`](.github/workflows/release.yml).

### Step-by-Step Instructions:

1. **Verify `app/build.gradle.kts`**:
   Ensure `versionCode` and `versionName` match the target release version (e.g., `versionCode = 35`, `versionName = "1.0.7"`).

2. **Tag the Release and Push**:
   Create and push the version tag to GitHub:
   ```bash
   git tag -a v1.0.7 -m "Release v1.0.7"
   git push origin v1.0.7
   ```
   *(Alternatively, trigger the **Release** workflow manually from GitHub Actions on the `main` branch).*

3. **Automated Pipeline Execution**:
   The GitHub Actions workflow will automatically:
   - Run unit tests (`./gradlew test`).
   - Build the release App Bundle (`./gradlew bundleRelease`).
   - Sign the AAB with `SIGNING_KEY` secrets.
   - Generate release notes and create a GitHub Release (`v1.0.7`).
   - Upload the signed AAB directly to **Google Play Internal Testing**.
   - Bump `versionCode` and `versionName` automatically on `main` branch post-build.

4. **Promote to Production in Google Play Console**:
   - Log into [Google Play Console](https://play.google.com/console).
   - Select **Kards** $\rightarrow$ **Testing > Internal testing**.
   - Review the newly uploaded build (`v1.0.7`).
   - Click **Promote release** $\rightarrow$ **Production**.
   - Review release notes, click **Save**, and **Start rollout to Production**.

---

## 3. Option B: Manual Build & Upload

If building or publishing manually outside CI/CD:

### Step 1: Pre-Release Verification
Run local unit tests and lint checks:
```bash
CI=true ./gradlew :app:testDebugUnitTest :shared:test :app:lintDebug
```

### Step 2: Build Signed App Bundle (AAB)
- **Command Line**:
  ```bash
  CI=true ./gradlew :app:bundleRelease
  ```
  Sign the generated bundle at `app/build/outputs/bundle/release/app-release.aab` using your keystore and `apksigner`.
- **Android Studio**:
  Navigate to **Build > Generate Signed Bundle / APK...** $\rightarrow$ **Android App Bundle** $\rightarrow$ select your release keystore and alias $\rightarrow$ select `release` build variant.

### Step 3: Upload to Google Play Console
1. Log into [Google Play Console](https://play.google.com/console).
2. Select **Kards** $\rightarrow$ **Release > Production** (or **Internal testing** first).
3. Click **Create new release** and upload `app-release.aab`.
4. Enter release notes and complete the release rollout.

### Step 4: Post-Release Version Bump
Update [`app/build.gradle.kts`](app/build.gradle.kts) for future development:
```kotlin
versionCode = 36
versionName = "1.0.8"
```
Commit and push:
```bash
git commit -am "chore: bump version to 1.0.8 [skip ci]"
git push origin main
```

---

## 4. Pre-Release Quality & Policy Checklist

Refer to [`PLAY_STORE_CHECKLIST.md`](PLAY_STORE_CHECKLIST.md) before publishing for complete compliance verification (Data Safety declarations, Store graphics, permissions, and policy checks).
