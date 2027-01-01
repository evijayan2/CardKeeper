# Upload Photos & PDFs — Design Plan (Future Work)

> **Status:** Plan only. Not implemented. No app code changed.
> **Mockup:** [`upload-documents-mockup.html`](upload-documents-mockup.html) (open in any browser).
> **Scope:** Every item type (all Region Pack types and custom cards).

## 1. Goal

Let the user add an item by uploading files instead of using the camera:

- Upload a **front photo** and a **back photo**, or
- Upload **one PDF** that has both sides (for example, a scanned driving licence PDF).

OCR runs the existing JSON pipeline and fills empty fields. The user edits and saves as usual.

## 2. What the code does today

| Area | File | Current behaviour |
| --- | --- | --- |
| Add/Edit screen | `app/src/main/java/com/impactflowlabs/cardkeeper/ui/document/DynamicAddDocumentRoute.kt` | One shared route for all types (`qualifiedTypeId`). Title `Add <type>`, top-bar `Save`, bottom `Save <type>`. |
| Form UI | `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/document/DynamicDocumentForm.kt` | `CardKeeperScanButtons` (Scan Front / Scan Back), Organization card, outlined fields, extra pages block, Save button. |
| Scan buttons | `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/common/CardKeeperScanButtons.kt` | Two equal buttons with camera icon. Captured state uses `primaryContainer`. |
| Capture | `app/src/main/java/com/impactflowlabs/cardkeeper/ui/document/DynamicAddDocumentCapture.kt` | ML Kit scanner → in-app camera → gallery pick (`GetContent("image/*")`) only from the camera fallback screen. `processCapturedBitmap` saves the image and runs OCR. There is **no upload button on the form**. |
| OCR | `app/src/main/java/com/impactflowlabs/cardkeeper/scanning/DynamicDocumentScanner.kt` | `scan(typeId, bitmap)` runs one bitmap and **resets `ExtractionContext` each call**. |
| Merge rule | `DynamicAddDocumentCapture.kt` | Fills only empty fields (first value wins). |
| Theme | `shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/ui/theme/Color.kt` | Slate `#F8FAFC`, navy primary `#1E3A8A`, emerald accent `#047857`, light-blue captured state. |
| PDF export | `app/src/main/java/com/impactflowlabs/cardkeeper/util/PdfExportManager.kt` | PDFBox (`tom_roush`) is already a dependency. |

### Item type inventory (31 bundled types)

- **28 types have `extractions`** in `app/src/main/assets/packs/<pack>/<type>.json`. Upload + OCR will fill fields with no JSON change.
- **3 types need extractions added** (data-only work, no Kotlin branches):
  - `us/drivers_license` — no `extractions`; relies on PDF417 barcode only.
  - `us/green_card` — no `extractions`.
  - `in/epfo_uan_card` — only 1 field has rules.
- **12 types have no back side** in pack JSON (`passport`, `pan`, `credit_card`, `debit_card`, `aadhaar`, `voter_id`, `oci`, `fastag`, `us/drivers_license`, `us/green_card`, `cheque`, …). Hide back-only actions for these.
- Types with `supportsExtraPages` (for example `passport`, `custom:card`) can accept more PDF pages.

## 3. UX design (see mockup)

Mockup shows three phone screens:

1. **Empty form:** the two existing scan buttons become tappable tiles (`Scan Front`, `Scan Back`). Below them, one full-width outlined action: **"Upload PDF with both sides"**. All other UI is unchanged.
2. **Tap a tile → bottom sheet with three choices:** Scan with camera · Choose a photo · Upload a PDF. The PDF choice is hidden for the back tile. For a type with no back side, the back tile is hidden.
3. **After upload:** tiles show `Front Captured` / `Back Captured` with the source (`page 1 of PDF`), a PDF chip shows `📎 name.pdf · size · tap to view`, OCR fields fill, and a snackbar shows `Extracted N field(s)`.

Rules:

