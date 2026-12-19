# Notes — viewer/US-000027

## Design decisions
- Reuses `DirectoryWatcher` from US-29, now also registering `ENTRY_MODIFY` and including size/mtime in the polled listing signature. Side effect: edits to files in expanded tree folders also trigger a (cheap) tree refresh.
- The watcher covers the open file's whole parent folder, so `MainView` compares a `FileSignature` (size, mtime, fileKey) with what is shown and reloads only if it differs; unrelated files in the folder don't cause reloads, and a rename-over save is seen as one change after the debounce.
- `MarkdownRenderer.rerender()` keeps the scroll position. The embedded component may reload the page, which resets scrolling, so the position is saved before and restored both right away and on the next page-load event (cleared by any plain `render`).
- A failed read (`IOException`) keeps the shown content and shows an error alert (non-blocking, replaceable in tests via `reloadErrorReporter`); there is no retry, the next change on disk triggers a new attempt.
- A file that disappears is ignored here; the notice belongs to US-28.
- Truncated-but-readable partial writes cannot be told from real content; the following write event reloads again.
- Timing is configurable through the package-private `documentWatchTiming` (300 ms debounce, 1 s poll by default).
