# Project Name: view-down

## Overall Description

`view-down` is a JavaFX desktop application that lets a user browse a directory
tree (or a `.zip`/`.jar` archive) rooted at a base path and preview Markdown
(`.md`) files as rendered HTML, side by side, without leaving the app. The
window is a horizontal split: a navigator (with a search box) on the left and
the Markdown viewer on the right. Selecting a file renders it immediately.
Access to files goes through `java.nio.file.Path`, so any NIO `FileSystem`
works. The user stories under `uzz/stories/` (see `index.md`) are the source of truth.

Functional domains:
- **navigation**: The lazily loaded, filtered and sorted tree of Markdown files and directories, file selection, and the tree's context menu.
- **viewer**: Rendering a selected document as HTML, Jira/Confluence conversion, error display, window title, the document context menu (select/copy, save as, export to PDF), and live reload of the open document and the tree when files change on disk (not yet implemented).
- **app**: Application shell: launch and base directory, menus (folder, archive, theme, about, quit), and archive file system lifecycle.
- **search**: Lucene index lifecycle (build, reuse, reindex), keyword search, and match highlighting in the tree and in the document.

## In-Scope Capabilities

* **navigation**:
  - [x] Display the base path as an expandable/collapsible tree showing only Markdown files and directories that transitively contain Markdown, sorted directories first then case-insensitively, labelled by name (`navigation/US-000001`).
  - [x] Load directory contents lazily, off the FX thread (`navigation/US-000002`).
  - [x] Select a Markdown file to render it, in a split-pane window; directory selection is ignored (`navigation/US-000003`).
  - [x] Context menu on Markdown files with `Save as...` and `Export to PDF...` (`navigation/US-000004`).
  - [x] Context menu on directories too, and `Copy name`, `Copy full path`, `Copy relative path` (relative to the base path) on tree entries. Details: `navigation/copy-path-scope.md`.
* **viewer**:
  - [x] Render Markdown as HTML, replacing the previous document (`viewer/US-000005`).
  - [x] Show a visible error in the viewer when a file cannot be read (`viewer/US-000006`).
  - [x] Window title with document path and optional front matter `title:`, capped at 80 characters (`viewer/US-000007`).
  - [x] Convert Jira/Confluence wiki markup to Markdown before rendering (`viewer/US-000008`).
  - [x] `Select all` and `Copy all` in the document context menu (`viewer/US-000009`).
  - [x] `Save as...` with existing-file dialog (`viewer/US-000010`).
  - [x] `Export to PDF...` (`viewer/US-000011`).
  - [ ] Live reload: detect changes to the open file via NIO `WatchService` on its parent directory (default file system), with ~1s `lastModified`/size polling fallback for other `FileSystem`s; debounce bursts; run off the FX thread; bind only to the open document.
  - [ ] Reload and re-render the open document preserving scroll position, re-applying search highlights and updating the title; a failed or partial read never blanks the viewer (`viewer/US-000027`).
  - [ ] Keep the last content with a "file no longer available" notice on delete/rename, and reload if the file reappears (`viewer/US-000028`).
  - [ ] Refresh the tree on create/delete/rename in the base path, preserving expansion and selection (`viewer/US-000029`).
  - [x] Render ```` ```mermaid ```` fenced blocks as diagrams with a bundled `mermaid.js`, offline; invalid diagrams fall back to the source with an inline error. Details and PDF-export story (implementation deferred): `viewer/mermaid-scope.md`.
  - [ ] Follow links in-app: `#anchor` scrolling and relative links to Markdown files (with optional `#section`) open in the viewer and select the file in the tree; unreachable targets show a short tooltip; other links keep using the platform opener; hovering any link shows its `href` in an overlay strip at the bottom of the viewer. Details: `viewer/links-scope.md`.
  - [ ] Show a breadcrumb trail of the documents visited through links above the viewer, to go back to an earlier one. Details: `viewer/breadcrumbs-scope.md`.
  - [ ] Copy only the selected portion of the rendered document, via `Copy` in the context menu and the platform shortcut (Cmd/Ctrl+C), and copy it as the original Markdown source via `Copy as Markdown` (Cmd/Ctrl+Shift+C). Details: `viewer/copy-selection-scope.md`.
* **app**:
  - [x] Base directory from the first CLI argument, defaulting to `user.dir` (`app/US-000012`).
  - [x] `File > Folder...` to switch base directory at runtime (`app/US-000013`).
  - [x] `File > Archive...` to browse a `.zip`/`.jar`, closing the previous archive (`app/US-000014`).
  - [x] `File > Theme` AtlantaFX themes, default Nord Light (`app/US-000015`).
  - [x] `Help > About...` (`app/US-000016`).
  - [x] `File > Quit` with platform shortcut (`app/US-000017`).
* **search**:
  - [x] Build or reuse a Lucene index in a sibling `.[name].view-down` directory (`search/US-000018`).
  - [x] Index asynchronously; a search issued during indexing is applied when it completes (`search/US-000019`).
  - [x] Manual `File > Reindex` (`search/US-000020`).
  - [ ] Inform the user when the index cannot be created (`search/US-000021`) — *proposed, TODO*.
  - [x] Keyword search via field + Enter/button (`search/US-000022`).
  - [x] Highlight matching files in the tree, expanding ancestors (`search/US-000023`).
  - [x] Keep results when the field is cleared (`search/US-000024`).
  - [x] Clear search on base path switch (`search/US-000025`).
  - [x] Highlight matching text in the rendered document (`search/US-000026`).

## Out-of-Scope / Future Enhancements

* Editing Markdown files or writing changes back to disk.
* Automatic search re-indexing on file changes (re-index stays manual via `File > Reindex`).
* Reloading when resources referenced by a document (images, links) change.
* Remote base "URLs" (HTTP, S3); only NIO `Path`-compatible file systems.
* Syntax highlighting for fenced code blocks.
* Back/Forward navigation history after following links.
* Multiple tabs / multiple files open simultaneously.
* Persisting the last-used base directory or window size/position between runs.
* Dark mode / theming of the rendered Markdown view.
* Drag-and-drop to change the base path.
* User settings for enabling/disabling live reload or tuning poll interval/debounce; confirmation prompts or diffing on reload.

## Technical Context & Infrastructure

* **Development Toolchain**: Java 26 + Maven; JavaFX 26.0.1 (controls, web, fxml); AtlantaFX; JavaFX-Markdown-Preview; Apache Lucene; JUnit 5, TestFX (headless via Monocle), AssertJ BDD style.
* **Target Systems/Platforms**: Desktop (macOS, Linux, Windows) with `java` 26+ on the `PATH`.
* **Design notes (live reload)**:
  - `MainView.onMarkdownFileSelected` already loads asynchronously (`FxBackground.io()`, `selectionSequence` guards stale results); reload should reuse it.
  - macOS `WatchService` is poll-based (multi-second latency).
* **Project Reference Docs**:
  - Project Overview: `uzz/project/overview.md`
  - Coding Standard: `uzz/project/coding_standard.md`
  - Development Framework: `uzz/project/development_framework.md`

### Keywords
- scope
- requirements
- boundaries
- in-scope
- out-of-scope
- navigation
- viewer
- search
- live-reload
