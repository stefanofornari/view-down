package ste.viewdown;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import io.github.raghultech.markdown.javafx.preview.MarkdownWebView;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.HostServices;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.concurrent.Worker;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.web.WebEngine;
import javafx.scene.web.WebView;
import javafx.util.Duration;
import netscape.javascript.JSObject;

/**
 * A component that renders markdown text as HTML, backed by the
 * <a href="https://github.com/raghul-tech/JavaFX-Markdown-Preview">
 * JavaFX-Markdown-Preview</a> {@link MarkdownWebView} component, which owns
 * and renders into its own {@link WebView}. Rendering requests made before
 * the underlying page has finished loading are queued and flushed as soon as
 * it becomes ready.
 *
 * <p>Optionally, occurrences of an active search query can be highlighted in
 * the rendered document via {@link #highlight(String)}. The highlight stays
 * active across subsequent {@link #render(String)} calls (so opening another
 * matching document highlights it automatically) until a different query is
 * set or {@link #clearHighlight()} is called.
 */
public class MarkdownRenderer extends StackPane {

    private static final Logger LOGGER = Logger.getLogger(MarkdownRenderer.class.getName());

    /** CSS class applied to the HTML elements wrapping search matches. */
    static final String SEARCH_HIGHLIGHT_STYLE_CLASS = "view-down-search-highlight";

    private static final int ANCHOR_RETRY_MILLIS = 100;
    private static final int ANCHOR_RETRIES = 30;

    private static final String SEARCH_HIGHLIGHT_STYLE_ID = "view-down-search-highlight-style";

    private static final String CODE_FONT_STYLE_ID = "view-down-code-font-style";

    /**
     * The embedded component forces its sans-serif font on every element
     * ({@code body *}), so syntax-highlighting spans inside code blocks would
     * not be monospaced and would differ in size from the surrounding code.
     * Makes them inherit the code font instead.
     */
    static final String CODE_FONT_CSS = "code *, pre * { font-family: inherit !important;"
            + " font-size: inherit !important; }";

    private static final String HIGHLIGHT_SCRIPT = """
            (function (query) {
                var highlightClass = '__HIGHLIGHT_CLASS__';
                var styleId = '__STYLE_ID__';
                var previous = document.querySelectorAll('mark.' + highlightClass);
                for (var p = 0; p < previous.length; p++) {
                    var mark = previous[p];
                    var parent = mark.parentNode;
                    if (parent) {
                        parent.replaceChild(document.createTextNode(mark.textContent), mark);
                        parent.normalize();
                    }
                }
                if (!query || !query.trim()) {
                    return;
                }
                if (!document.getElementById(styleId)) {
                    var style = document.createElement('style');
                    style.id = styleId;
                    style.textContent = 'mark.' + highlightClass
                        + ' { background-color: #ffe066; color: #000000;'
                        + '   border-radius: 2px; padding: 1px 2px; }';
                    (document.head || document.documentElement).appendChild(style);
                }
                var terms = query.trim().split(/\\s+/).filter(function (term) {
                    return term.length > 0;
                });
                if (terms.length === 0) {
                    return;
                }
                var lowerTerms = terms.map(function (term) {
                    return term.toLowerCase();
                });
                var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, {
                    acceptNode: function (node) {
                        var parent = node.parentNode;
                        var tagName = parent && parent.nodeName ? parent.nodeName.toUpperCase() : '';
                        if (!node.nodeValue.trim()
                                || tagName === 'SCRIPT' || tagName === 'STYLE'
                                || tagName === 'NOSCRIPT' || tagName === 'TEXTAREA'
                                || (parent.closest && parent.closest('div.mermaid, [id^="dview-down-mermaid"]'))) {
                            return NodeFilter.FILTER_REJECT;
                        }
                        return NodeFilter.FILTER_ACCEPT;
                    }
                });
                var textNodes = [];
                while (walker.nextNode()) {
                    textNodes.push(walker.currentNode);
                }
                textNodes.forEach(function (node) {
                    var text = node.nodeValue;
                    var lowerText = text.toLowerCase();
                    var fragment = document.createDocumentFragment();
                    var cursor = 0;
                    var matchIndex = -1;
                    var matchLength = 0;
                    while (true) {
                        matchIndex = -1;
                        matchLength = 0;
                        for (var i = 0; i < lowerTerms.length; i++) {
                            var candidate = lowerText.indexOf(lowerTerms[i], cursor);
                            if (candidate >= 0
                                    && (matchIndex === -1 || candidate < matchIndex
                                        || (candidate === matchIndex && lowerTerms[i].length > matchLength))) {
                                matchIndex = candidate;
                                matchLength = lowerTerms[i].length;
                            }
                        }
                        if (matchIndex === -1) {
                            break;
                        }
                        if (matchIndex > cursor) {
                            fragment.appendChild(document.createTextNode(text.slice(cursor, matchIndex)));
                        }
                        var match = document.createElement('mark');
                        match.className = highlightClass;
                        match.textContent = text.slice(matchIndex, matchIndex + matchLength);
                        fragment.appendChild(match);
                        cursor = matchIndex + matchLength;
                    }
                    if (cursor === 0) {
                        return;
                    }
                    if (cursor < text.length) {
                        fragment.appendChild(document.createTextNode(text.slice(cursor)));
                    }
                    node.parentNode.replaceChild(fragment, node);
                });
            })(__QUERY__);
            """;

