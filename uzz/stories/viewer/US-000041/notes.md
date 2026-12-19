## Notes — viewer/US-000041

1. The click handler classifies by the raw `href` attribute: `#…` is an anchor (`viewer/US-000039`), anything without a scheme (and not `//host`) is relative and sent to `MarkdownRenderer.setRelativeLinkHandler` as written; the page-resolved `target.href` is unusable for this because the page has no document base URL. Absolute links keep using the link opener.
2. `MainView.onRelativeLink` resolves against the parent of the tree's selected file (the open document), drops `#fragment` and `?query`, percent-decodes through `URI`, and normalises; it works on any NIO `FileSystem`, so archives need no special case.
3. A Markdown target inside the base path is opened via `MarkdownFileTreeView.select` (`navigation/US-000040`), which triggers the single normal load; a link to the open file therefore does nothing.
4. Interim behaviour until `viewer/US-000043`/`US-000044`: anything else (missing or outside the base path, non-Markdown) is passed to the platform opener as a `file:` URI of the resolved path.
5. The fragment of `file.md#section` is discarded here; `viewer/US-000042` applies it.
6. The flaky `link_opener_is_not_invoked_for_blank_urls` was really caused by the weakly referenced `LinkHandler` being garbage-collected; see `viewer/US-000045/notes.md`.