- Keep the button count low: capture methods live in the sheet; the form shows only the two tiles and one PDF action.
- Text uses existing English strings where possible. New strings needed: sheet title, "Choose a photo", "Upload a PDF", PDF description, PDF chip, field-count message, error messages. Add them to `values/`, `values-hi/`, `values-ta/` (app or shared as fits).
- Use the real theme tokens and Material 3 widgets (bottom sheet, outlined button, filled card, snackbar).

## 4. Behaviour

### Photos
- Front/back upload saves the picked image encrypted to the correct slot, same as a camera scan.
- OCR fills only empty fields. Never overwrite a field the user typed.
- Set `isExternalActionActive = true` before every external picker (AGENTS.md §3.4).

### PDF
- Picker: `ActivityResultContracts.OpenDocument(arrayOf("application/pdf"))`.
- Limits: 50 MB, 20 pages. Reject broken or oversized files with a clear message.
- Render pages to bitmaps **in memory** (PDFBox in-memory bytes), max side ~2000 px, recycle after use. No plaintext temp files.
- Page mapping: page 1 → front, page 2 → back (if type has back), remaining pages → extra pages when the type supports them; otherwise ignore with a message.
- Keep the original PDF encrypted as an attachment so the user can view it later. On the form, tapping the PDF chip opens the viewer.

### Shared OCR session across images
- Replace per-image scanning with `scanPages(typeId, images)`: one `ExtractionContext` for all images of the item (AGENTS.md §3.3).
- When the user adds a second side, re-run the pipeline on both images together. Cross-side rules (for example CVV against card number) then work even if the back is uploaded first.
- This one method serves both photo upload and PDF upload.

## 5. Data and storage changes

Reuse `document_records` and existing image refs so backup and export stay compatible.

- Add `attachmentMimeType` column to `document_records` (next free `.sqm` at merge time; last is `37.sqm`).
- New table `document_attachments`: `id`, `documentId`, `pageIndex`, `kind` (`image|pdf|pdf_page`), `mimeType`, `encryptedFileRef`, `sizeBytes`.
- PDF is stored as one encrypted blob plus encrypted page thumbnails. Photos stay in `frontImageRef` / `backImageRef` / `extraImageRefsJson`.
- FTS5 search covers metadata only in v1 (title, folder, tags, type). No PDF text search in v1.
- Add a `document` type in the `global` pack (`supportedScans: ["photo","pdf"]`) for standalone PDFs filed as a document item.
- Free cap: uploaded documents count toward the Free cap of 10 saved items (confirm).

## 6. Order of work (future tickets)

1. **Upload UI + pickers (photos)** — tiles open the sheet; upload to FRONT/BACK; reuse `processCapturedBitmap`. All types at once.
2. **Shared OCR session** — `scanPages` with one context, re-run on both sides.
3. **PDF import** — render in memory, page mapping, attachment storage, PDF viewer.
4. **Pack JSON extractions** — add rules for `us/drivers_license` (recommend PDF417 decode via existing AAMVA parser, option A: regex on printed text), `us/green_card`, `in/epfo_uan_card`.
5. **Backup v2 + PDF export** support for attachments.
6. **Tests, emulator check, README and `distribution/whatsnew/whatsnew-en-US` (≤ 500 chars).**

## 7. Tests to add

- Unit (JUnit 5 + MockK + Truth): front then back fills fields once; typed value is kept; cross-side rule works when back is uploaded first; PDF page mapping; type without back side; type without extractions; PDF size/page limits; malformed PDF; no plaintext temp files.
- Schema test: every bundled type has `extractions` or is on an allowlist.
- Emulator UI: upload two gallery photos for one type; upload a PDF for one type; check fields and saved record.

## 8. Open questions

1. For a type with no back side (for example Passport), should a second uploaded page still save as an extra page? (Suggested: yes for PDFs.)
2. Are the 3 missing OCR rule sets in scope with this feature? (Suggested: yes, otherwise upload fills no fields for those items.)
3. Does the original PDF count toward the Free cap of 10 saved items? (Suggested: yes.)
4. Ticket IDs and wave for the future work.