    private static final String ANCHOR_SCRIPT = """
            window.viewDownScrollToAnchor = function (fragment) {
                var id = fragment;
                try {
                    id = decodeURIComponent(fragment);
                } catch (error) {
                    // keep the raw fragment
                }
                if (!id) {
                    window.scrollTo(0, 0);
                    return true;
                }
                var target = document.getElementById(id)
                    || document.getElementsByName(id)[0];
                if (!target) {
                    var seen = {};
                    var headings = document.querySelectorAll('h1, h2, h3, h4, h5, h6');
                    for (var i = 0; i < headings.length && !target; i++) {
                        var slug = headings[i].textContent.trim().toLowerCase()
                            .replace(/[^\\p{L}\\p{N}\\s_-]/gu, '').replace(/\\s/g, '-');
                        var count = seen[slug] || 0;
                        seen[slug] = count + 1;
                        if ((count === 0 ? slug : slug + '-' + count) === id.toLowerCase()) {
                            target = headings[i];
                        }
                    }
                }
                if (!target) {
                    return false;
                }
                target.scrollIntoView();
                return true;
            };
            """;

    private static final String MERMAID_PREPARE_SCRIPT = """
            (function () {
                var blocks = document.querySelectorAll('pre > code.language-mermaid');
                for (var i = 0; i < blocks.length; i++) {
                    var diagram = document.createElement('div');
                    diagram.className = 'mermaid';
                    diagram.textContent = blocks[i].textContent;
                    diagram.setAttribute('data-mermaid-source', blocks[i].textContent);
                    blocks[i].parentNode.replaceWith(diagram);
                }
                return document.querySelectorAll('div.mermaid:not([data-processed])').length;
            })();
            """;

    private static final String MERMAID_RUN_SCRIPT = """
            (function () {
                var diagrams = document.querySelectorAll('div.mermaid:not([data-processed])');
                var sequence = window.viewDownMermaidSequence || 0;
                try {
                    var config = { startOnLoad: false };
                    if (window.viewDownElkLayouts) {
                        mermaid.registerLayoutLoaders(window.viewDownElkLayouts);
                        config.layout = 'elk';
                    }
                    mermaid.initialize(config);
                } catch (error) {
                    Array.prototype.forEach.call(diagrams, function (diagram) {
                        viewDownMermaidFail(diagram, error);
                    });
                    return;
                }
                Array.prototype.forEach.call(diagrams, function (diagram) {
                    diagram.setAttribute('data-processed', 'true');
                    var id = 'view-down-mermaid-' + (sequence++);
                    try {
                        mermaid.render(id, diagram.textContent).then(function (result) {
                            diagram.innerHTML = result.svg;
                        }).catch(function (error) {
                            var leftover = document.getElementById('d' + id);
                            if (leftover) {
                                leftover.remove();
                            }
                            viewDownMermaidFail(diagram, error);
                        });
                    } catch (error) {
                        viewDownMermaidFail(diagram, error);
                    }
                });
                window.viewDownMermaidSequence = sequence;
            })();
            """;

