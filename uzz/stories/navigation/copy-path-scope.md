# Project Name: view-down — navigation domain: Copy name and path from the tree

## Overall Description

Today the tree context menu exists only on Markdown files and offers `Save as...` and `Export to PDF...` (`navigation/US-000004`). This scope lets the reader copy the name, the full path or the path relative to the base path of any tree entry (file or directory) from its context menu.

Decisions taken:
- **Entries**: the context menu is available on files **and** directories. Directories get only the three copy items; files keep `Save as...` and `Export to PDF...` and gain the copy items (below a separator).
- **Items**: `Copy name`, `Copy full path`, `Copy relative path`.
- **Name**: the entry's file name only (no parent path), e.g. `README.md`.
- **Full path**: the absolute path of the entry as returned by the NIO `Path` (`toAbsolutePath()`), using the platform separator.
- **Relative path**: the path of the entry relative to the current base path (the root shown in the tree), using the platform separator, without a leading separator (e.g. `docs/guide/a.md`).
- **Archives** (`File > Archive...`, `app/US-000014`): the full path is the archive path plus the entry path inside it, joined with `!` (e.g. `/x/a.zip!/docs/a.md`); the relative path is relative to the archive root (e.g. `docs/a.md`).
- **Base path entry**: the root of the tree has `Copy name` and `Copy full path`; `Copy relative path` is disabled for it (the relative path would be empty).
- **Selection**: as in `navigation/US-000004`, requesting the menu also selects the entry.
- **Clipboard and feedback**: plain text only, no quoting or escaping (even with spaces); same "copied to clipboard" tooltip shown for 2.5 seconds as `Copy all` (`viewer/US-000009`), with a text specific to what was copied.

## In-Scope Capabilities

* **navigation / Tree context menu**:
  - [x] Show a context menu on directories (including the base path entry), with the three copy items.
  - [x] Add `Copy name`, `Copy full path` and `Copy relative path` to the Markdown file context menu, below a separator after `Save as...` and `Export to PDF...`.
  - [x] Requesting the menu on any entry also selects it.
* **navigation / Copy behaviour**:
  - [x] `Copy name` puts the entry's file name on the clipboard.
  - [x] `Copy full path` puts the absolute path on the clipboard (`archive!/entry` form inside archives).
  - [x] `Copy relative path` puts the path relative to the current base path on the clipboard, with the platform separator; disabled on the base path entry.
  - [x] Plain-text clipboard content; confirmation tooltip for 2.5 seconds.
  - [x] Paths are computed against the base path in use when the menu is opened, so they stay correct after `File > Folder...` / `File > Archive...`.

## Out-of-Scope / Future Enhancements

* Keyboard shortcuts for the copy items (e.g. Cmd/Ctrl+C on the selected tree entry).
* Copying multiple selected entries at once.
* Copying `file://` URIs, quoted/escaped paths, or paths with a forward-slash separator on Windows.
* "Reveal in Finder/Explorer", "Open in terminal" or other file-manager actions.
* Copying the name or path from the document view, the window title or search results.
* Copying paths of non-Markdown or hidden entries (they are not shown in the tree).
* Changes to `Save as...` / `Export to PDF...` behaviour.

## Technical Context & Infrastructure

* **Development Toolchain**: Java 26 + Maven; JavaFX 26.0.1; JUnit 5, TestFX (headless via Monocle), AssertJ BDD style.
* **Target Systems/Platforms**: Desktop (macOS, Linux, Windows).
* **Design notes**:
  - Integration point: `MarkdownFileTreeView` (`fileActions`, wired in `MainView`); the context menu must be extended to directory cells and the base path supplied to compute relative paths.
  - Reuse the clipboard and tooltip mechanism of `Copy all` in `DocumentContextMenu`.
  - Archive entries live on a zip `FileSystem`; the archive file path must be available to build `archive!/entry`.
  - Existing stories to reference, not repeat: `navigation/US-000004`, `viewer/US-000009`, `app/US-000014`.
* **Project Reference Docs**:
  - Main scope: `uzz/stories/scope.md`
  - Coding Standard: `uzz/project/coding_standard.md`
  - Development Framework: `uzz/project/development_framework.md`

### Keywords
* copy
* file name
* full path
* relative path
* clipboard
* context menu
* tree
* navigation
* archive
