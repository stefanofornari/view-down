# Notes — navigation/US-000036, US-000037, US-000038

Implemented together: they share the same menu and clipboard plumbing.

- `MarkdownFileTreeView` builds per-cell context menus (file: existing items + separator + copy items; directory/root: copy items only). Copy items are created per menu because a `MenuItem` should not be shared between menus.
- Text is handed to a `CopyAction(text, screenX, screenY)` set by `MainView`, which delegates to `DocumentContextMenu.copyText` (plain text clipboard + the existing 2.5 s tooltip, anchored at the right-click position).
- Archive full paths need the archive file, which the archive `FileSystem` root path does not expose reliably: `MainApp.openArchive` calls `treeView.archiveFile(...)` after `applyBasePath`; `basePath(...)` resets it to `null`.
- Name of an archive root (no file name) falls back to the archive file name.
- Relative path elements are joined with `File.separator` even for zip paths (which use `/`), so the output is consistent on Windows.
- `Copy relative path` is disabled for the base path entry in `updateItem`, so it is correct before the menu is shown.

### Keywords
- notes
- copy-path
- tree