    private static final String MERMAID_FAIL_SCRIPT = """
            window.viewDownMermaidFail = function (diagram, error) {
                var source = diagram.textContent;
                var message = document.createElement('div');
                message.className = 'mermaid-error-message';
                message.style.cssText = 'color: #842029; background: #f8d7da; padding: 6px 10px;';
                message.textContent = 'Mermaid diagram error: '
                    + (error && error.message ? error.message : String(error));
                var code = document.createElement('code');
                code.textContent = source;
                var pre = document.createElement('pre');
                pre.appendChild(code);
                diagram.className = 'mermaid-error';
                diagram.innerHTML = '';
                diagram.appendChild(message);
                diagram.appendChild(pre);
            };
            """;

    private static final String MERMAID_FAIL_ALL_SCRIPT = """
            Array.prototype.forEach.call(document.querySelectorAll('div.mermaid'), function (diagram) {
                viewDownMermaidFail(diagram, __MESSAGE__);
            });
            """;

    private static String bundledMermaidSource;
    private static String bundledElkSource;

    private final WebEngine engine;
    private final MarkdownWebView preview;
    private final WebView webView;
    private final HostServices hostServices;
    private final DocumentContextMenu contextMenu;
    private final Label noticeLabel = new Label();
    private final Label linkPreview = new Label();
    private final ReadOnlyBooleanWrapper pageLoaded = new ReadOnlyBooleanWrapper(false);

    private String pendingMarkdown;
    private boolean hasPendingMarkdown;
    private String highlightQuery;
    private String mermaidSourceOverride;
    private Double scrollToRestore;
    private String anchorToScroll;
    private int anchorToken;
    private Consumer<String> linkOpener;
    private Consumer<String> relativeLinkHandler;
    /** Held strongly: the WebView bridge keeps only a weak reference, and a collected handler silently stops working. */
    private final LinkHandler linkHandler = new LinkHandler();

    public MarkdownRenderer(HostServices hostServices) {
        if (hostServices == null) {
            throw new IllegalArgumentException("hostServices must not be null");
        }
        this.hostServices = hostServices;
        this.linkOpener = hostServices::showDocument;
        preview = new MarkdownWebView("", hostServices);
        webView = preview.launch();
        engine = webView.getEngine();
        noticeLabel.getStyleClass().add("document-notice");
        noticeLabel.setStyle("-fx-background-color: #fff3cd; -fx-text-fill: #664d03; -fx-padding: 6 10;");
        noticeLabel.setMaxWidth(Double.MAX_VALUE);
        notice(null);
        BorderPane content = new BorderPane(webView);
        content.setTop(noticeLabel);
        getChildren().add(content);
        setUpLinkPreview();
        contextMenu = new DocumentContextMenu(this);

        engine.getLoadWorker().stateProperty().addListener((observable, oldState, newState) -> {
            if (newState == Worker.State.SUCCEEDED) {
                pageLoaded.set(true);
                installExternalLinkHandler();
                if (hasPendingMarkdown) {
                    renderNow(pendingMarkdown);
                    pendingMarkdown = null;
                    hasPendingMarkdown = false;
                }
                applyCodeFontNow();
                applyMermaidNow();
                applyHighlightNow();
                if (scrollToRestore != null) {
                    restoreScrollY(scrollToRestore);
                    scrollToRestore = null;
                }
            }
        });
    }

