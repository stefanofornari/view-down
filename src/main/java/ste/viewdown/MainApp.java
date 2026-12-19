package ste.viewdown;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.application.Application;
import javafx.application.HostServices;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.apache.commons.lang3.StringUtils;

/**
 * Application entry point: shows a {@link MainView} rooted at a base directory
 * given as the first command line argument, defaulting to the current working
 * directory when none is provided. Markdown content is rendered with the
 * <a href="https://github.com/raghul-tech/JavaFX-Markdown-Preview">
 * JavaFX-Markdown-Preview</a> component. The UI is styled with an
 * <a href="https://github.com/mkpaz/atlantafx">AtlantaFX</a> theme, "Primer
 * Light" by default, switchable at runtime via {@code File > Theme}. The
 * menu bar also offers picking a new base folder ({@code File > Folder...}),
 * browsing the contents of a zip/jar archive
 * ({@code File > Archive...}, using the JDK's built-in {@code jar}
 * {@link java.nio.file.spi.FileSystemProvider}), or showing application
 * information ({@code Help > About...}). The main window layout is
 * declared in {@code MainApp.fxml} (this class acts as its own {@code
 * fx:controller}); the {@code Theme} submenu is populated at runtime
 * from {@link AppTheme}. The application's {@link HostServices}, needed by
 * components like {@link MarkdownRenderer} but only available once the
 * application has started, is exposed via the static {@link #hostServices()}
 * accessor so such components can be instantiated declaratively (e.g. from
 * FXML via a static factory) without threading the value through every
 * constructor.
 */
public class MainApp extends Application {

    private static final Logger LOGGER = Logger.getLogger(MainApp.class.getName());

    protected static final double INITIAL_WIDTH = 1200;
    protected static final double INITIAL_HEIGHT = 800;
    protected static final int MAX_WINDOW_TITLE_LENGTH = 120;

    private static HostServices hostServices;

    private FileSystem openArchiveFileSystem;
    private Stage stage;
    private MainView mainView;
    private final SearchIndexer searchIndexer = new SearchIndexer();
    private final MarkdownSearchService searchService = new MarkdownSearchService();
    private Path currentContentRoot;
    private Path currentIndexSource;
    private CompletableFuture<?> indexFuture;
    private String pendingSearchQuery;
    private int searchSequence;

    @FXML
    private MenuItem folderItem;

    @FXML
    private MenuItem archiveItem;

    @FXML
    private MenuItem reindexItem;

    @FXML
    private Menu themeMenu;

    @FXML
    private MenuItem quitItem;

    @FXML
    private MenuItem aboutItem;

    @Override
    public void start(Stage stage) {
        applyTheme(AppTheme.DEFAULT);

        Parameters parameters = getParameters();
        List<String> unnamedArguments = parameters != null ? parameters.getUnnamed() : List.of();

        Path basePath = resolveBasePath(unnamedArguments);

        hostServices(getHostServices());
        MainView mainView = new MainView(basePath);
        triggerIndexing(basePath, basePath);

        BorderPane root = buildRoot(stage, mainView);
        root.setCenter(mainView);

        stage.setTitle(windowTitle(basePath));
        Scene scene = new Scene(root, INITIAL_WIDTH, INITIAL_HEIGHT);
        scene.getStylesheets().add(getClass().getResource("MainApp.css").toExternalForm());
        stage.setScene(scene);
        stage.show();
    }

    @Override
    public void stop() {
        searchIndexer.cancelAndAwait();
        searchIndexer.shutdown();
        closeOpenArchive();
    }

    Path resolveBasePath(List<String> unnamedArguments) {
        if (!unnamedArguments.isEmpty()) {
            return Path.of(unnamedArguments.get(0));
        }
        return Path.of(System.getProperty("user.dir"));
    }

    /**
     * The window title for {@code basePath} (no document currently
     * selected), truncated to at most {@value #MAX_WINDOW_TITLE_LENGTH}
     * characters (with an ellipsis in the middle) when longer.
     */
    String windowTitle(Path basePath) {
        return StringUtils.abbreviateMiddle("view-down - " + basePath, "...", MAX_WINDOW_TITLE_LENGTH);
    }

