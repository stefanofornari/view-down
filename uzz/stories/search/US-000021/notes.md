# Notes — search/US-000021

- Chosen UI form: search field and button disabled, prompt "Search unavailable", tooltip with the reason (the exception message); no dialog, since this can happen at every startup on a read-only location.
- `SearchIndexer` still logs an indexing failure but now rethrows it (`UncheckedIOException`), so the future completes exceptionally; previously the failure was swallowed and the future looked successful. Cancellation is not treated as a failure.
- `MainApp` re-enables search whenever a new indexing (open folder/archive, Reindex) starts, and disables it again if that one fails.
- No "Indexing…" state was added; the existing deferred-query behavior covers it.