    /**
     * Static factory usable as an FXML {@code fx:factory} (see {@code
     * MainView.fxml}), for contexts where a constructor argument can't be
     * supplied (FXML only instantiates objects via no-arg constructors or
     * static factories). Reads the {@link HostServices} instance from
     * {@link MainApp#hostServices()}, which the application sets once at
     * startup.
     */
    public static MarkdownRenderer create() {
        HostServices hostServices = MainApp.hostServices()
                .orElseThrow(() -> new IllegalStateException(
                        "HostServices not available: MainApp must be started (or have "
                                + "hostServices set explicitly, e.g. in tests) before creating "
                                + "a MarkdownRenderer via create()"));
        return new MarkdownRenderer(hostServices);
    }

    /** The strip over the bottom-left corner of the document that shows the target of the hovered link. */
    private void setUpLinkPreview() {
        linkPreview.getStyleClass().add("link-preview");
        linkPreview.setStyle("-fx-background-color: #f1f3f4; -fx-text-fill: #202124; -fx-padding: 2 8;"
                + " -fx-border-color: #c8c8c8; -fx-border-width: 1 1 0 0; -fx-font-size: 12;");
        linkPreview.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
        linkPreview.setMouseTransparent(true);
        StackPane.setAlignment(linkPreview, Pos.BOTTOM_LEFT);
        showLinkPreview(null);
        getChildren().add(linkPreview);
        webView.addEventHandler(MouseEvent.MOUSE_EXITED, event -> showLinkPreview(null));
    }

    /** Shows {@code href} in the link preview strip; {@code null} or empty hides it. */
    private void showLinkPreview(String href) {
        boolean shown = href != null && !href.isEmpty();
        linkPreview.setText(shown ? href : null);
        linkPreview.setVisible(shown);
        linkPreview.setManaged(shown);
    }

    /** Shows {@code message} in a banner above the document, which stays as it is; {@code null} hides the banner. */
    public void notice(String message) {
        noticeLabel.setText(message);
        noticeLabel.setVisible(message != null);
        noticeLabel.setManaged(message != null);
    }

    /** The context menu of the document view. */
    public DocumentContextMenu contextMenu() {
        return contextMenu;
    }

    public ReadOnlyBooleanProperty pageLoadedProperty() {
        return pageLoaded.getReadOnlyProperty();
    }

    public void render(String markdownText) {
        render(markdownText, null);
    }

    /**
     * Renders {@code markdownText} and, once it is shown, scrolls to the section
     * {@code anchor} (see {@link #scrollToAnchor(String)}); a {@code null}
     * anchor or one that matches nothing leaves the document at the top.
     */
    public void render(String markdownText, String anchor) {
        scrollToRestore = null;
        anchorToken++;
        anchorToScroll = anchor;
        showLinkPreview(null);
        if (pageLoaded.get()) {
            renderNow(markdownText);
        } else {
            pendingMarkdown = markdownText;
            hasPendingMarkdown = true;
        }
    }

    /**
     * Renders updated content of the document already shown, keeping the
     * vertical scroll position (the active search highlight is re-applied as
     * for any render).
     */
    public void rerender(String markdownText) {
        if (!pageLoaded.get()) {
            render(markdownText);
            return;
        }
        anchorToken++;
        showLinkPreview(null);
        double scrollY = currentScrollY();
        // The component may reload the whole page for new content, which resets the scroll position.
        scrollToRestore = scrollY;
        preview.setContent(markdownText == null ? "" : markdownText);
        Platform.runLater(() -> {
            applyCodeFontNow();
            applyMermaidNow();
            applyHighlightNow();
            restoreScrollY(scrollY);
        });
    }

    private double currentScrollY() {
        try {
            return ((Number) engine.executeScript("window.scrollY")).doubleValue();
        } catch (Exception e) {
            return 0;
        }
    }

