# Project Name: view-down — viewer domain: Copy selected text

## Overall Description

Today the reader can only copy the whole document (`Copy all`, `viewer/US-000009`). This scope lets the reader select a portion of the rendered content with the mouse or keyboard and copy just that portion, using the platform copy shortcut (Cmd+C on macOS, Ctrl+C elsewhere) or the document context menu.

Decisions taken:
- **Menu**: a new `Copy` item is added above `Copy all`; `Copy all`, `Select all`, `Save as...` and `Export to PDF...` stay unchanged.
- **Copy enabled state**: `Copy` is enabled only when the selection is non-empty (and a document is open); otherwise disabled.
- **Clipboard format and feedback**: same as `Copy all` — plain text and HTML on the clipboard, and the "Text copied to clipboard" tooltip for 2.5 seconds.
- **Shortcut**: the platform copy shortcut copies the current selection; with no selection it does nothing (it does not fall back to copying the whole document).
- **Shortcut display**: the `Copy` menu item shows the platform accelerator (Cmd+C / Ctrl+C), following the pattern used for `Quit` (`app/US-000017`).
- **Selection**: made with the WebView's native selection (drag, double/triple click, Shift+arrows); `Select all` continues to work and Copy then copies everything.
- **Mermaid**: text within rendered diagrams follows whatever the WebView selects natively; no dedicated handling. `Copy as Markdown` on a selection containing a whole diagram yields its ```` ```mermaid ```` block (the diagram source is kept on the rendered element).
- **Copy as Markdown (menu)**: a separate `Copy as Markdown` item below `Copy`, enabled only with a non-empty selection and an open document.
- **Copy as Markdown (shortcut)**: Cmd+Shift+C (Ctrl+Shift+C elsewhere), shown on the menu item; no-op without a selection.
- **Copy as Markdown (method)**: the selected rendered HTML is converted back to Markdown by a small converter (jsoup based, no new dependency), not mapped to the original source. The result is a normalised rendering of exactly what is selected (a few words of a paragraph give just those words, with their inline formatting), not a byte-for-byte copy of the file: marker styles (`*` vs `_`, bullets), table alignment, reference-style links, raw HTML, front matter and comments are not reproduced.
- **Copy as Markdown (clipboard)**: plain-text flavour = the converted Markdown; HTML flavour = the HTML of the selection (as for `Copy`). Tooltip "Markdown copied to clipboard" for 2.5 seconds.
- **Jira/Confluence files**: the result is Markdown of what is rendered (already converted by `viewer/US-000008`), never the wiki markup.

## In-Scope Capabilities

* **viewer / Copy selection**:
  - [ ] `Copy` item in the document context menu, copying only the selected portion.
  - [ ] `Copy` disabled when nothing is selected or no document is open.
  - [ ] Platform copy shortcut (Cmd+C / Ctrl+C) copies the selection when the document view has focus; no-op without a selection.
  - [ ] Clipboard receives plain text and HTML of the selection, with the same confirmation tooltip as `Copy all`.
  - [ ] Show the accelerator on the `Copy` menu item.
  - [ ] Context menu enabled-state is evaluated each time the menu opens (reflecting the current selection).
* **viewer / Copy as Markdown**:
  - [ ] HTML-to-Markdown converter for the selected fragment: headings, paragraphs, bold/italic/strike/inline code, links, images, ordered/unordered/nested/task lists, fenced code blocks with language, blockquotes, tables, horizontal rules, mermaid diagrams.
  - [ ] `Copy as Markdown` item in the context menu, below `Copy`, enabled only with a selection.
  - [ ] Cmd/Ctrl+Shift+C copies the selection as Markdown; no-op without a selection; accelerator shown on the item.
  - [ ] Copy the converted Markdown (plain text) plus HTML flavour, with the "Markdown copied to clipboard" tooltip.

## Out-of-Scope / Future Enhancements

* Copying the whole document via shortcut when nothing is selected.
* Character-exact or byte-exact copy of the original Markdown source (marker styles, table alignment, reference links, raw HTML, front matter, comments); mapping the selection to source lines.
* Copying the original Jira/Confluence wiki markup.
* Copy link address, copy image, or copy diagram as image.
* Selection and copy in the navigator tree (file names/paths).
* Persisting or restoring the selection across reload (`viewer/US-000027`) or re-render.
* Keyboard shortcuts for `Select all`, `Save as...` or `Export to PDF...`.
* Custom text-selection styling or a selection toolbar.

## Technical Context & Infrastructure

* **Development Toolchain**: Java 26 + Maven; JavaFX 26.0.1 (`WebView`/`WebEngine`); JUnit 5, TestFX (headless via Monocle), AssertJ BDD style.
* **Target Systems/Platforms**: Desktop (macOS, Linux, Windows). Risk: reading the selected text and HTML from the `WebEngine` (e.g. via `window.getSelection()`) and headless/Monocle behaviour must be verified; `DocumentContextMenu` replaces the WebView default menu, so default Cmd+C handling may need to be wired explicitly.
* **Design notes**:
  - Integration point: `DocumentContextMenu` (existing `Copy all` implementation to be reused for clipboard content and tooltip).
  - Existing stories to reference, not repeat: `viewer/US-000009` (select/copy all).
* **Project Reference Docs**:
  - Main scope: `uzz/stories/scope.md`
  - Coding Standard: `uzz/project/coding_standard.md`
  - Development Framework: `uzz/project/development_framework.md`

### Keywords
* copy
* selection
* clipboard
* context menu
* keyboard shortcut
* viewer
* WebView
