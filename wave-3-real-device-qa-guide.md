# Kards Wave 3 — Real-Device Step-by-Step QA Guide

> Target build: `2.0.1-beta` (`versionCode = 50`), `com.impactflowlabs.cardkeeper`
> Scope: Wave 3 (`KARDS-303`, `KARDS-304`, `KARDS-306`, `KARDS-307`, `KARDS-308`, `KARDS-309`, `KARDS-310`) + core capture/security regression on **physical Android hardware**.
> Automated emulator UI tests live in `scripts/run-emulator-ui-tests.sh` (do not run against a physical device — they wipe vault state).
> Companion docs: [PLAY_STORE_CHECKLIST.md](../PLAY_STORE_CHECKLIST.md), [RELEASING.md](../RELEASING.md), [README.md](../README.md).

---

## 0. Test Setup & Preconditions

### Required Devices & Accounts
- **Primary phone:** Modern physical Android device (API 34–36) with NFC, camera, biometric unlock, and Google Play Store.
- **Compatibility phone (recommended):** Older device near `minSdk = 26` (Android 8/9) to verify crypto, CameraX, and notifications.
- **Play Console tester account:** Gmail added to **Setup → License testing** (`RESPOND_NORMALLY`) and to the **Internal testing** / **Beta** tester list.
- **Test fixtures:** Use **synthetic/masked cards and sample barcodes/QR codes only**. Never commit, log, or attach screenshots containing real PII, card numbers, CVVs, or IDs.

### Build Selection
1. **Billing & release verification (recommended):** Install the signed Play-uploaded build (`2.0.1-beta`, R8 minified) from the Internal/Beta opt-in link.
2. **Optional quick debug check (non-billing):**
   - Free tier (default): `./gradlew :app:installDebug`
   - Forced Pro UI check: `./gradlew :app:installDebug -PforcePro=true` (does **not** write an encrypted entitlement into `secure_prefs`; do not use this to verify Play Billing).
3. **Optional logcat PII watch (open in a terminal before starting):**
   ```bash
   adb logcat -c
   adb logcat | grep -iE "CardKeeper|NfcScanDialog|PlayBilling|BillingRepo|Pipeline"
   ```
   Confirm **zero** raw card numbers, CVVs, IDs, names, QR payloads, or purchase tokens appear during the entire session.

---

## 1. Fresh Install, Auth & Upgrade Grandfathering

### 1.1 Fresh Install & Biometric Setup
- [ ] Uninstall any prior build and install from Play Internal/Beta link.
- [ ] Launch **Kards**. Confirm Welcome screen loads cleanly and vault initializes with no crash or migration error.
- [ ] Enable device biometric/PIN lock if prompted; background app for >lock timeout and return → confirm unlock prompt appears.
- [ ] Confirm Android Auto Backup is disabled (`allowBackup="false"` — reinstalling should **not** silently restore vault contents).

### 1.2 Upgrade From `v1.0.7` (Grandfathering — `KARDS-304`)
> Run on a device with `v1.0.7` already populated with **>10 cards** and **multiple enabled region packs** (if available).
- [ ] Upgrade directly over `v1.0.7` (do **not** uninstall).
- [ ] Unlock vault and confirm migration succeeds with all existing cards, images, folders, and tags intact.
- [ ] Open each existing card and edit/save a non-destructive field → **must remain editable** even when total cards ≥ 10.
- [ ] Confirm trying to add a **new** card beyond 10 triggers the Kards Pro paywall (Free tier).
- [ ] Open Region Packs → confirm already-enabled packs remain enabled and usable (grandfathered).

---

## 2. Option A Free vs Pro Limits (`KARDS-304`)

| Capability | Free | Pro (`kards_pro_lifetime`) |
| :--- | :--- | :--- |
| Saved cards (total) | Up to **10** | Unlimited |
| Active region packs | `global` + **1** active regional pack | `global` + all packs |
| Pinned "Active Trip" cards | Up to **4** | Up to **10** |
| Full-item PDF export | Free | Free |
| Selective PDF page/image export | Locked (paywall) | Unlocked |
| `.kards` v2 encrypted export | 1 region per backup | Multi-region selective export |
| `.kards` v2 backup restore/import | **Always free** | **Always free** |
| Core encryption, biometric lock, offline storage | **Always free** | **Always free** |