    private void restoreScrollY(double scrollY) {
        try {
            engine.executeScript("window.scrollTo(0, " + scrollY + ")");
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to restore scroll position", e);
        }
    }

    /**
     * Highlights occurrences of {@code queryText} in the currently rendered
     * document and in any document rendered afterwards, until a different
     * query is set or {@link #clearHighlight()} is called. A {@code null} or
     * blank query clears any existing highlight.
     *
     * <p>The query is split into whitespace-separated terms, each of which is
     * matched case-insensitively as literal text. Only text nodes are
     * considered (markup, scripts and styles are left untouched).
     */
    public void highlight(String queryText) {
        this.highlightQuery = queryText == null || queryText.isBlank() ? null : queryText;
        if (pageLoaded.get()) {
            applyHighlightNow();
        }
    }

    /** Removes any search highlighting from the rendered document. */
    public void clearHighlight() {
        highlight(null);
    }

    /** Returns the active search-highlight query, or {@code null} if none is active. */
    String highlightQuery() {
        return highlightQuery;
    }

    public String getRenderedHtml() {
        Object result = engine.executeScript("document.body.innerHTML");
        return result == null ? "" : result.toString();
    }

    private void renderNow(String markdownText) {
        String previousHtml = anchorToScroll != null && pageLoaded.get() ? getRenderedHtml() : null;
        preview.setContent(markdownText == null ? "" : markdownText);
        // MarkdownWebView updates the web engine on a later runLater; queue
        // the highlight so it is applied after that content update.
        Platform.runLater(() -> {
            applyCodeFontNow();
            applyMermaidNow();
            applyHighlightNow();
            scrollToPendingAnchor(previousHtml);
        });
    }

    /**
     * The component fills the page in asynchronously, so a pending anchor is
     * retried until the new content has the target (or a limit is reached);
     * any newer render cancels it.
     */
    private void scrollToPendingAnchor(String previousHtml) {
        if (anchorToScroll == null) {
            return;
        }
        String anchor = anchorToScroll;
        anchorToScroll = null;
        int token = ++anchorToken;
        Timeline retries = new Timeline();
        retries.getKeyFrames().add(new KeyFrame(Duration.millis(ANCHOR_RETRY_MILLIS), event -> {
            if (token != anchorToken || contentUnchanged(previousHtml) || scrollToAnchor(anchor)) {
                retries.stop();
            }
        }));
        retries.setCycleCount(ANCHOR_RETRIES);
        retries.play();
    }

    private boolean contentUnchanged(String previousHtml) {
        return previousHtml != null && previousHtml.equals(getRenderedHtml());
    }

    /**
     * Scrolls the shown document to the element or heading that {@code anchor}
     * (the text after {@code #} in a link) designates; returns whether there
     * was one.
     */
    public boolean scrollToAnchor(String anchor) {
        try {
            return Boolean.TRUE.equals(((JSObject) engine.executeScript("window"))
                    .call("viewDownScrollToAnchor", anchor));
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to scroll to anchor: " + anchor, e);
            return false;
        }
    }

    private void applyCodeFontNow() {
        if (!pageLoaded.get()) {
            return;
        }
        try {
            engine.executeScript("(function () {"
                    + " if (document.getElementById('" + CODE_FONT_STYLE_ID + "')) { return; }"
                    + " var style = document.createElement('style');"
                    + " style.id = '" + CODE_FONT_STYLE_ID + "';"
                    + " style.textContent = '" + CODE_FONT_CSS + "';"
                    + " (document.head || document.documentElement).appendChild(style); })();");
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to apply code font style", e);
        }
    }

