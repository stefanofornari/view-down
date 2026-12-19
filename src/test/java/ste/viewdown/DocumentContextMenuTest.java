package ste.viewdown;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.BDDAssertions.then;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Application;
import javafx.application.HostServices;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.MenuItem;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

@ExtendWith(ApplicationExtension.class)
class DocumentContextMenuTest {

    private static final boolean OS_IS_MAC = System.getProperty("os.name").toLowerCase().contains("mac");

    private MarkdownRenderer renderer;
    private DocumentContextMenu menu;

    @Start
    void start(Stage stage) {
        HostServices hostServices = new Application() {
            @Override
            public void start(Stage primaryStage) {
            }
        }.getHostServices();
        renderer = new MarkdownRenderer(hostServices);
        menu = renderer.contextMenu();
        stage.setScene(new Scene(new StackPane(renderer), 400, 400));
        stage.show();
    }

    @BeforeEach
    void render_document() throws Exception {
        WaitForAsyncUtils.waitFor(5, SECONDS, renderer.pageLoadedProperty());
        WaitForAsyncUtils.waitForAsyncFx(2000, () -> renderer.render("# Hello\n\nSome **bold** text"));
        WaitForAsyncUtils.waitFor(5, SECONDS, () -> onFx(() -> renderer.getRenderedHtml()).contains("Hello"));
    }

    @Test
    void menu_offers_the_six_actions() {
        List<String> labels = menu.getItems().stream().map(MenuItem::getText).filter(t -> t != null).toList();

        then(labels).containsExactly("Select all", "Copy", "Copy as Markdown", "Copy all", "Save as...",
                "Export to PDF...");
    }

    @Test
    void all_actions_are_disabled_without_a_document_source() {
        then(menu.getItems().stream().filter(i -> i.getText() != null).map(MenuItem::isDisable)).containsOnly(true);
    }

    @Test
    void all_actions_but_the_copy_selection_ones_are_enabled_with_a_document_source(@TempDir Path dir) {
        onFx(() -> {
            menu.documentSource(dir.resolve("doc.md"));
            return null;
        });

        then(menu.getItems().stream()
                .filter(i -> i.getText() != null && !List.of("Copy", "Copy as Markdown").contains(i.getText()))
                .map(MenuItem::isDisable)).containsOnly(false);
    }

    @Test
    void copy_as_markdown_shows_the_accelerator_with_shift() {
        then(copyAsMarkdownItem().getAccelerator()).isEqualTo(
                new KeyCodeCombination(KeyCode.C, KeyCombination.SHORTCUT_DOWN, KeyCombination.SHIFT_DOWN));
    }

    @Test
    void copy_as_markdown_follows_the_selection_state(@TempDir Path dir) {
        onFx(() -> {
            menu.documentSource(dir.resolve("doc.md"));
            clearSelection();
            Event.fireEvent(menu, new WindowEvent(menu, WindowEvent.WINDOW_SHOWING));
            then(copyAsMarkdownItem().isDisable()).isTrue();
            select("h1");
            Event.fireEvent(menu, new WindowEvent(menu, WindowEvent.WINDOW_SHOWING));
            return null;
        });

        then(copyAsMarkdownItem().isDisable()).isFalse();
    }

    @Test
    void copy_as_markdown_puts_markdown_and_html_in_the_clipboard() {
        onFx(() -> {
            select("p");
            menu.copySelectionAsMarkdown();
            return null;
        });

        then(onFx(() -> Clipboard.getSystemClipboard().getString())).isEqualTo("Some **bold** text");
        then(onFx(() -> Clipboard.getSystemClipboard().getHtml())).contains("<strong>bold</strong>");
        then(onFx(() -> menu.copiedTooltipShowing())).isTrue();
    }

    @Test
    void copy_as_markdown_of_everything_keeps_the_heading_marker() {
        onFx(() -> {
            menu.selectAll();
            menu.copySelectionAsMarkdown();
            return null;
        });

        then(onFx(() -> Clipboard.getSystemClipboard().getString())).startsWith("# Hello").contains("**bold**");
    }

