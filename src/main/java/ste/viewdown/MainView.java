package ste.viewdown;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import ste.viewdown.jira.Jira2Markdown;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import atlantafx.base.controls.Breadcrumbs;

/**
 * The main application view: a {@link SplitPane} whose left item stacks a
 * search field/button (an AtlantaFX {@code InputGroup}, declared in {@code
 * MainView.fxml}) on top of a {@link MarkdownFileTreeView}, and whose right
 * item is a {@link MarkdownRenderer}. Selecting a markdown file in the tree
 * loads and renders its content. The entire static layout, including both
 * the left pane's search field/button and the right pane's {@code
 * MarkdownRenderer} (built via its {@link MarkdownRenderer#create()} static
 * factory, which reads {@link javafx.application.HostServices} from {@link
 * MainApp#hostServices()}), is declared in {@code MainView.fxml} (this class
 * acts as its own {@code fx:controller}/{@code fx:root}), including the
 * {@link MarkdownFileTreeView} itself (built via its no-arg constructor).
 * Only the tree's base path, known solely at {@code MainView} construction
 * time, is set in Java once the FXML-declared layout is loaded. Also exposes
 * {@link #documentTitleProperty()}, updated whenever the selected markdown
 * file changes (to the file's full path plus its YAML front matter {@code
 * title}, if any), or cleared when no file is selected, so callers (e.g.
 * {@code MainApp}) can reflect it in the window title.
 */
public class MainView extends SplitPane {

    private static final double LEFT_DIVIDER_POSITION = 0.3;

    /**
     * Matches a leading YAML front matter block delimited by {@code ---}
     * lines, e.g.:
     * <pre>
     * ---
     * atlcli:
     *   id: "1371308163"
     *   title: "LINK UTILI"
     * ---
     * </pre>
     */
    private final Pattern frontMatterPattern = Pattern.compile("\\A---\\R(.*?)\\R---\\R?", Pattern.DOTALL);

    /** Matches a {@code title: "..."} (or unquoted) line within a front matter block. */
    private final Pattern frontMatterTitlePattern =
            Pattern.compile("(?m)^[ \\t]*title:[ \\t]*\"?([^\"\\r\\n]*?)\"?[ \\t]*$");

    @FXML
    private MarkdownFileTreeView treeView;

    @FXML
    private MarkdownRenderer renderer;

    @FXML
    private TextField searchField;

    @FXML
    private Button searchButton;

    @FXML
    private HBox trailHolder;

    private static final int MAX_TRAIL = 10;

    private final Breadcrumbs<Path> trailBar = new Breadcrumbs<>();
    private java.util.List<Path> trail = java.util.List.of();
    /** How the next selection changes the trail; {@code null} means a fresh start (user selection). */
    private java.util.function.BiFunction<java.util.List<Path>, Path, java.util.List<Path>> pendingTrailChange;

    private int selectionSequence;
    private String pendingFragment;

    private Duration reloadDebounce = Duration.ofMillis(300);
    private Duration reloadPoll = Duration.ofSeconds(1);
    private DirectoryWatcher documentWatcher;
    private FileSignature shownSignature;
    private int reloadAttempt;
    private java.util.function.Consumer<String> reloadErrorReporter =
            message -> new Alert(Alert.AlertType.ERROR, message).show();
    private int documentReloads;

    private final ReadOnlyStringWrapper documentTitle = new ReadOnlyStringWrapper();

    private final Jira2Markdown jira2Markdown = new Jira2Markdown() {};

    public MainView(Path basePath) {
        loadFxml();

        treeView.basePath(basePath);
        setDividerPositions(LEFT_DIVIDER_POSITION);

        treeView.fileActions(() -> renderer.contextMenu().saveAs(), () -> renderer.contextMenu().exportToPdf());
        treeView.copyAction(renderer.contextMenu()::copyText);
        treeView.selectedMarkdownFileProperty()
                .addListener((observable, oldFile, newFile) -> onMarkdownFileSelected(newFile));
        renderer.setRelativeLinkHandler(this::onRelativeLink);
        setUpTrailBar();
    }

