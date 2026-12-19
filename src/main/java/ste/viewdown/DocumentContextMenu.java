package ste.viewdown;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.stage.DirectoryChooser;
import javafx.stage.Window;
import javafx.util.Duration;
import org.jsoup.Jsoup;
import org.jsoup.helper.W3CDom;

/**
 * The context menu of the document view (replacing the default WebView one),
 * offering <em>Select all</em>, <em>Copy</em> (the selection), <em>Copy as Markdown</em>, <em>Copy all</em>,
 * <em>Save as...</em> (the
 * source Markdown file) and <em>Export to PDF...</em>.
 */
public class DocumentContextMenu extends ContextMenu {

    private static final Logger LOGGER = Logger.getLogger(DocumentContextMenu.class.getName());

    private static final KeyCombination SELECT_ALL_SHORTCUT = new KeyCodeCombination(KeyCode.A,
            KeyCombination.SHORTCUT_DOWN);
    private static final KeyCombination COPY_SHORTCUT = new KeyCodeCombination(KeyCode.C, KeyCombination.SHORTCUT_DOWN);
    private static final KeyCombination COPY_AS_MARKDOWN_SHORTCUT = new KeyCodeCombination(KeyCode.C,
            KeyCombination.SHORTCUT_DOWN, KeyCombination.SHIFT_DOWN);

    /** Makes wide content wrap within the page, as it does in the web view. */
    private static final String PDF_STYLE = """
            pre, code { white-space: pre-wrap; word-wrap: break-word; overflow-wrap: break-word; }
            td, th { word-wrap: break-word; overflow-wrap: break-word; }
            img { max-width: 100%; }
            """ + MarkdownRenderer.CODE_FONT_CSS;

    private final MarkdownRenderer renderer;
    private final MenuItem saveAsItem = new MenuItem("Save as...");
    private final MenuItem copyItem = new MenuItem("Copy");
    private final MenuItem copyAsMarkdownItem = new MenuItem("Copy as Markdown");
    private final Tooltip copiedTooltip = new Tooltip("Text copied to clipboard");
    private final PauseTransition copiedTooltipTimer = new PauseTransition(Duration.millis(2500));
    private double lastScreenX;
    private double lastScreenY;

    private Function<String, Path> saveTargetChooser = suggestedName -> chooseTarget("Save as", suggestedName);
    private Function<String, Path> pdfTargetChooser = suggestedName -> chooseTarget("Export to PDF", suggestedName);
    private Consumer<String> failureReporter = message -> Platform.runLater(
            () -> new Alert(Alert.AlertType.ERROR, message).showAndWait());
    private final List<MenuItem> documentItems;
    private UnaryOperator<Path> existingFileResolver = this::resolveExistingFileWithDialog;
    private Path documentSource;