    @Test
    void copy_as_markdown_of_a_diagram_gives_the_mermaid_block() throws Exception {
        WaitForAsyncUtils.waitForAsyncFx(2000, () -> renderer.render("```mermaid\ngraph TD\nA-->B\n```"));
        WaitForAsyncUtils.waitFor(5, SECONDS, () -> onFx(() -> renderer.getRenderedHtml()).contains("mermaid-source"));
        onFx(() -> {
            menu.selectAll();
            menu.copySelectionAsMarkdown();
            return null;
        });

        then(onFx(() -> Clipboard.getSystemClipboard().getString())).contains("```mermaid\ngraph TD\nA-->B\n```");
    }

    @Test
    void the_markdown_shortcut_copies_markdown_and_the_plain_one_does_not() {
        onFx(() -> {
            select("p");
            Event.fireEvent(renderer.getWebView(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.C, true,
                    !OS_IS_MAC, false, OS_IS_MAC));
            return null;
        });
        then(onFx(() -> Clipboard.getSystemClipboard().getString())).isEqualTo("Some **bold** text");

        onFx(() -> {
            Event.fireEvent(renderer.getWebView(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.C, false,
                    !OS_IS_MAC, false, OS_IS_MAC));
            return null;
        });
        then(onFx(() -> Clipboard.getSystemClipboard().getString())).isEqualTo("Some bold text");
    }

    @Test
    void copy_as_markdown_without_a_selection_leaves_the_clipboard_untouched() {
        onFx(() -> {
            ClipboardContent content = new ClipboardContent();
            content.putString("sentinel");
            Clipboard.getSystemClipboard().setContent(content);
            clearSelection();
            Event.fireEvent(renderer.getWebView(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.C, true,
                    !OS_IS_MAC, false, OS_IS_MAC));
            return null;
        });

        then(onFx(() -> Clipboard.getSystemClipboard().getString())).isEqualTo("sentinel");
        then(onFx(() -> menu.copiedTooltipShowing())).isFalse();
    }

    private MenuItem copyAsMarkdownItem() {
        return menu.getItems().stream().filter(i -> "Copy as Markdown".equals(i.getText())).findFirst().orElseThrow();
    }

    @Test
    void copy_shows_the_platform_accelerator() {
        then(copyItem().getAccelerator()).isEqualTo(new KeyCodeCombination(KeyCode.C, KeyCombination.SHORTCUT_DOWN));
    }

    @Test
    void copy_is_disabled_without_a_selection(@TempDir Path dir) {
        onFx(() -> {
            menu.documentSource(dir.resolve("doc.md"));
            clearSelection();
            Event.fireEvent(menu, new WindowEvent(menu, WindowEvent.WINDOW_SHOWING));
            return null;
        });

        then(copyItem().isDisable()).isTrue();
    }

    @Test
    void copy_is_enabled_each_time_the_menu_opens_with_a_selection(@TempDir Path dir) {
        onFx(() -> {
            menu.documentSource(dir.resolve("doc.md"));
            Event.fireEvent(menu, new WindowEvent(menu, WindowEvent.WINDOW_SHOWING));
            then(copyItem().isDisable()).isTrue();
            select("h1");
            Event.fireEvent(menu, new WindowEvent(menu, WindowEvent.WINDOW_SHOWING));
            return null;
        });

        then(copyItem().isDisable()).isFalse();
    }

    @Test
    void copy_puts_only_the_selected_text_in_the_clipboard() {
        onFx(() -> {
            select("h1");
            menu.copySelection();
            return null;
        });

        then(onFx(() -> Clipboard.getSystemClipboard().getString())).contains("Hello").doesNotContain("bold");
        then(onFx(() -> Clipboard.getSystemClipboard().getHtml())).contains("Hello").doesNotContain("bold");
        then(onFx(() -> menu.copiedTooltipShowing())).isTrue();
    }