    /**
     * Replaces the {@code mermaid} code blocks with diagrams drawn by the
     * bundled mermaid.js, which is loaded only when the document has such
     * blocks. Drawing is asynchronous; the block sources are swapped
     * synchronously so that the search highlight never alters them.
     */
    private void applyMermaidNow() {
        if (!pageLoaded.get()) {
            return;
        }
        try {
            Number pending = (Number) engine.executeScript(MERMAID_PREPARE_SCRIPT);
            if (pending == null || pending.intValue() == 0) {
                return;
            }
            engine.executeScript(MERMAID_FAIL_SCRIPT);
            try {
                if ("undefined".equals(engine.executeScript("typeof mermaid"))) {
                    engine.executeScript(mermaidSource());
                }
                if ("undefined".equals(engine.executeScript("typeof mermaid"))) {
                    throw new IllegalStateException("mermaid.js could not be loaded");
                }
                loadElkLayout();
                engine.executeScript(MERMAID_RUN_SCRIPT);
            } catch (Exception e) {
                LOGGER.log(Level.WARNING, "Failed to render mermaid diagrams", e);
                engine.executeScript(MERMAID_FAIL_ALL_SCRIPT
                        .replace("__MESSAGE__", toJavaScriptString(String.valueOf(e.getMessage()))));
            }
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to prepare mermaid diagrams", e);
        }
    }

    /** Loads the ELK layout engine; on failure diagrams fall back to the default layout. */
    private void loadElkLayout() {
        if (mermaidSourceOverride != null
                || !"undefined".equals(engine.executeScript("typeof viewDownElkLayouts"))) {
            return;
        }
        try {
            engine.executeScript(bundledElkSource());
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to load the mermaid ELK layout", e);
        }
    }

