# Google Play Store Release Checklist

> For step-by-step instructions on executing automated and manual releases, see [RELEASING.md](RELEASING.md).

## GitHub Actions upload setup

- [ ] Upload the first app bundle manually in Play Console so the app is initialized for API uploads
- [ ] Enable the Google Play Android Developer API and grant a service account release access in Play Console
- [ ] Add the service account JSON as the GitHub Actions secret `PLAY_STORE_SERVICE_ACCOUNT_JSON`
- [ ] Confirm internal testers and their tester list are configured in Play Console
- [ ] Push a `v*` tag to build, sign, and upload the bundle to the Internal testing track

## Version and build

- [ ] Set the intended `versionName` before tagging a release (currently `2.0.1-beta`)
- [ ] Increase `versionCode` for every Play upload
- [ ] Verify the uploaded bundle appears in Play Console Internal testing
- [ ] Test an uploaded bundle through Play Console Internal testing
- [ ] Verify Play App Signing is enabled and securely store recovery information
- [ ] Complete at least one real-device test pass before promotion

## Required store configuration

- [ ] Privacy policy URL: `https://www.impactflowlabs.com/kards/privacy-policy`
- [ ] Terms URL: `https://www.impactflowlabs.com/kards/terms`
- [ ] Third-party notices URL: `https://www.impactflowlabs.com/kards/licenses`
- [ ] Support email: `hello@impactflowlabs.com`
- [ ] Developer identity and organization information
- [ ] App name, short description, full description, and category
- [ ] 512x512 icon
- [ ] 1024x500 feature graphic
- [ ] At least two quality phone screenshots
- [ ] Content rating questionnaire
- [ ] Target age declaration
- [ ] Ads declaration: select "No"
- [ ] Camera and notification permission declarations
- [ ] Data safety questionnaire
- [ ] Permission access reasons and reviewer instructions

## Kards Pro billing & pricing (`kards_pro_lifetime`)

> Complete these steps in Play Console once a bundle declaring `com.android.vending.BILLING` is uploaded to the Internal or Beta testing track. Do **not** create a second SKU for the launch promo, and do **not** advertise deferred Wave 3.1 features (custom templates or Family Profiles) in Pro or Founding Supporter copy.

- [x] Create and activate the one-time in-app product with product ID **`kards_pro_lifetime`** (must match `KARDS_PRO_SKU` in code)
- [x] Configure per-country PPP regular pricing on `kards_pro_lifetime`:
  - **US / EU / UK:** `$9.99–$12.99 USD` equivalent
  - **India:** `₹299–₹499 INR`
  - Verify other regions follow proportional purchasing-power tiers in Play Console
- [ ] Run the 30-day **Founding Supporter** launch promo using **Option 1: temporary price edit on the existing single purchase option** (do **not** create a second SKU, second purchase option, or separate Offer — `PlayBillingGateway` does not pass `offerToken`):
  1. **Before launch:** Record the regular per-country prices (or confirm they match the PPP table above) so reverting is exact.
  2. **On launch day (Start Date):** In Play Console → **Monetize with Play → Products → One-time products → `kards_pro_lifetime`**, edit the price on the **existing single purchase option**:
     - **US / EU / UK:** `$6.99 USD` equivalent
     - **India:** `₹199 INR`
     - Save changes and wait for Play Store price propagation.
  3. **Verify on a Play-installed build:** Confirm the Kards Pro paywall and Play checkout sheet display the discounted localized price, and update the release notes with start date, scheduled revert date (+30 days), and owner.
  4. **Set a calendar reminder** for **Day 30** (Scheduled Revert Date).
  5. **On Day 30 (Revert Date):** Edit the same purchase option back to the regular PPP prices (`$9.99–$12.99 USD` equiv. / `₹299–₹499 INR`), save, and confirm the paywall reflects the regular price.
  6. **100%-off promo codes (10 created, valid Dec 31, 2026 – Jan 31, 2027):** Send each recipient either their unique code (enter via **Redeem code** in Play checkout) or `https://play.google.com/redeem?code=THEIR_CODE`. Remind them to **open and unlock Kards within 3 days** of redeeming so `reconcileBilling` calls `acknowledgePurchase()` before Google Play auto-revokes it.

| Field | Value |
| :--- | :--- |
| SKU | `kards_pro_lifetime` (single purchase option) |
| 100%-Off Promo Codes Window | `Dec 31, 2026 – Jan 31, 2027` (10 codes) |
| Founding Supporter Price Start Date | `TBD` |
| Scheduled Revert Date (+30 days) | `TBD` |
| Owner | `TBD` |
| Launch Promo Price | US/EU/UK `$6.99 USD` equiv. · India `₹199 INR` |
| Regular Price (revert target) | US/EU/UK `$9.99–$12.99 USD` equiv. · India `₹299–₹499 INR` |
- [ ] Add license-tester Gmail accounts in Play Console (**Setup → License testing**) and set license response to `RESPOND_NORMALLY`
- [ ] Confirm `kards_pro_lifetime` resolves cleanly with live localized pricing on the Internal/Beta testing track (and verify offline fallback shows unavailable state with Buy disabled and Restore enabled)
- [ ] Verify Pro store copy lists only live Wave 3 entitlements: unlimited saved cards (Free = 10), multiple region packs (Free = `global` + 1), selective PDF export, and multi-region selective `.kards` export

## Data safety

Manually verify declarations against the actual installed app and SDK dependencies:

- [ ] Confirm sensitive fields are not uploaded
- [ ] Declare camera and photo collection accurately
- [ ] Declare app-local data and encrypted backup export behavior
- [ ] Declare Google Play Billing purchase processing (purchases processed by Google Play; no card numbers handled by Kards)
- [ ] Declare network asset requests and network providers
- [ ] Confirm no analytics or advertising SDKs
- [ ] Describe data retention and deletion behavior
- [ ] Explain that Android system backup is disabled

## Policy and legal review

- [ ] Replace the draft terms/privacy policy with counsel-reviewed copies if needed
- [ ] Search and clear the "Kards" name and logo for trademark conflicts
- [ ] Verify rights to all icons, including card-network artwork
- [ ] Provide third-party license texts and source notices
- [ ] Verify the UIDAI and Aadhaar references comply with applicable government use rules
- [ ] Verify all branding and screenshots contain only owned or licensed assets

## Release quality

- [ ] Run unit tests
- [ ] Run Android lint
- [ ] Test fresh install, authentication, backup restore, camera, notifications, and data deletion
- [ ] Test on API 26 and current API 36 devices
- [ ] Test denied and permanently denied camera/notification permissions
- [ ] Test release shrinkers by exercising the main flows