    @Test
    void copy_without_a_selection_leaves_the_clipboard_untouched() {
        onFx(() -> {
            ClipboardContent content = new ClipboardContent();
            content.putString("sentinel");
            Clipboard.getSystemClipboard().setContent(content);
            clearSelection();
            menu.copySelection();
            return null;
        });

        then(onFx(() -> Clipboard.getSystemClipboard().getString())).isEqualTo("sentinel");
        then(onFx(() -> menu.copiedTooltipShowing())).isFalse();
    }

    @Test
    void the_platform_copy_shortcut_copies_the_selection() {
        onFx(() -> {
            select("h1");
            Event.fireEvent(renderer.getWebView(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.C, false,
                    !OS_IS_MAC, false, OS_IS_MAC));
            return null;
        });

        then(onFx(() -> Clipboard.getSystemClipboard().getString())).contains("Hello").doesNotContain("bold");
    }

    @Test
    void select_all_then_copy_copies_everything() {
        onFx(() -> {
            menu.selectAll();
            menu.copySelection();
            return null;
        });

        then(onFx(() -> Clipboard.getSystemClipboard().getString())).contains("Hello").contains("bold");
    }

    private MenuItem copyItem() {
        return menu.getItems().stream().filter(i -> "Copy".equals(i.getText())).findFirst().orElseThrow();
    }

    private void select(String selector) {
        renderer.getWebView().getEngine().executeScript("""
                var r = document.createRange();
                r.selectNodeContents(document.querySelector('%s'));
                var s = window.getSelection();
                s.removeAllRanges();
                s.addRange(r);
                """.formatted(selector));
    }

    private void clearSelection() {
        renderer.getWebView().getEngine().executeScript("window.getSelection().removeAllRanges()");
    }

    @Test
    void select_all_shows_the_platform_accelerator() {
        then(menu.getItems().get(0).getAccelerator())
                .isEqualTo(new KeyCodeCombination(KeyCode.A, KeyCombination.SHORTCUT_DOWN));
    }

    @Test
    void the_platform_select_all_shortcut_selects_the_whole_document() {
        onFx(() -> {
            clearSelection();
            Event.fireEvent(renderer.getWebView(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.A, false,
                    !OS_IS_MAC, false, OS_IS_MAC));
            return null;
        });

        then(onFx(() -> renderer.getWebView().getEngine().executeScript("window.getSelection().toString()"))
                .toString()).contains("Hello").contains("bold");
    }

    @Test
    void select_all_selects_the_whole_document() {
        onFx(() -> {
            menu.selectAll();
            return null;
        });

        then(onFx(() -> renderer.getWebView().getEngine().executeScript("window.getSelection().toString()"))
                .toString()).contains("Hello").contains("bold");
    }

    @Test
    void copy_all_puts_the_document_text_in_the_clipboard() {
        onFx(() -> {
            menu.copyAll();
            return null;
        });

        then(onFx(() -> Clipboard.getSystemClipboard().getString())).contains("Hello").contains("bold");
        then(onFx(() -> Clipboard.getSystemClipboard().getHtml())).contains("<h1").contains("<strong>bold</strong>");
    }

    @Test
    void copy_all_shows_a_confirmation_tooltip() {
        onFx(() -> {
            menu.copyAll();
            return null;
        });

        then(onFx(() -> menu.copiedTooltipShowing())).isTrue();
    }

    @Test
    void copy_text_puts_plain_text_on_the_clipboard_and_shows_the_tooltip() {
        onFx(() -> {
            menu.copyText("docs/a.md", 10, 20);
            return null;
        });

        then(onFx(() -> Clipboard.getSystemClipboard().getString())).isEqualTo("docs/a.md");
        then(onFx(() -> menu.copiedTooltipShowing())).isTrue();
    }

    @Test
    void save_as_copies_the_source_file(@TempDir Path dir) throws Exception {
        Path source = Files.writeString(dir.resolve("doc.md"), "# Hello");
        Path target = dir.resolve("copy.md");
        menu.saveTargetChooser(name -> target);
        onFx(() -> {
            menu.documentSource(source);
            menu.saveAs();
            return null;
        });

        then(Files.readString(target)).isEqualTo("# Hello");
    }

