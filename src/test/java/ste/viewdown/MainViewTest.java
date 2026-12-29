package ste.viewdown;

import ste.viewdown.MarkdownRenderer;
import ste.viewdown.MarkdownFileTreeView;
import ste.viewdown.MainView;
import static org.assertj.core.api.BDDAssertions.then;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Application;
import javafx.application.HostServices;
import javafx.concurrent.Worker;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

@ExtendWith(ApplicationExtension.class)
class MainViewTest {

    @TempDir
    Path tempDir;

    private Stage stage;
    private MainView mainView;
    private HostServices hostServices;

    @Start
    void start(Stage stage) {
        this.stage = stage;
        hostServices = new Application() {
            @Override
            public void start(Stage primaryStage) {
                // not launched; only used to obtain a HostServices instance
            }
        }.getHostServices();
        MainApp.hostServices(hostServices);
        stage.show();
    }

    @BeforeEach
    void set_up_directory_structure_and_main_view() throws IOException {
        Files.writeString(tempDir.resolve("readme.md"), "h1. Hello World");
        Files.createDirectory(tempDir.resolve("docs"));
        Files.writeString(tempDir.resolve("docs").resolve("guide.md"), "**bold guide**");

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            mainView = new MainView(tempDir);
            stage.setScene(new Scene(mainView, 800, 600));
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    @Test
    void left_pane_is_a_markdown_file_tree_view() {
        then(mainView.treeView()).isInstanceOf(MarkdownFileTreeView.class);
    }

    @Test
    void right_pane_is_a_markdown_renderer() {
        then(mainView.renderer()).isInstanceOf(MarkdownRenderer.class);
    }

    @Test
    void base_path_returns_the_current_base_path() {
        then(mainView.basePath()).isEqualTo(tempDir);
    }

    @Test
    void base_path_updates_the_tree_view_root() throws IOException {
        Path anotherDir = Files.createDirectory(tempDir.resolve("another"));

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> mainView.basePath(anotherDir));
        WaitForAsyncUtils.waitForFxEvents();

        then(mainView.basePath()).isEqualTo(anotherDir);
        then(mainView.treeView().getRoot().getValue()).isEqualTo(anotherDir);
    }

    @Test
    void base_path_clears_previously_rendered_content() {
        selectFile("readme.md");

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> mainView.basePath(tempDir));
        WaitForAsyncUtils.waitForFxEvents();