- [ ] On Free tier with **10** saved cards, tap Add → save an 11th card → confirm **Kards Pro** bottom sheet appears.
- [ ] Confirm existing 10 cards stay viewable and editable.
- [ ] Confirm `global` + 1 regional pack (e.g., `US`) can be enabled on Free; trying to enable a **2nd** regional pack (e.g., `India`) triggers the paywall.
- [ ] Confirm full-item PDF export works on Free; toggling selective page/image PDF export triggers the paywall.
- [ ] Confirm single-region `.kards` export works on Free; selecting **2+ regions** triggers the paywall (`MULTI_REGION_EXPORT`).
- [ ] Confirm **Restore / Import** `.kards` backup works on Free even if the backup contains multiple regions or >10 cards.

---

## 3. Google Play Billing & Offline Entitlement (`KARDS-303`)

### 3.1 Live Pricing & Paywall Copy
- [ ] Open Kards Pro bottom sheet (from Settings or any Free gate).
- [ ] Verify headline matches trigger, subtitle reads **`One-Time Purchase — No Subscription`**, and button reads **`Unlock Kards Pro`**.
- [ ] Confirm live localized price for **`kards_pro_lifetime`** displays (e.g., promo `$6.99` / `₹199` during launch window, or regular PPP price outside promo).
- [ ] Confirm copy mentions only live Wave 3 entitlements (no deferred Wave 3.1 custom templates or Family Profiles).

### 3.2 Purchase Failure & Cancel Paths
- [ ] Tap **`Unlock Kards Pro`** → press Back/Cancel on Play checkout sheet → confirm app returns cleanly to Free state (no crash, no Pro badge).
- [ ] Repeat using **`Test card, always declines`** → confirm error message surfaces cleanly and user stays Free.

### 3.3 Pending Payment Handling (India UPI / Slow Test Card)
- [ ] Trigger checkout with **`Slow test card, approves after a few minutes`** (or real UPI test if applicable).
- [ ] Confirm paywall shows: **`Payment pending — Pro will unlock automatically once Google Play confirms.`**
- [ ] Confirm Pro features remain locked while `PENDING`.
- [ ] Reopen/unlock Kards after Play confirms → confirm Pro unlocks automatically and `acknowledgePurchase()` completes (no auto-refund after 3 days).

### 3.4 Approved Purchase & Instant Unlock
- [ ] Complete purchase with **`Test card, always approves`**.
- [ ] Confirm paywall auto-dismisses, small **`Pro`** badge appears next to **`Kards`** title on Home, and all Option A gates unlock immediately (11th card, 2nd region pack, up to 10 pinned cards, selective PDF export, multi-region export).

### 3.5 Offline Encrypted Cache & Store Unavailable
- [ ] **While Pro:** Force-close app → turn on **Airplane Mode** → cold launch and unlock → confirm Pro stays **unlocked** from the encrypted local cache.
- [ ] **While Free (unpurchased tester account):** Turn on **Airplane Mode** → open Pro bottom sheet → confirm **`Store unavailable. Buying is disabled until Google Play is reachable.`** (or unavailable state), **`Unlock Kards Pro`** button is disabled, and **`Restore Purchases`** remains enabled.
- [ ] Re-enable network → reopen sheet → confirm live pricing returns and **`Unlock Kards Pro`** re-enables.

### 3.6 Reinstall & Restore Purchases
- [ ] Uninstall Kards → reinstall from Play Internal/Beta link.
- [ ] Launch fresh (confirm starts Free before restore if cache wiped).
- [ ] Open Settings or Pro bottom sheet → tap **`Restore Purchases`** → confirm Pro unlocks immediately.

