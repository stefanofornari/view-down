package ste.viewdown;

import ste.viewdown.PathTreeItem;
import static org.assertj.core.api.BDDAssertions.then;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javafx.scene.control.TreeItem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PathTreeItemTest {

    @TempDir
    Path tempDir;

    @BeforeEach
    void set_up_directory_structure() throws IOException {
        Files.createFile(tempDir.resolve("readme.md"));
        Files.createFile(tempDir.resolve("notes.txt"));
        Path docs = Files.createDirectory(tempDir.resolve("docs"));
        Files.createFile(docs.resolve("guide.md"));
        Path images = Files.createDirectory(tempDir.resolve("images"));
        Files.createFile(images.resolve("logo.png"));
        Path zeta = Files.createDirectory(tempDir.resolve("zeta"));
        Files.createFile(zeta.resolve("last.md"));
        Path alpha = Files.createDirectory(tempDir.resolve("alpha"));
        Files.createFile(alpha.resolve("first.md"));
    }

    @Test
    void root_item_wraps_given_path() {
        PathTreeItem item = new PathTreeItem(tempDir);

        then(item.getValue()).isEqualTo(tempDir);
    }

    @Test
    void directory_item_is_not_a_leaf() {
        PathTreeItem item = new PathTreeItem(tempDir);

        then(item.isLeaf()).isFalse();
    }

    @Test
    void markdown_file_item_is_a_leaf() {
        PathTreeItem item = new PathTreeItem(tempDir.resolve("readme.md"));

        then(item.isLeaf()).isTrue();
    }

    @Test
    void children_only_contain_markdown_files_and_relevant_directories() {
        PathTreeItem item = new PathTreeItem(tempDir);

        var childPaths = item.getChildren().stream().map(TreeItem::getValue).toList();

        then(childPaths).containsExactlyInAnyOrder(
                tempDir.resolve("readme.md"),
                tempDir.resolve("docs"),
                tempDir.resolve("zeta"),
                tempDir.resolve("alpha"));
        then(childPaths).doesNotContain(tempDir.resolve("notes.txt"), tempDir.resolve("images"));
    }

    @Test
    void children_are_sorted_with_directories_first_then_alphabetically() {
        PathTreeItem item = new PathTreeItem(tempDir);

        var childPaths = item.getChildren().stream().map(TreeItem::getValue).toList();

        then(childPaths).containsExactly(
                tempDir.resolve("alpha"),
                tempDir.resolve("docs"),
                tempDir.resolve("zeta"),
                tempDir.resolve("readme.md"));
    }

    @Test
    void children_are_instances_of_path_tree_item() {
        PathTreeItem item = new PathTreeItem(tempDir);

        then(item.getChildren()).allMatch(child -> child instanceof PathTreeItem);
    }

    @Test
    void children_are_loaded_lazily_only_once() {
        PathTreeItem item = new PathTreeItem(tempDir);

        var firstCall = item.getChildren();
        var secondCall = item.getChildren();

        then(firstCall).isSameAs(secondCall);
    }

    @Test
    void markdown_file_item_has_no_children() {
        PathTreeItem item = new PathTreeItem(tempDir.resolve("readme.md"));

        then(item.getChildren()).isEmpty();
    }

    @Test
    void nested_directory_children_are_also_lazily_loaded() {
        PathTreeItem item = new PathTreeItem(tempDir);
        PathTreeItem docsItem = (PathTreeItem) item.getChildren().stream()
                .filter(child -> child.getValue().equals(tempDir.resolve("docs")))
                .findFirst()
                .orElseThrow();

        var docsChildren = docsItem.getChildren().stream().map(TreeItem::getValue).toList();

        then(docsChildren).containsExactly(tempDir.resolve("docs").resolve("guide.md"));
    }

    @Test
    void refresh_shows_a_created_markdown_file_in_sorted_position() throws IOException {
        PathTreeItem item = new PathTreeItem(tempDir);
        item.loadNow();

        Files.createFile(tempDir.resolve("middle.md"));
        item.refreshNow();

        then(childNames(item)).containsExactly("alpha", "docs", "zeta", "middle.md", "readme.md");
    }

    @Test
    void refresh_drops_deleted_files_and_folders_left_without_markdown() throws IOException {
        PathTreeItem item = new PathTreeItem(tempDir);
        item.loadNow();

        Files.delete(tempDir.resolve("readme.md"));
        Files.delete(tempDir.resolve("docs").resolve("guide.md"));
        item.refreshNow();

        then(childNames(item)).containsExactly("alpha", "zeta");
    }

    @Test
    void refresh_reflects_a_renamed_file() throws IOException {
        PathTreeItem item = new PathTreeItem(tempDir);
        item.loadNow();

        Files.move(tempDir.resolve("readme.md"), tempDir.resolve("intro.md"));
        item.refreshNow();

        then(childNames(item)).containsExactly("alpha", "docs", "zeta", "intro.md");
    }

    @Test
    void refresh_shows_a_folder_that_gained_its_first_markdown_file() throws IOException {
        PathTreeItem item = new PathTreeItem(tempDir);
        item.loadNow();

        Files.createFile(tempDir.resolve("images").resolve("caption.md"));
        item.refreshNow();

        then(childNames(item)).contains("images");
    }

    @Test
    void refresh_keeps_existing_items_with_their_expansion_and_loaded_children() throws IOException {
        PathTreeItem item = new PathTreeItem(tempDir);
        PathTreeItem docs = (PathTreeItem) item.getChildren().stream()
                .filter(child -> child.getValue().equals(tempDir.resolve("docs"))).findFirst().orElseThrow();
        docs.setExpanded(true);
        docs.loadNow();

        Files.createFile(tempDir.resolve("docs").resolve("extra.md"));
        Files.createFile(tempDir.resolve("new.md"));
        item.refreshNow();

        then(item.getChildren()).contains(docs);
        then(docs.isExpanded()).isTrue();
        then(childNames(docs)).containsExactly("extra.md", "guide.md");
    }

    private static java.util.List<String> childNames(TreeItem<Path> item) {
        return item.getChildren().stream().map(child -> child.getValue().getFileName().toString()).toList();
    }
}
