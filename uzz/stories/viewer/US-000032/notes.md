# Notes — viewer/US-000032

1. No production change was needed: `rerender` already runs `applyMermaidNow()` after `setContent` (see US-000030 note 2), and the page-load listener runs it too when the library reloads the page. This story adds the tests that pin the behaviour (edited, added/removed, scroll below a diagram).
2. Scroll restore happens before the asynchronous drawing finishes. The scroll test passes because the restored offset is clamped to the document height and the diagram height is the same before and after; a diagram whose height changes on edit could shift the position slightly. Accepted as-is, not covered by the acceptance criteria.
