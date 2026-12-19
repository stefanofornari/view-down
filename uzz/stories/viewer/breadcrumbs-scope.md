# Project Name: view-down — viewer domain: Navigation trail (breadcrumbs)
**Version:** 0.0.1-SNAPSHOT

## Overall Description

Following links between documents (`viewer/links-scope.md`) leaves the reader with no way back. This scope adds a breadcrumb bar on top of the content viewer showing the trail of documents visited by following links; clicking a crumb returns to that document. Back/forward buttons were deferred in the links scope; this replaces them with the trail.

Decisions taken:
- **Meaning**: the crumbs are the documents visited by following relative Markdown links (A > B > C), not the folder path of the open file. The last crumb is the open document.
- **Going back**: clicking an earlier crumb opens that document and drops all later crumbs. There is no forward navigation and no back/forward buttons.
- **What adds a crumb**: following a relative Markdown link to a *different* document appends it. A link to the open document, or an `#anchor` link, adds nothing (it only scrolls).
- **What resets the trail**: selecting a file in the tree, or changing the base path, starts a new trail made of that file only.
- **Visibility**: the bar is shown only when the trail has at least two crumbs; with one document the viewer looks as it does today.
- **Crumb label**: the file name, with the full path as tooltip.
- **Going back to a crumb**: the document is reloaded from the top; the tree selection follows (as for any link, `viewer/US-000041`). The `#section` of the link that led to it is not remembered.
- **Revisits**: a link back to a document already in the trail appends a new crumb (the trail records the path taken, it does not de-duplicate).
- **Length**: the trail keeps at most 10 crumbs; the oldest ones are dropped, and the bar never wraps (overflow is handled by the control, or the oldest crumbs are hidden).
- **Control**: AtlantaFX `Breadcrumbs` (`atlantafx.base.controls`, already a dependency, 2.1.0). It models a tree path from root to the selected crumb, which fits a linear trail (a chain of `BreadCrumbItem`s with the open document selected); its `BreadCrumbActionEvent` drives the navigation. Its automatic navigation drops the crumbs after the clicked one, matching the "no forward" decision. Its API in 2.1.0 must be verified before design.
- **Stale loads**: going back follows the same asynchronous load and stale-result rules as links (`MainView.selectionSequence`); an unreachable earlier document (deleted meanwhile) shows the "Link not reachable" tooltip and leaves the trail and viewer unchanged (`viewer/US-000043`).
- **Search highlights**: unchanged, as for any document change (`search/US-000026`).

## In-Scope Capabilities

* **viewer**:
  - [ ] Show a breadcrumb bar above the document with the trail of documents visited by following links, last crumb = open document.
  - [ ] Append a crumb when a relative Markdown link to a different document is followed; do nothing for anchors and links to the open document.
  - [ ] Return to an earlier document by clicking its crumb, dropping the crumbs after it, opening it from the top.
  - [ ] Reset the trail to the selected file when a file is selected in the tree or the base path changes.
  - [ ] Hide the bar while the trail has fewer than two crumbs.
  - [ ] Label crumbs with the file name and show the full path as tooltip.
  - [ ] Limit the trail to 10 crumbs, dropping the oldest.
  - [ ] Show the "Link not reachable" tooltip and keep the trail when a crumb's document can no longer be opened.
* **navigation**:
  - [ ] Keep the tree selection in step with the document opened through a crumb, without recording a new crumb.

## Out-of-Scope / Future Enhancements

* Forward navigation, back/forward buttons and keyboard shortcuts (Alt+Left/Right, mouse buttons).
* Showing the folder path of the open file as crumbs.
* Remembering the scroll position or `#section` of each crumb.
* Persisting the trail across restarts or across base-path changes.
* De-duplicating revisited documents.
* Crumb context menu, drag to reorder, closing individual crumbs.
* Showing front-matter titles instead of file names in the crumbs.

## Technical Context & Infrastructure

* **Development Toolchain**: Java 26 + Maven; JavaFX 26.0.1; AtlantaFX 2.1.0; JUnit 5, TestFX (headless via Monocle), AssertJ BDD style.
* **Design notes**:
  - The trail lives in `MainView` (it owns link following, tree selection and load sequencing); a crumb click must not itself append a crumb.
  - Tree selection by the user must be told apart from selection triggered by a link or a crumb (`MarkdownFileTreeView.select`).
  - The bar adds a row above the viewer's `StackPane`; check it does not disturb the link-preview strip or the search bar layout.
* **Target Systems/Platforms**: Desktop (macOS, Linux, Windows) with `java` 26+.
* **Project Reference Docs**:
  - Coding Standard: `uzz/project/coding_standard.md`
  - Development Framework: `uzz/project/development_framework.md`

### Keywords
* breadcrumbs
* navigation
* history
* trail
* links
* viewer
* atlantafx
