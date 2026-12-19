package ste.viewdown;

import ste.viewdown.MarkdownFileTreeView;
import static org.assertj.core.api.BDDAssertions.then;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javafx.scene.Scene;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

@ExtendWith(ApplicationExtension.class)
class MarkdownFileTreeViewTest {

    @TempDir
    Path tempDir;

    private Stage stage;
    private MarkdownFileTreeView treeView;

    @Start
    void start(Stage stage) {
        this.stage = stage;
        stage.setScene(new Scene(new StackPane(), 400, 400));
        stage.show();
    }

    @BeforeEach
    void set_up_directory_structure_and_tree_view() throws IOException {
        Files.createFile(tempDir.resolve("readme.md"));
        Path docs = Files.createDirectory(tempDir.resolve("docs"));
        Files.createFile(docs.resolve("guide.md"));
        Files.createFile(tempDir.resolve("notes.txt"));

        WaitForAsyncUtils.waitForAsyncFx(1000, () -> {
            treeView = new MarkdownFileTreeView(tempDir);
            ((StackPane) stage.getScene().getRoot()).getChildren().setAll(treeView);
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    @Test
    void children_are_loaded_in_the_background_without_blocking_the_fx_thread() throws Exception {
        Path other = Files.createDirectory(tempDir.resolve("other"));
        Files.writeString(other.resolve("late.md"), "x");
        java.util.concurrent.atomic.AtomicBoolean emptyRightAfterSwitch = new java.util.concurrent.atomic.AtomicBoolean();

        WaitForAsyncUtils.waitForAsyncFx(1000, () -> {
            treeView.basePath(other);
            emptyRightAfterSwitch.set(treeView.getRoot().getChildren().isEmpty());
        });

        then(emptyRightAfterSwitch).isTrue();
        WaitForAsyncUtils.waitFor(5, java.util.concurrent.TimeUnit.SECONDS, () -> WaitForAsyncUtils.asyncFx(
                () -> treeView.getRoot().getChildren().size() == 1).get());
    }

    @Test
    void root_item_value_is_base_path() {
        then(treeView.getRoot().getValue()).isEqualTo(tempDir);
    }

    @Test
    void base_path_returns_the_configured_base_path() {
        then(treeView.basePath()).isEqualTo(tempDir);
    }

    @Test
    void base_path_replaces_the_root_and_its_value() throws IOException {
        Path anotherDir = Files.createDirectory(tempDir.resolve("another"));
        Files.createFile(anotherDir.resolve("other.md"));

        WaitForAsyncUtils.waitForAsyncFx(1000, () -> treeView.basePath(anotherDir));
        WaitForAsyncUtils.waitForFxEvents();

        then(treeView.basePath()).isEqualTo(anotherDir);
        then(treeView.getRoot().getValue()).isEqualTo(anotherDir);
    }

    @Test
    void base_path_clears_the_current_selection() {
        TreeItem<Path> readmeItem = findChildByFileName(treeView.getRoot(), "readme.md");
        selectAndWait(readmeItem);

        WaitForAsyncUtils.waitForAsyncFx(1000, () -> treeView.basePath(tempDir));
        WaitForAsyncUtils.waitForFxEvents();

        then(treeView.selectedMarkdownFileProperty().get()).isNull();
    }

    @Test
    void root_is_expanded_by_default() {
        then(treeView.getRoot().isExpanded()).isTrue();
    }

    @Test
    void selected_markdown_file_is_initially_null() {
        then(treeView.selectedMarkdownFileProperty().get()).isNull();
    }

    @Test
    void selecting_a_markdown_file_updates_selected_markdown_file_property() {
        TreeItem<Path> readmeItem = findChildByFileName(treeView.getRoot(), "readme.md");

        selectAndWait(readmeItem);

        then(treeView.selectedMarkdownFileProperty().get()).isEqualTo(tempDir.resolve("readme.md"));
    }

    @Test
    void selecting_a_directory_does_not_update_selected_markdown_file_property() {
        TreeItem<Path> docsItem = findChildByFileName(treeView.getRoot(), "docs");

        selectAndWait(docsItem);

        then(treeView.selectedMarkdownFileProperty().get()).isNull();
    }

    @Test
    void tree_cell_displays_file_name_not_full_path() {
        TreeItem<Path> readmeItem = findChildByFileName(treeView.getRoot(), "readme.md");

        selectAndWait(readmeItem);

        TreeCell<Path> cell = (TreeCell<Path>) treeView.lookupAll(".tree-cell").stream()
                .filter(node -> node instanceof TreeCell<?> treeCell && treeCell.getItem() != null
                        && treeCell.getItem().equals(tempDir.resolve("readme.md")))
                .findFirst()
                .orElseThrow();

        then(cell.getText()).isEqualTo("readme.md");
    }

    @Test
    void search_match_cells_get_the_highlight_background_from_the_application_stylesheet() {
        Path readme = tempDir.resolve("readme.md");
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> stage.getScene().getStylesheets()
                .add(getClass().getResource("MainApp.css").toExternalForm()));

        WaitForAsyncUtils.waitForAsyncFx(1000, () -> treeView.highlightMatches(java.util.Set.of(readme)));
        WaitForAsyncUtils.waitForFxEvents();

        TreeCell<Path> cell = cellFor(readme);
        WaitForAsyncUtils.waitForAsyncFx(1000, cell::applyCss);

        then(cell.getBackground()).isNotNull();
        then(cell.getBackground().getFills()).isNotEmpty();
        then(cell.getBackground().getFills().get(0).getFill())
                .isEqualTo(javafx.scene.paint.Color.web("#ffe066"));
    }

    @Test
    void highlight_matches_marks_matching_cells_with_the_search_match_style_class() {
        Path readme = tempDir.resolve("readme.md");

        WaitForAsyncUtils.waitForAsyncFx(1000, () -> treeView.highlightMatches(java.util.Set.of(readme)));
        WaitForAsyncUtils.waitForFxEvents();

        then(cellFor(readme).getStyleClass()).contains(MarkdownFileTreeView.SEARCH_MATCH_STYLE_CLASS);
    }

    @Test
    void highlight_matches_does_not_mark_non_matching_cells() {
        Path readme = tempDir.resolve("readme.md");
        Path guide = tempDir.resolve("docs").resolve("guide.md");

        WaitForAsyncUtils.waitForAsyncFx(1000, () -> treeView.highlightMatches(java.util.Set.of(guide)));
        WaitForAsyncUtils.waitForFxEvents();

        then(cellFor(readme).getStyleClass()).doesNotContain(MarkdownFileTreeView.SEARCH_MATCH_STYLE_CLASS);
    }

    @Test
    void highlight_matches_expands_ancestor_directories_of_a_nested_match() {
        Path guide = tempDir.resolve("docs").resolve("guide.md");
        TreeItem<Path> docsItem = findChildByFileName(treeView.getRoot(), "docs");
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> docsItem.setExpanded(false));
        WaitForAsyncUtils.waitForFxEvents();

        WaitForAsyncUtils.waitForAsyncFx(1000, () -> treeView.highlightMatches(java.util.Set.of(guide)));
        WaitForAsyncUtils.waitForFxEvents();

        then(docsItem.isExpanded()).isTrue();
        then(cellFor(guide).getStyleClass()).contains(MarkdownFileTreeView.SEARCH_MATCH_STYLE_CLASS);
    }

    @Test
    void highlight_matches_scrolls_the_first_match_into_view() throws Exception {
        Path many = Files.createDirectory(tempDir.resolve("many"));
        Path last = null;
        for (int i = 0; i < 60; i++) {
            last = Files.writeString(many.resolve(String.format("doc-%02d.md", i)), "content");
        }
        Path target = last;

        WaitForAsyncUtils.waitForAsyncFx(1000, () -> {
            treeView.basePath(many);
            treeView.highlightMatches(java.util.Set.of(target));
        });
        WaitForAsyncUtils.waitForFxEvents();
        WaitForAsyncUtils.waitFor(2, java.util.concurrent.TimeUnit.SECONDS,
                () -> isCellRendered(target));

        then(isCellRendered(target)).isTrue();
    }

    @Test
    void clear_highlights_removes_the_search_match_style_class_from_all_cells() {
        Path readme = tempDir.resolve("readme.md");
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> treeView.highlightMatches(java.util.Set.of(readme)));
        WaitForAsyncUtils.waitForFxEvents();

        WaitForAsyncUtils.waitForAsyncFx(1000, () -> treeView.clearHighlights());
        WaitForAsyncUtils.waitForFxEvents();

        then(cellFor(readme).getStyleClass()).doesNotContain(MarkdownFileTreeView.SEARCH_MATCH_STYLE_CLASS);
    }

