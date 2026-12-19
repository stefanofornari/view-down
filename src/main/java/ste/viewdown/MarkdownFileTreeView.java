package ste.viewdown;

import java.io.File;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.util.Callback;

/**
 * A {@link TreeView} showing the markdown files (and directories containing
 * them) below a given base {@link Path}, using {@link PathTreeItem} for lazy
 * loading. Exposes {@link #selectedMarkdownFileProperty()} which is only
 * updated when the user selects a markdown file (directory selections leave
 * it untouched).
 */
public class MarkdownFileTreeView extends TreeView<Path> {

    /** CSS style class applied to tree cells whose file matches the current search. */
    public static final String SEARCH_MATCH_STYLE_CLASS = "search-match";

    private final ReadOnlyObjectWrapper<Path> selectedMarkdownFile = new ReadOnlyObjectWrapper<>(null);
    private Path basePath;
    private DirectoryWatcher watcher;
    private Set<Path> highlightedPaths = Collections.emptySet();
    private Runnable saveAsAction = () -> { };
    private Runnable exportToPdfAction = () -> { };
    private CopyAction copyAction = (text, screenX, screenY) -> { };
    private Path archiveFile;

    /** Receives the text copied from the tree and the screen position of the request, to anchor feedback. */
    @FunctionalInterface
    public interface CopyAction {
        void copy(String text, double screenX, double screenY);
    }

    public MarkdownFileTreeView() {
        setShowRoot(true);
        setCellFactory(fileNameCellFactory());

        getSelectionModel().selectedItemProperty().addListener((observable, oldItem, newItem) -> {
            if (newItem != null && isMarkdownFileItem(newItem)) {
                selectedMarkdownFile.set(newItem.getValue());
            }
        });
    }

    public MarkdownFileTreeView(Path basePath) {
        this();
        basePath(basePath);
    }

    public Path basePath() {
        return basePath;
    }

    /**
     * Replaces the tree's root with a new one rooted at {@code basePath},
     * discarding any previously loaded nodes and the current selection.
     */
    public void basePath(Path basePath) {
        this.basePath = basePath;
        this.archiveFile = null;
        if (getRoot() instanceof PathTreeItem previousRoot) {
            previousRoot.dispose();
        }
        PathTreeItem root = new PathTreeItem(basePath, true);
        root.setExpanded(true);
        root.addEventHandler(TreeItem.<Path>branchExpandedEvent(), event -> {
            if (event.getSource() instanceof PathTreeItem expanded && expanded != root) {
                expanded.refresh();
            }
            watchExpandedDirectories();
        });
        root.addEventHandler(TreeItem.branchCollapsedEvent(), event -> watchExpandedDirectories());
        setRoot(root);
        selectedMarkdownFile.set(null);
        restartWatcher();
    }

    private void restartWatcher() {
        if (watcher != null) {
            watcher.close();
        }
        watcher = new DirectoryWatcher(() -> FxBackground.runOnFx(this::refreshTree),
                Duration.ofMillis(300), Duration.ofSeconds(1));
        watchExpandedDirectories();
    }

    private void refreshTree() {
        if (getRoot() instanceof PathTreeItem root) {
            root.refresh();
            watchExpandedDirectories();
        }
    }

    /** Only the directories whose children are visible are watched; others are refreshed when expanded. */
    private void watchExpandedDirectories() {
        Set<Path> directories = new HashSet<>();
        if (getRoot() != null) {
            collectExpandedDirectories(getRoot(), directories);
        }
        watcher.watch(directories);
    }

    private static void collectExpandedDirectories(TreeItem<Path> item, Set<Path> directories) {
        if (item.isLeaf() || !item.isExpanded()) {
            return;
        }
        directories.add(item.getValue());
        for (TreeItem<Path> child : item.getChildren()) {
            collectExpandedDirectories(child, directories);
        }
    }

    /**
     * Sets the actions run by the context menu of markdown file cells. The
     * cell is selected when its menu is requested, so the actions operate on
     * the selected markdown file.
     */
    public void fileActions(Runnable saveAs, Runnable exportToPdf) {
        this.saveAsAction = saveAs;
        this.exportToPdfAction = exportToPdf;
    }

    /** Sets the receiver of the text copied by the context menu's copy items. */
    public void copyAction(CopyAction copyAction) {
        this.copyAction = copyAction;
    }

    /** Sets the archive file that the current base path (an archive root) belongs to, or {@code null}. */
    public void archiveFile(Path archiveFile) {
        this.archiveFile = archiveFile;
    }

    String nameOf(Path path) {
        Path fileName = path.getFileName();
        if (fileName != null) {
            return fileName.toString();
        }
        Path archiveName = archiveFile == null ? null : archiveFile.getFileName();
        return archiveName != null ? archiveName.toString() : path.toString();
    }

    String fullPathOf(Path path) {
        return archiveFile == null
                ? path.toAbsolutePath().toString()
                : archiveFile.toAbsolutePath() + "!" + path;
    }

    String relativePathOf(Path path) {
        Path relative = basePath.relativize(path);
        return String.join(File.separator,
                java.util.stream.StreamSupport.stream(relative.spliterator(), false).map(Path::toString).toList());
    }

    public ReadOnlyObjectProperty<Path> selectedMarkdownFileProperty() {
        return selectedMarkdownFile.getReadOnlyProperty();
    }

