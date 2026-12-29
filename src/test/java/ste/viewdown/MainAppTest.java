package ste.viewdown;

import ste.viewdown.MainApp;
import ste.viewdown.MainView;
import static org.assertj.core.api.BDDAssertions.then;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javafx.application.Application;
import javafx.application.HostServices;
import javafx.scene.control.Alert;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.util.WaitForAsyncUtils;

@ExtendWith(ApplicationExtension.class)
class MainAppTest {

    @TempDir
    Path tempDir;

    @BeforeEach
    void set_up_host_services() {
        MainApp.hostServices(hostServices());
    }

    @Test
    void resolve_base_path_returns_first_argument_as_path_when_provided() {
        Path resolved = new MainApp().resolveBasePath(List.of("/some/directory"));

        then(resolved).isEqualTo(Path.of("/some/directory"));
    }

    @Test
    void resolve_base_path_defaults_to_user_dir_when_no_arguments_given() {
        Path resolved = new MainApp().resolveBasePath(List.of());

        then(resolved).isEqualTo(Path.of(System.getProperty("user.dir")));
    }

    @Test
    void start_builds_scene_with_a_border_pane_root() {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            Stage stage = new Stage();
            new MainApp().start(stage);
            then(stage.getScene().getRoot()).isInstanceOf(BorderPane.class);
            stage.close();
        });
    }

    @Test
    void start_puts_the_main_view_in_the_center() {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            Stage stage = new Stage();
            new MainApp().start(stage);
            BorderPane root = (BorderPane) stage.getScene().getRoot();
            then(root.getCenter()).isInstanceOf(MainView.class);
            stage.close();
        });
    }

    @Test
    void start_puts_a_menu_bar_at_the_top() {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            Stage stage = new Stage();
            new MainApp().start(stage);
            BorderPane root = (BorderPane) stage.getScene().getRoot();
            then(root.getTop()).isInstanceOf(MenuBar.class);
            stage.close();
        });
    }

    @Test
    void start_sets_a_window_title() {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            Stage stage = new Stage();
            new MainApp().start(stage);
            then(stage.getTitle()).isNotBlank();
            stage.close();
        });
    }

    @Test
    void window_title_includes_the_base_path() {
        Path path = Path.of("/some/directory");

        then(new MainApp().windowTitle(path)).contains(path.toString());
    }

    @Test
    void window_title_is_truncated_to_at_most_eighty_characters_with_an_ellipsis_in_the_middle() {
        Path longPath = Path.of("/" + "a".repeat(80) + "/" + "b".repeat(80) + "/file.md");

        String title = new MainApp().windowTitle(longPath);

        then(title).hasSizeLessThanOrEqualTo(MainApp.MAX_WINDOW_TITLE_LENGTH).contains("...");
    }

    @Test
    void selecting_a_markdown_file_updates_the_window_title_with_its_path() throws Exception {
        Path folder = Files.createDirectory(tempDir.resolve("docs"));
        Path file = Files.writeString(folder.resolve("notes.md"), "# Notes");
        MainApp mainApp = new MainApp();
        MainView[] mainViewHolder = new MainView[1];
        Stage[] stageHolder = new Stage[1];

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            stageHolder[0] = new Stage();
            mainViewHolder[0] = new MainView(folder);
            mainApp.buildMenuBar(stageHolder[0], mainViewHolder[0]);
        });
        MainView mainView = mainViewHolder[0];
        Stage stage = stageHolder[0];

        WaitForAsyncUtils.waitFor(5, java.util.concurrent.TimeUnit.SECONDS, () -> WaitForAsyncUtils.asyncFx(
                () -> !mainView.treeView().getRoot().getChildren().isEmpty()).get());
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> mainView.treeView().getSelectionModel().select(
                mainView.treeView().getRoot().getChildren().get(0)));
        WaitForAsyncUtils.waitFor(5, java.util.concurrent.TimeUnit.SECONDS,
                () -> stage.getTitle() != null && stage.getTitle().endsWith(file.getFileName().toString()));

        then(stage.getTitle()).hasSizeLessThanOrEqualTo(MainApp.MAX_WINDOW_TITLE_LENGTH).endsWith(file.getFileName().toString());
    }

    @Test
    void selecting_a_markdown_file_with_front_matter_appends_its_title_to_the_window_title() throws Exception {
        Path folder = Files.createDirectory(tempDir.resolve("docs"));
        Path file = Files.writeString(folder.resolve("notes.md"), """
                ---
                atlcli:
                  id: "1371308163"
                  title: "LINK UTILI"
                ---
                # Notes
                """);
        MainApp mainApp = new MainApp();
        MainView[] mainViewHolder = new MainView[1];
        Stage[] stageHolder = new Stage[1];

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            stageHolder[0] = new Stage();
            mainViewHolder[0] = new MainView(folder);
            mainApp.buildMenuBar(stageHolder[0], mainViewHolder[0]);
        });
        MainView mainView = mainViewHolder[0];
        Stage stage = stageHolder[0];

        WaitForAsyncUtils.waitFor(5, java.util.concurrent.TimeUnit.SECONDS, () -> WaitForAsyncUtils.asyncFx(
                () -> !mainView.treeView().getRoot().getChildren().isEmpty()).get());
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> mainView.treeView().getSelectionModel().select(
                mainView.treeView().getRoot().getChildren().get(0)));
        WaitForAsyncUtils.waitFor(5, java.util.concurrent.TimeUnit.SECONDS,
                () -> stage.getTitle() != null && stage.getTitle().contains(file.getFileName().toString()));

        then(stage.getTitle()).hasSizeLessThanOrEqualTo(MainApp.MAX_WINDOW_TITLE_LENGTH).endsWith("LINK UTILI");
    }

    @Test
    void menu_bar_has_a_file_menu_with_a_folder_item() {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            MenuBar menuBar = new MainApp().buildMenuBar(new Stage(), new MainView(tempDir));
            Menu fileMenu = menuBar.getMenus().stream()
                    .filter(menu -> "File".equals(menu.getText()))
                    .findFirst()
                    .orElseThrow();

            then(fileMenu.getItems()).extracting(MenuItem::getText).contains("Folder...");
        });
    }

    @Test
    void file_menu_has_a_separator_before_the_quit_item() {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            MenuBar menuBar = new MainApp().buildMenuBar(new Stage(), new MainView(tempDir));
            Menu fileMenu = menuBar.getMenus().stream()
                    .filter(menu -> "File".equals(menu.getText()))
                    .findFirst()
                    .orElseThrow();

            var items = fileMenu.getItems();
            int quitIndex = items.indexOf(items.stream()
                    .filter(item -> "Quit".equals(item.getText()))
                    .findFirst()
                    .orElseThrow());

            then(items.get(quitIndex - 1)).isInstanceOf(SeparatorMenuItem.class);
        });
    }

    @Test
    void quit_item_has_the_platform_shortcut_q_accelerator() {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            MenuBar menuBar = new MainApp().buildMenuBar(new Stage(), new MainView(tempDir));
            Menu fileMenu = menuBar.getMenus().stream()
                    .filter(menu -> "File".equals(menu.getText()))
                    .findFirst()
                    .orElseThrow();
            MenuItem quitItem = fileMenu.getItems().stream()
                    .filter(item -> "Quit".equals(item.getText()))
                    .findFirst()
                    .orElseThrow();

            then(quitItem.getAccelerator())
                    .isEqualTo(new KeyCodeCombination(KeyCode.Q, KeyCombination.SHORTCUT_DOWN));
        });
    }

    @Test
    void menu_bar_has_a_help_menu_with_an_about_item() {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            MenuBar menuBar = new MainApp().buildMenuBar(new Stage(), new MainView(tempDir));
            Menu helpMenu = menuBar.getMenus().stream()
                    .filter(menu -> "Help".equals(menu.getText()))
                    .findFirst()
                    .orElseThrow();

            then(helpMenu.getItems()).extracting(MenuItem::getText).contains("About...");
        });
    }

    @Test
    void menu_bar_has_a_file_menu_with_a_theme_submenu() {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            MenuBar menuBar = new MainApp().buildMenuBar(new Stage(), new MainView(tempDir));
            Menu fileMenu = menuBar.getMenus().stream()
                    .filter(menu -> "File".equals(menu.getText()))
                    .findFirst()
                    .orElseThrow();

            then(fileMenu.getItems()).extracting(MenuItem::getText).contains("Theme");
        });
    }

    @Test
    void theme_submenu_has_a_radio_item_per_available_theme() {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            Menu themeMenu = new MainApp().buildThemeMenu();

            then(themeMenu.getItems()).hasSize(ste.viewdown.AppTheme.values().length);
            then(themeMenu.getItems()).allMatch(item -> item instanceof javafx.scene.control.RadioMenuItem);
        });
    }

    @Test
    void theme_submenu_selects_the_default_theme_item_initially() {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            Menu themeMenu = new MainApp().buildThemeMenu();

            javafx.scene.control.RadioMenuItem selected = themeMenu.getItems().stream()
                    .map(item -> (javafx.scene.control.RadioMenuItem) item)
                    .filter(javafx.scene.control.RadioMenuItem::isSelected)
                    .findFirst()
                    .orElseThrow();

            then(selected.getText()).isEqualTo(ste.viewdown.AppTheme.DEFAULT.displayName());
        });
    }

    @Test
    void selecting_a_theme_item_applies_its_stylesheet() {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            MainApp mainApp = new MainApp();
            Menu themeMenu = mainApp.buildThemeMenu();
            javafx.scene.control.RadioMenuItem darkItem = themeMenu.getItems().stream()
                    .map(item -> (javafx.scene.control.RadioMenuItem) item)
                    .filter(item -> item.getUserData() == ste.viewdown.AppTheme.DRACULA)
                    .findFirst()
                    .orElseThrow();

            darkItem.fire();

            then(javafx.application.Application.getUserAgentStylesheet())
                    .isEqualTo(ste.viewdown.AppTheme.DRACULA.userAgentStylesheet());

            mainApp.applyTheme(ste.viewdown.AppTheme.DEFAULT);
        });
    }

    @Test
    void choose_folder_applies_the_selected_path_when_a_folder_was_picked() throws IOException {
        Path anotherDir = Files.createDirectory(tempDir.resolve("another"));

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            Stage stage = new Stage();
            MainView mainView = new MainView(tempDir);

            new MainApp().applyBasePath(mainView, stage, anotherDir);

            then(mainView.basePath()).isEqualTo(anotherDir);
            then(stage.getTitle()).hasSizeLessThanOrEqualTo(MainApp.MAX_WINDOW_TITLE_LENGTH).endsWith(anotherDir.getFileName().toString());
        });
    }

    @Test
    void trigger_indexing_builds_a_search_index_next_to_the_given_folder() throws Exception {
        Path folder = Files.createDirectory(tempDir.resolve("docs"));
        Files.writeString(folder.resolve("readme.md"), "hello world");
        MainApp mainApp = new MainApp();

        mainApp.triggerIndexing(folder, folder).get(5, java.util.concurrent.TimeUnit.SECONDS);

        Path indexDirectory = IndexLocation.DEFAULT.indexPathOf(folder);
        then(mainApp.searchIndexer().indexExists(indexDirectory)).isTrue();
    }

    @Test
    void open_archive_triggers_indexing_next_to_the_archive_file() throws Exception {
        Path zipFile = createZipWithMarkdownEntry();

        MainApp mainApp = new MainApp();
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> mainApp.openArchive(
                new MainView(tempDir), new Stage(), zipFile));

        waitUntilDirectoryExists(IndexLocation.DEFAULT.indexPathOf(zipFile));
        WaitForAsyncUtils.waitForAsyncFx(10_000, mainApp::closeOpenArchive);
    }

    private void waitUntilDirectoryExists(Path directory) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline && !Files.isDirectory(directory)) {
            Thread.sleep(50);
        }
        then(Files.isDirectory(directory)).isTrue();
    }

    @Test
    void menu_bar_has_a_file_menu_with_an_archive_item() {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            MenuBar menuBar = new MainApp().buildMenuBar(new Stage(), new MainView(tempDir));
            Menu fileMenu = menuBar.getMenus().stream()
                    .filter(menu -> "File".equals(menu.getText()))
                    .findFirst()
                    .orElseThrow();

            then(fileMenu.getItems()).extracting(MenuItem::getText).contains("Archive...");
        });
    }

    @Test
    void menu_bar_has_a_file_menu_with_a_reindex_item() {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            MenuBar menuBar = new MainApp().buildMenuBar(new Stage(), new MainView(tempDir));
            Menu fileMenu = menuBar.getMenus().stream()
                    .filter(menu -> "File".equals(menu.getText()))
                    .findFirst()
                    .orElseThrow();

            then(fileMenu.getItems()).extracting(MenuItem::getText).contains("Reindex");
        });
    }

    @Test
    void reindex_rebuilds_the_index_for_the_currently_open_base_path() throws Exception {
        Path folder = Files.createDirectory(tempDir.resolve("docs"));
        Files.writeString(folder.resolve("readme.md"), "hello world");
        MainApp mainApp = new MainApp();
        mainApp.triggerIndexing(folder, folder).get(5, java.util.concurrent.TimeUnit.SECONDS);
        Files.writeString(folder.resolve("another.md"), "more content");

        mainApp.reindex().get(5, java.util.concurrent.TimeUnit.SECONDS);

        Path indexDirectory = IndexLocation.DEFAULT.indexPathOf(folder);
        then(mainApp.searchIndexer().indexExists(indexDirectory)).isTrue();
    }

    @Test
    void reindex_is_a_no_op_when_no_base_path_has_been_indexed_yet() throws Exception {
        MainApp mainApp = new MainApp();

        mainApp.reindex().get(5, java.util.concurrent.TimeUnit.SECONDS);
    }

    @Test
    void menu_bar_area_has_a_right_aligned_search_field() {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            Stage stage = new Stage();
            MainApp mainApp = new MainApp();
            mainApp.buildMenuBar(stage, new MainView(tempDir));

            then(mainApp.searchField()).isNotNull();
        });
    }

    @Test
    void run_search_highlights_matching_files_in_the_tree() throws Exception {
        Path folder = Files.createDirectory(tempDir.resolve("docs"));
        Files.writeString(folder.resolve("readme.md"), "hello world");
        Files.writeString(folder.resolve("other.md"), "nothing relevant here");
        MainApp mainApp = new MainApp();
        MainView[] mainViewHolder = new MainView[1];

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            mainViewHolder[0] = new MainView(folder);
            mainApp.buildMenuBar(new Stage(), mainViewHolder[0]);
        });
        MainView mainView = mainViewHolder[0];
        mainApp.triggerIndexing(folder, folder).get(5, java.util.concurrent.TimeUnit.SECONDS);

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            mainApp.searchField().setText("hello");
            mainApp.runSearch();
        });
        awaitSearchHighlight(mainView, "hello");

        then(mainView.treeView().isHighlighted(folder.resolve("readme.md"))).isTrue();
        then(mainView.treeView().isHighlighted(folder.resolve("other.md"))).isFalse();
        then(mainView.renderer().highlightQuery()).isEqualTo("hello");
    }

    @Test
    void pressing_enter_in_the_search_field_runs_the_search() throws Exception {
        MainView mainView = searchWiredMainView(false);

        awaitSearchHighlight(mainView, "hello");

        then(mainView.renderer().highlightQuery()).isEqualTo("hello");
    }

    @Test
    void clicking_the_search_button_runs_the_search() throws Exception {
        MainView mainView = searchWiredMainView(true);

        awaitSearchHighlight(mainView, "hello");

        then(mainView.renderer().highlightQuery()).isEqualTo("hello");
    }

    private static void awaitSearchHighlight(MainView mainView, String query) throws Exception {
        WaitForAsyncUtils.waitFor(5, java.util.concurrent.TimeUnit.SECONDS, () -> WaitForAsyncUtils
                .asyncFx(() -> query.equals(mainView.renderer().highlightQuery())).get());
    }

    @Test
    void search_is_disabled_with_an_explanation_when_the_index_cannot_be_created() throws Exception {
        Path parent = Files.createDirectory(tempDir.resolve("readonly"));
        Path folder = Files.createDirectory(parent.resolve("docs"));
        Files.writeString(folder.resolve("readme.md"), "hello world");
        MainApp mainApp = new MainApp();
        MainView mainView = mainViewWithMenu(mainApp, folder);

        parent.toFile().setWritable(false);
        try {
            awaitIndexing(mainApp.triggerIndexing(folder, folder));
            WaitForAsyncUtils.waitForFxEvents();

            then(mainView.searchField().isDisabled()).isTrue();
            then(mainView.searchButton().isDisabled()).isTrue();
            then(mainView.searchField().getPromptText()).containsIgnoringCase("unavailable");
            then(mainView.searchField().getTooltip().getText()).containsIgnoringCase("index");

            parent.toFile().setWritable(true);
            awaitIndexing(mainApp.reindex());
            WaitForAsyncUtils.waitForFxEvents();

            then(mainView.searchField().isDisabled()).isFalse();
            then(mainView.searchButton().isDisabled()).isFalse();
            then(mainView.searchField().getTooltip()).isNull();
        } finally {
            parent.toFile().setWritable(true);
        }
    }

    @Test
    void browsing_still_works_when_search_is_unavailable() throws Exception {
        Path parent = Files.createDirectory(tempDir.resolve("readonly"));
        Path folder = Files.createDirectory(parent.resolve("docs"));
        Files.writeString(folder.resolve("readme.md"), "# Still readable");
        MainApp mainApp = new MainApp();
        MainView mainView = mainViewWithMenu(mainApp, folder);

        parent.toFile().setWritable(false);
        try {
            awaitIndexing(mainApp.triggerIndexing(folder, folder));
            WaitForAsyncUtils.waitFor(5, java.util.concurrent.TimeUnit.SECONDS, () -> WaitForAsyncUtils
                    .asyncFx(() -> !mainView.treeView().getRoot().getChildren().isEmpty()).get());
            WaitForAsyncUtils.waitForAsyncFx(10_000, () -> mainView.treeView().getSelectionModel()
                    .select(mainView.treeView().getRoot().getChildren().get(0)));

            WaitForAsyncUtils.waitFor(5, java.util.concurrent.TimeUnit.SECONDS, () -> WaitForAsyncUtils
                    .asyncFx(() -> mainView.renderer().getRenderedHtml().contains("Still readable")).get());
        } finally {
            parent.toFile().setWritable(true);
        }
    }

    private MainView mainViewWithMenu(MainApp mainApp, Path folder) {
        MainView[] holder = new MainView[1];
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            holder[0] = new MainView(folder);
            mainApp.buildMenuBar(new Stage(), holder[0]);
        });
        return holder[0];
    }

    private static void awaitIndexing(java.util.concurrent.CompletableFuture<?> future) throws Exception {
        future.handle((result, error) -> null).get(5, java.util.concurrent.TimeUnit.SECONDS);
    }

    private MainView searchWiredMainView(boolean useButton) throws Exception {
        Path folder = Files.createDirectory(tempDir.resolve("docs"));
        Files.writeString(folder.resolve("readme.md"), "hello world");
        MainApp mainApp = new MainApp();
        MainView[] mainViewHolder = new MainView[1];

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            mainViewHolder[0] = new MainView(folder);
            mainApp.buildMenuBar(new Stage(), mainViewHolder[0]);
        });
        mainApp.triggerIndexing(folder, folder).get(5, java.util.concurrent.TimeUnit.SECONDS);

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            mainApp.searchField().setText("hello");
            if (useButton) {
                mainViewHolder[0].searchButton().fire();
            } else {
                mainApp.searchField().fireEvent(new javafx.event.ActionEvent());
            }
        });
        return mainViewHolder[0];
    }

    @Test
    void run_search_highlights_matching_text_in_the_rendered_document() throws Exception {
        Path folder = Files.createDirectory(tempDir.resolve("docs"));
        Files.writeString(folder.resolve("readme.md"), "hello world");
        MainApp mainApp = new MainApp();
        MainView[] mainViewHolder = new MainView[1];

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            mainViewHolder[0] = new MainView(folder);
            mainApp.buildMenuBar(new Stage(), mainViewHolder[0]);
        });
        MainView mainView = mainViewHolder[0];
        mainApp.triggerIndexing(folder, folder).get(5, java.util.concurrent.TimeUnit.SECONDS);

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            mainApp.searchField().setText("hello");
            mainApp.runSearch();
            mainView.treeView().getSelectionModel().select(
                    mainView.treeView().getRoot().getChildren().get(0));
        });
        WaitForAsyncUtils.waitFor(5, java.util.concurrent.TimeUnit.SECONDS,
                () -> renderedHtmlOf(mainView).contains("<mark"));

        then(renderedHtmlOf(mainView))
                .contains("<mark class=\"view-down-search-highlight\">hello</mark>");
    }

    @Test
    void clearing_the_search_field_keeps_highlighting_until_the_next_search() throws Exception {
        Path folder = Files.createDirectory(tempDir.resolve("docs"));
        Files.writeString(folder.resolve("readme.md"), "hello world");
        MainApp mainApp = new MainApp();
        MainView[] mainViewHolder = new MainView[1];

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            mainViewHolder[0] = new MainView(folder);
            mainApp.buildMenuBar(new Stage(), mainViewHolder[0]);
        });
        MainView mainView = mainViewHolder[0];
        mainApp.triggerIndexing(folder, folder).get(5, java.util.concurrent.TimeUnit.SECONDS);

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            mainApp.searchField().setText("hello");
            mainApp.runSearch();
        });
        awaitSearchHighlight(mainView, "hello");

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            mainApp.searchField().clear();
        });
        WaitForAsyncUtils.waitForFxEvents();

        then(mainView.treeView().isHighlighted(folder.resolve("readme.md"))).isTrue();
        then(mainView.renderer().highlightQuery()).isEqualTo("hello");
    }

    @Test
    void a_search_run_while_indexing_is_in_progress_is_applied_once_indexing_completes() throws Exception {
        Path folder = Files.createDirectory(tempDir.resolve("docs"));
        Path readme = Files.writeString(folder.resolve("readme.md"), "hello world");
        for (int i = 0; i < 800; i++) {
            Files.writeString(folder.resolve("bulk-" + i + ".md"), "filler text ".repeat(100));
        }
        MainApp mainApp = new MainApp();
        MainView[] mainViewHolder = new MainView[1];

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            mainViewHolder[0] = new MainView(folder);
            mainApp.buildMenuBar(new Stage(), mainViewHolder[0]);
        });
        MainView mainView = mainViewHolder[0];

        java.util.concurrent.Future<?> indexing = mainApp.triggerIndexing(folder, folder);
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            mainApp.searchField().setText("hello");
            mainApp.runSearch();
        });
        indexing.get(30, java.util.concurrent.TimeUnit.SECONDS);

        WaitForAsyncUtils.waitFor(10, java.util.concurrent.TimeUnit.SECONDS,
                () -> mainView.treeView().isHighlighted(readme));

        then(mainView.treeView().isHighlighted(readme)).isTrue();
        then(mainView.renderer().highlightQuery()).isEqualTo("hello");
    }

    @Test
    void open_archive_switches_the_base_path_to_the_archive_root() throws IOException {
        Path zipFile = createZipWithMarkdownEntry();

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            Stage stage = new Stage();
            MainView mainView = new MainView(tempDir);
            MainApp mainApp = new MainApp();

            mainApp.openArchive(mainView, stage, zipFile);

            then(mainView.basePath().getFileSystem().provider().getScheme()).isEqualTo("jar");
            then(stage.getTitle()).contains("/");
            mainApp.closeOpenArchive();
        });
    }

    @Test
    void open_archive_lists_the_markdown_entry_in_the_tree_view() throws Exception {
        Path zipFile = createZipWithMarkdownEntry();

        MainApp mainApp = new MainApp();
        MainView[] mainViewHolder = new MainView[1];
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            mainViewHolder[0] = new MainView(tempDir);
            mainApp.openArchive(mainViewHolder[0], new Stage(), zipFile);
        });
        MarkdownFileTreeView treeView = mainViewHolder[0].treeView();

        WaitForAsyncUtils.waitFor(5, java.util.concurrent.TimeUnit.SECONDS, () -> WaitForAsyncUtils.asyncFx(
                () -> treeView.getRoot().getChildren().stream()
                        .anyMatch(item -> item.getValue().getFileName().toString().equals("notes.md"))).get());
        WaitForAsyncUtils.waitForAsyncFx(10_000, mainApp::closeOpenArchive);
    }

    @Test
    void open_archive_closes_the_previously_open_archive() throws IOException {
        Path firstZip = createZipWithMarkdownEntry();
        Path secondZip = createZipWithMarkdownEntry();

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            Stage stage = new Stage();
            MainView mainView = new MainView(tempDir);
            MainApp mainApp = new MainApp();

            mainApp.openArchive(mainView, stage, firstZip);
            FileSystem firstFileSystem = mainApp.openArchiveFileSystem();

            mainApp.openArchive(mainView, stage, secondZip);

            then(firstFileSystem.isOpen()).isFalse();
            mainApp.closeOpenArchive();
        });
    }

    @Test
    void choose_folder_closes_the_previously_open_archive() throws IOException {
        Path zipFile = createZipWithMarkdownEntry();

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            Stage stage = new Stage();
            MainView mainView = new MainView(tempDir);
            MainApp mainApp = new MainApp();

            mainApp.openArchive(mainView, stage, zipFile);
            FileSystem archiveFileSystem = mainApp.openArchiveFileSystem();

            mainApp.applyBasePath(mainView, stage, tempDir);
            mainApp.closeOpenArchive();

            then(archiveFileSystem.isOpen()).isFalse();
        });
    }

    @Test
    void open_archive_shows_an_error_alert_when_the_file_is_not_a_valid_archive(org.testfx.api.FxRobot robot)
            throws IOException {
        Path notAnArchive = Files.writeString(tempDir.resolve("not-an-archive.zip"), "not a zip file");
        var stageHolder = new Stage[1];
        var mainViewHolder = new MainView[1];
        var mainAppHolder = new MainApp[1];

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            stageHolder[0] = new Stage();
            stageHolder[0].setScene(new javafx.scene.Scene(new javafx.scene.layout.StackPane()));
            stageHolder[0].show();
            mainViewHolder[0] = new MainView(tempDir);
            mainAppHolder[0] = new MainApp();
        });
        Stage stage = stageHolder[0];
        MainView mainView = mainViewHolder[0];
        MainApp mainApp = mainAppHolder[0];

        javafx.application.Platform.runLater(() -> mainApp.openArchive(mainView, stage, notAnArchive));
        WaitForAsyncUtils.waitForFxEvents();
        robot.push(javafx.scene.input.KeyCode.ENTER);
        WaitForAsyncUtils.waitForFxEvents();

        then(mainView.basePath()).isEqualTo(tempDir);
        WaitForAsyncUtils.waitForAsyncFx(10_000, stage::close);
    }

    @Test
    void stop_closes_the_open_archive() throws IOException {
        Path zipFile = createZipWithMarkdownEntry();

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            Stage stage = new Stage();
            MainView mainView = new MainView(tempDir);
            MainApp mainApp = new MainApp();

            mainApp.openArchive(mainView, stage, zipFile);
            FileSystem archiveFileSystem = mainApp.openArchiveFileSystem();

            mainApp.stop();

            then(archiveFileSystem.isOpen()).isFalse();
        });
    }

    private Path createZipWithMarkdownEntry() throws IOException {
        Path zipFile = Files.createTempFile(tempDir, "archive", ".zip");
        try (var zipOutputStream = new java.util.zip.ZipOutputStream(Files.newOutputStream(zipFile))) {
            zipOutputStream.putNextEntry(new java.util.zip.ZipEntry("notes.md"));
            zipOutputStream.write("# Notes".getBytes());
            zipOutputStream.closeEntry();
        }
        return zipFile;
    }

    private String renderedHtmlOf(MainView mainView) {
        java.util.concurrent.atomic.AtomicReference<String> html = new java.util.concurrent.atomic.AtomicReference<>("");
        WaitForAsyncUtils.waitForAsyncFx(10_000,
                () -> html.set(mainView.renderer().getRenderedHtml()));
        return html.get();
    }

    @Test
    void about_alert_shows_the_application_name() {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            Stage stage = new Stage();
            stage.setScene(new javafx.scene.Scene(new javafx.scene.layout.StackPane()));
            stage.show();

            Alert alert = new MainApp().buildAboutAlert(stage);

            then(alert.getHeaderText()).contains(AppInfo.name());
            stage.close();
        });
    }

    private HostServices hostServices() {
        return new Application() {
            @Override
            public void start(Stage primaryStage) {
                // not launched; only used to obtain a HostServices instance
            }
        }.getHostServices();
    }
}
