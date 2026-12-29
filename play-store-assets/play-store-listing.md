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
Kards is a calm, offline-first digital vault for credit/debit cards, bank accounts, IDs, passports, insurance, and rewards cards — stored strictly on your device with hardware-backed encryption.

No accounts. No cloud servers. No ads. No tracking. Your records never leave your phone.

BUILT FOR PRIVACY
• Hardware-backed encryption: SQLCipher (AES-256) with keys protected by the Android Keystore.
• Biometric & credential lock: Fingerprint, face, or device PIN/pattern with auto-lock timeouts (immediately, 1, 5, or 15 min).
• Masked by default: Sensitive numbers and CVVs stay hidden until you tap Reveal or Copy, and re-mask when you leave.
• Screen protection: Blocks screenshots and recent-apps previews.
• Zero-account design: Use core features offline without signing up or sharing an email.

4 CLEAR CATEGORIES
• Finance — Credit/debit cards and bank accounts (routing, SWIFT, IFSC, wire details, expiry tracking).
• Identity — Driver licenses, US Green Cards, Aadhaar, PAN, voter IDs, and Health/Insurance cards.
• Travel — Passports (with multi-page visa/stamp attachments) and travel records, ready offline.
• Rewards — Loyalty, gift, and library cards with barcode and QR storage.

FAST ON-DEVICE SCANNING
• Card OCR: Capture credit/debit card details on your device.
• MRZ scanner: Read Passport and Green Card MRZs without uploading photos.
• Barcode & QR: Scan driver license PDF417 barcodes, secure Aadhaar QRs, and retail barcodes.
• Gallery fallback: Import photos directly from your device.

EXPIRATIONS & SEARCH
• Expirations & Renewals dashboard highlights expired, expiring soon, and upcoming renewals.
• Local reminders (default 30, 7, and 1 day before expiry).
• Zero-PII search across cardholders, issuers, types, folders, and tags — sensitive numbers are never indexed.

ENCRYPTED BACKUP & RESTORE
• Export vault data and images into a password-protected AES-256-GCM encrypted backup archive.
• Restore smoothly onto a new phone — you hold the password. (Android system backup is disabled.)

FREE FOREVER VS. OPTIONAL KARDS PRO (ONE-TIME)
Security, SQLCipher encryption, biometric lock, offline storage, clipboard auto-clear, full-item password-protected PDF export, single-region offboarding backups, and all restores are free forever.
Optional Kards Pro (one-time Google Play purchase, no subscription) adds:
• Unlimited saved cards (Free = 10; existing users with more keep full access)
• Multiple concurrent region packs (Free = Global + 1)
• Up to 10 pinned Active Trip cards (Free = 4)
• Selective PDF image/page export
• Multi-region selective .kards backup export

CLEAN & FLEXIBLE
• Light, Dark, and System Default themes.
• Multi-photo viewer with swipe and zoom for front, back, and passport visa pages.
• Locale-aware date formats.

Network note: All vault storage, scanning, and reminders work offline. Optional network access is used only for static UI/verification assets (e.g., issuer logos/certs) and Google Play Billing verification — never to upload vault contents.

