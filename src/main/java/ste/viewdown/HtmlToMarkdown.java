package ste.viewdown;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

/**
 * Converts an HTML fragment, as rendered by the document view, back to
 * Markdown. The result is a normalised rendering of the fragment, not the
 * original source: marker styles, table alignment, reference links and raw
 * HTML are not reproduced.
 */
final class HtmlToMarkdown {

    private static final Set<String> BLOCKS = Set.of("p", "h1", "h2", "h3", "h4", "h5", "h6", "ul", "ol", "li", "pre",
            "blockquote", "table", "thead", "tbody", "tr", "hr", "div", "section", "article", "header", "footer",
            "nav", "aside", "figure", "dl", "dt", "dd", "details", "summary");
    private static final Pattern BACKTICKS = Pattern.compile("`+");

    private HtmlToMarkdown() {
    }

    static String convert(String html) {
        return blocks(Jsoup.parseBodyFragment(html == null ? "" : html).body(), "\n\n");
    }

    private static String blocks(Node parent, String separator) {
        List<String> parts = new ArrayList<>();
        StringBuilder inline = new StringBuilder();
        for (Node child : parent.childNodes()) {
            if (child instanceof Element element && BLOCKS.contains(element.normalName())) {
                flush(inline, parts);
                String block = block(element);
                if (!block.isEmpty()) {
                    parts.add(block);
                }
            } else {
                inline.append(inline(child));
            }
        }
        flush(inline, parts);
        return String.join(separator, parts);
    }

    private static void flush(StringBuilder inline, List<String> parts) {
        String text = inline.toString().strip();
        if (!text.isEmpty()) {
            parts.add(text);
        }
        inline.setLength(0);
    }

    private static String block(Element element) {
        if (element.hasAttr("data-mermaid-source")) {
            return fence(element.attr("data-mermaid-source"), "mermaid");
        }
        String tag = element.normalName();
        if (tag.matches("h[1-6]")) {
            return "#".repeat(tag.charAt(1) - '0') + " " + inlineChildren(element).strip();
        }
        return switch (tag) {
            case "p" -> inlineChildren(element).strip();
            case "ul", "ol" -> list(element);
            case "pre" -> codeBlock(element);
            case "blockquote" -> quote(element);
            case "table" -> table(element);
            case "hr" -> "---";
            default -> blocks(element, "\n\n");
        };
    }

    private static String list(Element list) {
        boolean ordered = list.normalName().equals("ol");
        List<String> items = new ArrayList<>();
        int number = 1;
        for (Element item : list.children()) {
            if (!item.normalName().equals("li")) {
                continue;
            }
            String marker = ordered ? number++ + ". " : "- ";
            String content = blocks(item, "\n");
            items.add(marker + content.replace("\n", "\n" + " ".repeat(marker.length())));
        }
        return String.join("\n", items);
    }

    private static String codeBlock(Element pre) {
        Element code = pre.selectFirst("code");
        String language = "";
        if (code != null) {
            for (String className : code.classNames()) {
                if (className.startsWith("language-")) {
                    language = className.substring("language-".length());
                }
            }
        }
        return fence((code == null ? pre : code).wholeText(), language);
    }

    private static String fence(String text, String language) {
        int longestRun = 0;
        Matcher matcher = BACKTICKS.matcher(text);
        while (matcher.find()) {
            longestRun = Math.max(longestRun, matcher.group().length());
        }
        String fence = "`".repeat(Math.max(3, longestRun + 1));
        return fence + language + "\n" + text.replaceAll("\n+$", "") + "\n" + fence;
    }

    private static String quote(Element quote) {
        return blocks(quote, "\n\n").lines()
                .map(line -> line.isEmpty() ? ">" : "> " + line)
                .reduce((a, b) -> a + "\n" + b).orElse("");
    }

    private static String table(Element table) {
        List<String> rows = new ArrayList<>();
        for (Element row : table.select("tr")) {
            List<String> cells = row.children().stream()
                    .filter(cell -> cell.normalName().equals("th") || cell.normalName().equals("td"))
                    .map(cell -> inlineChildren(cell).strip().replace("|", "\\|").replace("\n", " "))
                    .toList();
            rows.add("| " + String.join(" | ", cells) + " |");
            if (rows.size() == 1) {
                rows.add("| " + String.join(" | ", cells.stream().map(cell -> "---").toList()) + " |");
            }
        }
        return String.join("\n", rows);
    }

    private static String inlineChildren(Element element) {
        StringBuilder result = new StringBuilder();
        element.childNodes().forEach(child -> result.append(inline(child)));
        return result.toString();
    }

    private static String inline(Node node) {
        if (node instanceof TextNode text) {
            return text.getWholeText().replaceAll("\\s+", " ");
        }
        if (!(node instanceof Element element)) {
            return "";
        }
        return switch (element.normalName()) {
            case "strong", "b" -> wrap("**", inlineChildren(element));
            case "em", "i" -> wrap("*", inlineChildren(element));
            case "del", "s", "strike" -> wrap("~~", inlineChildren(element));
            case "code" -> wrap("`", element.wholeText());
            case "a" -> link(element);
            case "img" -> "![" + element.attr("alt") + "](" + element.attr("src") + ")";
            case "br" -> "  \n";
            case "input" -> element.attr("type").equals("checkbox") ? (element.hasAttr("checked") ? "[x]" : "[ ]") : "";
            case "svg", "script", "style" -> "";
            default -> BLOCKS.contains(element.normalName()) ? block(element) : inlineChildren(element);
        };
    }

    private static String link(Element link) {
        String text = inlineChildren(link);
        String href = link.attr("href");
        return href.isEmpty() || text.isBlank() ? text : "[" + text.strip() + "](" + href + ")";
    }

    /** Wraps the text in markers, keeping its surrounding whitespace outside them. */
    private static String wrap(String marker, String text) {
        String stripped = text.strip();
        if (stripped.isEmpty()) {
            return text;
        }
        int start = text.indexOf(stripped);
        return text.substring(0, start) + marker + stripped + marker + text.substring(start + stripped.length());
    }
}