    /**
     * The application's {@link HostServices}, set once at startup (see
     * {@link #start(Stage)}) and consumed by components that need it but
     * can't receive it as a constructor argument (e.g. when instantiated
     * declaratively from FXML via a static factory, as {@link
     * MarkdownRenderer#create()} does). Empty until the application has
     * started (or, in tests, until explicitly set via {@link
     * #hostServices(HostServices)}).
     */
    static Optional<HostServices> hostServices() {
        return Optional.ofNullable(hostServices);
    }

    static void hostServices(HostServices value) {
        hostServices = value;
    }

    MenuBar buildMenuBar(Stage stage, MainView mainView) {
        return (MenuBar) buildRoot(stage, mainView).getTop();
    }

    /**
     * Loads the main window layout from {@code MainApp.fxml} (this instance
     * acting as its own {@code fx:controller}), wires the {@code Theme}
     * submenu (built dynamically from {@link AppTheme}) and the search
     * field/button hosted by {@code mainView}'s left pane, and remembers the
     * given {@code stage}/{@code mainView} so the FXML-declared menu action
     * handlers ({@code onChooseFolder}, {@code onChooseArchive}, {@code
     * onQuit}, {@code onAbout}) can operate on them.
     */
    private BorderPane buildRoot(Stage stage, MainView mainView) {
        this.stage = stage;
        this.mainView = mainView;
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("MainApp.fxml"));
            loader.setController(this);
            BorderPane root = loader.load();
            populateThemeMenu();
            wireSearchField();
            wireWindowTitle();
            return root;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void populateThemeMenu() {
        Menu builtThemeMenu = buildThemeMenu();
        List<MenuItem> items = new ArrayList<>(builtThemeMenu.getItems());
        builtThemeMenu.getItems().clear();
        themeMenu.getItems().setAll(items);
    }

    /**
     * Wires {@code mainView}'s search field/button (declared in {@code
     * MainView.fxml}, hosted above the file tree in the left pane): Enter in
     * the field or clicking the button runs the search. Clearing the field
     * does not discard the active search results: matching files stay
     * highlighted in the tree and matches stay highlighted in the rendered
     * document until the next search (or until the base path changes).
     */
    private void wireSearchField() {
        mainView.searchField().setOnAction(event -> onSearch());
        mainView.searchButton().setOnAction(event -> onSearch());
    }

    /**
     * Reflects {@code mainView}'s {@link MainView#documentTitleProperty()}
     * in the window title: while a markdown file is selected, the title
     * becomes its full path plus its front matter title (if any); once
     * deselected (e.g. after switching the base path), the title falls back
     * to {@link #windowTitle(Path)}.
     */
    private void wireWindowTitle() {
        mainView.documentTitleProperty().addListener((observable, oldValue, newValue) -> updateWindowTitle(newValue));
    }

    private void updateWindowTitle(String documentTitle) {
        if (stage == null) {
            return;
        }
        String title = documentTitle != null
                ? StringUtils.abbreviateMiddle("view-down - " + documentTitle, "...", MAX_WINDOW_TITLE_LENGTH)
                : windowTitle(mainView.basePath());
        stage.setTitle(title);
    }

    Menu buildThemeMenu() {
        ToggleGroup toggleGroup = new ToggleGroup();
        Menu themeMenu = new Menu("Theme");
        for (AppTheme theme : AppTheme.values()) {
            RadioMenuItem themeItem = new RadioMenuItem(theme.displayName());
            themeItem.setToggleGroup(toggleGroup);
            themeItem.setSelected(theme == AppTheme.DEFAULT);
            themeItem.setUserData(theme);
            themeItem.setOnAction(event -> applyTheme(theme));
            themeMenu.getItems().add(themeItem);
        }
        return themeMenu;
    }

    void applyTheme(AppTheme theme) {
        Application.setUserAgentStylesheet(theme.userAgentStylesheet());
    }

    @FXML
    private void onChooseFolder() {
        chooseFolder(stage, mainView);
    }

    @FXML
    private void onChooseArchive() {
        chooseArchive(stage, mainView);
    }

    @FXML
    private void onReindex() {
        reindex();
    }

    @FXML
    private void onSearch() {
        runSearch();
    }

    @FXML
    private void onQuit() {
        Platform.exit();
    }

    @FXML
    private void onAbout() {
        buildAboutAlert(stage).showAndWait();
    }

