package ste.viewdown;

import ste.viewdown.MarkdownRenderer;
import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javafx.application.Application;
import javafx.application.HostServices;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.scene.web.WebEngine;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

/**
 * Exercises {@link MarkdownRenderer}, backed by
 * <a href="https://github.com/raghul-tech/JavaFX-Markdown-Preview">
 * JavaFX-Markdown-Preview</a>'s {@code MarkdownWebView} component.
 */
@ExtendWith(ApplicationExtension.class)
class MarkdownRendererTest {

    private MarkdownRenderer renderer;

    @Start
    void start(Stage stage) {
        HostServices hostServices = new Application() {
            @Override
            public void start(Stage primaryStage) {
                // not launched; only used to obtain a HostServices instance
            }
        }.getHostServices();
        renderer = new MarkdownRenderer(hostServices);
        stage.setScene(new Scene(new StackPane(renderer), 400, 400));
        stage.show();
    }

    @BeforeEach
    void wait_for_page_to_load() throws Exception {
        WaitForAsyncUtils.waitFor(5, SECONDS, renderer.pageLoadedProperty());
    }

    @Test
    void rendered_html_has_no_headings_before_any_content_is_rendered() {
        then(renderedHtml()).doesNotContain("<h1");
    }

    @Test
    void render_with_null_content_clears_previously_rendered_heading() {
        renderMarkdownAndWait("# Something");

        renderMarkdownAndWait(null);

        then(renderedHtml()).doesNotContain("Something");
    }