    private void setUpTrailBar() {
        trailBar.setAutoNavigationEnabled(false);
        trailBar.setCrumbFactory(crumb -> {
            Path file = crumb.getValue();
            javafx.scene.control.Button button = new Button(String.valueOf(file.getFileName()));
            button.setTooltip(new javafx.scene.control.Tooltip(file.toString()));
            button.getStyleClass().add("trail-crumb");
            if (crumb.isLast()) {
                button.getStyleClass().add("trail-crumb-last");
            }
            return button;
        });
        trailBar.setOnCrumbAction(event -> onCrumbSelected(event.getSelectedCrumb()));
        trailHolder.getChildren().add(trailBar);
    }

    /** The documents reached by following links, oldest first; the last is the open one. */
    java.util.List<Path> trail() {
        return trail;
    }

    Breadcrumbs<Path> trailBar() {
        return trailBar;
    }

    private void refreshTrailBar() {
        boolean visible = trail.size() >= 2;
        trailHolder.setVisible(visible);
        trailHolder.setManaged(visible);
        if (visible) {
            trailBar.setSelectedCrumb(Breadcrumbs.buildTreeModel(trail.toArray(Path[]::new)));
        }
    }

    private void updateTrail(Path openedFile) {
        var change = pendingTrailChange;
        pendingTrailChange = null;
        if (openedFile == null) {
            trail = java.util.List.of();
        } else if (change == null) {
            trail = java.util.List.of(openedFile);
        } else {
            trail = change.apply(trail, openedFile);
        }
        refreshTrailBar();
    }

    private void onCrumbSelected(Breadcrumbs.BreadCrumbItem<Path> crumb) {
        int index = -1;
        for (var item = crumb; item != null; item = (Breadcrumbs.BreadCrumbItem<Path>) item.getParent()) {
            index++;
        }
        if (index == trail.size() - 1) {
            return;
        }
        Path target = trail.get(index);
        int keep = index + 1;
        CompletableFuture.supplyAsync(() -> Files.isRegularFile(target) && Files.isReadable(target),
                FxBackground.io())
                .whenComplete((reachable, error) -> FxBackground.runOnFx(() -> {
                    boolean opened = Boolean.TRUE.equals(reachable) && openWithTrail(target, null,
                            (current, file) -> java.util.List.copyOf(current.subList(0, keep)));
                    if (!opened) {
                        renderer.contextMenu().showNotice("Link not reachable");
                    }
                }));
    }

    private boolean openWithTrail(Path target, String fragment,
            java.util.function.BiFunction<java.util.List<Path>, Path, java.util.List<Path>> change) {
        pendingTrailChange = change;
        pendingFragment = fragment;
        try {
            return treeView.select(target);
        } finally {
            pendingTrailChange = null;
            pendingFragment = null;
        }
    }

    /**
     * Follows a relative link of the open document: a Markdown file inside the
     * base path is opened by selecting it in the tree, then scrolled to the
     * link's {@code #section} if it has one; anything else goes to the platform.
     */
    private void onRelativeLink(String href) {
        Path document = treeView.selectedMarkdownFileProperty().get();
        Path target = document == null ? null : resolveLink(document, href);
        if (target == null) {
            return;
        }
        int hash = href.indexOf('#');
        String fragment = hash >= 0 ? href.substring(hash + 1) : null;
        if (target.equals(document)) {
            if (fragment != null) {
                renderer.scrollToAnchor(fragment);
            }
            return;
        }
        if (!MarkdownFileFilter.hasMarkdownExtension(target)) {
            if (target.getFileSystem() == java.nio.file.FileSystems.getDefault()) {
                renderer.openExternally(target.toUri().toString());
            } else {
                renderer.contextMenu().showNotice("Link not reachable");
            }
            return;
        }
        boolean insideBase = target.startsWith(treeView.basePath());
        CompletableFuture.supplyAsync(() -> insideBase && Files.isRegularFile(target) && Files.isReadable(target),
                FxBackground.io())
                .whenComplete((reachable, error) -> FxBackground.runOnFx(() -> {
                    if (!openLinkedDocument(target, fragment, Boolean.TRUE.equals(reachable))) {
                        renderer.contextMenu().showNotice("Link not reachable");
                    }
                }));
    }

    private boolean openLinkedDocument(Path target, String fragment, boolean reachable) {
        if (!reachable) {
            return false;
        }
        return openWithTrail(target, fragment, (current, file) -> {
            var extended = new java.util.ArrayList<>(current);
            extended.add(file);
            return java.util.List.copyOf(extended.subList(Math.max(0, extended.size() - MAX_TRAIL), extended.size()));
        });
    }

