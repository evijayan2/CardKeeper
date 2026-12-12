---
title: 'Kards Redacted App Gallery'
type: feature
ticket: ''
created: '2026-12-12'
status: built
baseline_revision: 214e058fe9a55e9d2c2e300ffa551e0db9d92c95
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** The Kards product page currently shows a synthetic screen instead of the real app. Visitors should see the main vault categories and representative item screens, while the screenshots must not expose the imported personal data.

**Approach:** Replace the synthetic hero image with a manual-only gallery of locally captured, fully redacted app screens. Keep the existing product copy, visual theme, and privacy messaging; animate transitions only when a visitor uses the controls.

## Boundaries & Constraints

**Always:** Capture only from the isolated marketing-demo package. Process screenshots in memory and save only verified sanitized PNGs. Mask all personal text and numbers, system bars, and the complete QR/barcode image region. Restore the temporary Android debug changes and uninstall only the demo package after capture; preserve the original app and encrypted backup.

**Never:** Save, inspect, or publish unredacted screenshots; expose QR/barcode content; weaken screenshot protection in the release build or original package; delete the user's backup; or change unrelated product claims and pages.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| REQ-01 | Capture a requested screen | Demo app displays Finance, Identity, Passports, Rewards, an item detail, or QR/barcode | A local PNG is written only after personal text, numbers, system bars, and any QR/barcode pixels are fully obscured | If the screen or mask bounds are uncertain, do not save that capture |
| REQ-02 | Show gallery | Visitor opens the Kards page | Gallery presents all six sanitized screens with matching captions and useful image descriptions | First sanitized screen remains available if gallery scripting is unavailable |
| REQ-03 | Reduced motion | Visitor has reduced motion enabled | Gallery does not auto-advance or animate; manual controls remain usable | No error expected |

</frozen-after-approval>

## Code Map

- `C:\dev\impactflowlabs-website\kards\index.html` -- Existing hero figure uses `kards-app-home.png`; keep the page copy, layout, and scoped styling, replacing the image with an accessible gallery.
- `C:\dev\impactflowlabs-website\kards\kards-tab-finance.png` -- Existing sanitized capture to inspect and reuse only if redaction is complete; capture the other requested screens from the isolated Android demo without persisting raw pixels.
- `C:\dev\impactflowlabs-website\kards\kards-app-home.png` -- Synthetic sample asset; remove it from the page and the site after the real sanitized gallery is ready.
- `C:\dev\CardKeeper\app\build.gradle.kts`, `app\src\main\java\com\impactflowlabs\cardkeeper\MainActivity.kt`, and `AuthActivity.kt` -- Temporary demo package suffix and debug screenshot-protection bypass; restore these exact temporary changes after capture.
- `C:\dev\impactflowlabs-website\projects.html` and `sitemap.xml` -- Existing Kards links are already present; leave unchanged.
- `C:\dev\impactflowlabs-website` -- Static site has no Git checkout or build runner; verify locally with link/image checks and a browser preview.

## Tasks & Acceptance

**Execution:**
- [x] Capture Finance, Identity, Passports, Rewards, item-detail, and QR/barcode views into sanitized PNGs; verify each image before saving and never persist raw captures.
- [x] Update `kards\index.html` with an accessible gallery, descriptions/captions, manual controls, a reduced-motion-safe transition, and a static first-screen fallback.
- [x] Remove the synthetic hero asset; verify all gallery references and restore the Android demo setup, uninstalling only the isolated package.

**Acceptance Criteria:**
- REQ-01: WHEN each requested app view is captured, the saved PNG shall contain no personal text, numbers, system-bar content, or readable QR/barcode pixels.
- REQ-02: WHEN a visitor opens the product page, the gallery shall display all six sanitized views with matching captions and accessible descriptions.
- REQ-03: WHEN reduced motion is enabled, the gallery shall not auto-advance or animate, and its manual controls shall remain available.
- REQ-04: WHEN cleanup completes, the original app and encrypted backup shall remain untouched, the temporary Android source changes shall be restored, and the isolated demo package shall be uninstalled.

## Implementation Notes

The first capture pass blanked the item lists. After user feedback, the gallery was recaptured with generic synthetic entries in the isolated demo; the personal backup was not used. Numeric and identifier fields, system bars, and the complete barcode region are obscured.

The gallery uses manual controls with a brief transition. Browser checks confirmed that transitions run normally and are disabled when reduced motion is requested.

## Plan Change Log

## Review Triage Log

- Pass 1 (direct quick review): high=0, medium=0, low=0, false=0, maybe-false=0; no findings after checking the page, gallery behavior, six sanitized images, and cleanup against the acceptance criteria.

## Design Notes

Use the current `.kards-phone` device frame and existing sage/forest palette. Gallery movement is manual-only; keep transitions brief and disable them for reduced motion. Use the first screenshot as the no-script fallback. Treat a full-screen or ambiguous redaction region as a failed capture rather than risking a partial mask.

## Verification

**Manual checks:**
- Inspect only saved sanitized images; confirm each requested view is represented and no sensitive text or QR/barcode pixels remain.
- Confirm every image path resolves, the gallery controls and captions stay synchronized, reduced-motion disables automatic movement, and the page renders at mobile and desktop widths.
- Confirm the synthetic image is no longer referenced, the demo package is absent, and the temporary Android diff is empty.

