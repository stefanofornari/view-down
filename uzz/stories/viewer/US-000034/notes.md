# Notes — viewer/US-000034

1. The shortcut is an event filter on the `WebView` (Cmd/Ctrl+C), not only the menu accelerator: a `ContextMenu` accelerator fires only while the menu is open, and the native WebView copy would skip our clipboard format and tooltip. The filter consumes the event.
2. `Copy` is deliberately outside `documentItems`: its enabled state also depends on the selection, recomputed on `documentSource(...)` and each time the menu is showing (`setOnShowing`).
3. The selection HTML is built from `Range.cloneContents()` of every range in the selection; plain text is `getSelection().toString()`.
4. Copy with an empty selection is a no-op (clipboard and tooltip untouched), so `viewer/US-000035` can reuse the same guard.