    /**
     * Runs the search field's current query against the index for the
     * currently open base path, highlighting matching files in the tree and
     * matching occurrences in the rendered document. A blank query leaves the
     * active search (and its highlights) untouched: clearing the field alone
     * does not discard the previous results.
     *
     * <p>When the index is still being built (e.g. the first search right
     * after startup or a folder switch), the query is remembered and applied
     * as soon as indexing completes, so a search is never silently lost
     * against a not-yet-ready index.
     */
    void runSearch() {
        String queryText = mainView != null ? mainView.searchField().getText() : null;
        if (queryText == null || queryText.isBlank()) {
            return;
        }
        if (currentContentRoot == null || currentIndexSource == null) {
            return;
        }
        boolean deferred;
        synchronized (this) {
            deferred = indexFuture != null && !indexFuture.isDone();
            if (deferred) {
                pendingSearchQuery = queryText;
            }
        }
        if (deferred) {
            mainView.treeView().clearHighlights();
            mainView.renderer().highlight(queryText);
            return;
        }
        applySearch(queryText);
    }

    private void applySearch(String queryText) {
        if (currentContentRoot == null || currentIndexSource == null) {
            return;
        }
        int sequence = ++searchSequence;
        Path indexSource = currentIndexSource;
        Path indexDirectory = IndexLocation.DEFAULT.indexPathOf(indexSource);
        FileSystem fileSystem = currentContentRoot.getFileSystem();
        CompletableFuture.supplyAsync(() -> searchService.search(indexDirectory, queryText, fileSystem),
                        FxBackground.io())
                .whenComplete((matches, error) -> FxBackground.runOnFx(() -> {
                    // Ignore results of a superseded search or of a folder that is no longer open.
                    if (sequence != searchSequence || indexSource != currentIndexSource) {
                        return;
                    }
                    Set<Path> found = error == null ? matches : Set.of();
                    LOGGER.log(Level.INFO, "Search for \"{0}\" matched {1} file(s)",
                            new Object[] {queryText, found.size()});
                    mainView.treeView().highlightMatches(found);
                    mainView.renderer().highlight(queryText);
                }));
    }

    /**
     * Applies a search that was requested while indexing was still running.
     * Called on the JavaFX Application Thread once indexing completes.
     */
    private void applyPendingSearch() {
        String queryText;
        synchronized (this) {
            queryText = pendingSearchQuery;
            pendingSearchQuery = null;
        }
        if (queryText != null) {
            applySearch(queryText);
        }
    }

    private void onIndexingComplete(CompletableFuture<?> completed, Throwable error) {
        synchronized (this) {
            // A superseded (e.g. cancelled) run must not consume the query meant for the current one.
            if (completed != indexFuture) {
                return;
            }
        }
        boolean failed = error != null && !(error instanceof java.util.concurrent.CancellationException);
        Runnable update = failed ? () -> showSearchAvailability(unavailableReason(error)) : this::applyPendingSearch;
        try {
            if (Platform.isFxApplicationThread()) {
                update.run();
            } else {
                Platform.runLater(update);
            }
        } catch (IllegalStateException e) {
            // The JavaFX toolkit has already shut down; nothing left to update.
        }
    }

    private void showSearchAvailability(String unavailableReason) {
        Runnable update = () -> {
            if (mainView != null) {
                mainView.searchUnavailable(unavailableReason);
            }
        };
        if (Platform.isFxApplicationThread()) {
            update.run();
        } else {
            Platform.runLater(update);
        }
    }