    @Test
    void constructor_throws_when_host_services_is_null() {
        thenThrownBy(() -> new MarkdownRenderer(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void render_converts_heading_markdown_to_html() {
        renderMarkdownAndWait("# Title");

        then(renderedHtml()).contains("<h1").contains("Title");
    }

    @Test
    void render_converts_bullet_list_markdown_to_html() {
        renderMarkdownAndWait("- one\n- two");

        then(renderedHtml()).contains("<ul>").contains("<li>one</li>").contains("<li>two</li>");
    }

    @Test
    void render_converts_bold_markdown_to_html() {
        renderMarkdownAndWait("**bold text**");

        then(renderedHtml()).contains("<strong>bold text</strong>");
    }

    @Test
    void render_replaces_previous_content() {
        renderMarkdownAndWait("# First");
        renderMarkdownAndWait("# Second");

        then(renderedHtml()).contains("Second").doesNotContain("First");
    }

    @Test
    void highlight_wraps_matching_text_in_a_mark_element() {
        renderMarkdownAndWait("# Searchable Title");

        highlightAndWait("searchable");

        then(renderedHtml())
                .contains("<mark class=\"view-down-search-highlight\">Searchable</mark>");
    }

    @Test
    void highlight_is_case_insensitive_and_covers_every_occurrence() {
        renderMarkdownAndWait("Hello there, hello again. HELLO!");

        highlightAndWait("hello");

        String html = renderedHtml();
        then(html).contains("<mark class=\"view-down-search-highlight\">Hello</mark>");
        then(html).contains("<mark class=\"view-down-search-highlight\">hello</mark>");
        then(html).contains("<mark class=\"view-down-search-highlight\">HELLO</mark>");
    }

    @Test
    void highlight_matches_each_whitespace_separated_term() {
        renderMarkdownAndWait("alpha and beta");

        highlightAndWait("alpha beta");

        then(renderedHtml())
                .contains("<mark class=\"view-down-search-highlight\">alpha</mark>")
                .contains("<mark class=\"view-down-search-highlight\">beta</mark>");
    }

    @Test
    void highlight_handles_quotes_and_backslashes_in_the_query() {
        renderMarkdownAndWait("don't use C:\\\\temp");

        highlightAndWait("don't");

        then(renderedHtml()).contains("<mark class=\"view-down-search-highlight\">don't</mark>");
    }

    @Test
    void highlight_persists_across_subsequent_renders() {
        highlightAndWait("hello");

        renderMarkdownAndWait("# Hello again");

        then(renderedHtml())
                .contains("<mark class=\"view-down-search-highlight\">Hello</mark>");
    }

    @Test
    void clear_highlight_removes_previous_marks() {
        renderMarkdownAndWait("# Hello");
        highlightAndWait("hello");

        clearHighlightAndWait();

        then(renderedHtml()).doesNotContain("<mark").contains("Hello");
    }

    @Test
    void highlight_with_blank_query_removes_previous_marks() {
        renderMarkdownAndWait("# Hello");
        highlightAndWait("hello");

        highlightAndWait("   ");

        then(renderedHtml()).doesNotContain("<mark").contains("Hello");
    }

    @Test
    void clicking_rendered_link_invokes_link_opener_with_target_href() throws Exception {
        List<String> openedLinks = new ArrayList<>();
        Consumer<String> recordingOpener = openedLinks::add;
        renderer.setLinkOpener(recordingOpener);

        renderMarkdownAndWait("[open me](file:///tmp/sample.txt)");
        waitForLinkElement();

        dispatchClickOnFirstLink();

        then(openedLinks).containsExactly("file:///tmp/sample.txt");
    }

    @Test
    void clicking_an_anchor_link_scrolls_to_the_heading_without_opening_it_externally() throws Exception {
        List<String> openedLinks = new ArrayList<>();
        renderer.setLinkOpener(openedLinks::add);
        renderMarkdownAndWait("[Install](#install)\n\n" + longDocument("filler") + "\n# Install\n\ntext\n");
        waitForLinkElement();

        clickLinkWithHref("#install");

        then(scrollPosition()).isPositive();
        then(openedLinks).isEmpty();
    }

    @Test
    void anchors_follow_github_slug_rules_with_numbered_duplicates() throws Exception {
        renderMarkdownAndWait("[first](#getting-started)\n[second](#getting-started-1)\n\n"
                + longDocument("a") + "\n## Getting Started!\n\n" + longDocument("b")
                + "\n## Getting Started!\n\ntail\n");
        waitForLinkElement();

        clickLinkWithHref("#getting-started");
        int first = scrollPosition();
        clickLinkWithHref("#getting-started-1");
        int second = scrollPosition();

        then(first).isPositive();
        then(second).isGreaterThan(first);
    }

    @Test
    void anchors_honour_explicit_ids() throws Exception {
        renderMarkdownAndWait("[go](#custom-target)\n\n" + longDocument("filler")
                + "\n<div id=\"custom-target\">here</div>\n");
        waitForLinkElement();

        clickLinkWithHref("#custom-target");

        then(scrollPosition()).isPositive();
    }

    @Test
    void an_unknown_anchor_leaves_the_document_unchanged() throws Exception {
        List<String> openedLinks = new ArrayList<>();
        renderer.setLinkOpener(openedLinks::add);
        renderMarkdownAndWait("[nope](#missing)\n\n" + longDocument("filler"));
        waitForLinkElement();

        clickLinkWithHref("#missing");

        then(scrollPosition()).isZero();
        then(openedLinks).isEmpty();
    }

    @Test
    void search_highlights_survive_an_anchor_jump() throws Exception {
        renderMarkdownAndWait("[Install](#install)\n\n" + longDocument("filler") + "\n# Install\n");
        highlightAndWait("filler");
        waitForLinkElement();

        clickLinkWithHref("#install");

        then(renderedHtml()).contains("<mark");
    }

    @Test
    void clicking_a_relative_link_passes_it_as_written_to_the_relative_link_handler() throws Exception {
        List<String> relative = new ArrayList<>();
        List<String> opened = new ArrayList<>();
        renderer.setRelativeLinkHandler(relative::add);
        renderer.setLinkOpener(opened::add);
        renderMarkdownAndWait("[a](../docs/a.md#top) [b](https://example.com)");
        waitForLinkElement();

        clickLinkWithHref("../docs/a.md#top");
        clickLinkWithHref("https://example.com");

        then(relative).containsExactly("../docs/a.md#top");
        then(opened).containsExactly("https://example.com/");
    }

    @Test
    void hovering_a_link_shows_its_href_as_written() throws Exception {
        renderMarkdownAndWait("[Setup](../docs/setup.md#install)");
        waitForLinkElement();

        hover("a");

        then(linkPreviewText()).isEqualTo("../docs/setup.md#install");
    }

    @Test
    void every_kind_of_link_is_shown_as_written() throws Exception {
        renderMarkdownAndWait("[a](#install) [b](other.md) [c](https://example.com)");
        waitForLinkElement();

        hover("a[href='#install']");
        then(linkPreviewText()).isEqualTo("#install");
        hover("a[href='other.md']");
        then(linkPreviewText()).isEqualTo("other.md");
        hover("a[href='https://example.com']");
        then(linkPreviewText()).isEqualTo("https://example.com");
    }

    @Test
    void the_link_preview_is_hidden_when_the_pointer_moves_off_the_link() throws Exception {
        renderMarkdownAndWait("[Setup](setup.md)\n\nplain text");
        waitForLinkElement();
        hover("a");

        hover("p:last-of-type");

        then(linkPreviewText()).isNull();
    }

    @Test
    void the_link_preview_is_hidden_when_the_pointer_leaves_the_viewer() throws Exception {
        renderMarkdownAndWait("[Setup](setup.md)");
        waitForLinkElement();
        hover("a");

        WaitForAsyncUtils.waitForAsyncFx(2000, () -> javafx.event.Event.fireEvent(renderer.getWebView(),
                new javafx.scene.input.MouseEvent(javafx.scene.input.MouseEvent.MOUSE_EXITED, 0, 0, 0, 0,
                        javafx.scene.input.MouseButton.NONE, 0, false, false, false, false, false, false, false,
                        false, false, false, null)));
        WaitForAsyncUtils.waitForFxEvents();

        then(linkPreviewText()).isNull();
    }

    @Test
    void the_link_preview_is_hidden_when_a_document_is_rendered_or_rerendered() throws Exception {
        renderMarkdownAndWait("[Setup](setup.md)");
        waitForLinkElement();
        hover("a");
        renderMarkdownAndWait("[Other](other.md)");
        then(linkPreviewText()).isNull();

        waitForLinkElement();
        hover("a");
        WaitForAsyncUtils.waitForAsyncFx(2000, () -> renderer.rerender("[Again](again.md)"));
        WaitForAsyncUtils.waitForFxEvents();

        then(linkPreviewText()).isNull();
    }

    @Test
    void hovering_formatted_link_text_shows_the_href() throws Exception {
        renderMarkdownAndWait("[**bold** text](bold.md)");
        WaitForAsyncUtils.waitFor(5, SECONDS, () -> renderedHtml().contains("<strong"));

        hover("a strong");

        then(linkPreviewText()).isEqualTo("bold.md");
    }

    @Test
    void hovering_text_that_is_not_a_link_shows_nothing() throws Exception {
        renderMarkdownAndWait("# Heading\n\nplain paragraph");
        WaitForAsyncUtils.waitFor(5, SECONDS, () -> renderedHtml().contains("<h1"));

        hover("p");
        then(linkPreviewText()).isNull();
        hover("h1");

        then(linkPreviewText()).isNull();
    }

    @Test
    void a_long_href_is_shortened_in_the_middle_to_fit_the_viewer() throws Exception {
        String href = "folder/".repeat(60) + "file.md";
        renderMarkdownAndWait("[long](" + href + ")");
        waitForLinkElement();

        hover("a");
        WaitForAsyncUtils.waitForFxEvents();

        then(linkPreviewText()).isEqualTo(href);
        then(linkPreview().getWidth()).isLessThanOrEqualTo(renderer.getWidth());
        then(linkPreviewDisplayedText()).contains("...").startsWith("folder/").endsWith("file.md")
                .hasSizeLessThan(href.length());
    }

    @Test
    void the_link_preview_does_not_intercept_the_mouse() {
        then(linkPreview().isMouseTransparent()).isTrue();
    }

    @Test
    void link_opener_is_not_invoked_for_blank_urls() throws Exception {
        List<String> openedLinks = new ArrayList<>();
        renderer.setLinkOpener(openedLinks::add);
        // pageLoaded turns true just before the link handler is installed
        WaitForAsyncUtils.waitFor(5, SECONDS, () -> "object".equals(script("typeof window.viewDownLinkHandler")));

        WaitForAsyncUtils.waitForAsyncFx(1000, () ->
                engine().executeScript("window.viewDownLinkHandler.handleLink('')"));
        WaitForAsyncUtils.waitForFxEvents();

        then(openedLinks).isEmpty();
    }

    @Test
    void set_link_opener_throws_when_null() {
        thenThrownBy(() -> renderer.setLinkOpener(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void elements_inside_code_blocks_use_the_code_font_and_size() throws Exception {
        renderMarkdownAndWait("```\nsbt test  # comment\n```");
        WaitForAsyncUtils.waitFor(5, SECONDS, () -> renderedHtml().contains("<pre"));
        WaitForAsyncUtils.waitForAsyncFx(2000, () -> engine().executeScript(
                "document.querySelector('pre code').innerHTML = 'a <span class=\"hljs-comment\">b</span>'"));
        WaitForAsyncUtils.waitForFxEvents();

        then(computed("pre code span", "fontFamily")).isEqualTo(computed("pre code", "fontFamily"));
        then(computed("pre code span", "fontSize")).isEqualTo(computed("pre code", "fontSize"));
    }

    @Test
    void rerender_shows_the_new_content_keeping_the_scroll_position() throws Exception {
        renderMarkdownAndWait(longDocument("first"));
        scrollTo(600);

        WaitForAsyncUtils.waitForAsyncFx(2000, () -> renderer.rerender(longDocument("second")));
        WaitForAsyncUtils.waitFor(5, SECONDS, () -> renderedHtml().contains("second line 1<"));
        WaitForAsyncUtils.waitFor(5, SECONDS, () -> scrollPosition() == 600);

        then(scrollPosition()).isEqualTo(600);
    }

    @Test
    void render_of_another_document_starts_at_the_top() {
        renderMarkdownAndWait(longDocument("first"));
        scrollTo(600);

        renderMarkdownAndWait(longDocument("second"));

        then(scrollPosition()).isZero();
    }

    @Test
    void a_notice_is_shown_without_erasing_the_document_and_can_be_removed() {
        renderMarkdownAndWait("# Keep me");

        WaitForAsyncUtils.waitForAsyncFx(2000, () -> renderer.notice("File no longer available"));
        WaitForAsyncUtils.waitForFxEvents();

        then(noticeLabel().isVisible()).isTrue();
        then(noticeLabel().getText()).isEqualTo("File no longer available");
        then(renderedHtml()).contains("Keep me");

        WaitForAsyncUtils.waitForAsyncFx(2000, () -> renderer.notice(null));

        then(noticeLabel().isVisible()).isFalse();
        then(noticeLabel().isManaged()).isFalse();
    }

    @Test
    void there_is_no_notice_by_default() {
        then(noticeLabel().isVisible()).isFalse();
    }

    private javafx.scene.control.Label noticeLabel() {
        return (javafx.scene.control.Label) renderer.lookup(".document-notice");
    }

    private static String longDocument(String word) {
        StringBuilder text = new StringBuilder();
        for (int i = 1; i <= 120; i++) {
            text.append(word).append(" line ").append(i).append("\n\n");
        }
        return text.toString();
    }

    private void scrollTo(int y) {
        WaitForAsyncUtils.waitForAsyncFx(2000, () -> engine().executeScript("window.scrollTo(0, " + y + ")"));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private int scrollPosition() {
        AtomicReference<Integer> ref = new AtomicReference<>();
        WaitForAsyncUtils.waitForAsyncFx(2000,
                () -> ref.set(((Number) engine().executeScript("Math.round(window.scrollY)")).intValue()));
        return ref.get();
    }

    private String computed(String selector, String property) {
        AtomicReference<String> ref = new AtomicReference<>();
        WaitForAsyncUtils.waitForAsyncFx(2000, () -> ref.set(String.valueOf(engine().executeScript(
                "window.getComputedStyle(document.querySelector('" + selector + "'))." + property))));
        return ref.get();
    }

    @Test
    void mermaid_block_is_displayed_as_a_diagram_instead_of_its_source() throws Exception {
        renderMarkdownAndWait("# Doc\n\n```mermaid\ngraph TD;\n  Alpha-->Beta;\n```\n");

        waitForDiagrams(1);

        then(renderedHtml()).contains("Alpha").contains("Beta");
        then(visibleText()).doesNotContain("graph TD");
    }

    private String visibleText() {
        AtomicReference<String> ref = new AtomicReference<>();
        WaitForAsyncUtils.waitForAsyncFx(2000,
                () -> ref.set(String.valueOf(engine().executeScript("document.body.innerText"))));
        return ref.get();
    }

    @Test
    void mermaid_diagrams_use_the_elk_layout_with_subgraphs() throws Exception {
        renderMarkdownAndWait("```mermaid\nflowchart LR\n  subgraph S\n    A-->B\n  end\n  B-->C\n```\n");

        waitForDiagrams(1);

        then(script("typeof viewDownElkLayouts")).isEqualTo("object");
        then(script("document.querySelectorAll('div.mermaid-error').length")).isEqualTo("0");
        then(renderedHtml()).contains(">C<");
    }

    @Test
    void several_mermaid_blocks_are_displayed_as_separate_diagrams() throws Exception {
        renderMarkdownAndWait("```mermaid\ngraph TD;\n  A1-->B1;\n```\n\ntext\n\n"
                + "```mermaid\nsequenceDiagram\n  Ann->>Bob: hi\n```\n");

        waitForDiagrams(2);

        then(diagramCount()).isEqualTo(2);
    }

    @Test
    void other_code_blocks_are_left_as_code() throws Exception {
        renderMarkdownAndWait("```java\nint x = 1;\n```\n\n```mermaid\ngraph TD;\n  A-->B;\n```\n");

        waitForDiagrams(1);

        then(renderedHtml()).contains("int").contains("language-java");
    }

    @Test
    void mermaid_is_not_loaded_for_documents_without_diagrams() {
        renderMarkdownAndWait("# No diagrams\n\n```java\nint x = 1;\n```\n");

        then(script("typeof mermaid")).isEqualTo("undefined");
    }

    @Test
    void search_highlight_marks_text_outside_diagrams_and_leaves_diagrams_alone() throws Exception {
        highlightAndWait("Zebra");
        renderMarkdownAndWait("Zebra paragraph\n\n```mermaid\ngraph TD;\n  Zebra-->B;\n```\n");

        waitForDiagrams(1);

        then(script("document.querySelectorAll('mark').length")).isEqualTo("1");
        then(script("document.querySelectorAll('div.mermaid mark').length")).isEqualTo("0");
    }

    @Test
    void invalid_mermaid_block_shows_an_error_above_its_source() throws Exception {
        renderMarkdownAndWait("Intro\n\n```mermaid\nthis is not valid\n```\n");

        waitForDiagramErrors(1);

        then(script("document.querySelector('div.mermaid-error > :first-child').textContent"))
                .containsIgnoringCase("error");
        then(script("document.querySelector('div.mermaid-error pre code').textContent"))
                .contains("this is not valid");
        then(script("document.querySelectorAll('svg[id^=\"dview-down-mermaid\"]').length")).isEqualTo("0");
        then(renderedHtml()).contains("Intro");
    }

    @Test
    void one_invalid_diagram_does_not_affect_the_valid_ones() throws Exception {
        renderMarkdownAndWait("```mermaid\ngraph TD;\n  Good1-->Good2;\n```\n\nBetween\n\n"
                + "```mermaid\nnot valid\n```\n");

        waitForDiagramErrors(1);
        waitForDiagrams(1);

        then(diagramCount()).isEqualTo(1);
        then(renderedHtml()).contains("Between").contains("Good1");
    }

    @Test
    void every_mermaid_block_shows_an_error_and_its_source_when_mermaid_cannot_run() throws Exception {
        renderer.setMermaidSource("var mermaid = { initialize: function () { throw new Error('boom'); } };");

        renderMarkdownAndWait("Text\n\n```mermaid\ngraph TD;\n  A-->B;\n```\n\n```mermaid\ngraph TD;\n  C-->D;\n```\n");

        waitForDiagramErrors(2);

        then(script("document.querySelectorAll('div.mermaid-error pre code').length")).isEqualTo("2");
        then(renderedHtml()).contains("Text").contains("boom");
    }

    @Test
    void rerender_shows_the_edited_diagram() throws Exception {
        renderMarkdownAndWait("```mermaid\ngraph TD;\n  Alpha-->Beta;\n```\n");
        waitForDiagrams(1);

        WaitForAsyncUtils.waitForAsyncFx(2000,
                () -> renderer.rerender("```mermaid\ngraph TD;\n  Gamma-->Delta;\n```\n"));
        WaitForAsyncUtils.waitFor(20, SECONDS, () -> renderedHtml().contains("Gamma") && diagramCount() == 1);

        then(renderedHtml()).contains("Gamma").contains("Delta").doesNotContain("Alpha");
    }

    @Test
    void rerender_shows_and_removes_diagrams() throws Exception {
        renderMarkdownAndWait("# Doc\n");

        WaitForAsyncUtils.waitForAsyncFx(2000,
                () -> renderer.rerender("# Doc\n\n```mermaid\ngraph TD;\n  Alpha-->Beta;\n```\n"));
        waitForDiagrams(1);

        WaitForAsyncUtils.waitForAsyncFx(2000, () -> renderer.rerender("# Doc\n"));
        WaitForAsyncUtils.waitFor(20, SECONDS, () -> diagramCount() == 0);

        then(renderedHtml()).doesNotContain("Alpha");
    }

    @Test
    void rerender_keeps_the_scroll_position_below_a_diagram() throws Exception {
        String diagram = "```mermaid\ngraph TD;\n  Alpha-->Beta;\n```\n\n";
        renderMarkdownAndWait(diagram + longDocument("first"));
        waitForDiagrams(1);
        scrollTo(600);

        WaitForAsyncUtils.waitForAsyncFx(2000, () -> renderer.rerender(diagram + longDocument("second")));
        WaitForAsyncUtils.waitFor(5, SECONDS, () -> renderedHtml().contains("second line 1<"));
        waitForDiagrams(1);
        WaitForAsyncUtils.waitForFxEvents();

        then(scrollPosition()).isEqualTo(600);
    }

    private void waitForDiagramErrors(int count) throws Exception {
        WaitForAsyncUtils.waitFor(20, SECONDS,
                () -> Integer.parseInt(script("document.querySelectorAll('div.mermaid-error').length")) >= count);
    }

    private String script(String js) {
        AtomicReference<String> ref = new AtomicReference<>();
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> ref.set(String.valueOf(engine().executeScript(js))));
        return ref.get();
    }

    private void waitForDiagrams(int count) throws Exception {
        WaitForAsyncUtils.waitFor(20, SECONDS, () -> diagramCount() >= count);
    }

    private int diagramCount() {
        AtomicReference<Integer> ref = new AtomicReference<>();
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> ref.set(((Number) engine().executeScript(
                "document.querySelectorAll('div.mermaid svg').length")).intValue()));
        return ref.get();
    }

    private void renderMarkdownAndWait(String markdown) {
        WaitForAsyncUtils.waitForAsyncFx(2000, () -> renderer.render(markdown));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void highlightAndWait(String query) {
        WaitForAsyncUtils.waitForAsyncFx(2000, () -> renderer.highlight(query));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void clearHighlightAndWait() {
        WaitForAsyncUtils.waitForAsyncFx(2000, renderer::clearHighlight);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private String renderedHtml() {
        AtomicReference<String> htmlRef = new AtomicReference<>();
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> htmlRef.set(renderer.getRenderedHtml()));
        return htmlRef.get();
    }

    private void waitForLinkElement() throws Exception {
        WaitForAsyncUtils.waitFor(5, SECONDS, () -> renderedHtml().contains("<a "));
    }

    private void dispatchClickOnFirstLink() {
        WaitForAsyncUtils.waitForAsyncFx(2000, () ->
                engine().executeScript(
                        "var link = document.querySelector('a');" +
                        "var event = new MouseEvent('click', {" +
                        "  bubbles: true, cancelable: true, view: window" +
                        "});" +
                        "link.dispatchEvent(event);"));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void hover(String selector) {
        WaitForAsyncUtils.waitForAsyncFx(2000, () -> engine().executeScript(
                "document.querySelector(\"" + selector + "\").dispatchEvent("
                + "new MouseEvent('mouseover', {bubbles: true, cancelable: true, view: window}))"));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private javafx.scene.control.Label linkPreview() {
        return (javafx.scene.control.Label) renderer.lookup(".link-preview");
    }

    /** The text of the link preview, or {@code null} when it is not shown. */
    private String linkPreviewText() throws Exception {
        return WaitForAsyncUtils.asyncFx(() -> linkPreview().isVisible() ? linkPreview().getText() : null).get();
    }

    private String linkPreviewDisplayedText() throws Exception {
        return WaitForAsyncUtils.asyncFx(() -> ((javafx.scene.text.Text) linkPreview().lookup(".text")).getText()).get();
    }

    private void clickLinkWithHref(String href) {
        WaitForAsyncUtils.waitForAsyncFx(2000, () -> engine().executeScript(
                "var link = document.querySelector('a[href=\"" + href + "\"]');"
                + "link.dispatchEvent(new MouseEvent('click', {bubbles: true, cancelable: true, view: window}));"));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private WebEngine engine() {
        return renderer.getWebView().getEngine();
    }
}
