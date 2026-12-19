package ste.viewdown;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Decides whether a directory (recursively) contains at least one markdown
 * file, remembering every answer so that sibling and nested lookups while
 * building a tree don't rescan the same subtrees. Symlink loops are cut by
 * tracking the real paths currently being scanned, and a scan can be
 * {@linkplain #cancel() cancelled} when its results are no longer wanted.
 * Thread-safe; meant to be shared by all items of one tree.
 */
final class DirectoryRelevance {

    private final Map<Path, Boolean> known = new ConcurrentHashMap<>();
    private volatile boolean cancelled;

    boolean isRelevant(Path directory) {
        return scan(directory, new HashSet<>());
    }

    /** Makes ongoing and future scans return quickly; answers computed afterwards are meaningless. */
    void cancel() {
        cancelled = true;
    }

    /** Forgets every remembered answer, e.g. because the file system changed. */
    void reset() {
        known.clear();
    }

    boolean isCancelled() {
        return cancelled;
    }

    private boolean scan(Path directory, Set<Path> inProgress) {
        Boolean cached = known.get(directory);
        if (cached != null) {
            return cached;
        }
        if (cancelled || !inProgress.add(realPath(directory))) {
            return false;
        }
        boolean relevant = false;
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory)) {
            for (Path child : stream) {
                if (cancelled) {
                    return false;
                }
                if (isRelevantChild(child, inProgress)) {
                    relevant = true;
                    break;
                }
            }
        } catch (IOException | UncheckedIOException e) {
            relevant = false;
        } finally {
            inProgress.remove(realPath(directory));
        }
        known.put(directory, relevant);
        return relevant;
    }

    private boolean isRelevantChild(Path child, Set<Path> inProgress) {
        try {
            BasicFileAttributes attributes = Files.readAttributes(child, BasicFileAttributes.class);
            if (attributes.isDirectory()) {
                return scan(child, inProgress);
            }
            return MarkdownFileFilter.hasMarkdownExtension(child);
        } catch (IOException e) {
            return false;
        }
    }

    private static Path realPath(Path path) {
        try {
            return path.toRealPath();
        } catch (IOException e) {
            return path.toAbsolutePath().normalize();
        }
    }
}
