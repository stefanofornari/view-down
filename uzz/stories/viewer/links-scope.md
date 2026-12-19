# Project Name: view-down — viewer domain: In-app links and anchors
**Version:** 0.0.1-SNAPSHOT

## Overall Description

Today every click on a link in the rendered document is handed to the platform (`HostServices.showDocument`, `viewer/US-000005`). A relative link to another Markdown file therefore opens in the OS default app instead of in view-down, and `#anchor` links do not reliably scroll. This scope makes links between documents and within a document work inside the app.

Decisions taken:
- **Classification**: on click, the link is resolved against the open document's path (`java.nio.file.Path`, so it also works in `.zip`/`.jar` archives) and handled as one of: in-page anchor, relative Markdown link, other link.
- **In-page anchor** (`#section`): scrolls the viewer to the target element; no document reload, no tree change.
- **Relative Markdown link** (`other.md`, `../docs/a.md`, optionally with `#section`): the target is opened in the viewer and selected in the tree (ancestors expanded), exactly as if the user had selected it (`navigation/US-000003`, `viewer/US-000005`). With `#section`, the viewer scrolls to that element once rendered. A link to the open document with a different anchor only scrolls.
- **Missing or unreachable target**: nothing is navigated and the open document stays as is. A short tooltip tells the user that the link is not reachable (same tooltip mechanism and 2.5 s duration as the copy feedback, `viewer/US-000009`). This applies to a missing file, a target outside the base path, and an unreadable target.
- **Unknown anchor**: the document is opened (for cross-document links) and the viewer stays at the top; no error.
- **Anchor ids**: headings are matched with GitHub-style slugs (lower case, spaces to `-`, punctuation dropped, duplicates suffixed `-1`, `-2`); explicit `id` attributes are honoured.
- **Search highlights**: stay active across navigation, as with any document change (`search/US-000026`).
- **Non-Markdown relative links and absolute links** (`http(s)://`, `mailto:`, `file://`, pdf, images, ...): unchanged, handed to the platform opener. Inside an archive, relative links to non-Markdown entries cannot be opened externally, so the same "not reachable" tooltip is shown.
- **Percent-encoding**: relative paths are URL-decoded before resolution (e.g. `my%20file.md`).
- **Link preview**: while the pointer is over a link, a small overlay strip at the bottom-left of the viewer pane (over the document, not a new bar and not over the tree) shows the link's `href` exactly as written in the document (`#install`, `../docs/a.md#setup`, `https://example.com`). The strip is hidden as soon as the pointer leaves the link, when a new document is rendered, or when the viewer is left. It applies to every link kind (anchor, relative, absolute); no reachability check is done on hover. A long href is shortened with a middle ellipsis to the width of the pane, and the strip never intercepts mouse events. Hover only: keyboard focus does not show it.
- **Threading**: file resolution and reading follow the existing asynchronous load, with stale results discarded (`MainView.selectionSequence`).

## In-Scope Capabilities

* **viewer**:
  - [ ] Scroll to a `#anchor` target within the open document when its link is clicked.
  - [ ] Match heading anchors with GitHub-style slugs and honour explicit `id` attributes.
  - [ ] Open a relative link to a Markdown file in the viewer and select it in the tree, expanding ancestors.
  - [ ] Support `file.md#section`: open the file and scroll to the section; a link to the open file only scrolls.
  - [ ] Resolve relative links against the open document, including inside `.zip`/`.jar` archives, decoding percent-encoded paths.
  - [ ] Show a short "link not reachable" tooltip, without changing the viewer, when the target is missing, outside the base path or unreadable.
  - [ ] Show the same tooltip for relative non-Markdown links inside an archive.
  - [ ] Show the `href` as written, in an overlay strip at the bottom-left of the viewer pane, while the pointer is over any link, and hide it when the pointer leaves the link, a new document is rendered, or the viewer is left.
  - [ ] Shorten a long `href` with a middle ellipsis to fit the pane; the strip does not capture mouse events.
  - [ ] Keep the platform opener for absolute links and for relative non-Markdown links to real files.
* **navigation**:
  - [ ] Programmatic tree selection of the link target (expand ancestors, scroll into view) without re-triggering a second load.

## Out-of-Scope / Future Enhancements

* Back/Forward history and its buttons or shortcuts (deferred by decision; a breadcrumb trail is scoped in `breadcrumbs-scope.md`).
* Extracting archive entries to temporary files to open them externally.
* Navigating to documents outside the base path (refused with the tooltip).
* Opening a link in a new tab or window (multiple documents are out of scope in the main scope).
* Showing the resolved path, or whether the target is reachable, in the hover strip; a permanent status bar or a cursor tooltip as alternatives to the overlay strip; showing the strip on keyboard focus.
* Link checking or reporting of broken links across the tree.
* Reference-style or wiki-style links beyond what the Markdown renderer already emits as `<a>`.
* Updating links when files are renamed or moved.

## Technical Context & Infrastructure

* **Development Toolchain**: Java 26 + Maven; JavaFX 26.0.1 (web); JavaFX-Markdown-Preview; JUnit 5, TestFX (headless via Monocle), AssertJ BDD style.
* **Design notes**:
  - The click interceptor already exists (`MarkdownRenderer.installExternalLinkHandler`, `linkOpener`); it should route through a classifier before falling back to `HostServices`.
  - The renderer must know the open document's `Path`; today it only receives content.
  - Anchor scrolling needs heading ids in the rendered HTML; verify whether the library emits them before choosing between using them or injecting slugs.
* **Target Systems/Platforms**: Desktop (macOS, Linux, Windows) with `java` 26+.
* **Project Reference Docs**:
  - Coding Standard: `uzz/project/coding_standard.md`
  - Development Framework: `uzz/project/development_framework.md`

### Keywords
* links
* anchors
* relative-links
* navigation
* viewer
* archive
* tooltip
* hover
* link-preview