    public DocumentContextMenu(MarkdownRenderer renderer) {
        this.renderer = renderer;

        MenuItem selectAllItem = new MenuItem("Select all");
        selectAllItem.setAccelerator(SELECT_ALL_SHORTCUT);
        selectAllItem.setOnAction(event -> selectAll());
        copyItem.setAccelerator(COPY_SHORTCUT);
        copyItem.setOnAction(event -> copySelection());
        copyItem.setDisable(true);
        copyAsMarkdownItem.setAccelerator(COPY_AS_MARKDOWN_SHORTCUT);
        copyAsMarkdownItem.setOnAction(event -> copySelectionAsMarkdown());
        copyAsMarkdownItem.setDisable(true);
        MenuItem copyAllItem = new MenuItem("Copy all");
        copyAllItem.setOnAction(event -> copyAll());
        saveAsItem.setOnAction(event -> saveAs());
        MenuItem exportPdfItem = new MenuItem("Export to PDF...");
        exportPdfItem.setOnAction(event -> exportToPdf());
        copiedTooltipTimer.setOnFinished(event -> copiedTooltip.hide());
        // Without a selected document there's nothing to act on.
        for (MenuItem item : List.of(selectAllItem, copyAllItem, saveAsItem, exportPdfItem)) {
            item.setDisable(true);
        }
        documentItems = List.of(selectAllItem, copyAllItem, saveAsItem, exportPdfItem);

        getItems().addAll(selectAllItem, copyItem, copyAsMarkdownItem, copyAllItem, new SeparatorMenuItem(),
                saveAsItem, exportPdfItem);
        setOnShowing(event -> refreshCopyItems());

        // The native handling would copy without our feedback, and the menu accelerator only works while it is open.
        renderer.getWebView().addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (COPY_SHORTCUT.match(event)) {
                copySelection();
                event.consume();
            } else if (COPY_AS_MARKDOWN_SHORTCUT.match(event)) {
                copySelectionAsMarkdown();
                event.consume();
            } else if (SELECT_ALL_SHORTCUT.match(event)) {
                selectAll();
                event.consume();
            }
        });

        renderer.getWebView().setContextMenuEnabled(false);
        renderer.getWebView().setOnContextMenuRequested(
                event -> {
                    lastScreenX = event.getScreenX();
                    lastScreenY = event.getScreenY();
                    show(renderer.getWebView(), lastScreenX, lastScreenY);
                });
        renderer.getWebView().setOnMousePressed(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                hide();
            }
        });
    }

    /** Sets the file that "Save as..." copies; {@code null} disables that item. */
    public void documentSource(Path documentSource) {
        this.documentSource = documentSource;
        documentItems.forEach(item -> item.setDisable(documentSource == null));
        refreshCopyItems();
    }

    public Path documentSource() {
        return documentSource;
    }

    /** Selects the whole document content. */
    public void selectAll() {
        renderer.getWebView().getEngine().executeScript(
                "window.getSelection().selectAllChildren(document.body)");
    }

    /** Copies the selected text, as plain text and HTML, to the system clipboard; does nothing without a selection. */
    public void copySelection() {
        String text = selectedText();
        if (!text.isEmpty()) {
            copyToClipboard(text, selectedHtml(), "Text copied to clipboard");
        }
    }

    /** Copies the selection converted to Markdown (plus its HTML) to the system clipboard; does nothing without a selection. */
    public void copySelectionAsMarkdown() {
        if (!selectedText().isEmpty()) {
            String html = selectedHtml();
            copyToClipboard(HtmlToMarkdown.convert(html), html, "Markdown copied to clipboard");
        }
    }

    /** Copies the whole document's text to the system clipboard. */
    public void copyAll() {
        var engine = renderer.getWebView().getEngine();
        copyToClipboard(engine.executeScript("document.body.innerText"),
                engine.executeScript("document.body.innerHTML"), "Text copied to clipboard");
    }

    /** Copies plain text to the system clipboard and shows the confirmation tooltip at the given screen position. */
    public void copyText(String text, double screenX, double screenY) {
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
        lastScreenX = screenX;
        lastScreenY = screenY;
        copiedTooltip.setText("Copied to clipboard");
        showCopiedTooltip();
    }

    private void copyToClipboard(Object text, Object html, String message) {
        ClipboardContent content = new ClipboardContent();
        content.putString(text == null ? "" : text.toString());
        content.putHtml(html == null ? "" : html.toString());
        Clipboard.getSystemClipboard().setContent(content);
        copiedTooltip.setText(message);
        showCopiedTooltip();
    }

    private void refreshCopyItems() {
        boolean disabled = documentSource == null || selectedText().isEmpty();
        copyItem.setDisable(disabled);
        copyAsMarkdownItem.setDisable(disabled);
    }

    private String selectedText() {
        Object selected = renderer.getWebView().getEngine().executeScript("window.getSelection().toString()");
        return selected == null ? "" : selected.toString();
    }

    private String selectedHtml() {
        Object html = renderer.getWebView().getEngine().executeScript("""
                (function () {
                    var container = document.createElement('div');
                    var selection = window.getSelection();
                    for (var i = 0; i < selection.rangeCount; i++) {
                        container.appendChild(selection.getRangeAt(i).cloneContents());
                    }
                    return container.innerHTML;
                })()
                """);
        return html == null ? "" : html.toString();
    }

    private void showCopiedTooltip() {
        Window owner = renderer.getScene() == null ? null : renderer.getScene().getWindow();
        if (owner == null) {
            return;
        }
        copiedTooltip.show(owner, lastScreenX, lastScreenY);
        copiedTooltipTimer.playFromStart();
    }

    /** Shows a short message, using the copy-feedback tooltip, at the top centre of the document. */
    public void showNotice(String message) {
        Window owner = renderer.getScene() == null ? null : renderer.getScene().getWindow();
        if (owner == null) {
            return;
        }
        var bounds = renderer.localToScreen(renderer.getBoundsInLocal());
        copiedTooltip.setText(message);
        copiedTooltip.show(owner, bounds.getMinX() + bounds.getWidth() / 2, bounds.getMinY() + 24);
        copiedTooltipTimer.playFromStart();
    }

    boolean copiedTooltipShowing() {
        return copiedTooltip.isShowing();
    }

    /** Asks for a target file and copies the current document's source file there. */
    public void saveAs() {
        if (documentSource == null) {
            return;
        }
        Path target = resolveConflicts(saveTargetChooser.apply(documentSource.getFileName().toString()));
        if (target == null) {
            return;
        }
        try {
            Files.copy(documentSource, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            reportFailure("save the document", e);
        }
    }

    /** Asks for a target file and writes the rendered document there as a PDF. */
    public void exportToPdf() {
        Path target = resolveConflicts(pdfTargetChooser.apply(pdfFileName()));
        if (target == null) {
            return;
        }
        Object html = renderer.getWebView().getEngine().executeScript("document.documentElement.outerHTML");
        String baseUri = renderer.getWebView().getEngine().getLocation();
        try {
            writePdf(html == null ? "" : html.toString(), baseUri, target);
        } catch (Exception | LinkageError e) {
            reportFailure("export the document to PDF", e);
        }
    }

    void writePdf(String html, String baseUri, Path target) throws IOException {
        var parsed = Jsoup.parse(html, baseUri == null ? "" : baseUri);
        parsed.head().appendElement("style").text(PDF_STYLE);
        var w3cDocument = new W3CDom().fromJsoup(parsed);
        try (OutputStream out = Files.newOutputStream(target)) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            builder.withW3cDocument(w3cDocument, baseUri);
            builder.toStream(out);
            builder.run();
        }
    }

    /**
     * While {@code target} exists, asks the resolver what to do: returning the
     * same path means "replace", a different path is checked again, and
     * {@code null} cancels. Returns the final target, or {@code null} if cancelled.
     */
    private Path resolveConflicts(Path target) {
        Path current = target;
        while (current != null && Files.exists(current)) {
            Path resolved = existingFileResolver.apply(current);
            if (resolved == null || resolved.equals(current)) {
                return resolved;
            }
            current = resolved;
        }
        return current;
    }

    private Path resolveExistingFileWithDialog(Path existing) {
        ExistingFileDialog dialog = new ExistingFileDialog(existing);
        Window owner = renderer.getScene() == null ? null : renderer.getScene().getWindow();
        if (owner != null) {
            dialog.initOwner(owner);
        }
        return dialog.showAndWait().orElse(null);
    }

    private String pdfFileName() {
        String name = documentSource == null ? "document" : documentSource.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return (dot > 0 ? name.substring(0, dot) : name) + ".pdf";
    }

    /**
     * Lets the user pick a destination folder; the file name is the suggested
     * one. A folder chooser is used (rather than a save dialog) because the
     * native save dialog asks its own overwrite confirmation, duplicating ours.
     */
    private Path chooseTarget(String title, String suggestedName) {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(title);
        Window owner = renderer.getScene() == null ? null : renderer.getScene().getWindow();
        var folder = chooser.showDialog(owner);
        return folder == null ? null : folder.toPath().resolve(suggestedName);
    }

    private void reportFailure(String action, Throwable e) {
        LOGGER.log(Level.WARNING, "Failed to " + action, e);
        failureReporter.accept("Unable to " + action + ": " + e.getMessage());
    }

    /** Replaces the "Save as..." target chooser; intended for tests. */
    void saveTargetChooser(Function<String, Path> chooser) {
        this.saveTargetChooser = chooser;
    }

    /** Replaces the "Export to PDF..." target chooser; intended for tests. */
    void pdfTargetChooser(Function<String, Path> chooser) {
        this.pdfTargetChooser = chooser;
    }

    /** Replaces the handler that tells the user about a failure; intended for tests. */
    void failureReporter(Consumer<String> reporter) {
        this.failureReporter = reporter;
    }

    /**
     * Replaces the resolution of an already existing target: return the same
     * path to replace it, another path to use instead, or {@code null} to
     * cancel; intended for tests.
     */
    void existingFileResolver(UnaryOperator<Path> resolver) {
        this.existingFileResolver = resolver;
    }
}