Support: hello@impactflowlabs.com
Privacy Policy: https://www.impactflowlabs.com/kards/privacy-policy
Terms of Use: https://www.impactflowlabs.com/kards/terms
```

---

## Release Notes / What's New (`v2.0.1-beta` / Wave 3 — max 500 characters)

```text
• Faster, zero-PII offline search across titles, issuers, folders, and tags
• Pinned Active Trip deck and 1-tap card quick actions (copy, barcode, encrypted PDF)
• Preview-before-you-pay Region Pack catalog for Global, US, and India packs
• Optional EMV contactless NFC card reading (100% on-device)
• Optional Kards Pro one-time unlock via Google Play (no subscription); all core security and restores remain free
```

*(Check your final `v2.0.x` git diff before publishing and tweak bullets as needed.)*

---

## Store Metadata

| Field | Value |
| :--- | :--- |
| **App Category** | Productivity *(secondary suggestion: Finance or Tools)* |
| **Tags** | `Tools`, `Barcode scanner`, `Privacy & security`, `Productivity` *(optional 5th: `Loyalty program` if listed)* |
| **Contains Ads** | No |
| **In-App Purchases** | Yes — `kards_pro_lifetime` (optional one-time unlock; no subscription) |
| **Support Email** | `hello@impactflowlabs.com` |
| **Privacy Policy** | `https://www.impactflowlabs.com/kards/privacy-policy` |
| **Terms URL** | `https://www.impactflowlabs.com/kards/terms` |
| **Third-Party Notices** | `https://www.impactflowlabs.com/kards/licenses` |
| **Feature Graphic** | [kards-feature-graphic.png](file:///C:/dev/CardKeeper/play-store-assets/kards-feature-graphic.png) (`1024×500`) |

---

## Phone Screenshots (`1080×1920`, 9:16 PNG)

Eight phone screenshots (`1080×1920`, 9:16 PNG) captured from the **real Compose app** on the `Pixel_9` emulator with synthetic demo data (unframed `1080×2424` device renders are saved in `screenshots/raw/`):

1. `screenshots/01-finance-vault.png` — *All your cards. One private vault.* (Home Finance: Pinned / Active Trip strip, expiring-soon banner, region/folder filters, collapsible Health Insurance & Credit Cards groups)
2. `screenshots/02-card-detail-masked.png` — *Masked numbers. One-tap reveal & copy.* (Card detail with identity heading, quiet type subtitle, masked PAN/CVV)
3. `screenshots/03-identity-grouped.png` — *IDs & licenses, grouped by region.* (Aadhaar and US/India Driver's Licenses grouped with region badges)
4. `screenshots/04-scan-and-add.png` — *Scan any card. Add in seconds.* (Add sheet: Scan Document + Global / IN / US region pack filters)
5. `screenshots/05-travel-passports.png` — *Passports & travel docs, ready offline.* (Global Entry, Green Card (PR) and Passports grouped)
6. `screenshots/06-expirations-renewals.png` — *Never miss a renewal deadline.* (Expirations & Renewals dashboard with Expired / Soon / Later badges, driven by the 40 / 11 / 1-day reminders)
7. `screenshots/07-smart-search.png` — *Find any document in a single tap.* (Zero-PII metadata/tag search results across categories)
8. `screenshots/08-rewards-barcode.png` — *Scan & save at any checkout.* (Rewards Card detail with rendered Code-128 barcode)

---

## Promo Video

- `kards-promo.mp4` — **52 s**, `1080×1920` (9:16 portrait), 30 fps, H.264 video + AAC stereo voiceover (48 kHz), ~3.7 MB.
- Structure: Kards logo intro card → the same 8 real-app feature scenes as the screenshots (phone slide-in + headline fade, 0.45 s crossfades) → "Encrypted. Offline. Yours." outro card. Scene lengths are timed to the narration.
- Voiceover: AI narration (`en-US-AriaNeural`, 48 kHz stereo, −16 LUFS target) walking through the app and each screen:

| Scene | Narration |
| :--- | :--- |
| Intro | *"Meet Kards, the private, encrypted vault for your cards, IDs, and passports."* |
| 01 Home | *"Everything in one place. Pinned cards, grouped sections, and alerts before anything expires."* |
| 02 Card detail | *"Numbers stay masked by default. Tap to reveal or copy, and they hide again when you leave."* |
| 03 Identity | *"Store IDs and licenses from the US and India, grouped by region."* |
| 04 Scan & add | *"Add any card or document in seconds with on-device scanning."* |
| 05 Travel | *"Passports and travel documents, ready offline."* |
| 06 Expirations | *"The expirations dashboard keeps renewals in view, with reminders you control."* |
| 07 Search | *"Find any document in a tap. Search never touches sensitive numbers."* |
| 08 Rewards | *"Keep loyalty cards and scannable barcodes ready at checkout."* |
| Outro | *"No accounts, no cloud, no tracking. Kards — encrypted, offline, yours."* |

- Google Play does **not** accept direct video uploads; host the MP4 on YouTube and paste the URL under Play Console → Store listing → Videos. (YouTube Shorts works for 9:16.)

---

## Quick Pre-Upload Review Notes

- **Synthetic data only:** All screenshots are real Compose renders seeded through instrumentation with the fictional persona **Maya Patel** and masked synthetic identifiers — zero real PII.
- **Real-app capture:** `PlayStoreScreenshotTest` clears `FLAG_SECURE` only for the instrumentation run so the listing can capture the genuine UI; release builds keep screen protection enabled.
- **Brand/trademark note:** Screenshots contain plain-text issuer names (`Chase`, `American Express`, `Citi`, `HDFC Bank`, `BlueCross BlueShield`, `Starbucks`) and no third-party logo files. If Play review ever questions brand names in screenshots (especially `VISA` text on slide 2), swap those to generic names such as `Horizon Bank` / `Apex Reserve` / `SIGNATURE`.
- **UI polish noticed while capturing:** In Dark Mode, the Home `FloatingActionButton` (`+`) and selected `FilterChip` background currently inherit Material 3's default baseline purple (`primaryContainer` / `secondaryContainer`), because `DarkColorScheme` in [Theme.kt](file:///C:/dev/CardKeeper/shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Theme.kt) doesn't override those two slots yet. Setting them to slate/emerald tokens in a follow-up PR will make the live app match `DESIGN.md` and the feature graphic even more closely.