### 3.7 100%-Off Promo Code (Optional, Window: Dec 31, 2026 – Jan 31, 2027)
- [ ] Redeem one test promo code in Play checkout (or `https://play.google.com/redeem?code=...`).
- [ ] Open and unlock Kards immediately (must happen within **3 days** so purchase is acknowledged before Google Play auto-revokes it).
- [ ] Confirm Pro unlocks and persists offline.

---

## 4. Region Pack Preview Catalog (`KARDS-306`)

- [ ] Go to **Settings → Region Packs**.
- [ ] Tap an **inactive** regional pack (e.g., **India Pack** or **US Pack**) to open **`Region Pack Preview`** bottom sheet.
- [ ] Confirm flag emoji, title, **`Version <x> · Included document types and fields`**, capture/scan modes, and field labels render cleanly without clipping.
- [ ] Dismiss the sheet without tapping Enable → confirm pack **remains disabled**.
- [ ] **On Free with 0 regional packs enabled:** Open preview → button reads **`Enable <Name> Pack`** → tap → pack enables and appears in Add sheet.
- [ ] **On Free with 1 regional pack already enabled:** Open preview for a 2nd regional pack → **`Pro`** badge appears in header and button reads **`Unlock with Kards Pro`** → tap → routes to Kards Pro paywall.
- [ ] **On Pro:** Open preview → enables cleanly without paywall.
- [ ] Confirm disabling a pack hides its types from Add sheet while keeping already-saved documents intact.

---

## 5. Pinned "Active Trip" Deck & Quick Actions (`KARDS-307`)

- [ ] Open quick actions sheet on a saved card (long-press / quick-action trigger on Home).
- [ ] Verify conditional rows match card data:
  - **`Copy <label>`** appears when card has a primary number → tap → verify clipboard value matches and snackbar/feedback appears.
  - **`Show Fullscreen Barcode`** appears only when card has a barcode/QR → tap → verify crisp full-screen display suitable for retail scanner.
  - **`Export Encrypted PDF`** appears only when card has exportable images → tap → verify encrypted PDF export dialog opens.
  - **`Pin to Active Trip`** / **`Unpin from Active Trip`** always appears.
- [ ] Pin 4 cards on **Free** → confirm **`Pinned` / `Active Trip`** horizontal strip appears above Home tabs and updates immediately.
- [ ] Attempt to pin a **5th** card on Free → confirm blocked with: **`You can pin up to 4 cards to Active Trip.`**
- [ ] Switch to **Pro** → pin up to 10 cards → attempt **11th** pin → confirm blocked with: **`You can pin up to 10 cards to Active Trip.`**
- [ ] Unpin a card → confirm it disappears from the strip; kill & relaunch app → confirm pin state persists.

---

## 6. Zero-PII FTS5 Search (`KARDS-308`)

- [ ] Open Search from Home.
- [ ] Search by **title**, **issuer**, **folder**, and **tag** → confirm instant results with formatted category badges (e.g., `Credit Card`, `Passport`, `Aadhaar Card`).
- [ ] Toggle category filter chips: **`Finance`**, **`Identity`**, **`Travel`**, **`Rewards`** → confirm filtering matches chip selection.
- [ ] **Zero-PII check:** Search for a saved sensitive value (e.g., exact CVV, full card number, Aadhaar/SSN/PAN number) → confirm **zero** matches are returned from FTS5.
- [ ] Create a new card, rename it, and delete it → confirm search index updates immediately on each action (no stale deleted cards).
- [ ] On an upgraded `v1.0.7` device, confirm older cards created prior to Wave 3 are searchable after FTS rebuild migration.

---

## 7. EMV Contactless NFC Card Reading (`KARDS-310`)