    private static String unavailableReason(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null && (cause instanceof java.util.concurrent.CompletionException
                || cause instanceof java.io.UncheckedIOException)) {
            cause = cause.getCause();
        }
        String detail = cause.getMessage() != null ? cause.getMessage() : cause.getClass().getSimpleName();
        return "The search index could not be created (" + detail + "). Browsing is not affected.";
    }

    void chooseFolder(Stage stage, MainView mainView) {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Select Folder");
        Path currentBasePath = mainView.basePath();
        if (currentBasePath != null && currentBasePath.getFileSystem() == FileSystems.getDefault()
                && Files.isDirectory(currentBasePath)) {
            chooser.setInitialDirectory(currentBasePath.toFile());
        }
        File selected = chooser.showDialog(stage);
        if (selected != null) {
            searchIndexer.cancelAndAwait();
            closeOpenArchive();
            Path folder = selected.toPath();
            applyBasePath(mainView, stage, folder);
            clearSearch();
            triggerIndexing(folder, folder);
        }
    }

    void chooseArchive(Stage stage, MainView mainView) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select Archive");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Archives", "*.zip", "*.jar"));
        File selected = chooser.showOpenDialog(stage);
        if (selected != null) {
            openArchive(mainView, stage, selected.toPath());
        }
    }

    void openArchive(MainView mainView, Stage stage, Path archiveFile) {
        try {
            FileSystem fileSystem = FileSystems.newFileSystem(archiveFile);
            searchIndexer.cancelAndAwait();
            closeOpenArchive();
            openArchiveFileSystem = fileSystem;
            Path contentRoot = fileSystem.getPath("/");
            applyBasePath(mainView, stage, contentRoot);
            mainView.treeView().archiveFile(archiveFile);
            clearSearch();
            triggerIndexing(contentRoot, archiveFile);
        } catch (IOException e) {
            Alert alert = new Alert(AlertType.ERROR);
            alert.initOwner(stage);
            alert.setTitle("Unable to Open Archive");
            alert.setHeaderText("Unable to open archive `" + archiveFile.getFileName() + "`");
            alert.setContentText(e.getMessage());
            alert.showAndWait();
        }
    }

    FileSystem openArchiveFileSystem() {
        return openArchiveFileSystem;
    }

    void closeOpenArchive() {
        if (openArchiveFileSystem == null) {
            return;
        }
        try {
            openArchiveFileSystem.close();
        } catch (IOException e) {
            // best effort: nothing sensible to do if closing the archive fails
        } finally {
            openArchiveFileSystem = null;
        }
    }

    void applyBasePath(MainView mainView, Stage stage, Path basePath) {
        mainView.basePath(basePath);
        stage.setTitle(windowTitle(basePath));
    }

    private void clearSearch() {
        if (mainView != null) {
            mainView.searchField().clear();
        }
    }

    /**
     * Ensures a search index is available for {@code contentRoot} (the path
     * to walk when indexing, which may live on a non-default file system,
     * e.g. an open archive), storing it in the sibling index directory
     * computed from {@code realSourcePath} (a real, default-file-system
     * path: the folder itself, or the archive file).
     */
    CompletableFuture<?> triggerIndexing(Path contentRoot, Path realSourcePath) {
        Path indexDirectory = IndexLocation.DEFAULT.indexPathOf(realSourcePath);
        searchIndexer.cancelAndAwait();
        CompletableFuture<?> future;
        synchronized (this) {
            currentContentRoot = contentRoot;
            currentIndexSource = realSourcePath;
            pendingSearchQuery = null;
            future = searchIndexer.ensureIndexAsync(contentRoot, indexDirectory);
            indexFuture = future;
        }
        showSearchAvailability(null);
        future.whenComplete((result, error) -> onIndexingComplete(future, error));
        return future;
    }

    CompletableFuture<?> reindex() {
        if (currentContentRoot == null || currentIndexSource == null) {
            return CompletableFuture.completedFuture(null);
        }
        Path indexDirectory = IndexLocation.DEFAULT.indexPathOf(currentIndexSource);
        searchIndexer.cancelAndAwait();
        CompletableFuture<?> future;
        synchronized (this) {
            future = searchIndexer.reindexAsync(currentContentRoot, indexDirectory);
            indexFuture = future;
        }
        showSearchAvailability(null);
        future.whenComplete((result, error) -> onIndexingComplete(future, error));
        return future;
    }

    SearchIndexer searchIndexer() {
        return searchIndexer;
    }

    javafx.scene.control.TextField searchField() {
        return mainView != null ? mainView.searchField() : null;
    }

    Alert buildAboutAlert(Stage owner) {
        Alert alert = new Alert(AlertType.INFORMATION);
        alert.initOwner(owner);
        alert.setTitle("About " + AppInfo.name());
        alert.setHeaderText(AppInfo.name() + " " + AppInfo.version());
        alert.setContentText(
                "View all Markdown files in a folder and its subfolders");
        return alert;
    }

    public static void main(String[] args) {
        launch(args);
    }
}
