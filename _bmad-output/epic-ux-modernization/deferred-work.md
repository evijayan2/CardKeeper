- source_plan: `_bmad-output/epic-ux-modernization/plan-custom-tags-folders.md`
  summary: Make backup restore atomic across every item collection and organization metadata.
  evidence: The baseline restore already deletes and reinserts each item collection sequentially without one transaction; organization assignments now replace atomically after item restoration, but a failure in the broader restore can still leave item data partially replaced.
