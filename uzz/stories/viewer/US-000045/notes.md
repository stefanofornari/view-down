## Notes — viewer/US-000045

1. The strip is a `Label.link-preview` in the renderer's `StackPane`, aligned bottom-left, `mouseTransparent`, and neither visible nor managed when empty. Middle ellipsis comes from `OverrunStyle.CENTER_ELLIPSIS` with the pane width as the limit; the platform draws it as `...`.
2. Hover is a capture-phase `mouseover` listener next to the click listener; it walks up to the nearest `<a>` and sends its raw `href` attribute (or `null`) to `LinkHandler.hoverLink`. Moving off a link onto any other element therefore hides the strip without needing `mouseout`; leaving the page is covered by a `MOUSE_EXITED` handler on the `WebView`.
3. `render` and `rerender` hide the strip, since the element under the pointer is replaced.
4. Root cause of the occasional link-test failures (`MainViewTest.relative_links_work_inside_an_archive`, `MarkdownRendererTest.link_opener_is_not_invoked_for_blank_urls`, "undefined is not a function"): `window.setMember` keeps only a weak reference to the Java `LinkHandler`, so once garbage-collected the page's click/hover calls silently did nothing. The renderer now holds it in a field. Both tests also wait for the handler to exist.
