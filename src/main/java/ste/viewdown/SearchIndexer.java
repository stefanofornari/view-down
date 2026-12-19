package ste.viewdown;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Comparator;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;
import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;

/**
 * Builds and maintains a Lucene full-text index of the Markdown files below a
 * given content root, so they can later be searched by content and file
 * name/path. Where the index lives on disk is decided by an
 * {@link IndexLocation} (defaulting to {@link IndexLocation#DEFAULT}, a
 * sibling directory next to the folder/archive being browsed), so it can be
 * reused across runs without re-indexing.
 *
 * <p>{@link #ensureIndexAsync(Path, Path)} and {@link #reindexAsync(Path,
 * Path)} run on a dedicated background thread so indexing never blocks the
 * JavaFX Application Thread. Progress (start/progress/completion) is
 * reported only via {@link java.util.logging} for now; dedicated UI
 * feedback is a future enhancement.
 */
public class SearchIndexer {

    private static final Logger LOGGER = Logger.getLogger(SearchIndexer.class.getName());
    private static final int PROGRESS_LOG_INTERVAL = 50;

    /** Field name storing the indexed file's absolute path (stored, not tokenized). */
    public static final String FIELD_PATH = "path";
    /** Field name storing the indexed file's name (tokenized, searchable). */
    public static final String FIELD_NAME = "name";
    /** Field name storing the indexed file's Markdown content (tokenized, searchable). */
    public static final String FIELD_CONTENT = "content";

    private static final long CANCEL_TIMEOUT_SECONDS = 30;

    private final Set<IndexingJob> jobs = ConcurrentHashMap.newKeySet();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(SearchIndexer::newDaemonThread);

    private static Thread newDaemonThread(Runnable runnable) {
        Thread thread = new Thread(runnable, "search-indexer");
        thread.setDaemon(true);
        return thread;
    }

