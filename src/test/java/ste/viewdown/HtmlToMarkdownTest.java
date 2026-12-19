package ste.viewdown;

import static org.assertj.core.api.BDDAssertions.then;

import org.junit.jupiter.api.Test;

class HtmlToMarkdownTest {

    @Test
    void converts_a_paragraph_with_inline_formatting() {
        then(HtmlToMarkdown.convert("<p>Some <strong>bold</strong>, <em>italic</em>, <del>gone</del> and <code>code</code></p>"))
                .isEqualTo("Some **bold**, *italic*, ~~gone~~ and `code`");
    }

    @Test
    void converts_a_fragment_without_block_elements() {
        then(HtmlToMarkdown.convert("just <b>a few</b> words")).isEqualTo("just **a few** words");
    }

    @Test
    void converts_headings_and_separates_blocks_with_a_blank_line() {
        then(HtmlToMarkdown.convert("<h1>Title</h1><h3>Sub</h3><p>Text</p>"))
                .isEqualTo("# Title\n\n### Sub\n\nText");
    }

    @Test
    void converts_links_and_images() {
        then(HtmlToMarkdown.convert("<p><a href=\"http://x.org/a\">link</a> <img src=\"a.png\" alt=\"pic\"></p>"))
                .isEqualTo("[link](http://x.org/a) ![pic](a.png)");
    }

    @Test
    void keeps_whitespace_outside_the_emphasis_markers() {
        then(HtmlToMarkdown.convert("<p>a<strong> bold </strong>b</p>")).isEqualTo("a **bold** b");
    }

    @Test
    void converts_unordered_ordered_and_nested_lists() {
        then(HtmlToMarkdown.convert("<ul><li>one<ul><li>inner</li></ul></li><li>two</li></ul>"
                + "<ol><li>first</li><li>second</li></ol>"))
                .isEqualTo("- one\n  - inner\n- two\n\n1. first\n2. second");
    }

    @Test
    void converts_task_list_items() {
        then(HtmlToMarkdown.convert("<ul><li><input type=\"checkbox\" checked> done</li>"
                + "<li><input type=\"checkbox\"> todo</li></ul>"))
                .isEqualTo("- [x] done\n- [ ] todo");
    }

    @Test
    void converts_fenced_code_blocks_with_language() {
        then(HtmlToMarkdown.convert("<pre><code class=\"language-java\">int a = 1;\nint b = 2;\n</code></pre>"))
                .isEqualTo("```java\nint a = 1;\nint b = 2;\n```");
    }

    @Test
    void uses_a_longer_fence_when_the_code_contains_one() {
        then(HtmlToMarkdown.convert("<pre><code>```\nx\n```</code></pre>"))
                .isEqualTo("````\n```\nx\n```\n````");
    }

    @Test
    void converts_blockquotes() {
        then(HtmlToMarkdown.convert("<blockquote><p>one</p><p>two</p></blockquote>"))
                .isEqualTo("> one\n>\n> two");
    }

    @Test
    void converts_tables() {
        then(HtmlToMarkdown.convert("<table><thead><tr><th>A</th><th>B</th></tr></thead>"
                + "<tbody><tr><td>1</td><td>x|y</td></tr></tbody></table>"))
                .isEqualTo("| A | B |\n| --- | --- |\n| 1 | x\\|y |");
    }

    @Test
    void converts_horizontal_rules() {
        then(HtmlToMarkdown.convert("<p>a</p><hr><p>b</p>")).isEqualTo("a\n\n---\n\nb");
    }

    @Test
    void converts_a_mermaid_diagram_to_a_fenced_block_using_its_source() {
        then(HtmlToMarkdown.convert("<div class=\"mermaid\" data-mermaid-source=\"graph TD\nA--&gt;B\"><svg><text>A</text></svg></div>"))
                .isEqualTo("```mermaid\ngraph TD\nA-->B\n```");
    }

    @Test
    void ignores_search_highlight_marks() {
        then(HtmlToMarkdown.convert("<p>a <mark class=\"x\">hit</mark> b</p>")).isEqualTo("a hit b");
    }

    @Test
    void converts_nothing_to_an_empty_string() {
        then(HtmlToMarkdown.convert("")).isEmpty();
    }
}
