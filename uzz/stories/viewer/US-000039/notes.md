## Notes — viewer/US-000039

1. The library emits no heading ids (the slug test failed before the change), so slugs are computed in the page at click time (`ANCHOR_SCRIPT`, `window.viewDownScrollToAnchor`); explicit `id` and `name` are tried first.
2. Anchors are recognised from the raw `href` attribute (starts with `#`), not the resolved `target.href`, which is absolute (`file:///...#x`) and indistinguishable from links to other files.
3. Handled entirely in JavaScript: no Java round trip, no document reload, so highlights and scroll state are untouched. An unknown anchor is a silent no-op, as is the platform opener.
4. An empty fragment (`#`) scrolls to the top, matching browsers.
5. Tests run with mvnd under JDK 27 (`JAVA_HOME` must point to it; the default daemon JDK 21 cannot compile release 26).
