# Notes — viewer/US-000030

1. **Spike result**: `mermaid` 11.17.2 (`dist/mermaid.min.js`, MIT, `mermaid.LICENSE` alongside) runs in the JavaFX WebView and in headless Monocle; no older version was needed. Resources: `src/main/resources/ste/viewdown/mermaid.min.js`.
2. `MarkdownRenderer.applyMermaidNow()` runs after the code-font step and before the search highlight, on every render path (initial load, `render`, `rerender`).
3. Block sources are swapped synchronously for `<div class="mermaid">` holding the source; drawing (`mermaid.run`) is asynchronous. The highlight script skips text under `div.mermaid`, so it neither corrupts the source nor touches diagrams.
4. `mermaid.js` (3.5 MB) is read once and evaluated into the page only when a document has mermaid blocks; the page is reloaded by the library on each render, so it is evaluated again then.
5. Errors: each block is drawn with its own `mermaid.render`; a rejection (syntax error, unsupported type) turns only that block into `div.mermaid-error` (message + `pre code` source) via `viewDownMermaidFail`. Failures of `mermaid.js` itself (not loadable, `initialize` throws) do the same for all blocks. JavaFX `executeScript` does not reliably throw on script errors, so failures are caught in JavaScript and by checking `typeof mermaid`.
7. The library may reload the whole page on a render, so page globals cannot be relied on; tests inject a failing mermaid.js through the package-private `MarkdownRenderer.setMermaidSource`.
6. Tests need JDK 26+ (`JAVA_HOME` of a Zulu/OpenJDK 27 works) with Maven from `/opt/netbeans/java/maven`.
