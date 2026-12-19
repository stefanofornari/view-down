# Notes — viewer/US-000028

- The notice is a banner owned by `MarkdownRenderer` (`notice(String)`, style class `document-notice`), placed above the web view in a `BorderPane`, so the document is neither covered nor erased. Inline style rather than CSS file, since the renderer is also used without `MainApp.css`.
- Missing file detection reuses the US-27 reload path: a `NoSuchFileException` while reading the signature yields `Reloaded.MISSING`, which clears the shown signature so that the file reappearing (even with identical content) is treated as a change and reloaded.
- The notice is cleared on successful reload, selection change and base path change.
- A file briefly absent during a rename-over save is normally hidden by the debounce; if not, the notice flashes and disappears on the next reload.
