package ste.viewdown;

import static org.assertj.core.api.BDDAssertions.then;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MarkdownSearchServiceTest {

    @TempDir
    Path tempDir;

    private final SearchIndexer indexer = new SearchIndexer();
    private final MarkdownSearchService searchService = new MarkdownSearchService();

    @Test
    void search_returns_an_empty_set_when_the_index_directory_does_not_exist() {
        Path indexDirectory = tempDir.resolve(".docs.view-down");

        then(searchService.search(indexDirectory, "hello")).isEmpty();
    }

    @Test
    void search_returns_an_empty_set_for_a_blank_query() throws Exception {
        Path contentRoot = Files.createDirectory(tempDir.resolve("docs"));
        Files.writeString(contentRoot.resolve("readme.md"), "hello world");
        Path indexDirectory = tempDir.resolve(".docs.view-down");
        indexer.buildIndex(contentRoot, indexDirectory);

        then(searchService.search(indexDirectory, "   ")).isEmpty();
    }

    @Test
    void search_finds_files_by_content() throws Exception {
        Path contentRoot = Files.createDirectory(tempDir.resolve("docs"));
        Path readme = Files.writeString(contentRoot.resolve("readme.md"), "hello world");
        Files.writeString(contentRoot.resolve("other.md"), "nothing relevant here");
        Path indexDirectory = tempDir.resolve(".docs.view-down");
        indexer.buildIndex(contentRoot, indexDirectory);

        then(searchService.search(indexDirectory, "hello")).containsExactly(readme);
    }

    @Test
    void search_finds_files_by_name() throws Exception {
        Path contentRoot = Files.createDirectory(tempDir.resolve("docs"));
        Path guide = Files.writeString(contentRoot.resolve("guide.md"), "unrelated content");
        Files.writeString(contentRoot.resolve("other.md"), "unrelated content too");
        Path indexDirectory = tempDir.resolve(".docs.view-down");
        indexer.buildIndex(contentRoot, indexDirectory);

        then(searchService.search(indexDirectory, "guide")).containsExactly(guide);
    }

    @Test
    void search_is_case_insensitive() throws Exception {
        Path contentRoot = Files.createDirectory(tempDir.resolve("docs"));
        Path readme = Files.writeString(contentRoot.resolve("readme.md"), "Hello World");
        Path indexDirectory = tempDir.resolve(".docs.view-down");
        indexer.buildIndex(contentRoot, indexDirectory);

        then(searchService.search(indexDirectory, "HELLO")).containsExactly(readme);
    }

    @Test
    void search_returns_an_empty_set_when_nothing_matches() throws Exception {
        Path contentRoot = Files.createDirectory(tempDir.resolve("docs"));
        Files.writeString(contentRoot.resolve("readme.md"), "hello world");
        Path indexDirectory = tempDir.resolve(".docs.view-down");
        indexer.buildIndex(contentRoot, indexDirectory);

        then(searchService.search(indexDirectory, "nonexistentterm")).isEmpty();
    }

    @Test
    void search_returns_multiple_matches_as_a_set() throws Exception {
        Path contentRoot = Files.createDirectory(tempDir.resolve("docs"));
        Path first = Files.writeString(contentRoot.resolve("first.md"), "shared keyword here");
        Path second = Files.writeString(contentRoot.resolve("second.md"), "shared keyword also");
        Path indexDirectory = tempDir.resolve(".docs.view-down");
        indexer.buildIndex(contentRoot, indexDirectory);

        Set<Path> results = searchService.search(indexDirectory, "shared");

        then(results).containsExactlyInAnyOrder(first, second);
    }
}
