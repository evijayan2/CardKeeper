# Kards Play Beta — Billing & Pricing QA Script

> Target build: `2.0.1-beta` (`versionCode = 50`), installed from Google Play **Beta** track (`com.impactflowlabs.cardkeeper`).
> Scope: `KARDS-303` (Play Billing + offline encrypted cache), `KARDS-304` (Option A entitlement gates), `KARDS-306` (Founding Supporter / PPP pricing), `KARDS-309` (sandbox QA).
> Full device QA: [wave-3-real-device-qa-guide.md](wave-3-real-device-qa-guide.md) · Store checklist: [PLAY_STORE_CHECKLIST.md](../PLAY_STORE_CHECKLIST.md).

---

## Pre-Flight

- [x] Phone's active **Google Play Store** account matches a Gmail listed in **Play Console → Setup → License testing** (`RESPOND_NORMALLY`).
- [x] Product **`kards_pro_lifetime`** is **Active** with a **single purchase option** (`PlayBillingGateway` does not pass `offerToken`).
- [x] App was installed from the Play Store Beta opt-in link (not debug `-PforcePro=true`).
- [x] Zero-PII logcat audit completed (`adb logcat`):
  ```bash
  adb logcat -c
  adb logcat | grep -iE "PlayBilling|BillingRepo|Billing"
  ```
  Confirmed **zero** purchase tokens or PII leaked.

---

## Scenario 1 — Live Price & Copy (`KARDS-306`)

- [ ] Open **Settings → Kards Pro** (or hit any Free gate: 2nd regional pack, 11th card, selective PDF, multi-region `.kards` export).
- [ ] Verify headline matches the trigger (e.g. `Unlock more regions with Kards Pro`).
- [ ] Verify subtitle reads: `One-Time Purchase — No Subscription`.
- [ ] Verify price line reads: `<localized price> · one-time purchase`.
  - Launch promo target: US/EU/UK `$6.99 USD` equiv. · India `₹199 INR`
  - Regular PPP target: US/EU/UK `$9.99–$12.99 USD` equiv. · India `₹299–₹499 INR`
- [ ] Verify button reads **`Unlock Kards Pro`** and is enabled.
- [ ] Confirm copy lists only shipped Wave 3 features (no custom templates or Family Profiles).

---

## Scenario 2 — Cancel & Declined Card (`KARDS-303` / `KARDS-309`)

- [ ] Tap **`Unlock Kards Pro`** → confirm Play checkout sheet price matches the paywall price.
- [ ] Press Back to cancel → verify message: **`Purchase canceled.`**, stays Free, button re-enables.
- [ ] Tap **`Unlock Kards Pro`** → select **`Test card, always declines`** → complete checkout.
- [ ] Verify message: **`Purchase could not be completed. Try again.`**, stays Free, no `Pro` badge on Home.

---

## Scenario 3 — Slow / Pending Payment (India UPI Simulation)

- [ ] Tap **`Unlock Kards Pro`** → select **`Slow test card, approves after a few minutes`**.
- [ ] Return to Kards:
  - [ ] Expect message: **`Payment pending — Pro will unlock automatically once Google Play confirms.`**
  - [ ] Verify Pro stays **locked** and **`Unlock Kards Pro`** is disabled while pending.
- [ ] Wait a few minutes until Google Play approves the slow test order.
- [ ] Background and reopen (or cold launch) Kards.
- [ ] Verify automatic unlock, **`Pro`** badge beside **`Kards`** title on Home, and order shows acknowledged in **Play Console → Order management** (not "Pending acknowledgement").

---

## Scenario 4 — Approved Purchase + Option A Gates

> If Scenario 3 already unlocked Pro, run **Scenario 8 (Refund / Revocation)** first to return to Free.

- [ ] Tap **`Unlock Kards Pro`** → select **`Test card, always approves`** → buy.
- [ ] Verify bottom sheet auto-dismisses and **`Pro`** badge appears beside **`Kards`** title on Home.
- [ ] Verify all Option A gates unlock immediately:
  - [ ] Enable a **2nd regional pack** (`US` + `India`).
  - [ ] Save an **11th card** (beyond Free limit of 10).
  - [ ] Pin **5–10 cards** to `Active Trip` (Free cap is 4; 11th pin shows `You can pin up to 10 cards to Active Trip.`).
  - [ ] Toggle **selective page/image PDF export**.
  - [ ] Select **2+ regions** in `.kards` v2 encrypted export.

