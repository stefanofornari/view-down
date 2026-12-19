package ste.viewdown;

import static org.assertj.core.api.BDDAssertions.then;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SearchIndexerTest {

    @TempDir
    Path tempDir;

    private final SearchIndexer indexer = new SearchIndexer();

    @Test
    void index_exists_returns_false_when_the_directory_does_not_exist() {
        Path indexDirectory = tempDir.resolve(".docs.view-down");

        then(indexer.indexExists(indexDirectory)).isFalse();
    }

    @Test
    void index_exists_returns_false_when_the_directory_exists_but_has_no_lucene_index() throws Exception {
        Path indexDirectory = java.nio.file.Files.createDirectory(tempDir.resolve(".docs.view-down"));

        then(indexer.indexExists(indexDirectory)).isFalse();
    }

    @Test
    void build_index_creates_the_index_directory_when_missing() throws Exception {
        Path contentRoot = java.nio.file.Files.createDirectory(tempDir.resolve("docs"));
        Path indexDirectory = tempDir.resolve(".docs.view-down");

        indexer.buildIndex(contentRoot, indexDirectory);

        then(indexer.indexExists(indexDirectory)).isTrue();
    }

    @Test
    void build_index_indexes_every_markdown_file_below_the_content_root() throws Exception {
        Path contentRoot = java.nio.file.Files.createDirectory(tempDir.resolve("docs"));
        java.nio.file.Files.writeString(contentRoot.resolve("readme.md"), "hello world");
        Path sub = java.nio.file.Files.createDirectory(contentRoot.resolve("sub"));
        java.nio.file.Files.writeString(sub.resolve("guide.md"), "another document");
        java.nio.file.Files.writeString(contentRoot.resolve("notes.txt"), "not markdown");
        Path indexDirectory = tempDir.resolve(".docs.view-down");

        indexer.buildIndex(contentRoot, indexDirectory);

        then(documentCount(indexDirectory)).isEqualTo(2);
    }

    @Test
    void build_index_stores_the_indexed_file_path() throws Exception {
        Path contentRoot = java.nio.file.Files.createDirectory(tempDir.resolve("docs"));
        Path readme = java.nio.file.Files.writeString(contentRoot.resolve("readme.md"), "hello world");
        Path indexDirectory = tempDir.resolve(".docs.view-down");

        indexer.buildIndex(contentRoot, indexDirectory);

        then(indexedPaths(indexDirectory)).containsExactly(readme.toString());
    }

    private int documentCount(Path indexDirectory) throws Exception {
        try (org.apache.lucene.store.Directory directory = org.apache.lucene.store.FSDirectory.open(indexDirectory);
                org.apache.lucene.index.DirectoryReader reader = org.apache.lucene.index.DirectoryReader
                        .open(directory)) {
            return reader.numDocs();
        }
    }

    private java.util.List<String> indexedPaths(Path indexDirectory) throws Exception {
        try (org.apache.lucene.store.Directory directory = org.apache.lucene.store.FSDirectory.open(indexDirectory);
                org.apache.lucene.index.DirectoryReader reader = org.apache.lucene.index.DirectoryReader
                        .open(directory)) {
            java.util.List<String> paths = new java.util.ArrayList<>();
            org.apache.lucene.index.StoredFields storedFields = reader.storedFields();
            for (int i = 0; i < reader.maxDoc(); i++) {
                paths.add(storedFields.document(i).get(SearchIndexer.FIELD_PATH));
            }
            return paths;
        }
    }

    @Test
    void ensure_index_async_builds_the_index_when_missing() throws Exception {
        Path contentRoot = java.nio.file.Files.createDirectory(tempDir.resolve("docs"));
        java.nio.file.Files.writeString(contentRoot.resolve("readme.md"), "hello world");
        Path indexDirectory = tempDir.resolve(".docs.view-down");

        indexer.ensureIndexAsync(contentRoot, indexDirectory).get(5, java.util.concurrent.TimeUnit.SECONDS);

        then(indexer.indexExists(indexDirectory)).isTrue();
        then(documentCount(indexDirectory)).isEqualTo(1);
    }

    @Test
    void ensure_index_async_reuses_an_existing_index_without_rebuilding_it() throws Exception {
        Path contentRoot = java.nio.file.Files.createDirectory(tempDir.resolve("docs"));
        java.nio.file.Files.writeString(contentRoot.resolve("readme.md"), "hello world");
        Path indexDirectory = tempDir.resolve(".docs.view-down");
        indexer.buildIndex(contentRoot, indexDirectory);
        java.nio.file.Files.writeString(contentRoot.resolve("another.md"), "more content");

        indexer.ensureIndexAsync(contentRoot, indexDirectory).get(5, java.util.concurrent.TimeUnit.SECONDS);

        then(documentCount(indexDirectory)).isEqualTo(1);
    }

    @Test
    void reindex_async_rebuilds_an_existing_index_from_scratch() throws Exception {
        Path contentRoot = java.nio.file.Files.createDirectory(tempDir.resolve("docs"));
        java.nio.file.Files.writeString(contentRoot.resolve("readme.md"), "hello world");
        Path indexDirectory = tempDir.resolve(".docs.view-down");
        indexer.buildIndex(contentRoot, indexDirectory);
        java.nio.file.Files.writeString(contentRoot.resolve("another.md"), "more content");

        indexer.reindexAsync(contentRoot, indexDirectory).get(5, java.util.concurrent.TimeUnit.SECONDS);

        then(documentCount(indexDirectory)).isEqualTo(2);
    }

    @Test
    void build_index_skips_files_that_are_not_valid_utf8_and_indexes_the_others() throws Exception {
        Path contentRoot = java.nio.file.Files.createDirectory(tempDir.resolve("docs"));
        java.nio.file.Files.writeString(contentRoot.resolve("good.md"), "hello world");
        java.nio.file.Files.write(contentRoot.resolve("bad.md"), new byte[] {(byte) 0xC3, (byte) 0x28, (byte) 0xFF});
        Path indexDirectory = tempDir.resolve(".docs.view-down");

        indexer.buildIndex(contentRoot, indexDirectory);

        then(documentCount(indexDirectory)).isEqualTo(1);
    }

    @Test
    void build_index_leaves_no_index_and_no_temporary_directory_when_it_fails() throws Exception {
        Path missingRoot = tempDir.resolve("missing");
        Path indexDirectory = tempDir.resolve(".docs.view-down");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> indexer.buildIndex(missingRoot, indexDirectory))
                .isInstanceOf(java.io.IOException.class);

        then(indexer.indexExists(indexDirectory)).isFalse();
        then(tempDir.resolve(".docs.view-down.tmp")).doesNotExist();
    }

    @Test
    void cancel_and_await_stops_the_running_task_and_cancels_queued_ones() throws Exception {
        java.util.concurrent.CountDownLatch started = new java.util.concurrent.CountDownLatch(1);
        var running = indexer.submit(cancelled -> {
            started.countDown();
            while (!cancelled.getAsBoolean()) {
                Thread.onSpinWait();
            }
        });
        boolean[] queuedRan = {false};
        var queued = indexer.submit(cancelled -> queuedRan[0] = true);
        then(started.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();

        indexer.cancelAndAwait();

        then(running).isCancelled();
        then(queued).isCancelled();
        then(queuedRan[0]).isFalse();
    }
}