    private static synchronized String bundledElkSource() throws IOException {
        if (bundledElkSource == null) {
            try (InputStream in = MarkdownRenderer.class.getResourceAsStream("mermaid-layout-elk.min.js")) {
                bundledElkSource = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        return bundledElkSource;
    }

    private String mermaidSource() throws IOException {
        return mermaidSourceOverride != null ? mermaidSourceOverride : bundledMermaidSource();
    }

    private static synchronized String bundledMermaidSource() throws IOException {
        if (bundledMermaidSource == null) {
            try (InputStream in = MarkdownRenderer.class.getResourceAsStream("mermaid.min.js")) {
                bundledMermaidSource = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        return bundledMermaidSource;
    }

    /** Replaces the mermaid.js source to load; package-private and intended for tests. */
    void setMermaidSource(String source) {
        this.mermaidSourceOverride = source;
    }

    private void applyHighlightNow() {
        if (!pageLoaded.get()) {
            return;
        }
        try {
            engine.executeScript(buildHighlightScript(highlightQuery));
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to highlight search matches in rendered document", e);
        }
    }

    private String buildHighlightScript(String queryText) {
        return HIGHLIGHT_SCRIPT
                .replace("__HIGHLIGHT_CLASS__", SEARCH_HIGHLIGHT_STYLE_CLASS)
                .replace("__STYLE_ID__", SEARCH_HIGHLIGHT_STYLE_ID)
                .replace("__QUERY__", toJavaScriptString(queryText));
    }

    private String toJavaScriptString(String value) {
        if (value == null) {
            return "''";
        }
        StringBuilder escaped = new StringBuilder("'");
        for (char character : value.toCharArray()) {
            switch (character) {
                case '\\' -> escaped.append("\\\\");
                case '\'' -> escaped.append("\\'");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\u2028' -> escaped.append("\\u2028");
                case '\u2029' -> escaped.append("\\u2029");
                default -> escaped.append(character);
            }
        }
        return escaped.append("'").toString();
    }

    /**
     * Returns the underlying {@link WebView} used by the embedded
     * {@link MarkdownWebView}. Exposed so callers can interact with the
     * WebView directly when needed (for example to install custom link
     * handling).
     */
    public WebView getWebView() {
        return webView;
    }

    /**
     * Replaces the handler invoked when a link is clicked in the rendered
     * HTML. The default implementation delegates to
     * {@link HostServices#showDocument(String)}. Package-private and intended
     * for tests.
     */
    void setLinkOpener(Consumer<String> linkOpener) {
        if (linkOpener == null) {
            throw new IllegalArgumentException("linkOpener must not be null");
        }
        this.linkOpener = linkOpener;
    }

    /**
     * Installs a capture-phase click listener on the rendered document that
     * intercepts clicks on {@code <a>} tags and asks the platform to open the
     * linked resource. This works around the underlying component's own link
     * handler, which can silently fail to open {@code file://} links.
     */
    private void installExternalLinkHandler() {
        LOGGER.fine("Installing external link handler");
        try {
            JSObject window = (JSObject) engine.executeScript("window");
            window.setMember("viewDownLinkHandler", linkHandler);
            engine.executeScript(ANCHOR_SCRIPT);
            engine.executeScript(
                    "document.body.addEventListener('mouseover', function(e) {" +
                    "  var target = e.target;" +
                    "  while (target && target.nodeName !== 'A') { target = target.parentNode; }" +
                    "  window.viewDownLinkHandler.hoverLink(target ? target.getAttribute('href') : null);" +
                    "}, true);"
            );
            engine.executeScript(
                    "document.body.addEventListener('click', function(e) {" +
                    "  var target = e.target;" +
                    "  while (target && target.nodeName !== 'A') { target = target.parentNode; }" +
                    "  var href = target && target.getAttribute('href');" +
                    "  if (href && href.charAt(0) === '#') {" +
                    "    e.preventDefault();" +
                    "    e.stopPropagation();" +
                    "    window.viewDownScrollToAnchor(href.substring(1));" +
                    "    return;" +
                    "  }" +
                    "  if (href && !/^([a-zA-Z][a-zA-Z0-9+.-]*:|\\/\\/)/.test(href)) {" +
                    "    e.preventDefault();" +
                    "    e.stopPropagation();" +
                    "    window.viewDownLinkHandler.handleRelativeLink(href, target.href);" +
                    "    return;" +
                    "  }" +
                    "  if (target && target.href) {" +
                    "    e.preventDefault();" +
                    "    e.stopPropagation();" +
                    "    window.viewDownLinkHandler.handleLink(target.href);" +
                    "  }" +
                    "}, true);"
            );
            LOGGER.fine("External link handler installed");
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to install external link handler", e);
        }
    }

    /**
     * Sets the receiver of relative links (no scheme, not an anchor), given as
     * written in the document. Without one, they are handed to the platform
     * as resolved by the page.
     */
    void setRelativeLinkHandler(Consumer<String> relativeLinkHandler) {
        this.relativeLinkHandler = relativeLinkHandler;
    }

    /** Hands {@code url} to the platform, as for any non-document link. */
    void openExternally(String url) {
        linkOpener.accept(url);
    }

    /**
     * Java object exposed to the WebView's JavaScript context; invoked by
     * the capture-phase click listener installed above.
     */
    public class LinkHandler {
        @SuppressWarnings("unused")
        public void handleRelativeLink(String href, String resolvedUrl) {
            LOGGER.fine("Relative link clicked: " + href);
            try {
                if (relativeLinkHandler != null) {
                    relativeLinkHandler.accept(href);
                } else {
                    handleLink(resolvedUrl);
                }
            } catch (Exception e) {
                LOGGER.log(Level.WARNING, "Relative link handler failed for: " + href, e);
            }
        }

        @SuppressWarnings("unused")
        public void hoverLink(String href) {
            showLinkPreview(href);
        }

        @SuppressWarnings("unused")
        public void handleLink(String url) {
            LOGGER.fine("Link clicked: " + url);
            if (url != null && !url.isBlank()) {
                LOGGER.fine("Opening link via platform: " + url);
                try {
                    linkOpener.accept(url);
                } catch (Exception e) {
                    LOGGER.log(Level.WARNING, "Link opener failed for: " + url, e);
                }
            } else {
                LOGGER.fine("Ignoring blank link");
            }
        }
    }
}
