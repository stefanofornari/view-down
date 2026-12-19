## Notes — viewer/US-000043

1. `DocumentContextMenu.showNotice(message)` reuses the copy-feedback tooltip and its 2.5 s timer, positioned at the top centre of the renderer (a link click has no useful screen position). A notice replaces a copy confirmation if both are showing.
2. `MainView.onRelativeLink` checks base-path containment, regular file and readability on `FxBackground.io()`, then selects the file on the FX thread. A failed check or `treeView.select` returning false shows the notice.
3. Only Markdown targets are covered; other relative targets still go to the platform opener until US-000044.
