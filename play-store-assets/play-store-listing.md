# Kards — Google Play Store Listing Copy

Ready-to-paste copy for Google Play Console (`com.impactflowlabs.cardkeeper`), verified against Play Console character limits.

---

## App Title (max 30 characters)

```text
Kards: Private Card & ID Vault
```

*(30 characters)*

**Alternatives:**
- `Kards — Encrypted Card Vault` (28 chars)
- `Kards: Offline Document Vault` (29 chars)

---

## Short Description (max 80 characters)

```text
Offline encrypted vault for cards, IDs, passports & insurance. Zero cloud.
```

*(74 characters)*

**Alternatives:**
- `Store credit cards, IDs, passports & rewards privately. 100% offline.` (69 chars)
- `Hardware-encrypted local vault for cards, IDs & passports. No accounts.` (71 chars)

---

## Full Description (max 4,000 characters)

```text
Kards is a calm, offline-first digital vault for the cards and documents you rely on every day — credit and debit cards, bank accounts, government IDs, passports, insurance cards, and rewards cards — stored strictly on your device with hardware-backed encryption.

No accounts. No cloud servers. No ads. No tracking. Your sensitive records never leave your phone.

BUILT FOR PRIVACY
• Hardware-backed encryption: Your vault database is encrypted at rest with SQLCipher (AES-256) using keys protected by the Android Keystore.
• Biometric & credential lock: Unlock with fingerprint, face, or device PIN/pattern, with configurable auto-lock timeouts (immediately on background, 1, 5, or 15 minutes).
• Masked by default: Card numbers, CVVs, account numbers, and ID identifiers stay hidden until you explicitly tap Reveal or Copy — and automatically re-mask when you leave the screen.
• Screen protection: Prevents screenshots and recent-apps previews from exposing vault contents.
• Zero-account design: Use every core feature offline without signing up or sharing an email address.

ORGANIZED IN 4 CLEAR CATEGORIES
• Finance — Credit cards, debit cards, and bank accounts (routing, SWIFT, IFSC, wire details, and card expiry tracking).
• Identity — Driver licenses, US Green Cards, Aadhaar cards, PAN cards, voter IDs, and Health & Insurance cards (medical, dental, and vision).
• Travel — Passports (with multi-page visa and stamp photo attachments) and travel records, ready even with zero signal.
• Rewards — Loyalty cards, gift cards, library cards, and custom card types with barcode and QR storage.

FAST ON-DEVICE SCANNING
• Credit & debit card OCR: Quickly capture card details right on your device.
• Passport & Green Card MRZ scanner: Read Machine Readable Zones accurately without uploading photos.
• Barcode & QR scanning: Scan PDF417 barcodes on driver licenses, secure Aadhaar QR codes, and retail loyalty barcodes.
• Gallery fallback: Import photos directly from your device whenever camera access is unavailable or inconvenient.

STAY AHEAD OF EXPIRATIONS
• Built-in Expirations & Renewals dashboard highlights expired, expiring soon (within 30 days), and upcoming renewals.
• Customizable local reminders (default 30, 7, and 1 day before expiry) so passports, IDs, and cards never catch you off guard.

INSTANT SEARCH & REGION FILTERING
• Search across cardholders, issuers, document types, and categories in one tap.
• Filter by region pack (such as US or India), folder, or tag to keep multi-country documents effortless to navigate.

ENCRYPTED BACKUP & RESTORE
• Export your vault and document images into a password-protected AES-256-GCM encrypted backup archive whenever you choose.
• Restore smoothly onto a new phone — you hold the password and full control of your files. (Android system cloud backup is disabled to protect your data.)

CUSTOMIZABLE & CLEAN
• First-class Light, Dark, and System Default themes.
• Multi-photo viewer with smooth swipe and zoom for front, back, and passport visa pages.
• Flexible date formats and custom card types for anything else you want to keep safe.

Note on network access: Kards works offline for all vault storage, scanning, and reminders. Optional network access is used solely to fetch static UI/region assets (such as issuer logos or certificates) and never uploads your stored cards or document contents.

Support: hello@impactflowlabs.com
Privacy Policy: https://www.impactflowlabs.com/kards/privacy-policy
Terms of Use: https://www.impactflowlabs.com/kards/terms
```

---

## Release Notes / What's New (`v1.0.9` — max 500 characters)

```text
• Smoother photo viewer with swipe and previous/next controls scoped to each document
• Passport exports now include stored visa and stamping pages
• Region Pack improvements for multi-country IDs and filters
• Declarative on-device OCR scanning enhancements and UI polish
• Security, auto-lock, and stability improvements
```

*(Check your final `v1.0.9` git diff before publishing and tweak bullets as needed.)*

---

## Store Metadata

| Field | Value |
| :--- | :--- |
| **App Category** | Productivity *(secondary suggestion: Finance or Tools)* |
| **Tags** | `Tools`, `Barcode scanner`, `Privacy & security`, `Productivity` *(optional 5th: `Loyalty program` if listed)* |
| **Contains Ads** | No |
| **Support Email** | `hello@impactflowlabs.com` |
| **Privacy Policy** | `https://www.impactflowlabs.com/kards/privacy-policy` |
| **Terms URL** | `https://www.impactflowlabs.com/kards/terms` |
| **Third-Party Notices** | `https://www.impactflowlabs.com/kards/licenses` |
| **Feature Graphic** | [kards-feature-graphic.png](file:///C:/dev/CardKeeper/play-store-assets/kards-feature-graphic.png) (`1024×500`) |

---

## Phone Screenshots (`1080×1920`, 9:16 PNG)

Google Play allows up to **8 phone screenshots** per device type. Pick your favorite 8 of the 9 generated files below (unframed raw device renders are saved in `screenshots/raw/`):

1. `screenshots/01-finance-vault.png` — *All your cards. One private vault.*
2. `screenshots/02-card-detail-masked.png` — *Masked numbers. One-tap reveal & copy.*
3. `screenshots/03-identity-insurance.png` — *IDs & insurance, organized by region.*
4. `screenshots/04-scan-and-add.png` — *Scan any card. Add in seconds.*
5. `screenshots/05-travel-passports.png` — *Passports & visas, ready offline.*
6. `screenshots/06-expirations-renewals.png` — *Never miss a renewal deadline.*
7. `screenshots/07-smart-search.png` — *Find any document in a single tap.*
8. `screenshots/08-private-by-design.png` — *100% offline. Hardware-encrypted.*
9. `screenshots/09-rewards-barcode.png` — *Scan & save at any checkout.* (Rewards Card detail with real Code-128C barcode — great swap for slide 6, 7, or 8!)

---

## Quick Pre-Upload Review Notes

- **Synthetic data only:** All screenshots use the fictional persona **Maya Patel** and masked synthetic identifiers — zero real PII.
- **Brand/trademark note:** Screenshots contain plain-text issuer names (`Chase`, `American Express`, `Citi`, `HDFC Bank`, `BlueCross BlueShield`, `Starbucks`) and no third-party logo files. If Play review ever questions brand names in screenshots (especially `VISA` text on slide 2), swap those to generic names such as `Horizon Bank` / `Apex Reserve` / `SIGNATURE`.
- **UI polish noticed while capturing:** In Dark Mode, the Home `FloatingActionButton` (`+`) and selected `FilterChip` background currently inherit Material 3's default baseline purple (`primaryContainer` / `secondaryContainer`), because `DarkColorScheme` in [Theme.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Theme.kt) doesn't override those two slots yet. Setting them to slate/emerald tokens in a follow-up PR will make the live app match `DESIGN.md` and the feature graphic even more closely.
