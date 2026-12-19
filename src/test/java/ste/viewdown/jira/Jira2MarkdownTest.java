package ste.viewdown.jira;

import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.BDDAssertions.then;

class Jira2MarkdownTest {

    private Jira2Markdown jira2md;

    @BeforeEach
    void set_up() {
        jira2md = new Jira2Markdown() {};
    }

    @Test
    void should_handle_null_and_empty_inputs_safely() {
        then(jira2md.convert(null)).isNull();
        then(jira2md.convert("")).isEmpty();
    }

    @Test
    void should_convert_background_highlight_tags() {
        final String input = "This is {bg:rgb(198,237,251)}evidenziate{bg} text.";
        final String expected = "This is <span style=\"background-color: rgb(198,237,251);\">evidenziate</span> text.";

        then(jira2md.convert(input)).isEqualTo(expected);
    }

    @Test
    void should_convert_text_color_tags() {
        final String input = "This is {color:rgb(191,38,0)}red text{color}.";
        final String expected = "This is <span style=\"color: rgb(191,38,0);\">red text</span>.";

        then(jira2md.convert(input)).isEqualTo(expected);
    }

    @Test
    void should_convert_nested_or_combined_color_and_bg_tags() {
        final String input = "Text with {color:red}{bg:yellow}highlighted red{bg}{color}.";
        final String expected = "Text with <span style=\"color: red;\"><span style=\"background-color: yellow;\">highlighted red</span></span>.";

        then(jira2md.convert(input)).isEqualTo(expected);
    }

    @Test
    void should_convert_code_blocks_with_language() {
        final String input = "{code:java}\nSystem.out.println(\"Hello\");\n{code}";
        final String expected = "```java\nSystem.out.println(\"Hello\");\n```";

        then(jira2md.convert(input)).isEqualTo(expected);
    }

    @Test
    void should_convert_plain_code_blocks_without_language() {
        final String input = "{code}\nsome raw text\n{code}";
        final String expected = "```\nsome raw text\n```";

        then(jira2md.convert(input)).isEqualTo(expected);
    }

    @Test
    void should_convert_noformat_blocks() {
        final String input = "{noformat}\nUnformatted text block\n{noformat}";
        final String expected = "```\nUnformatted text block\n```";

        then(jira2md.convert(input)).isEqualTo(expected);
    }

    @Test
    void should_convert_panel_tags_to_markdown_blockquotes() {
        final String input = "{panel:title=Important Note}\nLine 1\nLine 2\n{panel}";
        final String expected = "> **Important Note**\n> Line 1\n> Line 2";

        then(jira2md.convert(input)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
        "'h1. Title 1', '# Title 1'",
        "'h2. Title 2', '## Title 2'",
        "'h3. Title 3', '### Title 3'",
        "'h4. Title 4', '#### Title 4'",
        "'h5. Title 5', '##### Title 5'",
        "'h6. Title 6', '###### Title 6'"
    })
    void should_convert_headers_to_markdown_headers(final String jiraHeader, final String expectedMarkdown) {
        then(jira2md.convert(jiraHeader)).isEqualTo(expectedMarkdown);
    }

    @Test
    void should_convert_inline_text_styles() {
        final String input = "A *bold* word, an _italic_ word, {{inline code}}, -strikethrough-, ^super^ and ~sub~.";
        final String expected = "A **bold** word, an *italic* word, `inline code`, ~~strikethrough~~, <sup>super</sup> and <sub>sub</sub>.";

        then(jira2md.convert(input)).isEqualTo(expected);
    }

    @Test
    void should_convert_jira_link_formats() {
        final String input = "Visit [Google|https://www.google.com] or [https://github.com].";
        final String expected = "Visit [Google](https://www.google.com) or <https://github.com>.";

        then(jira2md.convert(input)).isEqualTo(expected);
    }

    @Test
    void should_convert_jira_numbered_list_syntax() {
        final String input = "# First item\n# Second item\n## Nested item";
        final String expected = "1. First item\n1. Second item\n   1. Nested item";

        then(jira2md.convert(input)).isEqualTo(expected);
    }
    
