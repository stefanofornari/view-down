## Notes — viewer/US-000044

1. Absolute (`http(s)`, `mailto`, `file`) and blank links were already handled by the renderer (US-000005) and are untouched; the story only needed regression coverage there.
2. `MainView.onRelativeLink` sends a relative non-Markdown target to `openExternally` only when it lives on the default file system; any other file system (archives) gets the "Link not reachable" notice. The file's existence is not checked, so a missing file is left to the platform opener.