- [ ] **Global non-interference:** While on Home or outside Kards, tap a contactless card/transit card to the back of the phone → confirm Kards does **not** hijack the tap (foreground `enableReaderMode` only).
- [ ] Open **Add/Edit Card** (payment card type) → tap NFC scan button.
- [ ] **NFC disabled:** Turn off NFC in system settings → tap NFC scan → confirm graceful prompt/error (no crash).
- [ ] **NFC enabled:** Hold a contactless payment card flat against the phone's NFC antenna until spinner completes.
- [ ] Confirm card number/expiry populate accurately (and CVV stays blank — not present over EMV).
- [ ] Test quick tap/pull-away → confirm retryable error displays and dialog stays open for a retry.
- [ ] Check logcat → confirm **zero** PAN/expiry/APDU bytes logged.

---

## 8. Camera, Barcode/QR Capture & Permission Fallbacks

### 8.1 Document Photo Capture
- [ ] **Primary:** ML Kit Document Scanner opens, captures front/back, and returns without triggering the biometric lock screen (`isExternalActionActive`).
- [ ] **CameraX Fallback:** Trigger in-app CameraX capture → capture card → confirm crisp crop and no OOM after 5+ consecutive captures.
- [ ] **Gallery Fallback:** Pick a synthetic card image from Gallery (`ActivityResultContracts.GetContent`) → confirm no biometric re-prompt on return and OCR extracts fields cleanly.

### 8.2 QR / Barcode Scanner
- [ ] Live scan standard QR, PDF417, and retail 1D barcode → confirm fast single-shot emission (no duplicate callbacks).
- [ ] Test **pinch-to-zoom**, **zoom preset toggle**, **tap-to-focus**, and **torch toggle**.
- [ ] Test a **dense QR** image (e.g., high-density sample QR) via live camera (ZXing `TRY_HARDER` fallback) and via Gallery picker icon.
- [ ] Verify biometric lock does **not** interrupt returning from Gallery picker.

### 8.3 Permission Denial Flows
- [ ] Deny **Camera** once → confirm recovery UI offers retry / Gallery / manual entry.
- [ ] Permanently deny **Camera** ("Don't ask again") → confirm `CameraUnavailableFallback` / settings recovery works without looping or crashing.
- [ ] Deny **Notifications** (`POST_NOTIFICATIONS`) → confirm app continues normally; expiry reminders degrade cleanly.
- [ ] Deny **NFC** (if restricted by OEM/work profile) → confirm graceful failure message.

---

## 9. Backup, Restore, PDF Export & Deletion

- [ ] **Encrypted PDF (Full — Free):** Export a card with front/back images using a password → open PDF in an external viewer → confirm password prompt and clear pages.
- [ ] **Encrypted PDF (Selective — Pro):** Export only selected page(s)/image(s) on Pro → confirm only chosen pages appear; verify wrong password fails to open PDF.
- [ ] **`.kards` v2 Backup Export:**
  - Single-region export on Free → succeeds.
  - Multi-region export on Free → triggers Pro paywall.
  - Multi-region export on Pro → succeeds.
- [ ] **`.kards` v2 Restore:**
  - Try wrong password → confirm readable error (no crash, existing vault untouched).
  - Restore valid backup on a **Free** device → succeeds (including images, folders, tags, and multiple regions).
  - Verify returning from the Android file picker does **not** trigger a jarring biometric lock interruption.
- [ ] **Card deletion:** Delete a pinned card → confirm removed from Home, Active Trip strip, and Search results immediately.

---

## 10. Release Sign-Off

| Field | Value |
| :--- | :--- |
| Tester / Owner | `TBD` |
| Build (`versionName` / `versionCode`) | `2.0.1-beta` / `50` |
| Track (Internal / Beta) | `TBD` |
| Primary Device (Model / Android API) | `TBD` |
| Secondary / Min-SDK Device | `TBD` |
| Upgrade Tested From `v1.0.7` | `[ ] Pass  [ ] N/A` |
| Logcat Zero-PII Check | `[ ] Pass  [ ] Fail` |
| Play Billing (`kards_pro_lifetime`) | `[ ] Approve  [ ] Pending  [ ] Decline  [ ] Offline  [ ] Restore` |
| Ready to Promote (10% Staged Rollout) | `[ ] Yes  [ ] No (list blockers below)` |

**Blockers / Notes:**
- _None yet._
