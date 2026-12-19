## Notes — viewer/US-000046

1. The trail is a list of `Path`s in `MainView`, rebuilt into an AtlantaFX `Breadcrumbs<Path>` chain (`Breadcrumbs.buildTreeModel`) on every change. Auto navigation is disabled, so the control never changes its own selection and `onCrumbSelected` drives everything. Crumbs are `Button`s (label = file name, tooltip = full path) restyled in `MainApp.css` as borderless labels with a hover highlight; the last gets `trail-crumb-last` (bold, no hover, click ignored).
2. Every selection goes through `onMarkdownFileSelected`, which calls `updateTrail`. A link or crumb sets `pendingTrailChange` (append / truncate) around `treeView.select` (`openWithTrail`); with none set, the selection is a user's or a base-path change and the trail restarts as that file alone. The change is cleared in a `finally`, so a failed select cannot leak into a later user selection.
3. A crumb's position is its depth in the chain, not its path, since a document can appear twice (a > b > a). Clicking the last crumb does nothing.
4. The bar sits in an `HBox` (`trailHolder`) above the renderer, in a new right-hand `VBox`; it is neither visible nor managed with fewer than two crumbs, so the layout is unchanged for a single document.
5. Reachability of a crumb's file is checked on `FxBackground.io()` like links (US-000043); on failure the trail and viewer stay as they are.