    @Test
    void should_convert_confluence_view_file_macro_for_non_image_attachment() {
        final String input = ":::confluence view-file\n" +
            "<!--raw\n" +
            "<ac:structured-macro ac:name=\"view-file\" ac:schema-version=\"1\" ac:local-id=\"8e5239ff7176\" ac:macro-id=\"4806dd79-83d1-4121-ac1b-ed4f344e40fe\"><ac:parameter ac:name=\"name\"><ri:attachment ri:filename=\"AsyncAPI-Adesioni-Binary-CloudEvents.yaml\" ri:version-at-save=\"4\" /></ac:parameter></ac:structured-macro>\n" +
            "-->\n" +
            "*[view-file macro]*\n" +
            ":::";

        final String expected = "[AsyncAPI-Adesioni-Binary-CloudEvents.yaml](file:///some/dir/index.attachments/AsyncAPI-Adesioni-Binary-CloudEvents.yaml)";

        then(jira2md.convert(input, Path.of("/some/dir/index.md"))).isEqualTo(expected);
    }

    @Test
    void should_convert_confluence_view_file_macro_for_image_attachment() {
        final String input = ":::confluence view-file\n" +
            "<!--raw\n" +
            "<ac:structured-macro ac:name=\"view-file\" ac:schema-version=\"1\" ac:local-id=\"8e5239ff7176\" ac:macro-id=\"4806dd79-83d1-4121-ac1b-ed4f344e40fe\"><ac:parameter ac:name=\"name\"><ri:attachment ri:filename=\"architecture-diagram.png\" ri:version-at-save=\"1\" /></ac:parameter></ac:structured-macro>\n" +
            "-->\n" +
            "*[view-file macro]*\n" +
            ":::";

        final String expected = "![architecture-diagram.png](file:///some/dir/index.attachments/architecture-diagram.png)";

        then(jira2md.convert(input, Path.of("/some/dir/index.md"))).isEqualTo(expected);
    }

    @Test
    void should_convert_view_file_macro_to_bare_filename_when_source_file_unknown() {
        final String input = ":::confluence view-file\n" +
            "<!--raw\n" +
            "<ac:structured-macro ac:name=\"view-file\" ac:schema-version=\"1\" ac:local-id=\"8e5239ff7176\" ac:macro-id=\"4806dd79-83d1-4121-ac1b-ed4f344e40fe\"><ac:parameter ac:name=\"name\"><ri:attachment ri:filename=\"AsyncAPI-Adesioni-Binary-CloudEvents.yaml\" ri:version-at-save=\"4\" /></ac:parameter></ac:structured-macro>\n" +
            "-->\n" +
            "*[view-file macro]*\n" +
            ":::";

        final String expected = "[AsyncAPI-Adesioni-Binary-CloudEvents.yaml](AsyncAPI-Adesioni-Binary-CloudEvents.yaml)";

        then(jira2md.convert(input)).isEqualTo(expected);
    }

    @Test
    void should_link_view_file_attachments_to_source_file_attachments_directory() {
        final String input = ":::confluence view-file\n" +
            "<!--raw\n" +
            "<ac:structured-macro ac:name=\"view-file\" ac:schema-version=\"1\" ac:local-id=\"7032a9934c0b\" ac:macro-id=\"2b07746e-0b19-4658-9891-329e8e776996\"><ac:parameter ac:name=\"name\"><ri:attachment ri:filename=\"AF_FWKCONN_v1.docx\" ri:version-at-save=\"1\" /></ac:parameter></ac:structured-macro>\n" +
            "-->\n" +
            "*[view-file macro]*\n" +
            ":::";

        final String expected = "[AF_FWKCONN_v1.docx](file:///some/dir/index.attachments/AF_FWKCONN_v1.docx)";

        then(jira2md.convert(input, Path.of("/some/dir/index.md"))).isEqualTo(expected);
    }

    @Test
    void should_leave_markdown_headings_untouched() {
        final String input = "# Title\n\n## Section\n\n### Sub\n\nSome text.";

        then(jira2md.convert(input)).isEqualTo(input);
    }

    @Test
    void should_leave_markdown_h1_and_h2_untouched_when_document_has_markdown_constructs() {
        final String input = "# Title\n\nSee [docs](http://x.org).\n\n## Section";

        then(jira2md.convert(input)).isEqualTo(input);
    }

    @Test
    void should_not_convert_inside_fenced_or_inline_code() {
        final String input = "# Title\n\n```bash\n# comment\nx=2^3^ ~a~ _b_ *c*\n```\n\nUse `a^b^ and _c_` here.";

        then(jira2md.convert(input)).isEqualTo(input);
    }

    @Test
    void should_still_convert_text_around_protected_code() {
        final String input = "h1. Title\n\nA *bold* and `*raw*` word.";

        then(jira2md.convert(input)).isEqualTo("# Title\n\nA **bold** and `*raw*` word.");
    }
}
