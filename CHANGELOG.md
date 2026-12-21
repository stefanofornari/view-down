# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).


## [0.0.7] - 2026-12-21

### Added
- `#anchor` links in a document now scroll to the target section instead of being sent to the platform. Headings are matched with GitHub-style slugs (duplicates get `-1`, `-2`), and explicit `id` attributes work too.
- Relative links to Markdown files (`other.md`, `../docs/a.md`, percent-encoded names) now open the document inside the app and select it in the tree, also inside archives. A `file.md#section` suffix opens the file scrolled to that heading (from the top if the section does not exist), and `#section` on the open file only scrolls.
- Hovering a link in a document shows its target, as written in the document, in a small strip at the bottom-left of the viewer. Long targets are shortened in the middle.
- A relative Markdown link whose target is missing, unreadable or outside the base path shows a "Link not reachable" tooltip for 2.5 seconds and leaves the current document untouched.
- Relative links to non-Markdown files (pdf, images, ...) open with the platform application; inside an archive, where there is no real file, they show the "Link not reachable" tooltip instead.
- A breadcrumb bar above the document shows the trail of documents reached by following links (up to 10). Clicking a crumb returns to that document and drops the later ones; selecting a file in the tree or changing the base path starts a new trail. The bar is hidden while only one document is in the trail.

## [0.0.6] - 2026-12-10

### Added
- Copy from the file tree: right-click a file or directory (including the base folder) and choose `Copy name`, `Copy full path` or `Copy relative path` (relative to the base folder or archive root, with the platform separator). Inside an archive the full path reads `/path/to/a.zip!/docs/a.md`. `Copy relative path` is disabled on the base entry.
- Directories now have a context menu in the tree (copy items only).
- Copy only what you select: `Copy` in the document context menu and Cmd+C (Ctrl+C on Windows and Linux); the clipboard gets plain text and HTML.
- `Copy as Markdown` in the document context menu and Cmd+Shift+C (Ctrl+Shift+C): the selection is converted back to Markdown (headings, emphasis, links, images, lists, code blocks, quotes, tables, Mermaid blocks). The result is normalised, not a byte-for-byte copy of the source file.
- `Select all` now has the Cmd+A (Ctrl+A) shortcut.

### Changed
- The "copied to clipboard" confirmation tooltip now disappears after 2.5 seconds instead of 3.

## [0.0.4] - 2026-12-03

### Changed
- Mermaid diagrams use the ELK layout engine (bundled `@mermaid-js/layout-elk`, loaded only for documents that contain diagrams); if it cannot be loaded, diagrams fall back to the default layout.

## [0.0.3] - 2026-11-30

### Added
- Mermaid diagrams: `mermaid` code blocks are rendered as diagrams (bundled mermaid.js, MIT, loaded only for documents that contain such blocks).
- An invalid or unsupported diagram shows an error above its source, without affecting the other diagrams.
- Diagrams are redrawn when the open document reloads, keeping the scroll position.

### Known limitations
- Mermaid diagrams are not yet included in the PDF export.

## [0.0.2] - 2026-11-25

### Added
- Reload an open document if it changes
- Reload the folder tree if files or directory are deleted or created

## [0.0.1] - 2026-11-12

### Added
- Search highlighting: matches are highlighted in the file tree (first match scrolled into view) and in the rendered document (case-insensitive, every occurrence, each term of a multi-word query), also for searches run before the document was opened.
- Document context menu: Select all, Copy all, Save as..., Export to PDF..., with an overwrite/rename dialog when the target file already exists.
- Tree view context menu on Markdown files: Save as..., Export to PDF...

### Changed
- Requires JDK 26+ (tested with JDK 26 and 27); upgraded to JavaFX 26.0.1, which provides its own `jdk.jsobject` module.
- Clearing the search field now keeps the current highlights until a new search is run or the base folder changes.
- Distribution launcher renamed from `bin/view-down.sh` to `bin/view-down`.
- File tree children, document loading and search now run in the background, so large folders no longer freeze the UI; the "contains Markdown" directory scan is memoized and safe against symlink loops.

### Fixed
- Plain Markdown no longer corrupted by the Jira converter: `#` headings are kept (Jira `#` lists are converted only when the text doesn't look like Markdown), and fenced/inline code is never converted.
- Search index is built in a temporary directory and moved into place when complete; unreadable (e.g. non-UTF-8) files are skipped instead of leaving a partial index.
- Switching folder/archive, reindexing and quitting now cancel running indexing before closing the archive; a superseded indexing run can no longer consume a pending search.

## [0.0.0] - 2026-09-28

### Added
- Initial release: JavaFX Markdown viewer with a split pane (file tree on the left, rendered document on the right).
- Lazy, `java.nio.file.Path`-based tree showing only directories and `.md` files (directories first, alphabetical), so folders and `.zip`/`.jar` archives can be browsed.
- Markdown rendering via JavaFX-Markdown-Preview, with a visible error message for unreadable files and external/`file://` links opened through the platform.
- Jira/Confluence wiki markup conversion to Markdown before rendering.
- Window title showing the document path and optional YAML front matter `title:` (capped at 80 characters).
- Menu bar: `File > Folder...`, `File > Archive...`, `File > Theme` (AtlantaFX themes, default Nord Light), `File > Reindex`, `File > Quit`, `Help > About...`.
- Full-text search (Lucene index built in the background) over content and file names, with matching files highlighted in the tree.
- Base folder selectable as first command line argument (defaults to the working directory).
- Distribution package (`tar.gz`/`zip`) with start script and libraries.