---

## Scenario 5 — Offline Encrypted Cache (While Pro)

- [ ] Force-close Kards.
- [ ] Turn on **Airplane Mode**.
- [ ] Cold launch and unlock vault.
- [ ] Verify **Pro stays unlocked** indefinitely from the AES-256-GCM encrypted cache and all Pro gates stay open.
- [ ] Turn off Airplane Mode when finished.

---

## Scenario 6 — Offline / Unreachable Store (While Free)

> Run while account is Free (before purchase or after Scenario 8 refund/revocation).

- [ ] Turn on **Airplane Mode** → cold launch and unlock Kards.
- [ ] Open the Kards Pro bottom sheet.
- [ ] Verify behavior:
  - [ ] If price was cached earlier: `<price> · one-time purchase` + **`Store unavailable. Buying is disabled until Google Play is reachable.`**
  - [ ] If price was never fetched: **`Store unavailable`**.
  - [ ] **`Unlock Kards Pro`** button is **disabled**.
  - [ ] **`Restore Purchases`** stays **enabled**.
- [ ] Turn off Airplane Mode → reopen sheet or tap **`Restore Purchases`** → verify live price returns and **`Unlock Kards Pro`** re-enables.

---

## Scenario 7 — Reinstall & Restore Purchases

- [ ] Uninstall Kards → reinstall from Google Play Beta link (`allowBackup="false"`, so cache starts empty).
- [ ] Launch and unlock vault.
- [ ] Open Settings or Pro bottom sheet → tap **`Restore Purchases`**.
- [ ] Verify message **`Kards Pro unlocked.`** (or **`Purchases restored.`** if already cached) and **`Pro`** badge returns.
- [ ] Edge check (if ever purchasing while already owned): expect **`You already own Kards Pro. Use Restore Purchases to activate it.`**

---

## Scenario 8 — Refund / Revocation (Reset Between Loops)

- [ ] Open **Play Console → Order management** → select test order → click **Refund** and check **Remove entitlement**.
- [ ] Wait ~2–5 minutes.
- [ ] Force-close and reopen Kards **online**.
- [ ] Verify online `reconcile()` revokes cached Pro: **`Pro`** badge disappears and Option A gates re-lock.
- [ ] Verify existing cards and already-enabled packs stay **viewable and editable** (never deleted).

---

## Scenario 9 — Founding Supporter Temp Price Edit (`KARDS-306`, Option 1)

