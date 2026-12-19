package ste.viewdown;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Decides which paths are relevant for the markdown file navigator:
 * directories (that transitively contain at least one markdown file)
 * and regular files with a {@code .md} extension.
 */
public final class MarkdownFileFilter {

    public static final String MARKDOWN_EXTENSION = ".md";

    private MarkdownFileFilter() {
    }

    public static boolean isMarkdownFile(Path path) {
        return path != null && hasMarkdownExtension(path) && !Files.isDirectory(path);
    }

    /** Name-only check (no file system access): whether {@code path} ends with {@value #MARKDOWN_EXTENSION}. */
    public static boolean hasMarkdownExtension(Path path) {
        if (path == null) {
            return false;
        }
        String fileName = path.getFileName() == null ? "" : path.getFileName().toString();
        return fileName.toLowerCase(Locale.ROOT).endsWith(MARKDOWN_EXTENSION);
    }

    /**
     * A directory is relevant when it (recursively) contains at least one markdown file.
     * This avoids cluttering the tree with directories that hold no markdown content.
     */
    public static boolean isRelevantDirectory(Path path) {
        if (path == null || !Files.isDirectory(path)) {
            return false;
        }
        return new DirectoryRelevance().isRelevant(path);
    }

    public static boolean isRelevant(Path path) {
        return isMarkdownFile(path) || isRelevantDirectory(path);
    }
}
