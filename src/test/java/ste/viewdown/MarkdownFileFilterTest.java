package ste.viewdown;

import ste.viewdown.MarkdownFileFilter;
import static org.assertj.core.api.BDDAssertions.then;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MarkdownFileFilterTest {

    @TempDir
    Path tempDir;

    private Path markdownFile;
    private Path textFile;
    private Path directoryWithMarkdown;
    private Path directoryWithoutMarkdown;
    private Path nestedDirectoryWithMarkdown;

    @BeforeEach
    void set_up_directory_structure() throws IOException {
        markdownFile = Files.createFile(tempDir.resolve("readme.md"));
        textFile = Files.createFile(tempDir.resolve("notes.txt"));
        directoryWithMarkdown = Files.createDirectory(tempDir.resolve("docs"));
        Files.createFile(directoryWithMarkdown.resolve("guide.md"));
        directoryWithoutMarkdown = Files.createDirectory(tempDir.resolve("images"));
        Files.createFile(directoryWithoutMarkdown.resolve("logo.png"));
        nestedDirectoryWithMarkdown = Files.createDirectory(tempDir.resolve("outer"));
        Path innerDir = Files.createDirectory(nestedDirectoryWithMarkdown.resolve("inner"));
        Files.createFile(innerDir.resolve("deep.md"));
    }

    @Test
    void is_markdown_file_returns_true_for_md_extension() {
        then(MarkdownFileFilter.isMarkdownFile(markdownFile)).isTrue();
    }

    @Test
    void is_markdown_file_returns_false_for_non_md_extension() {
        then(MarkdownFileFilter.isMarkdownFile(textFile)).isFalse();
    }

    @Test
    void is_markdown_file_returns_false_for_directory() {
        then(MarkdownFileFilter.isMarkdownFile(directoryWithMarkdown)).isFalse();
    }

    @Test
    void is_markdown_file_is_case_insensitive() throws IOException {
        Path upperCaseMd = Files.createFile(tempDir.resolve("UPPER.MD"));

        then(MarkdownFileFilter.isMarkdownFile(upperCaseMd)).isTrue();
    }

    @Test
    void is_relevant_directory_returns_true_when_containing_markdown_directly() {
        then(MarkdownFileFilter.isRelevantDirectory(directoryWithMarkdown)).isTrue();
    }

    @Test
    void is_relevant_directory_returns_false_when_no_markdown_present() {
        then(MarkdownFileFilter.isRelevantDirectory(directoryWithoutMarkdown)).isFalse();
    }

    @Test
    void is_relevant_directory_returns_true_when_markdown_nested_deeply() {
        then(MarkdownFileFilter.isRelevantDirectory(nestedDirectoryWithMarkdown)).isTrue();
    }

    @Test
    void is_relevant_directory_returns_false_for_a_regular_file() {
        then(MarkdownFileFilter.isRelevantDirectory(markdownFile)).isFalse();
    }

    @Test
    void is_relevant_returns_true_for_markdown_file() {
        then(MarkdownFileFilter.isRelevant(markdownFile)).isTrue();
    }

    @Test
    void is_relevant_returns_true_for_directory_with_markdown() {
        then(MarkdownFileFilter.isRelevant(directoryWithMarkdown)).isTrue();
    }

    @Test
    void is_relevant_returns_false_for_text_file() {
        then(MarkdownFileFilter.isRelevant(textFile)).isFalse();
    }

    @Test
    void is_relevant_returns_false_for_directory_without_markdown() {
        then(MarkdownFileFilter.isRelevant(directoryWithoutMarkdown)).isFalse();
    }

    @Test
    void relevance_scan_terminates_on_symlink_loops() throws Exception {
        java.nio.file.Path isolated = java.nio.file.Files.createDirectory(tempDir.resolve("isolated"));
        java.nio.file.Path dir = java.nio.file.Files.createDirectory(isolated.resolve("loop"));
        java.nio.file.Files.createSymbolicLink(dir.resolve("self"), dir);
        java.nio.file.Files.createSymbolicLink(dir.resolve("up"), isolated);

        then(MarkdownFileFilter.isRelevantDirectory(dir)).isFalse();
    }

    @Test
    void relevance_scan_finds_markdown_reachable_through_a_symlinked_directory() throws Exception {
        java.nio.file.Path target = java.nio.file.Files.createDirectory(tempDir.resolve("target"));
        java.nio.file.Files.createFile(target.resolve("doc.md"));
        java.nio.file.Path dir = java.nio.file.Files.createDirectory(tempDir.resolve("holder"));
        java.nio.file.Files.createSymbolicLink(dir.resolve("link"), target);

        then(MarkdownFileFilter.isRelevantDirectory(dir)).isTrue();
    }

    @Test
    void has_markdown_extension_checks_the_name_only() {
        then(MarkdownFileFilter.hasMarkdownExtension(tempDir.resolve("missing.MD"))).isTrue();
        then(MarkdownFileFilter.hasMarkdownExtension(tempDir.resolve("missing.txt"))).isFalse();
        then(MarkdownFileFilter.hasMarkdownExtension(null)).isFalse();
    }
}
