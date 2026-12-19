# Notes — viewer/US-000035

1. Chosen over mapping to the original source (decision with the user): the selection HTML (`Range.cloneContents()`, shared with `Copy`) is converted by `HtmlToMarkdown`, a hand-written jsoup walker. No new dependency; partial selections come out exact, but the output is normalised, not the original text.
2. A selection lying inside a single text node loses its enclosing inline formatting (the DOM range clones only the text). Accepted limitation.
3. Text is not escaped for Markdown (`*`, `_`, `#` in prose are copied as they are), to keep the output readable.
4. Mermaid: `MERMAID_PREPARE_SCRIPT` stores the diagram source in `data-mermaid-source` before the block is replaced; the converter emits a ```` ```mermaid ```` fence from it. If only part of a diagram's SVG is selected, the wrapper element is not part of the cloned fragment and the SVG is skipped.
5. `MarkdownRendererTest` now checks the visible text (`innerText`) for the absence of the diagram source, since the source lives in the attribute.