    @Test
    void export_to_pdf_writes_a_pdf_file(@TempDir Path dir) throws Exception {
        Path target = dir.resolve("out.pdf");
        AtomicReference<String> suggested = new AtomicReference<>();
        menu.pdfTargetChooser(name -> {
            suggested.set(name);
            return target;
        });
        onFx(() -> {
            menu.documentSource(dir.resolve("doc.md"));
            menu.exportToPdf();
            return null;
        });

        then(suggested.get()).isEqualTo("doc.pdf");
        then(new String(Files.readAllBytes(target), StandardCharsets.ISO_8859_1)).startsWith("%PDF");
        then(Files.size(target)).isGreaterThan(1000);
    }

    @Test
    void save_as_reports_failure_when_the_target_cannot_be_written(@TempDir Path dir) throws Exception {
        Path source = Files.writeString(dir.resolve("doc.md"), "# Hello");
        AtomicReference<String> message = new AtomicReference<>();
        menu.failureReporter(message::set);
        menu.saveTargetChooser(name -> dir.resolve("missing-dir").resolve("copy.md"));
        onFx(() -> {
            menu.documentSource(source);
            menu.saveAs();
            return null;
        });

        then(message.get()).startsWith("Unable to save the document");
    }

    @Test
    void export_to_pdf_reports_failure_when_the_target_cannot_be_written(@TempDir Path dir) {
        AtomicReference<String> message = new AtomicReference<>();
        menu.failureReporter(message::set);
        menu.pdfTargetChooser(name -> dir.resolve("missing-dir").resolve("out.pdf"));
        onFx(() -> {
            menu.exportToPdf();
            return null;
        });

        then(message.get()).startsWith("Unable to export the document to PDF");
    }

    @Test
    void save_as_asks_what_to_do_and_keeps_existing_file_when_cancelled(@TempDir Path dir) throws Exception {
        Path source = Files.writeString(dir.resolve("doc.md"), "# New");
        Path target = Files.writeString(dir.resolve("copy.md"), "old");
        AtomicReference<Path> asked = new AtomicReference<>();
        menu.saveTargetChooser(name -> target);
        menu.existingFileResolver(path -> {
            asked.set(path);
            return null;
        });
        onFx(() -> {
            menu.documentSource(source);
            menu.saveAs();
            return null;
        });

        then(asked.get()).isEqualTo(target);
        then(Files.readString(target)).isEqualTo("old");
    }

    @Test
    void save_as_overwrites_existing_file_when_replace_chosen(@TempDir Path dir) throws Exception {
        Path source = Files.writeString(dir.resolve("doc.md"), "# New");
        Path target = Files.writeString(dir.resolve("copy.md"), "old");
        menu.saveTargetChooser(name -> target);
        menu.existingFileResolver(path -> path);
        onFx(() -> {
            menu.documentSource(source);
            menu.saveAs();
            return null;
        });

        then(Files.readString(target)).isEqualTo("# New");
    }

    @Test
    void save_as_does_not_ask_confirmation_for_a_new_file(@TempDir Path dir) throws Exception {
        Path source = Files.writeString(dir.resolve("doc.md"), "# New");
        Path target = dir.resolve("copy.md");
        menu.saveTargetChooser(name -> target);
        menu.existingFileResolver(path -> {
            throw new AssertionError("confirmation not expected");
        });
        onFx(() -> {
            menu.documentSource(source);
            menu.saveAs();
            return null;
        });

        then(Files.readString(target)).isEqualTo("# New");
    }

    @Test
    void export_to_pdf_keeps_existing_file_when_overwrite_is_cancelled(@TempDir Path dir) throws Exception {
        Path target = Files.writeString(dir.resolve("out.pdf"), "old");
        AtomicReference<Path> asked = new AtomicReference<>();
        menu.pdfTargetChooser(name -> target);
        menu.existingFileResolver(path -> {
            asked.set(path);
            return null;
        });
        onFx(() -> {
            menu.exportToPdf();
            return null;
        });

        then(asked.get()).isEqualTo(target);
        then(Files.readString(target)).isEqualTo("old");
    }

