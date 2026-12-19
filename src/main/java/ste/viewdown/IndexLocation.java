package ste.viewdown;

import java.nio.file.Path;

/**
 * Computes where the Lucene search index for a given source (a folder or
 * archive file) should live on disk. A plain functional interface so it can
 * be used as a method parameter type and swapped out (e.g. in tests).
 */
@FunctionalInterface
public interface IndexLocation {

    /**
     * The default strategy: a sibling directory next to {@code source},
     * named {@code .[name].view-down}, e.g. {@code docs} -&gt;
     * {@code .docs.view-down} in the same parent directory.
     */
    IndexLocation DEFAULT = source -> {
        Path absoluteSource = source.toAbsolutePath().normalize();
        Path fileName = absoluteSource.getFileName();
        String name = fileName != null ? fileName.toString() : absoluteSource.toString();
        Path parent = absoluteSource.getParent();
        if (parent == null) {
            parent = absoluteSource;
        }
        return parent.resolve("." + name + ".view-down");
    };

    Path indexPathOf(Path source);
}