        then(renderedHtml()).doesNotContain("Hello World");
    }

    @Test
    void selecting_a_markdown_file_renders_its_content() {
        selectFile("readme.md");

        then(renderedHtml()).contains("<h1").contains("Hello World");
    }

    @Test
    void selecting_a_markdown_file_highlights_active_search_matches() {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> mainView.renderer().highlight("Hello"));

        selectFile("readme.md");

        then(renderedHtml())
                .contains("<mark class=\"view-down-search-highlight\">Hello</mark>");
    }

    @Test
    void selecting_a_markdown_file_without_matches_does_not_add_highlighting() {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> mainView.renderer().highlight("Hello"));

        selectFileUnderDocs("guide.md");

        then(renderedHtml()).doesNotContain("<mark");
    }

    @Test
    void switching_base_path_clears_the_active_search_highlight() {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> mainView.renderer().highlight("Hello"));
        selectFile("readme.md");

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> mainView.basePath(tempDir));
        WaitForAsyncUtils.waitForFxEvents();

        then(mainView.renderer().highlightQuery()).isNull();
        then(renderedHtml()).doesNotContain("<mark");
    }

    @Test
    void selecting_a_jira_markdown_file_converts_jira_markup_before_rendering() throws IOException {
        Path jiraFile = tempDir.resolve("jira-export.md");
        Files.writeString(jiraFile, "h1. Hello Jira");
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            mainView = new MainView(tempDir);
            stage.setScene(new Scene(mainView, 800, 600));
        });
        WaitForAsyncUtils.waitForFxEvents();

        selectFile("jira-export.md");

        then(renderedHtml()).contains("<h1").contains("Hello Jira");
    }

    @Test
    void selecting_a_different_markdown_file_replaces_rendered_content() {
        selectFile("readme.md");
        selectFileUnderDocs("guide.md");

        then(renderedHtml()).contains("<strong>bold guide</strong>").doesNotContain("Hello World");
    }

    @Test
    void selecting_a_markdown_file_without_front_matter_sets_the_document_title_to_its_path() {
        selectFile("readme.md");

        then(mainView.documentTitleProperty().get()).isEqualTo(tempDir.resolve("readme.md").toString());
    }

    @Test
    void selecting_a_markdown_file_with_front_matter_appends_its_title() throws IOException {
        Path withTitle = tempDir.resolve("with-title.md");
        Files.writeString(withTitle, """
                ---
                atlcli:
                  id: "1371308163"
                  title: "LINK UTILI"
                ---
                # Content
                """);
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
            mainView = new MainView(tempDir);
            stage.setScene(new Scene(mainView, 800, 600));
        });
        WaitForAsyncUtils.waitForFxEvents();

        selectFile("with-title.md");

        then(mainView.documentTitleProperty().get()).isEqualTo(withTitle + " LINK UTILI");
    }

    @Test
    void switching_base_path_clears_the_document_title() {
        selectFile("readme.md");

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> mainView.basePath(tempDir));
        WaitForAsyncUtils.waitForFxEvents();

        then(mainView.documentTitleProperty().get()).isNull();
    }

    @Test
    void selecting_an_unreadable_markdown_file_shows_an_error_message() throws Exception {
        Path unreadable = tempDir.resolve("secret.md");
        Files.writeString(unreadable, "top secret");
        Files.setPosixFilePermissions(unreadable, Set.of(PosixFilePermission.OWNER_WRITE));

        try {
            WaitForAsyncUtils.waitForAsyncFx(10_000, () -> {
                mainView = new MainView(tempDir);
                stage.setScene(new Scene(mainView, 800, 600));
            });
            WaitForAsyncUtils.waitForFxEvents();

            selectFileWithoutWaiting("secret.md");

            WaitForAsyncUtils.waitFor(5, SECONDS, () -> renderedHtml().toLowerCase().contains("error"));
            then(renderedHtml().toLowerCase()).contains("error");
        } finally {
            Files.setPosixFilePermissions(unreadable,
                    Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
        }
    }

    @Test
    void a_modified_open_document_is_rendered_again_and_its_title_updated() throws Exception {
        selectFile("readme.md");

        Files.writeString(tempDir.resolve("readme.md"), "---\ntitle: \"Fresh\"\n---\n# Brand new");

        awaitRendered("Brand new");
        then(mainView.documentTitleProperty().get()).endsWith(" Fresh");
    }

    @Test
    void a_reloaded_document_keeps_the_search_highlight() throws Exception {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> mainView.renderer().highlight("Brand"));
        selectFile("readme.md");

        Files.writeString(tempDir.resolve("readme.md"), "# Brand new");

        awaitRendered("<mark class=\"view-down-search-highlight\">Brand</mark>");
    }

    @Test
    void saving_through_a_temporary_file_and_rename_reloads_once() throws Exception {
        selectFile("readme.md");
        int before = mainView.documentReloads();

        Path temporary = Files.writeString(tempDir.resolve(".readme.md.tmp"), "# Saved atomically");
        Files.move(temporary, tempDir.resolve("readme.md"), java.nio.file.StandardCopyOption.ATOMIC_MOVE);

        awaitRendered("Saved atomically");
        Thread.sleep(2500);
        then(mainView.documentReloads()).isEqualTo(before + 1);
    }

    @Test
    void changes_to_other_files_in_the_folder_do_not_reload_the_open_document() throws Exception {
        selectFile("readme.md");
        int before = mainView.documentReloads();

        Files.writeString(tempDir.resolve("other.md"), "# Other");

        Thread.sleep(3500);
        then(mainView.documentReloads()).isEqualTo(before);
    }

    @Test
    void changes_to_a_previously_selected_file_no_longer_reload() throws Exception {
        selectFile("readme.md");
        selectFileUnderDocs("guide.md");

        Files.writeString(tempDir.resolve("readme.md"), "# Stale news");

        Thread.sleep(3500);
        then(renderedHtml()).doesNotContain("Stale news").contains("bold guide");
    }

    @Test
    void a_failed_reload_shows_an_alert_and_keeps_the_previous_content() throws Exception {
        java.util.List<String> alerts = new java.util.concurrent.CopyOnWriteArrayList<>();
        mainView.reloadErrorReporter(alerts::add);
        selectFile("readme.md");
        Path file = tempDir.resolve("readme.md");

        try {
            Files.writeString(file, "# Unreadable now");
            Files.setPosixFilePermissions(file, Set.of(PosixFilePermission.OWNER_WRITE));

            WaitForAsyncUtils.waitFor(20, SECONDS, () -> !alerts.isEmpty());
            then(alerts.get(0)).contains("readme.md");
            then(renderedHtml()).contains("Hello World");
        } finally {
            Files.setPosixFilePermissions(file, Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
        }
    }

    @Test
    void a_deleted_open_document_stays_visible_with_a_notice_until_it_reappears() throws Exception {
        selectFile("readme.md");
        Path file = tempDir.resolve("readme.md");

        Files.delete(file);

        WaitForAsyncUtils.waitFor(20, SECONDS, () -> noticeText() != null);
        then(noticeText()).containsIgnoringCase("no longer available");
        then(renderedHtml()).contains("Hello World");

        Files.writeString(file, "# Back again");

        awaitRendered("Back again");
        then(noticeText()).isNull();
    }

    @Test
    void a_renamed_open_document_shows_the_notice() throws Exception {
        selectFile("readme.md");

        Files.move(tempDir.resolve("readme.md"), tempDir.resolve("renamed.md"));

        WaitForAsyncUtils.waitFor(20, SECONDS, () -> noticeText() != null);
        then(renderedHtml()).contains("Hello World");
    }

    @Test
    void selecting_another_file_removes_the_notice() throws Exception {
        selectFile("readme.md");
        Files.delete(tempDir.resolve("readme.md"));
        WaitForAsyncUtils.waitFor(20, SECONDS, () -> noticeText() != null);

        selectFileUnderDocs("guide.md");

        then(noticeText()).isNull();
    }

    @Test
    void clicking_a_relative_markdown_link_opens_that_document_and_selects_it_in_the_tree() throws Exception {
        Path linked = useLinkFolder("a.md", "[to B](b.md)", "b.md", "# Document B");
        java.util.List<String> opened = recordLinkOpener();
        selectFile("a.md");

        clickFirstLink();

        awaitRendered("Document B");
        then(mainView.treeView().selectedMarkdownFileProperty().get()).isEqualTo(linked.resolve("b.md"));
        then(opened).isEmpty();
    }

    @Test
    void relative_links_may_go_to_a_parent_directory() throws Exception {
        Path linked = useLinkFolder("top.md", "# Top Document", "sub/inner.md", "[up](../top.md)");
        selectFileIn(linked.resolve("sub"), "inner.md");

        clickFirstLink();

        awaitRendered("Top Document");
        then(mainView.treeView().selectedMarkdownFileProperty().get()).isEqualTo(linked.resolve("top.md"));
    }

    @Test
    void relative_links_are_percent_decoded() throws Exception {
        useLinkFolder("a.md", "[spaced](my%20file.md)", "my file.md", "# Spaced Document");
        selectFile("a.md");

        clickFirstLink();

        awaitRendered("Spaced Document");
    }

    @Test
    void a_link_to_the_open_document_does_not_reload_it() throws Exception {
        useLinkFolder("a.md", "[self](a.md)");
        selectFile("a.md");
        java.util.List<Path> selections = new java.util.ArrayList<>();
        mainView.treeView().selectedMarkdownFileProperty()
                .addListener((observable, oldFile, newFile) -> selections.add(newFile));

        clickFirstLink();

        then(selections).isEmpty();
    }

    @Test
    void the_window_title_follows_a_followed_link() throws Exception {
        Path linked = useLinkFolder("a.md", "[B](b.md)", "b.md", "---\ntitle: Beta\n---\n# B");
        selectFile("a.md");

        clickFirstLink();

        String expected = linked.resolve("b.md") + " Beta";
        WaitForAsyncUtils.waitFor(5, SECONDS, () -> expected.equals(mainView.documentTitleProperty().get()));
    }

    @Test
    void relative_links_work_inside_an_archive() throws Exception {
        Path archive = tempDir.resolve("docs.zip");
        try (var out = new java.util.zip.ZipOutputStream(Files.newOutputStream(archive))) {
            out.putNextEntry(new java.util.zip.ZipEntry("a.md"));
            out.write("[to B](b.md)".getBytes());
            out.closeEntry();
            out.putNextEntry(new java.util.zip.ZipEntry("b.md"));
            out.write("# Archived B".getBytes());
            out.closeEntry();
        }
        try (var fileSystem = java.nio.file.FileSystems.newFileSystem(archive)) {
            WaitForAsyncUtils.waitForAsyncFx(10_000, () -> mainView.basePath(fileSystem.getPath("/")));
            selectFile("a.md");

            clickFirstLink();

            awaitRendered("Archived B");
            then(mainView.treeView().selectedMarkdownFileProperty().get().toString()).isEqualTo("/b.md");
        }
    }

    @Test
    void a_relative_link_to_a_non_markdown_file_goes_to_the_platform_opener() throws Exception {
        Path linked = useLinkFolder("a.md", "# Current\n\n[Spec](spec.pdf)", "spec.pdf", "pdf");
        java.util.List<String> opened = recordLinkOpener();
        selectFile("a.md");
        awaitRendered("Current");

        clickFirstLink();

        WaitForAsyncUtils.waitFor(5, SECONDS, () -> !opened.isEmpty());
        then(opened).containsExactly(linked.resolve("spec.pdf").toUri().toString());
        then(mainView.treeView().selectedMarkdownFileProperty().get()).isEqualTo(linked.resolve("a.md"));
    }

    @Test
    void a_relative_non_markdown_link_inside_an_archive_shows_a_notice() throws Exception {
        Path archive = tempDir.resolve("docs2.zip");
        try (var out = new java.util.zip.ZipOutputStream(Files.newOutputStream(archive))) {
            out.putNextEntry(new java.util.zip.ZipEntry("a.md"));
            out.write("[Spec](spec.pdf)".getBytes());
            out.closeEntry();
            out.putNextEntry(new java.util.zip.ZipEntry("spec.pdf"));
            out.write("pdf".getBytes());
            out.closeEntry();
        }
        try (var fileSystem = java.nio.file.FileSystems.newFileSystem(archive)) {
            WaitForAsyncUtils.waitForAsyncFx(10_000, () -> mainView.basePath(fileSystem.getPath("/")));
            java.util.List<String> opened = recordLinkOpener();
            selectFile("a.md");

            clickFirstLink();

            awaitNotice();
            then(opened).isEmpty();
        }
    }

    @Test
    void a_single_document_shows_no_trail() throws Exception {
        useLinkFolder("a.md", "# Doc A\n\n[to B](b.md)", "b.md", "# Doc B");
        selectFile("a.md");

        then(trailNames()).containsExactly("a.md");
        then(trailBarShowing()).isFalse();
    }

    @Test
    void following_links_builds_the_trail() throws Exception {
        Path linked = chain("a", "b", "c");

        followLinkFrom("Doc A", "Doc B");
        followLinkFrom("Doc B", "Doc C");

        then(trailNames()).containsExactly("a.md", "b.md", "c.md");
        then(trailBarShowing()).isTrue();
        then(crumbLabels()).containsExactly("a.md", "b.md", "c.md");
        then(mainView.treeView().selectedMarkdownFileProperty().get()).isEqualTo(linked.resolve("c.md"));
    }

    @Test
    void clicking_the_first_crumb_goes_back_and_hides_the_bar() throws Exception {
        chain("a", "b", "c");
        followLinkFrom("Doc A", "Doc B");
        followLinkFrom("Doc B", "Doc C");

        clickCrumb(0);

        awaitRendered("Doc A");
        then(trailNames()).containsExactly("a.md");
        then(trailBarShowing()).isFalse();
    }

    @Test
    void clicking_a_middle_crumb_drops_only_the_later_ones() throws Exception {
        chain("a", "b", "c");
        followLinkFrom("Doc A", "Doc B");
        followLinkFrom("Doc B", "Doc C");

        clickCrumb(1);

        awaitRendered("Doc B");
        then(trailNames()).containsExactly("a.md", "b.md");
    }

    @Test
    void a_link_to_the_open_document_does_not_extend_the_trail() throws Exception {
        useLinkFolder("a.md", "# Doc A\n\n[to B](b.md)", "b.md", "# Doc B\n\n[self](b.md)");
        selectFile("a.md");
        followLinkFrom("Doc A", "Doc B");

        clickFirstLink();

        then(trailNames()).containsExactly("a.md", "b.md");
    }

    @Test
    void selecting_a_file_in_the_tree_resets_the_trail() throws Exception {
        useLinkFolder("a.md", "# Doc A\n\n[to B](b.md)", "b.md", "# Doc B", "z.md", "# Doc Z");
        selectFile("a.md");
        followLinkFrom("Doc A", "Doc B");

        selectFile("z.md");

        then(trailNames()).containsExactly("z.md");
        then(trailBarShowing()).isFalse();
    }

    @Test
    void changing_the_base_path_resets_the_trail() throws Exception {
        Path linked = chain("a", "b");
        followLinkFrom("Doc A", "Doc B");

        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> mainView.basePath(linked.resolve("..")));

        then(trailNames()).isEmpty();
        then(trailBarShowing()).isFalse();
    }

    @Test
    void a_revisited_document_is_appended_again() throws Exception {
        useLinkFolder("a.md", "# Doc A\n\n[to B](b.md)", "b.md", "# Doc B\n\n[to A](a.md)");
        selectFile("a.md");

        followLinkFrom("Doc A", "Doc B");
        followLinkFrom("Doc B", "Doc A");

        then(trailNames()).containsExactly("a.md", "b.md", "a.md");
    }

    @Test
    void the_trail_keeps_only_the_ten_most_recent_documents() throws Exception {
        chain("d1", "d2", "d3", "d4", "d5", "d6", "d7", "d8", "d9", "d10", "d11", "d12");
        for (int i = 1; i < 12; i++) {
            followLinkFrom("Doc D" + i, "Doc D" + (i + 1));
        }

        then(trailNames()).hasSize(10).startsWith("d3.md").endsWith("d12.md");
    }

    @Test
    void a_crumb_label_is_the_file_name_and_its_tooltip_the_full_path() throws Exception {
        Path linked = useLinkFolder("a.md", "# Doc A\n\n[to B](docs/b.md)", "docs/b.md", "# Doc B");
        selectFile("a.md");

        followLinkFrom("Doc A", "Doc B");

        then(crumbLabels()).containsExactly("a.md", "b.md");
        then(onFx(() -> crumbButtons().get(1).getTooltip().getText())).isEqualTo(linked.resolve("docs/b.md").toString());
    }

    @Test
    void a_crumb_whose_document_is_gone_shows_a_notice_and_keeps_the_trail() throws Exception {
        Path linked = chain("a", "b");
        followLinkFrom("Doc A", "Doc B");
        Files.delete(linked.resolve("a.md"));

        clickCrumb(0);

        awaitNotice();
        then(trailNames()).containsExactly("a.md", "b.md");
        then(renderedHtml()).contains("Doc B");
    }

    @Test
    void only_the_last_crumb_is_marked_as_not_clickable() throws Exception {
        chain("a", "b", "c");
        followLinkFrom("Doc A", "Doc B");
        followLinkFrom("Doc B", "Doc C");

        then(onFx(() -> crumbButtons().stream()
                .map(button -> button.getStyleClass().contains("trail-crumb-last")).toList()))
                .containsExactly(false, false, true);
    }

    /** Creates documents "name.md" titled "Doc NAME", each linking to the next, and opens the first. */
    private Path chain(String... names) throws IOException {
        String[] namesAndContents = new String[names.length * 2];
        for (int i = 0; i < names.length; i++) {
            String link = i + 1 < names.length ? "\n\n[next](" + names[i + 1] + ".md)" : "";
            namesAndContents[2 * i] = names[i] + ".md";
            namesAndContents[2 * i + 1] = "# Doc " + names[i].toUpperCase() + link;
        }
        Path folder = useLinkFolder(namesAndContents);
        selectFile(names[0] + ".md");
        return folder;
    }

    private void followLinkFrom(String current, String next) throws Exception {
        awaitRendered(current);
        clickFirstLink();
        awaitRendered(next);
    }

    private java.util.List<String> trailNames() throws Exception {
        return onFx(() -> mainView.trail().stream().map(file -> file.getFileName().toString()).toList());
    }

    private boolean trailBarShowing() throws Exception {
        return onFx(() -> mainView.trailBar().getParent().isVisible() && mainView.trailBar().getParent().isManaged());
    }

    private java.util.List<javafx.scene.control.Button> crumbButtons() {
        return mainView.trailBar().lookupAll(".button").stream()
                .map(javafx.scene.control.Button.class::cast).toList();
    }

    private java.util.List<String> crumbLabels() throws Exception {
        return onFx(() -> crumbButtons().stream().map(javafx.scene.control.Button::getText).toList());
    }

    private void clickCrumb(int index) throws Exception {
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> crumbButtons().get(index).fire());
        WaitForAsyncUtils.waitForFxEvents();
    }

    private <T> T onFx(java.util.concurrent.Callable<T> action) throws Exception {
        return WaitForAsyncUtils.asyncFx(action).get();
    }

    @Test
    void a_link_to_a_missing_document_shows_a_notice_and_keeps_the_current_one() throws Exception {
        Path linked = useLinkFolder("a.md", "# Current\n\n[Gone](gone.md)");
        java.util.List<String> opened = recordLinkOpener();
        selectFile("a.md");
        awaitRendered("Current");

        clickFirstLink();

        awaitNotice();
        then(mainView.treeView().selectedMarkdownFileProperty().get()).isEqualTo(linked.resolve("a.md"));
        then(opened).isEmpty();
    }

    @Test
    void a_link_outside_the_base_path_shows_a_notice_and_opens_nothing() throws Exception {
        Path linked = useLinkFolder("docs/a.md", "# Current\n\n[Secret](../secret.md)", "secret.md", "# Secret");
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> mainView.basePath(linked.resolve("docs")));
        java.util.List<String> opened = recordLinkOpener();
        selectFile("a.md");
        awaitRendered("Current");

        clickFirstLink();

        awaitNotice();
        then(mainView.treeView().selectedMarkdownFileProperty().get()).isEqualTo(linked.resolve("docs/a.md"));
        then(opened).isEmpty();
    }

    @Test
    void the_notice_disappears_after_a_few_seconds() throws Exception {
        useLinkFolder("a.md", "[Gone](gone.md)");
        selectFile("a.md");

        clickFirstLink();

        awaitNotice();
        WaitForAsyncUtils.waitFor(6, SECONDS, () -> !noticeShowing());
    }

    private boolean noticeShowing() throws Exception {
        return WaitForAsyncUtils.asyncFx(() -> mainView.renderer().contextMenu().copiedTooltipShowing()).get();
    }

    private void awaitNotice() throws Exception {
        WaitForAsyncUtils.waitFor(5, SECONDS, this::noticeShowing);
    }

    @Test
    void a_link_with_a_section_opens_the_file_scrolled_to_it() throws Exception {
        useLinkFolder("a.md", "[Setup](b.md#setup)", "b.md", filler("b") + "\n# Setup\n\nend of b");
        selectFile("a.md");

        clickFirstLink();

        awaitRendered("end of b");
        WaitForAsyncUtils.waitFor(10, SECONDS, () -> scrollY() > 0);
    }

    @Test
    void a_link_with_a_section_to_the_open_file_only_scrolls() throws Exception {
        useLinkFolder("a.md", "[Usage](a.md#usage)\n\n" + filler("a") + "\n# Usage\n\nend of a");
        selectFile("a.md");
        java.util.List<Path> selections = new java.util.ArrayList<>();
        mainView.treeView().selectedMarkdownFileProperty()
                .addListener((observable, oldFile, newFile) -> selections.add(newFile));

        clickFirstLink();

        WaitForAsyncUtils.waitFor(10, SECONDS, () -> scrollY() > 0);
        then(selections).isEmpty();
    }

    @Test
    void an_unknown_section_opens_the_file_from_the_top() throws Exception {
        useLinkFolder("a.md", "[Nope](b.md#nope)", "b.md", filler("b") + "\nend of b");
        selectFile("a.md");

        clickFirstLink();

        awaitRendered("end of b");
        WaitForAsyncUtils.waitForFxEvents();
        then(scrollY()).isZero();
    }

    @Test
    void the_section_of_a_superseded_link_is_not_applied() throws Exception {
        useLinkFolder("a.md", "[Setup](b.md#setup)", "b.md", filler("b") + "\n# Setup\n\nend of b",
                "c.md", filler("c") + "\nend of c");
        selectFile("a.md");

        clickFirstLink();
        selectFileWithoutWaiting("c.md");

        awaitRendered("end of c");
        WaitForAsyncUtils.waitForFxEvents();
        then(scrollY()).isZero();
    }

    private static String filler(String word) {
        StringBuilder text = new StringBuilder();
        for (int i = 1; i <= 120; i++) {
            text.append(word).append(" line ").append(i).append("\n\n");
        }
        // a "**" keeps the document from being treated as Jira markup, where "# x" is a list
        return text.append("**end of filler**\n\n").toString();
    }

    private int scrollY() throws Exception {
        return WaitForAsyncUtils.asyncFx(() -> ((Number) mainView.renderer().getWebView().getEngine()
                .executeScript("Math.round(window.scrollY)")).intValue()).get();
    }

    private Path useLinkFolder(String... namesAndContents) throws IOException {
        Path folder = Files.createDirectory(tempDir.resolve("links"));
        for (int i = 0; i < namesAndContents.length; i += 2) {
            Path file = folder.resolve(namesAndContents[i]);
            Files.createDirectories(file.getParent());
            Files.writeString(file, namesAndContents[i + 1]);
        }
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> mainView.basePath(folder));
        WaitForAsyncUtils.waitForFxEvents();
        return folder;
    }

    private java.util.List<String> recordLinkOpener() {
        java.util.List<String> opened = new java.util.concurrent.CopyOnWriteArrayList<>();
        mainView.renderer().setLinkOpener(opened::add);
        return opened;
    }

    private void selectFileIn(Path folder, String fileName) {
        MarkdownFileTreeView treeView = mainView.treeView();
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> treeView.select(folder.resolve(fileName)));
        awaitDocument();
    }

    private void clickFirstLink() throws Exception {
        WaitForAsyncUtils.waitFor(10, SECONDS, () -> renderedHtml().contains("<a "));
        WaitForAsyncUtils.waitFor(10, SECONDS, () -> WaitForAsyncUtils.asyncFx(() -> "object".equals(String.valueOf(
                mainView.renderer().getWebView().getEngine().executeScript("typeof window.viewDownLinkHandler"))))
                .get());
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> mainView.renderer().getWebView().getEngine().executeScript(
                "document.querySelector('a').dispatchEvent("
                + "new MouseEvent('click', {bubbles: true, cancelable: true, view: window}))"));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private String noticeText() throws Exception {
        return WaitForAsyncUtils.asyncFx(() -> {
            var label = (javafx.scene.control.Label) mainView.renderer().lookup(".document-notice");
            return label.isVisible() ? label.getText() : null;
        }).get();
    }

    private void awaitRendered(String text) throws Exception {
        WaitForAsyncUtils.waitFor(20, SECONDS, () -> renderedHtml().contains(text));
    }

    private void selectFile(String fileName) {
        selectFileWithoutWaiting(fileName);
        awaitDocument();
    }

    private void selectFileWithoutWaiting(String fileName) {
        MarkdownFileTreeView treeView = mainView.treeView();
        var item = awaitChildren(treeView.getRoot()).stream()
                .filter(child -> child.getValue().getFileName().toString().equals(fileName))
                .findFirst()
                .orElseThrow();
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> treeView.getSelectionModel().select(item));
    }

    private void selectFileUnderDocs(String fileName) {
        selectFileUnderDocsWithoutWaiting(fileName);
        awaitDocument();
    }

    private void selectFileUnderDocsWithoutWaiting(String fileName) {
        MarkdownFileTreeView treeView = mainView.treeView();
        var docsItem = awaitChildren(treeView.getRoot()).stream()
                .filter(child -> child.getValue().getFileName().toString().equals("docs"))
                .findFirst()
                .orElseThrow();
        var item = awaitChildren(docsItem).stream()
                .filter(child -> child.getValue().getFileName().toString().equals(fileName))
                .findFirst()
                .orElseThrow();
        WaitForAsyncUtils.waitForAsyncFx(10_000, () -> treeView.getSelectionModel().select(item));
    }

    private String renderedHtml() {
        MarkdownRenderer renderer = mainView.renderer();
        AtomicReference<String> htmlRef = new AtomicReference<>();
        try {
            WaitForAsyncUtils.waitFor(2, SECONDS, renderer.pageLoadedProperty());
            // A render triggered by the page-load listener, or by rerender(), loads the new
            // document asynchronously; wait for that load to finish before reading the HTML.
            WaitForAsyncUtils.waitForFxEvents();
            WaitForAsyncUtils.waitFor(5, SECONDS, () -> {
                try {
                    return WaitForAsyncUtils.asyncFx(() -> renderer.getWebView().getEngine()
                            .getLoadWorker().getState() == Worker.State.SUCCEEDED).get();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            WaitForAsyncUtils.waitForAsyncFx(10_000, () -> htmlRef.set(renderer.getRenderedHtml()));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return htmlRef.get();
    }

    private static java.util.List<javafx.scene.control.TreeItem<Path>> awaitChildren(
            javafx.scene.control.TreeItem<Path> parent) {
        try {
            WaitForAsyncUtils.waitFor(5, SECONDS, () -> WaitForAsyncUtils
                    .asyncFx(() -> !parent.getChildren().isEmpty()).get());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return parent.getChildren();
    }

    /** Waits until the asynchronous load of the selected file has been applied (title set, or an error shown). */
    private void awaitDocument() {
        try {
            WaitForAsyncUtils.waitFor(5, SECONDS, () -> mainView.documentTitleProperty().get() != null);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        WaitForAsyncUtils.waitForFxEvents();
    }
}