    @Test
    void select_expands_the_ancestors_and_selects_the_file() {
        Path guide = tempDir.resolve("docs").resolve("guide.md");
        TreeItem<Path> docsItem = findChildByFileName(treeView.getRoot(), "docs");
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> docsItem.setExpanded(false));
        WaitForAsyncUtils.waitForFxEvents();

        then(selectPath(guide)).isTrue();

        then(docsItem.isExpanded()).isTrue();
        then(treeView.getSelectionModel().getSelectedItem().getValue()).isEqualTo(guide);
        then(treeView.selectedMarkdownFileProperty().get()).isEqualTo(guide);
    }

    @Test
    void select_notifies_the_selected_file_exactly_once() {
        Path guide = tempDir.resolve("docs").resolve("guide.md");
        java.util.List<Path> notified = new java.util.ArrayList<>();
        treeView.selectedMarkdownFileProperty().addListener((observable, oldFile, newFile) -> notified.add(newFile));

        selectPath(guide);
        selectPath(guide);

        then(notified).containsExactly(guide);
    }

    @Test
    void select_ignores_paths_that_are_not_in_the_tree() {
        Path readme = tempDir.resolve("readme.md");
        selectPath(readme);

        then(selectPath(tempDir.resolve("notes.txt"))).isFalse();
        then(selectPath(tempDir.resolve("missing.md"))).isFalse();
        then(selectPath(tempDir.getParent().resolve("outside.md"))).isFalse();

        then(treeView.getSelectionModel().getSelectedItem().getValue()).isEqualTo(readme);
    }

    @Test
    void select_keeps_the_search_highlights() {
        Path readme = tempDir.resolve("readme.md");
        Path guide = tempDir.resolve("docs").resolve("guide.md");
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> treeView.highlightMatches(java.util.Set.of(readme)));
        WaitForAsyncUtils.waitForFxEvents();

        selectPath(guide);

        then(cellFor(readme).getStyleClass()).contains(MarkdownFileTreeView.SEARCH_MATCH_STYLE_CLASS);
    }

    @Test
    void select_works_inside_an_archive() throws Exception {
        Path archive = tempDir.resolve("a.zip");
        try (var out = new java.util.zip.ZipOutputStream(Files.newOutputStream(archive))) {
            out.putNextEntry(new java.util.zip.ZipEntry("docs/a.md"));
            out.write('x');
            out.closeEntry();
        }
        try (var fileSystem = java.nio.file.FileSystems.newFileSystem(archive)) {
            Path entry = fileSystem.getPath("/docs/a.md");
            WaitForAsyncUtils.waitForAsyncFx(1000, () -> treeView.basePath(fileSystem.getPath("/")));

            then(selectPath(entry)).isTrue();

            then(treeView.selectedMarkdownFileProperty().get()).isEqualTo(entry);
        }
    }

    private boolean selectPath(Path path) {
        java.util.concurrent.atomic.AtomicBoolean result = new java.util.concurrent.atomic.AtomicBoolean();
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> result.set(treeView.select(path)));
        WaitForAsyncUtils.waitForFxEvents();
        return result.get();
    }

    private boolean isCellRendered(Path path) {
        return treeView.lookupAll(".tree-cell").stream()
                .anyMatch(node -> node instanceof TreeCell<?> cell && path.equals(cell.getItem()));
    }

    private TreeCell<Path> cellFor(Path path) {
        return (TreeCell<Path>) treeView.lookupAll(".tree-cell").stream()
                .filter(node -> node instanceof TreeCell<?> treeCell && treeCell.getItem() != null
                        && treeCell.getItem().equals(path))
                .findFirst()
                .orElseThrow();
    }

    private TreeItem<Path> findChildByFileName(TreeItem<Path> parent, String fileName) {
        return parent.getChildren().stream()
                .filter(child -> child.getValue().getFileName().toString().equals(fileName))
                .findFirst()
                .orElseThrow();
    }

    private void selectAndWait(TreeItem<Path> item) {
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> treeView.getSelectionModel().select(item));
        WaitForAsyncUtils.waitForFxEvents();
    }

    @Test
    void markdown_file_cells_have_a_context_menu_with_save_as_and_export_to_pdf() {
        TreeCell<Path> cell = cellFor(tempDir.resolve("readme.md"));

        then(cell.getContextMenu().getItems().stream().map(javafx.scene.control.MenuItem::getText))
                .containsExactly("Save as...", "Export to PDF...", null,
                        "Copy name", "Copy full path", "Copy relative path");
    }

    @Test
    void directory_cells_have_a_context_menu_with_only_the_copy_items() {
        then(cellFor(tempDir.resolve("docs")).getContextMenu().getItems().stream()
                .map(javafx.scene.control.MenuItem::getText))
                .containsExactly("Copy name", "Copy full path", "Copy relative path");
    }

    @Test
    void copy_name_copies_the_file_name_of_a_file_and_of_a_directory() {
        then(copyFrom(tempDir.resolve("readme.md"), "Copy name")).isEqualTo("readme.md");
        then(copyFrom(tempDir.resolve("docs"), "Copy name")).isEqualTo("docs");
    }

    @Test
    void copy_full_path_copies_the_absolute_path_of_files_directories_and_the_base_path() {
        then(copyFrom(tempDir.resolve("docs"), "Copy full path")).isEqualTo(tempDir.resolve("docs").toString());
        then(copyFrom(tempDir, "Copy full path")).isEqualTo(tempDir.toString());
    }

    @Test
    void copy_relative_path_is_relative_to_the_base_path_with_the_platform_separator() throws Exception {
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> treeView.getRoot().getChildren().stream()
                .filter(child -> child.getValue().getFileName().toString().equals("docs"))
                .forEach(child -> child.setExpanded(true)));
        waitUntilFx(() -> treeView.getRoot().getChildren().stream()
                .anyMatch(child -> !child.getChildren().isEmpty()));
        WaitForAsyncUtils.waitForFxEvents();

        then(copyFrom(tempDir.resolve("docs").resolve("guide.md"), "Copy relative path"))
                .isEqualTo("docs" + java.io.File.separator + "guide.md");
        then(copyFrom(tempDir.resolve("docs"), "Copy relative path")).isEqualTo("docs");
    }

    @Test
    void copy_relative_path_is_disabled_on_the_base_path_entry() {
        then(menuItem(cellFor(tempDir), "Copy relative path").isDisable()).isTrue();
        then(menuItem(cellFor(tempDir.resolve("docs")), "Copy relative path").isDisable()).isFalse();
    }

    @Test
    void relative_path_follows_a_base_path_change() throws Exception {
        Path other = Files.createDirectory(tempDir.resolve("other"));
        Files.createFile(other.resolve("x.md"));
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> treeView.basePath(other));
        waitUntilFx(() -> treeView.getRoot().getChildren().size() == 1);
        WaitForAsyncUtils.waitForFxEvents();

        then(copyFrom(other.resolve("x.md"), "Copy relative path")).isEqualTo("x.md");
    }

    @Test
    void entries_of_an_archive_are_copied_as_archive_bang_entry_and_relative_to_its_root() throws Exception {
        Path archive = tempDir.resolve("a.zip");
        try (var out = new java.util.zip.ZipOutputStream(Files.newOutputStream(archive))) {
            out.putNextEntry(new java.util.zip.ZipEntry("docs/a.md"));
            out.write('x');
            out.closeEntry();
        }
        try (var fileSystem = java.nio.file.FileSystems.newFileSystem(archive)) {
            Path root = fileSystem.getPath("/");
            WaitForAsyncUtils.waitForAsyncFx(1000, () -> {
                treeView.basePath(root);
                treeView.archiveFile(archive);
            });
            waitUntilFx(() -> treeView.getRoot().getChildren().size() == 1);
            WaitForAsyncUtils.waitForAsyncFx(1000, () -> treeView.getRoot().getChildren().get(0).setExpanded(true));
            waitUntilFx(() -> !treeView.getRoot().getChildren().get(0).getChildren().isEmpty());
            WaitForAsyncUtils.waitForFxEvents();
            Path entry = fileSystem.getPath("/docs/a.md");

            then(copyFrom(entry, "Copy full path")).isEqualTo(archive + "!/docs/a.md");
            then(copyFrom(entry, "Copy relative path")).isEqualTo("docs" + java.io.File.separator + "a.md");
            then(copyFrom(root, "Copy full path")).isEqualTo(archive + "!/");
        }
    }

    @Test
    void switching_base_path_forgets_the_archive() {
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> {
            treeView.archiveFile(tempDir.resolve("a.zip"));
            treeView.basePath(tempDir);
        });
        WaitForAsyncUtils.waitForFxEvents();

        then(copyFrom(tempDir.resolve("docs"), "Copy full path")).isEqualTo(tempDir.resolve("docs").toString());
    }

    @Test
    void requesting_the_menu_on_a_directory_selects_it() {
        copyFrom(tempDir.resolve("docs"), "Copy name");

        then(treeView.getSelectionModel().getSelectedItem().getValue()).isEqualTo(tempDir.resolve("docs"));
    }

    private javafx.scene.control.MenuItem menuItem(TreeCell<Path> cell, String text) {
        return cell.getContextMenu().getItems().stream()
                .filter(item -> text.equals(item.getText())).findFirst().orElseThrow();
    }

    private String copyFrom(Path entry, String itemText) {
        java.util.concurrent.atomic.AtomicReference<String> copied = new java.util.concurrent.atomic.AtomicReference<>();
        TreeCell<Path> cell = cellFor(entry);
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> {
            treeView.copyAction((text, x, y) -> copied.set(text));
            javafx.event.Event.fireEvent(cell, new javafx.scene.input.ContextMenuEvent(
                    javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED, 0, 0, 0, 0, false, null));
            menuItem(cell, itemText).fire();
        });
        return copied.get();
    }

    @Test
    void requesting_the_context_menu_selects_the_file_and_the_items_run_the_configured_actions() {
        java.util.List<String> calls = new java.util.ArrayList<>();
        treeView.fileActions(() -> calls.add("saveAs"), () -> calls.add("pdf"));
        Path readme = tempDir.resolve("readme.md");
        TreeCell<Path> cell = cellFor(readme);

        WaitForAsyncUtils.waitForAsyncFx(1000, () -> {
            javafx.event.Event.fireEvent(cell, new javafx.scene.input.ContextMenuEvent(
                    javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED, 0, 0, 0, 0, false, null));
            cell.getContextMenu().getItems().forEach(javafx.scene.control.MenuItem::fire);
        });

        then(treeView.selectedMarkdownFileProperty().get()).isEqualTo(readme);
        then(calls).containsExactly("saveAs", "pdf");
    }

    @Test
    void a_markdown_file_created_on_disk_appears_in_the_tree() throws Exception {
        Files.createFile(tempDir.resolve("fresh.md"));

        awaitRootChildren(names -> names.contains("fresh.md"));

        then(rootChildNames()).containsExactly("docs", "fresh.md", "readme.md");
    }

    @Test
    void a_file_deleted_on_disk_disappears_from_the_tree() throws Exception {
        Files.delete(tempDir.resolve("readme.md"));

        awaitRootChildren(names -> !names.contains("readme.md"));
    }

    @Test
    void a_file_created_in_an_expanded_folder_appears_and_expansion_and_selection_are_kept() throws Exception {
        TreeItem<Path> docs = findChildByFileName(treeView.getRoot(), "docs");
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> docs.setExpanded(true));
        WaitForAsyncUtils.waitForFxEvents();
        TreeItem<Path> guide = findChildByFileName(docs, "guide.md");
        selectAndWait(guide);

        Files.createFile(tempDir.resolve("docs").resolve("appendix.md"));

        waitUntilFx(() -> docs.getChildren().size() == 2);
        then(docs.isExpanded()).isTrue();
        then(treeView.getSelectionModel().getSelectedItem()).isSameAs(guide);
        then(docs.getChildren().get(0).getValue().getFileName().toString()).isEqualTo("appendix.md");
    }

    @Test
    void a_folder_expanded_after_it_changed_shows_its_current_content() throws Exception {
        Files.createFile(tempDir.resolve("docs").resolve("later.md"));
        TreeItem<Path> docs = findChildByFileName(treeView.getRoot(), "docs");

        WaitForAsyncUtils.waitForAsyncFx(1000, () -> docs.setExpanded(true));

        waitUntilFx(() -> docs.getChildren().size() == 2);
    }

    @Test
    void changes_below_a_previous_base_path_are_ignored() throws Exception {
        Path other = Files.createDirectory(tempDir.resolve("other"));
        Files.writeString(other.resolve("x.md"), "x");
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> treeView.basePath(other));
        waitUntilFx(() -> treeView.getRoot().getChildren().size() == 1);

        Files.createFile(tempDir.resolve("ignored.md"));
        Thread.sleep(3000);

        then(rootChildNames()).containsExactly("x.md");
    }

    private java.util.List<String> rootChildNames() throws Exception {
        return WaitForAsyncUtils.asyncFx(() -> treeView.getRoot().getChildren().stream()
                .map(child -> child.getValue().getFileName().toString()).toList()).get();
    }

    private void awaitRootChildren(java.util.function.Predicate<java.util.List<String>> condition) throws Exception {
        waitUntilFx(() -> condition.test(treeView.getRoot().getChildren().stream()
                .map(child -> child.getValue().getFileName().toString()).toList()));
    }

    private void waitUntilFx(java.util.function.BooleanSupplier condition) throws Exception {
        WaitForAsyncUtils.waitFor(20, java.util.concurrent.TimeUnit.SECONDS,
                () -> WaitForAsyncUtils.asyncFx(condition::getAsBoolean).get());
    }
}