    /**
     * Returns whether {@code indexDirectory} contains a valid, usable Lucene
     * index.
     */
    public boolean indexExists(Path indexDirectory) {
        if (!Files.isDirectory(indexDirectory)) {
            return false;
        }
        try (Directory directory = FSDirectory.open(indexDirectory)) {
            return DirectoryReader.indexExists(directory);
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Builds a Lucene index at {@code indexDirectory} (created if missing)
     * for every Markdown file found below {@code contentRoot}, indexing its
     * file path, name, and content.
     *
     * <p>The index is first built in a temporary sibling directory and moved
     * into place only once complete, so a failed or cancelled build never
     * leaves a partial index that {@link #indexExists(Path)} would accept.
     * Files that cannot be read (e.g. not valid UTF-8) are skipped.
     */
    public void buildIndex(Path contentRoot, Path indexDirectory) throws IOException {
        buildIndex(contentRoot, indexDirectory, () -> false);
    }

    private void buildIndex(Path contentRoot, Path indexDirectory, BooleanSupplier cancelled) throws IOException {
        LOGGER.info(() -> "Indexing started: " + contentRoot + " -> " + indexDirectory);
        long startTime = System.currentTimeMillis();
        int[] indexedCount = {0};
        Path parent = indexDirectory.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path workDirectory = indexDirectory.resolveSibling(indexDirectory.getFileName() + ".tmp");
        deleteRecursively(workDirectory);
        boolean completed = false;
        try {
            try (Directory directory = FSDirectory.open(workDirectory);
                    IndexWriter writer = new IndexWriter(directory, new IndexWriterConfig(new StandardAnalyzer()))) {
                walkMarkdownFiles(contentRoot, writer, indexedCount, cancelled);
                if (cancelled.getAsBoolean()) {
                    throw new CancellationException("Indexing cancelled: " + contentRoot);
                }
                writer.commit();
            }
            deleteRecursively(indexDirectory);
            Files.move(workDirectory, indexDirectory);
            completed = true;
        } finally {
            if (!completed) {
                deleteRecursively(workDirectory);
            }
        }
        long elapsedMillis = System.currentTimeMillis() - startTime;
        LOGGER.info(() -> "Indexing completed: " + indexedCount[0] + " file(s) indexed in " + elapsedMillis
                + " ms at " + indexDirectory);
    }

    private void walkMarkdownFiles(Path contentRoot, IndexWriter writer, int[] indexedCount,
            BooleanSupplier cancelled) throws IOException {
        Files.walkFileTree(contentRoot, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                if (cancelled.getAsBoolean()) {
                    return FileVisitResult.TERMINATE;
                }
                if (attributes.isRegularFile() && MarkdownFileFilter.isMarkdownFile(file)) {
                    try {
                        indexFile(writer, file, indexedCount);
                    } catch (IOException | UncheckedIOException e) {
                        LOGGER.log(Level.WARNING, "Skipping unreadable file " + file, e);
                    }
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException e) throws IOException {
                if (file.equals(contentRoot)) {
                    throw e;
                }
                LOGGER.log(Level.WARNING, "Skipping inaccessible path " + file, e);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    /**
     * Ensures a search index is available for {@code contentRoot}, reusing
     * the one at {@code indexDirectory} if it already exists, or building it
     * in the background otherwise. Returns the {@link CompletableFuture} tracking the
     * (possibly no-op) background task.
     */
    public CompletableFuture<Void> ensureIndexAsync(Path contentRoot, Path indexDirectory) {
        return submit(cancelled -> {
            if (indexExists(indexDirectory)) {
                LOGGER.info(() -> "Search index already present at " + indexDirectory + ", reusing it");
                return;
            }
            runLogged(() -> buildIndex(contentRoot, indexDirectory, cancelled), contentRoot);
        });
    }

    /**
     * Forces a rebuild of the search index for {@code contentRoot} in the
     * background. Any existing index at {@code indexDirectory} is replaced
     * only once the new one is complete.
     */
    public CompletableFuture<Void> reindexAsync(Path contentRoot, Path indexDirectory) {
        return submit(cancelled -> runLogged(() -> buildIndex(contentRoot, indexDirectory, cancelled), contentRoot));
    }

    /**
     * Cancels every queued and running indexing task and waits (briefly) for
     * the indexing thread to go idle, so the content being indexed (e.g. an
     * archive file system) can safely be closed afterwards. Cancelled tasks'
     * futures complete with a {@link CancellationException}.
     */
    public void cancelAndAwait() {
        jobs.forEach(IndexingJob::cancel);
        try {
            executor.submit(() -> { }).get(CANCEL_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException | RejectedExecutionException e) {
            LOGGER.log(Level.WARNING, "Indexing did not stop in time", e);
        }
    }

    interface IndexingBody {
        void run(BooleanSupplier cancelled);
    }

    private static final class IndexingJob {
        private final AtomicBoolean cancelled = new AtomicBoolean();
        private final CompletableFuture<Void> future = new CompletableFuture<>();

        void cancel() {
            cancelled.set(true);
        }
    }

    CompletableFuture<Void> submit(IndexingBody body) {
        IndexingJob job = new IndexingJob();
        jobs.add(job);
        job.future.whenComplete((result, error) -> jobs.remove(job));
        try {
            executor.execute(() -> {
                try {
                    if (job.cancelled.get()) {
                        job.future.cancel(false);
                        return;
                    }
                    body.run(job.cancelled::get);
                    if (job.cancelled.get()) {
                        job.future.cancel(false);
                    } else {
                        job.future.complete(null);
                    }
                } catch (CancellationException e) {
                    job.future.cancel(false);
                } catch (Throwable e) {
                    job.future.completeExceptionally(e);
                }
            });
        } catch (RejectedExecutionException e) {
            job.future.cancel(false);
        }
        return job.future;
    }

    private interface IndexingTask {
        void run() throws IOException;
    }

    /** Logs an indexing failure and rethrows it, so that the task's future completes exceptionally. */
    private void runLogged(IndexingTask task, Path contentRoot) {
        try {
            task.run();
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Indexing failed for " + contentRoot, e);
            throw new UncheckedIOException(e);
        }
    }

    private void indexFile(IndexWriter writer, Path path, int[] indexedCount) throws IOException {
        String content = Files.readString(path);
        Document document = new Document();
        document.add(new StringField(FIELD_PATH, path.toString(), Field.Store.YES));
        Path fileName = path.getFileName();
        document.add(new TextField(FIELD_NAME, searchableName(fileName), Field.Store.NO));
        document.add(new TextField(FIELD_CONTENT, content, Field.Store.NO));
        writer.addDocument(document);
        indexedCount[0]++;
        if (indexedCount[0] % PROGRESS_LOG_INTERVAL == 0) {
            int countSoFar = indexedCount[0];
            LOGGER.info(() -> "Indexing in progress: " + countSoFar + " file(s) indexed so far");
        }
    }

    /**
     * Replaces punctuation in a file name with spaces so it tokenizes into
     * separate searchable words (e.g. {@code guide.md} -&gt; {@code guide
     * md}), since {@link StandardAnalyzer} otherwise keeps host-like tokens
     * (e.g. {@code guide.md}) together as a single term.
     */
    private String searchableName(Path fileName) {
        if (fileName == null) {
            return "";
        }
        return fileName.toString().replaceAll("[._-]", " ");
    }

    private void deleteRecursively(Path directory) {
        if (!Files.exists(directory)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(directory)) {
            paths.sorted(Comparator.reverseOrder()).forEach(this::deleteQuietly);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void deleteQuietly(Path path) {
        try {
            Files.delete(path);
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Unable to delete " + path, e);
        }
    }

    /** Cancels any indexing and shuts down the background thread; call on application exit. */
    public void shutdown() {
        jobs.forEach(IndexingJob::cancel);
        executor.shutdown();
    }
}