    @Test
    void export_to_pdf_overwrites_existing_file_when_replace_chosen(@TempDir Path dir) throws Exception {
        Path target = Files.writeString(dir.resolve("out.pdf"), "old");
        menu.pdfTargetChooser(name -> target);
        menu.existingFileResolver(path -> path);
        onFx(() -> {
            menu.exportToPdf();
            return null;
        });

        then(new String(Files.readAllBytes(target), StandardCharsets.ISO_8859_1)).startsWith("%PDF");
    }

    @Test
    void save_as_writes_to_the_new_name_when_rename_is_chosen(@TempDir Path dir) throws Exception {
        Path source = Files.writeString(dir.resolve("doc.md"), "# New");
        Path target = Files.writeString(dir.resolve("copy.md"), "old");
        menu.saveTargetChooser(name -> target);
        menu.existingFileResolver(path -> path.resolveSibling("renamed.md"));
        onFx(() -> {
            menu.documentSource(source);
            menu.saveAs();
            return null;
        });

        then(Files.readString(target)).isEqualTo("old");
        then(Files.readString(dir.resolve("renamed.md"))).isEqualTo("# New");
    }

    @Test
    void save_as_asks_again_when_the_new_name_also_exists(@TempDir Path dir) throws Exception {
        Path source = Files.writeString(dir.resolve("doc.md"), "# New");
        Path target = Files.writeString(dir.resolve("copy.md"), "old");
        Files.writeString(dir.resolve("second.md"), "second");
        List<String> asked = new java.util.ArrayList<>();
        menu.saveTargetChooser(name -> target);
        menu.existingFileResolver(path -> {
            asked.add(path.getFileName().toString());
            return path.getFileName().toString().equals("copy.md") ? path.resolveSibling("second.md") : null;
        });
        onFx(() -> {
            menu.documentSource(source);
            menu.saveAs();
            return null;
        });

        then(asked).containsExactly("copy.md", "second.md");
        then(Files.readString(dir.resolve("second.md"))).isEqualTo("second");
    }

    @Test
    void export_to_pdf_writes_to_the_new_name_when_rename_is_chosen(@TempDir Path dir) throws Exception {
        Path target = Files.writeString(dir.resolve("out.pdf"), "old");
        menu.pdfTargetChooser(name -> target);
        menu.existingFileResolver(path -> path.resolveSibling("renamed.pdf"));
        onFx(() -> {
            menu.exportToPdf();
            return null;
        });

        then(Files.readString(target)).isEqualTo("old");
        then(new String(Files.readAllBytes(dir.resolve("renamed.pdf")), StandardCharsets.ISO_8859_1))
                .startsWith("%PDF");
    }

    @Test
    void pdf_wraps_long_code_lines_instead_of_overflowing_the_page(@TempDir Path dir) throws Exception {
        Path target = dir.resolve("wrapped.pdf");
        String longLine = "word ".repeat(80).strip();
        String html = "<html><head></head><body><pre><code>" + longLine + "</code></pre></body></html>";

        menu.writePdf(html, "", target);

        try (var document = org.apache.pdfbox.pdmodel.PDDocument.load(target.toFile())) {
            String text = new org.apache.pdfbox.text.PDFTextStripper().getText(document);
            then(text.lines().mapToInt(String::length).max().orElse(0)).isLessThan(longLine.length());
        }
    }

    private <T> T onFx(java.util.concurrent.Callable<T> action) {
        AtomicReference<T> ref = new AtomicReference<>();
        AtomicReference<Exception> error = new AtomicReference<>();
        WaitForAsyncUtils.waitForAsyncFx(10000, () -> {
            try {
                ref.set(action.call());
            } catch (Exception e) {
                error.set(e);
            }
        });
        if (error.get() != null) {
            throw new IllegalStateException(error.get());
        }
        return ref.get();
    }
}
