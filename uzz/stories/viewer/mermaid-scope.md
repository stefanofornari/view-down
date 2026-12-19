# Project Name: view-down — viewer domain: Mermaid diagrams

## Overall Description

A fenced code block with the info string `mermaid` is rendered as a diagram
instead of as source code. The Markdown library (JavaFX-Markdown-Preview) has no
Mermaid support: it emits `<pre><code class="language-mermaid">` and highlights it
with its bundled highlight.js, inside a JavaFX `WebView` (old WebKit, no network
required). view-down therefore adds the support itself.

Decisions taken:
- **Approach**: `mermaid.js` is bundled as a resource of view-down (works offline) and run in the `WebView` after each render, in `MarkdownRenderer`, next to the existing post-render steps (code font, search highlight, scroll restore). The library is not patched.
- **Version**: the bundled `mermaid.js` must run in JavaFX WebKit as a classic (UMD) script; a spike picks the newest version that does, and the choice is recorded here.
- **Failure behaviour**: if the diagram syntax is invalid or `mermaid.js` fails to run, the block stays visible as source code with an inline error message above it; the rest of the document renders normally and the viewer never blanks.
- **Re-render**: diagrams are drawn again on every render, including live reload (`viewer/US-000027`), and the scroll position is preserved.
- **Search highlighting**: text inside rendered diagrams is not highlighted.
- **PDF export / Save as / Copy**: in scope, as a separate story whose implementation is deferred. Until then `Export to PDF...` shows the Mermaid source as a code block (openhtmltopdf cannot run JavaScript); the story will evaluate inlining the rendered SVG.
- **Theme**: diagrams use the light default theme, matching the rendered view (no dark mode, see main scope).

## In-Scope Capabilities

* **viewer / Mermaid**:
  - [x] Spike: `mermaid.js` 11.17.2 runs in the JavaFX WebView (see `US-000030/notes.md`).
  - [x] Render each ```` ```mermaid ```` block as an SVG diagram, replacing the source block, offline.
  - [x] Render all diagram types supported by the bundled version and by WebKit; an unsupported type follows the failure behaviour.
  - [x] Show an inline error plus the original source for an invalid diagram or a Mermaid load failure; other blocks and the document are unaffected.
  - [x] Documents with several diagrams render each independently; a document without diagrams does not load or run `mermaid.js`.
  - [ ] Re-render diagrams on document change and live reload, preserving scroll position.
  - [x] Keep other fenced code blocks (non-`mermaid`) highlighted as today.
  - [ ] *Deferred implementation*: include diagrams in `Export to PDF...`, and in `Save as...` where relevant (own user story).

## Out-of-Scope / Future Enhancements

* Zoom, pan, fullscreen or "copy/save diagram as image" controls.
* Dark mode / theme-matched diagrams; user-configurable Mermaid themes or config.
* Editing diagrams or live preview while editing.
* Loading `mermaid.js` from a CDN or any network resource.
* Highlighting search matches inside diagrams.
* Patching or forking JavaFX-Markdown-Preview.
* Other diagram languages (PlantUML, Graphviz, ...) and other `WebView` features (e.g. math).
* Clickable diagram nodes/links (Mermaid `click` directives) opening external resources.

## Technical Context & Infrastructure

* **Development Toolchain**: Java 26 + Maven; JavaFX 26.0.1 (`WebView`/`WebEngine`); `mermaid.js` as a bundled resource under `src/main/resources`; JUnit 5, TestFX (headless via Monocle), AssertJ BDD style.
* **Target Systems/Platforms**: Desktop (macOS, Linux, Windows) with `java` 26+. Risk: Monocle/headless WebView support for SVG and `mermaid.js` must be verified in the spike.
* **Design notes**:
  - Integration point: `MarkdownRenderer.renderNow` / `rerender` (post-render `Platform.runLater` hook).
  - Order: render mermaid before applying the search highlight, so highlighting never alters diagram sources.
  - Bundle size and licence (MIT) of `mermaid.js` to be noted in the About/licence notes.
* **Project Reference Docs**:
  - Main scope: `uzz/stories/scope.md`
  - Coding Standard: `uzz/project/coding_standard.md`
  - Development Framework: `uzz/project/development_framework.md`

### Keywords
* mermaid
* diagram
* markdown
* viewer
* WebView
* SVG
* PDF export
