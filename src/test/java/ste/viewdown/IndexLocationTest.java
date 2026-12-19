package ste.viewdown;

import static org.assertj.core.api.BDDAssertions.then;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class IndexLocationTest {

    @TempDir
    Path tempDir;

    @Test
    void default_returns_a_directory_named_after_the_folder_in_the_same_parent() {
        Path folder = tempDir.resolve("docs");

        Path indexPath = IndexLocation.DEFAULT.indexPathOf(folder);

        then(indexPath).isEqualTo(tempDir.resolve(".docs.view-down"));
    }

    @Test
    void default_returns_a_directory_named_after_the_archive_file_in_the_same_parent() {
        Path archive = tempDir.resolve("docs.zip");

        Path indexPath = IndexLocation.DEFAULT.indexPathOf(archive);

        then(indexPath).isEqualTo(tempDir.resolve(".docs.zip.view-down"));
    }

    @Test
    void default_is_stable_across_repeated_calls_for_the_same_source() {
        Path folder = tempDir.resolve("docs");

        then(IndexLocation.DEFAULT.indexPathOf(folder)).isEqualTo(IndexLocation.DEFAULT.indexPathOf(folder));
    }

    @Test
    void index_location_can_be_implemented_with_a_different_strategy() {
        IndexLocation constant = source -> Path.of("/elsewhere");

        then(constant.indexPathOf(tempDir.resolve("docs"))).isEqualTo(Path.of("/elsewhere"));
    }
}