- [ ] Record current regular per-country prices before editing.
- [ ] In **Play Console → Monetize with Play → Products → One-time products → `kards_pro_lifetime`**, edit the **existing single purchase option** price (US/EU/UK `$6.99` equiv. · India `₹199`).
- [ ] Wait for Play propagation, force-close & reopen Kards → confirm updated localized price displays in both the Kards paywall and Play checkout sheet.
- [ ] Record Promo Start Date, Scheduled Revert Date (+30 days), and Owner in [PLAY_STORE_CHECKLIST.md](../PLAY_STORE_CHECKLIST.md#L56-L66).
- [ ] Set a Day 30 calendar reminder to revert back to regular PPP pricing.

---

## Scenario 10 — 100%-Off Promo Code (Dec 31, 2026 – Jan 31, 2027)

- [ ] Redeem one test promo code via Play checkout (**Redeem code**) or `https://play.google.com/redeem?code=CODE`.
- [ ] Open and unlock Kards within **3 days** so `reconcile()` calls `acknowledgePurchase()` before Google Play auto-revokes it.
- [ ] Confirm Pro unlocks, order is acknowledged, and Pro persists offline in Airplane Mode.

---

## Sign-Off

| Field | Value |
| :--- | :--- |
| Tester / Owner | Vijay (real device, Play Beta track) |
| Build (`versionName` / `versionCode`) | `2.0.1-beta` / `50` |
| Device / Android API | Physical Android device (exact model/API not recorded) |
| License Tester Account | Active (`RESPOND_NORMALLY`) |
| Country / Currency Observed | `TBD` |
| Scenario 1 (Price & Copy) | `[x] Pass  [ ] Fail` |
| Scenario 2 (Cancel / Decline) | `[ ] Pass  [x] Fail` — Cancel passed (`Purchase canceled.`, button stayed enabled). `Test card, always declines` returned `ProxyBillingActivity` `responseCode: 3` (`BILLING_UNAVAILABLE`), locking Buy disabled with duplicate `Store unavailable` messages (patched locally; verify in next Beta). |
| Scenario 3 (Pending / UPI) | `[x] Pass  [ ] Fail` |
| Scenario 4 (Approve + Option A) | `[x] Pass  [ ] Fail` — 2nd regional pack, selective PDF export, 10 pinned Active Trip (11th blocked), and multi-region `.kards` export all verified. |
| Scenario 5 (Offline Pro Cache) | `[x] Pass  [ ] Fail` |
| Scenario 6 (Offline Free State) | `[x] Pass*` — `Store unavailable` + disabled Buy + enabled Restore confirmed; Quick Settings network restore required manual `Restore Purchases` (auto-`reconcile()` on sheet/Settings open patched locally). |
| Scenario 7 (Reinstall / Restore) | `[x] Pass  [ ] Fail` — Silent `reconcile()` on unlock auto-restored `Pro` badge immediately after reinstall. |
| Scenario 8 (Refund / Revoke) | `[x] Pass  [ ] Fail` — `Pro` badge cleared on online reopen after Play Console Refund + Remove entitlement. |
| Scenario 9 (Temp Price Edit) | `[ ] Pass  [x] Fail` — Play checkout showed `$6.99` US promo while UI showed `$9.99` (`oneTimePurchaseOfferDetails` returned legacy baseline before `oneTimePurchaseOfferDetailsList`). Patched locally in `PlayBillingGateway.kt`; verify in next Beta. |
| Scenario 10 (Promo Code 3-Day Ack) | `[ ] Pass  [x] N/A` (window: Dec 31, 2026 – Jan 31, 2027) |
| Logcat Zero-PII Check | `[x] Pass  [ ] Fail` — FTS5 zero-PII search passed; `adb logcat` audit confirmed no data leaks/tokens. |

**Blockers / Notes:**
- **Fixed locally (pending new Beta upload + re-verify):**
  - `BillingRepository.kt`: `handlePurchaseUpdate` keeps `storeAvailable = true` & `buyReady = true` on `STORE_UNAVAILABLE` (`responseCode: 3` from declined checkout) and reports `"Purchase could not be completed. Try again."`.
  - `ProUpgradeBottomSheet.kt` & `SettingsComponents.kt`: hide duplicate `"Store unavailable..."` helper line when `proState.message != null`.
  - `CardKeeperNavGraph.kt` & `SettingsRoute.kt`: call `billingRepository.reconcile()` on open to recover automatically after Airplane Mode.
  - `PlayBillingGateway.kt`: debug-only (`BuildConfig.DEBUG`) `responseCode` / offer-count logging (zero tokens/PII); prefer lowest-price entry in `oneTimePurchaseOfferDetailsList` over legacy `oneTimePurchaseOfferDetails` and pass its non-blank `offerToken` to `launchBillingFlow` so displayed price matches Play checkout (`$6.99` promo vs `$9.99` baseline).
  - `ViewDocumentRoute.kt`: Option A fix — request `ExportLocationProvider.LOCATION_PERMISSIONS` via `RequestMultiplePermissions` before opening `BiometricPrompt` / `ItemShareUtils.shareSelectedImagesAsPdf(...)` (first regular PDF export previously skipped the permission prompt and showed `"Location unavailable; exporting without location metadata."`).
- **Verification:** `:shared:test`, full `:app:testDebugUnitTest` (with updated `BillingRepositoryTest.kt`), and `:app:lintDebug` all passed (`BUILD SUCCESSFUL`).
