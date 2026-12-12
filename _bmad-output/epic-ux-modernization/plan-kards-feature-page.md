---
title: 'Kards Product Page'
type: feature
ticket: ''
created: '2026-12-12'
status: built
baseline_revision: NO_VCS
route: oneshot
route_source: auto
risk: low
review: quick
review_source: pinned
lenses_ran: [quick]
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** The Impact Flow Labs website has no dedicated page explaining Kards to prospective users.

**Approach:** Add a concise Kards product page under `/kards/`, describing its documented privacy and organization features with a simple animated visual, and link to it from the projects page.

</frozen-after-approval>

## Implementation Notes

This is a small static-site addition that reuses the site's existing Tailwind styling, with page-scoped animation CSS. Added the Kards URL to the sitemap. The website folder has no Git checkout or build/test runner; static checks validated the sitemap, local links, project listing, and reduced-motion behavior.

The quick review identified low-contrast footer text on the new page; changed it to `text-slate-700`. The reported live 404s do not describe the local source tree, where the Kards page and legal pages exist, and the Kards canonical host matches its existing legal pages.

## Review Triage Log

- `false` — Reviewer reported the Kards and legal URLs return 404 on the live site. The new page and existing legal pages are present under the local `kards/` directory; deployment is outside this source change.
- `false` — Reviewer reported the Kards canonical host differs from the rest of the site. Existing Kards legal pages and their sitemap entries also use the `www` host.
- `low (patched)` — The new page's footer used the site's low-contrast `text-slate-600`; changed this page to `text-slate-700` for stronger contrast.
