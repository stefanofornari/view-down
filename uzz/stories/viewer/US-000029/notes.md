# Notes — viewer/US-000029

## Design decisions
- **`DirectoryWatcher`** is introduced here and meant to be reused by `viewer/US-000027`/`028`. Default-FS directories use a `WatchService` (registered with `SensitivityWatchEventModifier.HIGH`, as macOS's native service is otherwise poll-based with ~10 s latency); other file systems, registration failures, or a forced flag use polling of the directory listing. Events are debounced (300 ms quiet period). Only `ENTRY_CREATE`/`ENTRY_DELETE` are registered; US-27 will need `ENTRY_MODIFY` (or mtime in the polled signature).
- **Watched set** = root + expanded directories whose ancestors are expanded. Collapsed directories are not watched; instead an expansion triggers `PathTreeItem.refresh()` on that item.
- **`PathTreeItem.refresh()`** re-lists in the background and reconciles on the FX thread: unchanged items are reused (expansion, loaded subtree, selection survive), and children are changed with `removeIf` + positional `add`, never `setAll`, because `setAll` makes `TreeView` lose the selection. It resets the shared `DirectoryRelevance` cache first, otherwise folders that gained/lost their only Markdown file would keep stale answers.
- The polling signature treats any exception (e.g. a closed zip file system, as used by tests) as an empty listing, so the watcher thread never dies.

## Known limitations
- A change deep inside an unexpanded folder that alters whether an ancestor is "relevant" is only seen when that ancestor is next refreshed.
- A watched directory deleted and re-created is re-registered on the next expand/collapse or refresh.