    /**
     * Marks each of the given paths as a search match: their cells get
     * {@link #SEARCH_MATCH_STYLE_CLASS}, their ancestor directories are
     * expanded, and the first match is scrolled into view so the highlights
     * are actually visible.
     */
    public void highlightMatches(Set<Path> matches) {
        this.highlightedPaths = Set.copyOf(matches);
        List<TreeItem<Path>> expandedMatches = highlightedPaths.stream()
                .sorted(java.util.Comparator.comparing(Path::toString))
                .map(this::expandAncestorsAndFind)
                .filter(java.util.Objects::nonNull)
                .toList();
        refresh();
        if (!expandedMatches.isEmpty()) {
            int row = getRow(expandedMatches.get(0));
            if (row >= 0) {
                scrollTo(row);
            }
        }
    }

    /**
     * Selects the markdown file {@code path}, expanding its ancestors and
     * scrolling it into view; this updates {@link #selectedMarkdownFileProperty()}
     * as a user selection would. Returns {@code false}, leaving the selection
     * unchanged, when the tree has no markdown file entry for {@code path}.
     */
    public boolean select(Path path) {
        TreeItem<Path> item = expandAncestorsAndFind(path);
        if (!isMarkdownFileItem(item)) {
            return false;
        }
        getSelectionModel().select(item);
        int row = getRow(item);
        if (row >= 0) {
            scrollTo(row);
        }
        return true;
    }

    /** Clears any highlighted search matches. */
    public void clearHighlights() {
        this.highlightedPaths = Collections.emptySet();
        refresh();
    }

    /** Returns whether {@code path} is currently highlighted as a search match. */
    boolean isHighlighted(Path path) {
        return highlightedPaths.contains(path);
    }

    /** Whether {@code item} is a markdown file leaf; decided without touching the file system. */
    private static boolean isMarkdownFileItem(TreeItem<Path> item) {
        return item != null && item.isLeaf() && MarkdownFileFilter.hasMarkdownExtension(item.getValue());
    }

    private TreeItem<Path> expandAncestorsAndFind(Path match) {
        TreeItem<Path> current = getRoot();
        if (current == null || !match.startsWith(current.getValue())) {
            return null;
        }
        if (current instanceof PathTreeItem pathItem) {
            pathItem.loadNow();
        }
        while (!current.getValue().equals(match)) {
            TreeItem<Path> child = current.getChildren().stream()
                    .filter(candidate -> match.startsWith(candidate.getValue()))
                    .findFirst()
                    .orElse(null);
            if (child == null) {
                return null;
            }
            current.setExpanded(true);
            current = child;
            if (current instanceof PathTreeItem pathItem) {
                pathItem.loadNow();
            }
        }
        return current;
    }

    private Callback<TreeView<Path>, TreeCell<Path>> fileNameCellFactory() {
        return treeView -> new TreeCell<>() {
            private double screenX;
            private double screenY;
            private final List<MenuItem> relativePathItems = new java.util.ArrayList<>();
            private final ContextMenu directoryMenu = new ContextMenu(copyItems().toArray(MenuItem[]::new));
            private final ContextMenu fileMenu = buildFileMenu();

            {
                setOnContextMenuRequested(event -> {
                    screenX = event.getScreenX();
                    screenY = event.getScreenY();
                    if (getTreeItem() != null) {
                        treeView.getSelectionModel().select(getTreeItem());
                    }
                });
            }

            private List<MenuItem> copyItems() {
                MenuItem name = new MenuItem("Copy name");
                name.setOnAction(event -> copy(MarkdownFileTreeView.this.nameOf(getItem())));
                MenuItem fullPath = new MenuItem("Copy full path");
                fullPath.setOnAction(event -> copy(fullPathOf(getItem())));
                MenuItem relativePath = new MenuItem("Copy relative path");
                relativePath.setOnAction(event -> copy(relativePathOf(getItem())));
                relativePathItems.add(relativePath);
                return List.of(name, fullPath, relativePath);
            }

            private ContextMenu buildFileMenu() {
                MenuItem saveAs = new MenuItem("Save as...");
                saveAs.setOnAction(event -> saveAsAction.run());
                MenuItem exportToPdf = new MenuItem("Export to PDF...");
                exportToPdf.setOnAction(event -> exportToPdfAction.run());
                ContextMenu menu = new ContextMenu(saveAs, exportToPdf, new SeparatorMenuItem());
                menu.getItems().addAll(copyItems());
                return menu;
            }

            private void copy(String text) {
                copyAction.copy(text, screenX, screenY);
            }

            @Override
            protected void updateItem(Path item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().remove(SEARCH_MATCH_STYLE_CLASS);
                if (empty || item == null) {
                    setContextMenu(null);
                    setText(null);
                } else {
                    setContextMenu(isMarkdownFileItem(getTreeItem()) ? fileMenu : directoryMenu);
                    relativePathItems.forEach(relativePath -> relativePath.setDisable(item.equals(basePath)));
                    Path fileName = item.getFileName();
                    setText(fileName != null ? fileName.toString() : item.toString());
                    if (highlightedPaths.contains(item)) {
                        getStyleClass().add(SEARCH_MATCH_STYLE_CLASS);
                    }
                }
            }
        };
    }
}
