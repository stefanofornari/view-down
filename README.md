# view-down

A simple JavaFX desktop app to browse a folder of Markdown files and
preview them rendered as HTML, side by side.

- **Left pane** — a tree view of the folder you point it at, showing only
  directories and `.md` files.
- **Right pane** — a live preview of the selected Markdown file, rendered
  with the [JavaFX-Markdown-Preview](https://github.com/raghul-tech/JavaFX-Markdown-Preview)
  component, embedded directly in the right pane.
- **Menu bar** — `File > Folder...` opens a native folder picker to
  switch the base directory without restarting the app;
  `File > Archive...` opens a `.zip`/`.jar` file and browses its contents
  as if it were a regular folder, using the JDK's built-in `zipfs`
  provider (no extra dependency needed);
  `File > Theme` switches between the available
  [AtlantaFX](https://github.com/mkpaz/atlantafx) look and feels
  (Primer, Nord, Cupertino, and Dracula, each in a light/dark variant
  where applicable) at runtime;
  `File > Quit` (`Ctrl+Q`, or `Cmd+Q` on macOS) exits the application;
  `Help > About...` shows basic application information.

Click any Markdown file on the left to see it rendered on the right.

## Requirements

- **Java 26 or later (JDK)** — verified with JDK 26 and JDK 27. Maven 3.9+.

> The app depends on JavaFX modules (`javafx-controls`, `javafx-web`,
> `javafx-fxml`); Maven downloads the correct platform-specific artifacts
> automatically, no separate JavaFX SDK installation is required.
>
> JavaFX 26.0.1 is used because JDK 27 removed the JDK's `jdk.jsobject`
> module; JavaFX 24+ ships its own copy of that module.

## Building

From the project root:

```bash
mvn clean package
```

This compiles the app, runs the full test suite, and produces
`target/view-down-<version>.jar`.

To build without running tests:

```bash
mvn clean package -DskipTests
```

## Running

### Option A — from the distribution package (recommended for end users)

Build a self-contained distribution archive:

```bash
mvn clean package
```

This produces `target/view-down-<version>.tar.gz` and
`target/view-down-<version>.zip`, each containing:

```
view-down-<version>/
  bin/view-down.sh   # start script (Unix/macOS)
  lib/*.jar           # application jar + all runtime dependencies
```

Extract the archive and run the start script, passing the base directory
to browse as the first argument (defaults to the current directory if
omitted):

```bash
tar xzf target/view-down-<version>.tar.gz
cd view-down-<version>
./bin/view-down.sh /path/to/your/notes
```

Requires a Java 26+ runtime available on the `PATH` (`java` command). No
Maven is needed to run the extracted distribution.

> The start script launches `ste.viewdown.Launcher`, a small
> indirection class that just delegates to the real application entry
> point (`MainApp`). This avoids a launcher quirk on some JDK builds
> that refuse to run a plain classpath (`-cp`) main class that directly
> extends `javafx.application.Application`, reporting "JavaFX runtime
> components are missing" even though the JavaFX jars are present.

> The distribution bundles the JavaFX native libraries for the operating
> system/architecture it was **built** on (Maven resolves them
> automatically). Build it on the machine (or same OS/arch) you intend to
> run it on.

### Option B — directly with Maven (for development)

```bash
# Browse the current directory
mvn javafx:run

# Browse a specific directory
mvn javafx:run -Djavafx.args="/path/to/your/notes"
```

The first (optional) argument is the base directory the file navigator
starts from. If omitted, it defaults to the directory you run the
command from.

> Note: use `-Djavafx.args`, not `-Dexec.args` or `-DcommandlineArgs` —
> `-Dexec.args` is for the (unrelated) `exec-maven-plugin`, and
> `-DcommandlineArgs` is silently ignored by this version of
> `javafx-maven-plugin`; both fall back to the default directory instead
> of an error.

## Usage

1. Launch the app (see above) pointing it at a folder containing
   Markdown files.
2. The left pane shows a tree of that folder — only subfolders that
   contain Markdown files (directly or in nested folders) and the
   Markdown files themselves are shown; everything else is hidden.
3. Click on a `.md` file in the tree.
4. The right pane immediately renders that file's content as HTML.
5. If a file can't be read (e.g. permission issues), an error message is
   shown in the preview pane instead of the content.
6. Use `File > Folder...` to switch to a different folder at any time,
   or `File > Archive...` to browse a `.zip`/`.jar` file directly — its
   contents (Markdown files and folders) are shown exactly like a
   regular folder, with no need to extract it first.
7. Use `File > Theme` to switch the application's look and feel between
   the bundled AtlantaFX themes at any time.

## Running the tests

```bash
mvn test
```

The test suite includes:

- Plain JUnit 5 unit tests for the file-filtering and tree-model logic.
- [TestFX](https://github.com/TestFX/TestFX)-driven UI tests that launch
  real JavaFX components (tree view, web-view based renderer, and the
  full main window) and simulate user interaction such as selecting a
  file in the tree.

Tests run **headless** by default (via [TestFX](https://github.com/TestFX/TestFX)
and [Monocle](https://github.com/TestFX/Monocle)), so no display or virtual
framebuffer (e.g. `xvfb`) is required — this also works in CI. Verified
green on both JDK 26 and JDK 27 (the surefire config opens the internal
JavaFX/Monocle packages needed on newer, stricter-module-system JDKs).
To run the UI tests against a real, visible JavaFX window instead, use
the `headful` Maven profile:

```bash
mvn test -Pheadful
```

## Project layout

```
src/main/java/ste/viewdown/    application source code
src/main/resources/ste/viewdown/MainApp.fxml   main window layout (menu bar)
src/main/dist/bin/             start script(s) bundled into the distribution archive
src/main/assembly/dist.xml     maven-assembly-plugin descriptor for the distribution archive
src/test/java/ste/viewdown/    unit and UI tests
uzz/                            knowledge base: project docs and user stories (uzz/stories/index.md)
```

See [`uzz/stories/scope.md`](uzz/stories/scope.md) and
[`uzz/stories/index.md`](uzz/stories/index.md) for the feature overview and
user stories.