    /** Resolves {@code href} (without query and fragment, percent-decoded) against the folder of {@code document}. */
    private static Path resolveLink(Path document, String href) {
        String location = href;
        int cut = location.indexOf('#');
        location = cut >= 0 ? location.substring(0, cut) : location;
        cut = location.indexOf('?');
        location = cut >= 0 ? location.substring(0, cut) : location;
        try {
            location = new java.net.URI(location).getPath();
        } catch (java.net.URISyntaxException e) {
            // keep the text as written
        }
        if (location == null || location.isEmpty()) {
            return document;
        }
        try {
            Path folder = document.getParent();
            return (folder == null ? document.getFileSystem().getPath("") : folder).resolve(location).normalize();
        } catch (java.nio.file.InvalidPathException e) {
            return null;
        }
    }

    private void loadFxml() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("MainView.fxml"));
            loader.setRoot(this);
            loader.setController(this);
            loader.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public Path basePath() {
        return treeView.basePath();
    }

    public MarkdownFileTreeView treeView() {
        return treeView;
    }

    public MarkdownRenderer renderer() {
        return renderer;
    }

    public TextField searchField() {
        return searchField;
    }

    public Button searchButton() {
        return searchButton;
    }

    /**
     * The currently viewed document's full path plus its YAML front matter
     * {@code title} (if any), or {@code null} when no markdown file is
     * selected. Updated whenever the tree's selection changes.
     */
    public ReadOnlyStringProperty documentTitleProperty() {
        return documentTitle.getReadOnlyProperty();
    }

    /**
     * Points the file navigator at a new base path, discarding any
     * previously rendered content and clearing any active search
     * highlighting.
     */
    public void basePath(Path basePath) {
        selectionSequence++;
        stopWatchingDocument();
        treeView.basePath(basePath);
        treeView.clearHighlights();
        renderer.clearHighlight();
        renderer.render(null);
        renderer.contextMenu().documentSource(null);
        documentTitle.set(null);
    }

    /** The outcome of reading a selected file: either rendered markdown plus title, or an error message. */
    private record LoadedDocument(String markdown, String title) {
    }

    /** What identifies a version of a file on disk; a file replaced by rename changes size, time or key. */
    private record FileSignature(long size, long modifiedMillis, Object fileKey) {

        static FileSignature of(Path file) throws IOException {
            var attributes = Files.readAttributes(file, java.nio.file.attribute.BasicFileAttributes.class);
            return new FileSignature(attributes.size(), attributes.lastModifiedTime().toMillis(),
                    attributes.fileKey());
        }
    }

    /** Sets how a changed open document is detected: quiet period before reloading, and polling interval. */
    void documentWatchTiming(Duration debounce, Duration poll) {
        this.reloadDebounce = debounce;
        this.reloadPoll = poll;
    }

    /**
     * Disables the search field and button, explaining {@code reason} in the field's prompt and
     * tooltip; {@code null} makes search available again.
     */
    public void searchUnavailable(String reason) {
        boolean unavailable = reason != null;
        searchField.setDisable(unavailable);
        searchButton.setDisable(unavailable);
        searchField.setPromptText(unavailable ? "Search unavailable" : "Search...");
        searchField.setTooltip(unavailable ? new javafx.scene.control.Tooltip(reason) : null);
    }

    /** Replaces the alert shown when the open document cannot be reloaded. */
    void reloadErrorReporter(java.util.function.Consumer<String> reporter) {
        this.reloadErrorReporter = reporter;
    }

    /** How many times the open document was reloaded after a change on disk. */
    int documentReloads() {
        return documentReloads;
    }

    private void onMarkdownFileSelected(Path markdownFile) {
        int sequence = ++selectionSequence;
        String fragment = pendingFragment;
        pendingFragment = null;
        updateTrail(markdownFile);
        stopWatchingDocument();
        renderer.contextMenu().documentSource(markdownFile);
        if (markdownFile == null) {
            documentTitle.set(null);
            return;
        }
        watchDocument(markdownFile, sequence);
        CompletableFuture.supplyAsync(() -> loadDocument(markdownFile), FxBackground.io())
                .whenComplete((document, error) -> FxBackground.runOnFx(() -> {
                    // A newer selection (or a base path switch) supersedes this one.
                    if (sequence != selectionSequence) {
                        return;
                    }
                    LoadedDocument shown = error == null ? document : readFailure(markdownFile, error);
                    renderer.render(shown.markdown(), fragment);
                    documentTitle.set(shown.title());
                }));
    }

    private LoadedDocument loadDocument(Path markdownFile) {
        try {
            return readDocument(markdownFile);
        } catch (IOException | UncheckedIOException e) {
            return readFailure(markdownFile, e);
        }
    }

    private LoadedDocument readDocument(Path markdownFile) throws IOException {
        String content = Files.readString(markdownFile);
        return new LoadedDocument(jira2Markdown.convert(content, markdownFile),
                documentTitleFor(markdownFile, content));
    }

    private void watchDocument(Path markdownFile, int sequence) {
        Path folder = markdownFile.toAbsolutePath().getParent();
        if (folder == null) {
            return;
        }
        shownSignature = signatureOrNull(markdownFile);
        documentWatcher = new DirectoryWatcher(
                () -> FxBackground.runOnFx(() -> reloadIfChanged(markdownFile, sequence)),
                reloadDebounce, reloadPoll);
        documentWatcher.watch(Set.of(folder));
    }

    private void stopWatchingDocument() {
        reloadAttempt++;
        shownSignature = null;
        renderer.notice(null);
        if (documentWatcher != null) {
            documentWatcher.close();
            documentWatcher = null;
        }
    }

    private static FileSignature signatureOrNull(Path file) {
        try {
            return FileSignature.of(file);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** Re-reads the open document if its file differs from what is shown; a failed read keeps the previous content. */
    private void reloadIfChanged(Path markdownFile, int sequence) {
        if (sequence != selectionSequence) {
            return;
        }
        int attempt = ++reloadAttempt;
        FileSignature previous = shownSignature;
        CompletableFuture.supplyAsync(() -> readIfChanged(markdownFile, previous), FxBackground.io())
                .whenComplete((result, error) -> FxBackground.runOnFx(() -> {
                    if (sequence != selectionSequence || attempt != reloadAttempt) {
                        return;
                    }
                    if (error != null) {
                        reloadErrorReporter.accept("Unable to reload " + markdownFile.getFileName() + ": "
                                + (error.getCause() != null ? error.getCause().getMessage() : error.getMessage()));
                    } else if (result.isPresent() && result.get() == Reloaded.MISSING) {
                        shownSignature = null;
                        renderer.notice("This file is no longer available; showing its last content.");
                    } else if (result.isPresent()) {
                        shownSignature = result.get().signature();
                        renderer.notice(null);
                        documentReloads++;
                        renderer.rerender(result.get().document().markdown());
                        documentTitle.set(result.get().document().title());
                    }
                }));
    }

    private record Reloaded(FileSignature signature, LoadedDocument document) {

        /** The file is gone: the last content stays and a notice is shown. */
        static final Reloaded MISSING = new Reloaded(null, null);
    }

    private java.util.Optional<Reloaded> readIfChanged(Path markdownFile, FileSignature previous) {
        try {
            FileSignature current = FileSignature.of(markdownFile);
            if (current.equals(previous)) {
                return java.util.Optional.empty();
            }
            return java.util.Optional.of(new Reloaded(current, readDocument(markdownFile)));
        } catch (NoSuchFileException e) {
            return java.util.Optional.of(Reloaded.MISSING);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private LoadedDocument readFailure(Path markdownFile, Throwable error) {
        Throwable cause = error instanceof java.util.concurrent.CompletionException && error.getCause() != null
                ? error.getCause() : error;
        return new LoadedDocument("**Error:** unable to read file `" + markdownFile.getFileName() + "`: "
                + cause.getMessage(), null);
    }

    /**
     * Builds the document title for {@code markdownFile}: its full path,
     * followed by a space and its YAML front matter {@code title} value (if
     * {@code content} starts with a front matter block containing one).
     */
    private String documentTitleFor(Path markdownFile, String content) {
        String pathText = markdownFile.toString();
        Matcher frontMatterMatcher = frontMatterPattern.matcher(content);
        if (!frontMatterMatcher.find()) {
            return pathText;
        }
        Matcher titleMatcher = frontMatterTitlePattern.matcher(frontMatterMatcher.group(1));
        if (!titleMatcher.find()) {
            return pathText;
        }
        String title = titleMatcher.group(1).trim();
        return title.isEmpty() ? pathText : pathText + " " + title;
    }
}
