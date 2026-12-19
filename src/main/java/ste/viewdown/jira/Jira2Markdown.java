package ste.viewdown.jira;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public interface Jira2Markdown {

    Set<String> IMAGE_EXTENSIONS = Set.of("png", "jpg", "jpeg", "gif", "svg", "webp");

    /** Fenced code blocks (backticks or tildes), which must never be converted. */
    Pattern FENCED_CODE = Pattern.compile("^[ \\t]*(```|~~~)[^\\n]*\\n.*?^[ \\t]*\\1[ \\t]*$",
            Pattern.DOTALL | Pattern.MULTILINE);

    /** Inline code spans, which must never be converted. */
    Pattern INLINE_CODE = Pattern.compile("`[^`\\n]+`");

    /** Constructs that only exist in Jira/Confluence wiki markup. */
    Pattern JIRA_MARKERS = Pattern.compile(
            "(?m)^h[1-6]\\.\\s|\\{(?:code|noformat|panel|color|bg)[:}]|^:::confluence");

    /**
     * Constructs that only exist in Markdown. Jira's {@code #} numbered lists
     * collide with Markdown's {@code #} headings, so lists are converted only
     * when the document doesn't look like Markdown.
     */
    Pattern MARKDOWN_MARKERS = Pattern.compile(
            "(?m)^[ \\t]*(?:```|~~~)|\\]\\([^)\\s]+\\)|\\*\\*[^*\\s]|^#{3,6}\\s");

    default String convert(final String jiraText) {
        return convert(jiraText, null);
    }

    /**
     * Converts Jira/Confluence wiki markup in {@code jiraText} to Markdown.
     * When {@code sourceFile} is non-null it identifies the document being
     * converted; Confluence attachments are stored in a sibling
     * {@code <name-without-extension>.attachments} directory, so view-file
     * macros are linked as absolute {@code file://} URIs (e.g. for
     * {@code /dir/index.md} the link becomes
     * {@code file:///dir/index.attachments/<attachment>}) so the embedded
     * Markdown renderer can open them without a URL-scheme error. When
     * {@code sourceFile} is null the one-arg overload is used and links fall
     * back to bare filenames.
     */
    default String convert(final String jiraText, final Path sourceFile) {
        if (jiraText == null || jiraText.isEmpty()) {
            return jiraText;
        }

        String md = jiraText;
        final boolean convertNumberedLists = JIRA_MARKERS.matcher(jiraText).find()
                || !MARKDOWN_MARKERS.matcher(jiraText).find();

        // 1. Convert {code:lang}...{code} blocks
        Pattern codeBlockPattern = Pattern.compile("\\{code(?::([a-zA-Z0-9_+#-]+))?\\}\\r?\\n?(.*?)\\r?\\n?\\{code\\}", Pattern.DOTALL);
        Matcher codeMatcher = codeBlockPattern.matcher(md);
        StringBuilder codeSb = new StringBuilder();
        while (codeMatcher.find()) {
            final String lang = codeMatcher.group(1) != null ? codeMatcher.group(1) : "";
            final String body = codeMatcher.group(2);
            codeMatcher.appendReplacement(codeSb, Matcher.quoteReplacement("```" + lang + "\n" + body + "\n```"));
        }
        codeMatcher.appendTail(codeSb);
        md = codeSb.toString();

        // 2. Convert {noformat}...{noformat} to raw code block
        md = md.replaceAll("(?s)\\{noformat\\}\\r?\\n?(.*?)\\r?\\n?\\{noformat\\}", "```\n$1\n```");

        // 3. Convert :::confluence view-file macros to Markdown images or local links
        final String attachmentBase = attachmentUriFor(sourceFile);
        Pattern viewFilePattern = Pattern.compile(
            ":::confluence view-file\\r?\\n" +
            "<!--raw\\r?\\n" +
            "<ac:structured-macro[^>]*?>.*?<ri:attachment ri:filename=\"([^\"]+)\"[^>]*?>.*?</ac:structured-macro>\\r?\\n" +
            "-->\\r?\\n" +
            "\\*\\[view-file macro\\]\\*\\r?\\n" +
            ":::",
            Pattern.DOTALL
        );
        Matcher viewFileMatcher = viewFilePattern.matcher(md);
        StringBuilder viewFileSb = new StringBuilder();
        while (viewFileMatcher.find()) {
            final String filename = viewFileMatcher.group(1);
            final String href = attachmentBase + filename;
            final String replacement = isImageFile(filename)
                ? "![" + filename + "](" + href + ")"
                : "[" + filename + "](" + href + ")";
            viewFileMatcher.appendReplacement(viewFileSb, Matcher.quoteReplacement(replacement));
        }
        viewFileMatcher.appendTail(viewFileSb);
        md = viewFileSb.toString();

        // 4a. Convert {color:...}text{color} to HTML text color span
        md = md.replaceAll("\\{color:([^\\}]+)\\}(.*?)\\{color\\}", "<span style=\"color: $1;\">$2</span>");

        // 4b. Convert {bg:...}text{bg} to HTML background-color span
        md = md.replaceAll("\\{bg:([^\\}]+)\\}(.*?)\\{bg\\}", "<span style=\"background-color: $1;\">$2</span>");

        // 5. Convert {panel:title=...}...{panel} to blockquotes
        Pattern panelPattern = Pattern.compile("\\{panel(?::title=([^\\}]+))?\\}(.*?)\\{panel\\}", Pattern.DOTALL);
        Matcher panelMatcher = panelPattern.matcher(md);
        StringBuilder panelSb = new StringBuilder();
        while (panelMatcher.find()) {
            final String title = panelMatcher.group(1);
            final String body = panelMatcher.group(2).trim();
            StringBuilder replacement = new StringBuilder();
            if (title != null && !title.isEmpty()) {
                replacement.append("> **").append(title).append("**\n");
            }
            for (final String line : body.split("\r?\n")) {
                replacement.append("> ").append(line).append("\n");
            }
            panelMatcher.appendReplacement(panelSb, Matcher.quoteReplacement(replacement.toString().trim()));
        }
        panelMatcher.appendTail(panelSb);
        md = panelSb.toString();

        // Code is left untouched by every remaining (inline/list/link) rule
        final List<String> protectedCode = new ArrayList<>();
        md = protect(protect(md, FENCED_CODE, protectedCode), INLINE_CODE, protectedCode);

        // 6. Convert Jira Lists BEFORE Headers (Markdown headings win when the text looks like Markdown)
        if (convertNumberedLists) {
            md = md.replaceAll("(?m)^##\\s+", "   1. ");
            md = md.replaceAll("(?m)^#\\s+", "1. ");
        }

        // 7. Convert Headers at line starts: h1. Title -> # Title
        md = md.replaceAll("(?m)^h1\\.\\s+(.*)$", "# $1");
        md = md.replaceAll("(?m)^h2\\.\\s+(.*)$", "## $1");
        md = md.replaceAll("(?m)^h3\\.\\s+(.*)$", "### $1");
        md = md.replaceAll("(?m)^h4\\.\\s+(.*)$", "#### $1");
        md = md.replaceAll("(?m)^h5\\.\\s+(.*)$", "##### $1");
        md = md.replaceAll("(?m)^h6\\.\\s+(.*)$", "###### $1");

        // 8. Subscript and Superscript BEFORE strikethrough/bold to avoid ~ collision
        md = md.replaceAll("\\^([^\\^]+)\\^", "<sup>$1</sup>");
        md = md.replaceAll("~([^~]+)~", "<sub>$1</sub>");

        // 9. Convert Inline Text Formatting
        md = md.replaceAll("(?<=\\s|^|\\()\\*([^\\*\\s][^*]*?[^\\*\\s]|[^*\\s])\\*(?=\\s|$|\\.|,|\\))", "**$1**");
        md = md.replaceAll("(?<=\\s|^|\\()_([^_\\s][^_]*?[^_\\s]|[^_\\s])_(?=\\s|$|\\.|,|\\))", "*$1*");
        md = md.replaceAll("\\{\\{([^\\}]+)\\}\\}", "`$1`");
        md = md.replaceAll("(?<=\\s|^)-([^-\\s~][^~-]*?[^-\\s~]|[^-\\s~])-(?=\\s|$|\\.|,)", "~~$1~~");

        // 10. Convert Hyperlinks
        md = md.replaceAll("\\[([^\\]\\|]+)\\|([^\\]]+)\\]", "[$1]($2)");
        md = md.replaceAll("\\[(https?://[^\\]]+)\\]", "<$1>");

        return restore(md, protectedCode);
    }

    private static String protect(final String text, final Pattern pattern, final List<String> stash) {
        final Matcher matcher = pattern.matcher(text);
        final StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            stash.add(matcher.group());
            matcher.appendReplacement(sb, Matcher.quoteReplacement("\uE000" + (stash.size() - 1) + "\uE001"));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private static String restore(final String text, final List<String> stash) {
        if (stash.isEmpty()) {
            return text;
        }
        String result = text;
        for (int i = stash.size() - 1; i >= 0; i--) {
            result = result.replace("\uE000" + i + "\uE001", stash.get(i));
        }
        return result;
    }

    private static boolean isImageFile(final String filename) {
        if (filename == null || !filename.contains(".")) {
            return false;
        }
        final String extension = filename.substring(filename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        return IMAGE_EXTENSIONS.contains(extension);
    }

    /**
     * Builds the absolute {@code file://} URI prefix for the Confluence
     * attachments directory of {@code sourceFile} (its parent directory joined
     * with {@code <name-without-extension>.attachments}), or an empty string
     * when the source file is unknown. The returned URI always ends with a
     * trailing slash so it can be concatenated directly with an attachment
     * filename.
     */
    private static String attachmentUriFor(Path sourceFile) {
        if (sourceFile == null || sourceFile.getParent() == null) {
            return "";
        }
        String baseName = stripExtension(sourceFile.getFileName().toString());
        Path attachmentsDir = sourceFile.getParent().resolve(baseName + ".attachments");
        String uri = attachmentsDir.toUri().toString();
        return uri.endsWith("/") ? uri : uri + "/";
    }

    private static String stripExtension(final String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }
}