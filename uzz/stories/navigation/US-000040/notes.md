## Notes — navigation/US-000040

1. `MarkdownFileTreeView.select(Path)` reuses `expandAncestorsAndFind` (synchronous `loadNow()` per level, as for search highlights) and selects through the normal selection model, so `selectedMarkdownFileProperty()` stays consistent with the tree.
2. "No double load" is achieved by delegating, not suppressing: the link flow (`viewer/US-000041`) is expected to open a document by calling `select`, and the existing `MainView` listener does the single load. Selecting the already selected file fires no change, hence no reload.
3. Returns `false` and leaves the selection alone for non-Markdown, missing or out-of-tree paths, so callers can show the "not reachable" tooltip (`viewer/US-000043`).
