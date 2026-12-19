package ste.viewdown;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import javafx.collections.ObservableList;
import javafx.scene.control.TreeItem;

/**
 * A {@link TreeItem} backed by a {@link java.nio.file.Path}, lazily loading its
 * children the first time they are requested and filtering them so that only
 * markdown files and directories that (transitively) contain markdown files
 * are shown, as decided by {@link MarkdownFileFilter}.
 *
 * <p>By default the first {@link #getChildren()} call loads synchronously. An
 * item created with {@code asyncLoading} instead returns an empty list at
 * once, lists the directory on a background thread and fills the children in
 * on the JavaFX Application Thread when done, so large trees never block the
 * UI. {@link #loadNow()} forces a synchronous load either way. All state is
 * confined to the FX thread (or the caller's thread in synchronous mode).
 */
public class PathTreeItem extends TreeItem<Path> {

    private enum State { NOT_LOADED, LOADING, LOADED }

    private record Entry(Path path, boolean directory) {
    }

    private final boolean directory;
    private final boolean asyncLoading;
    private final DirectoryRelevance relevance;
    private State state = State.NOT_LOADED;

    public PathTreeItem(Path path) {
        this(path, false);
    }

    public PathTreeItem(Path path, boolean asyncLoading) {
        this(path, Files.isDirectory(path), asyncLoading, new DirectoryRelevance());
    }

    private PathTreeItem(Path path, boolean directory, boolean asyncLoading, DirectoryRelevance relevance) {
        super(path);
        this.directory = directory;
        this.asyncLoading = asyncLoading;
        this.relevance = relevance;
    }

    @Override
    public boolean isLeaf() {
        return !directory;
    }

    @Override
    public ObservableList<TreeItem<Path>> getChildren() {
        if (state == State.NOT_LOADED) {
            if (asyncLoading) {
                loadInBackground();
            } else {
                loadNow();
            }
        }
        return super.getChildren();
    }

    /** Loads the children synchronously on the calling thread, unless already loaded. */
    public void loadNow() {
        if (state != State.LOADED) {
            applyChildren(loadChildren());
        }
    }

    /** Stops any ongoing background scan below this item; call when the tree is discarded. */
    public void dispose() {
        relevance.cancel();
    }

    private void loadInBackground() {
        state = State.LOADING;
        CompletableFuture.supplyAsync(this::loadChildren, FxBackground.io())
                .whenComplete((children, error) -> FxBackground.runOnFx(() -> {
                    if (state == State.LOADING) {
                        applyChildren(error == null ? children : List.of());
                    }
                }));
    }

    private void applyChildren(List<TreeItem<Path>> children) {
        state = State.LOADED;
        super.getChildren().setAll(children);
    }

    /**
     * Re-reads this directory and every loaded directory below it on a
     * background thread, then reconciles the children on the FX thread.
     * Items whose path is still listed are kept, so expansion, loaded
     * subtrees and selection survive. Does nothing if the children were never
     * loaded, as they will be read fresh when first requested.
     */
    public void refresh() {
        relevance.reset();
        refreshInBackground();
    }

    /** Synchronous variant of {@link #refresh()} running on the calling thread. */
    void refreshNow() {
        relevance.reset();
        refreshRecursively();
    }

    private void refreshInBackground() {
        if (state != State.LOADED || isLeaf()) {
            return;
        }
        CompletableFuture.supplyAsync(this::scanEntries, FxBackground.io())
                .thenAccept(entries -> FxBackground.runOnFx(() -> {
                    if (state == State.LOADED && !relevance.isCancelled()) {
                        reconcile(entries).forEach(PathTreeItem::refreshInBackground);
                    }
                }));
    }

    private void refreshRecursively() {
        if (state == State.LOADED && !isLeaf()) {
            reconcile(scanEntries()).forEach(PathTreeItem::refreshRecursively);
        }
    }

    /** Applies the listed entries, reusing existing items; returns the reused directory items. */
    private List<PathTreeItem> reconcile(List<Entry> entries) {
        Map<Path, PathTreeItem> existing = new HashMap<>();
        for (TreeItem<Path> child : super.getChildren()) {
            existing.put(child.getValue(), (PathTreeItem) child);
        }
        List<TreeItem<Path>> updated = new ArrayList<>();
        List<PathTreeItem> reused = new ArrayList<>();
        for (Entry entry : entries) {
            PathTreeItem item = existing.get(entry.path());
            if (item != null && item.directory == entry.directory()) {
                if (item.directory) {
                    reused.add(item);
                }
            } else {
                item = new PathTreeItem(entry.path(), entry.directory(), asyncLoading, relevance);
            }
            updated.add(item);
        }
        ObservableList<TreeItem<Path>> children = super.getChildren();
        children.removeIf(child -> !updated.contains(child));
        for (int i = 0; i < updated.size(); i++) {
            if (i >= children.size() || children.get(i) != updated.get(i)) {
                children.add(i, updated.get(i));
            }
        }
        return reused;
    }

    private List<TreeItem<Path>> loadChildren() {
        List<TreeItem<Path>> children = new ArrayList<>();
        for (Entry entry : scanEntries()) {
            children.add(new PathTreeItem(entry.path(), entry.directory(), asyncLoading, relevance));
        }
        return children;
    }

    private List<Entry> scanEntries() {
        if (isLeaf()) {
            return List.of();
        }
        List<Entry> relevantChildren = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(getValue())) {
            for (Path child : stream) {
                Entry entry = relevantEntry(child);
                if (entry != null) {
                    relevantChildren.add(entry);
                }
            }
        } catch (IOException | UncheckedIOException e) {
            return List.of();
        }
        Comparator<Entry> byDirectoryFirstThenName = Comparator
                .comparing(Entry::directory).reversed()
                .thenComparing(entry -> entry.path().getFileName().toString(), String.CASE_INSENSITIVE_ORDER);
        relevantChildren.sort(byDirectoryFirstThenName);
        return relevantChildren;
    }

    private Entry relevantEntry(Path child) {
        try {
            boolean isDirectory = Files.readAttributes(child, BasicFileAttributes.class).isDirectory();
            boolean relevant = isDirectory ? relevance.isRelevant(child) : MarkdownFileFilter.hasMarkdownExtension(child);
            return relevant ? new Entry(child, isDirectory) : null;
        } catch (IOException e) {
            return null;
        }
    }
}
