## Notes — viewer/US-000042

1. `MainView.onRelativeLink` splits off the `#fragment`. Same file: only `renderer.scrollToAnchor`. Other file: the fragment is held in `pendingFragment` while `treeView.select` triggers the load, and `onMarkdownFileSelected` captures it at start so a superseded load never applies it.
2. `MarkdownWebView.setContent` fills the page asynchronously, so `render(markdown, anchor)` retries the scroll every 100 ms (max 30 tries) until the anchor is found, the content is replaced, or a newer render/rerender bumps `anchorToken`. An unknown anchor leaves the document at the top.
3. Test pitfall: a document with no Markdown marker is treated as Jira markup, where `# Heading` becomes a numbered list. Test documents with headings need a marker such as `**bold**` (see `filler`).
