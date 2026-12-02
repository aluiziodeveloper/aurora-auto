package br.com.aurora.knowledge.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** Splits a corpus document where the document itself is split: a regulation at each article, the conditions at each clause. */
public final class Passages {

    static final String PREAMBLE = "preâmbulo";

    private static final Pattern ARTICLE = Pattern.compile("^Art\\.\\s*(\\d+)(?:º|°|o)?(-[A-Z])?\\.?(?:\\s|$)");
    // Repeated on every page of a SUSEP circular: "Continuação da Circular Susep nº 621, de 12 de fevereiro de 2021."
    private static final Pattern CONTINUATION = Pattern.compile("^Continuação d[aoe] .+");
    private static final Pattern PAGE_NUMBER = Pattern.compile("^\\d+$");
    private static final Pattern CLAUSE = Pattern.compile("^## (.+)$");

    private Passages() {}

    /** A regulation read page by page: one passage per article, without the header and the number of each page. */
    public static List<Passage> byArticle(CorpusDocument document, List<Page> pages) {
        List<Passage> passages = new ArrayList<>();
        String section = PREAMBLE;
        int sectionPage = pages.isEmpty() ? 1 : pages.getFirst().number();
        List<String> lines = new ArrayList<>();
        for (Page page : pages) {
            for (String raw : page.text().lines().toList()) {
                String line = raw.strip();
                if (line.isEmpty()
                        || CONTINUATION.matcher(line).matches()
                        || PAGE_NUMBER.matcher(line).matches()) {
                    continue;
                }
                Matcher article = ARTICLE.matcher(line);
                if (!article.find()) {
                    lines.add(line);
                    continue;
                }
                // Lines without final punctuation right above an article are its headings ("CAPÍTULO II", "Franquias").
                List<String> heading = new ArrayList<>();
                // An article line is never a heading, even a revoked one: "Art. 18. (Revogado pela Circular …)".
                while (!lines.isEmpty()
                        && !endsASentence(lines.getLast())
                        && !ARTICLE.matcher(lines.getLast()).find()) {
                    heading.addFirst(lines.removeLast());
                }
                add(passages, document, section, sectionPage, lines);
                section = "Art. " + article.group(1) + (article.group(2) == null ? "" : article.group(2));
                sectionPage = page.number();
                lines = new ArrayList<>(heading);
                lines.add(line);
            }
        }
        add(passages, document, section, sectionPage, lines);
        return passages;
    }

    /** The Aurora conditions, in Markdown: one passage per clause, the "## " heading included. */
    public static List<Passage> byClause(CorpusDocument document, String markdown) {
        List<Passage> passages = new ArrayList<>();
        String section = PREAMBLE;
        List<String> lines = new ArrayList<>();
        for (String raw : markdown.lines().toList()) {
            String line = raw.stripTrailing();
            Matcher clause = CLAUSE.matcher(line);
            if (clause.matches()) {
                add(passages, document, section, null, lines);
                section = clause.group(1).strip();
                lines = new ArrayList<>();
            }
            lines.add(line);
        }
        add(passages, document, section, null, lines);
        return passages;
    }

    private static boolean endsASentence(String line) {
        return line.endsWith(".") || line.endsWith(";") || line.endsWith(":") || line.endsWith(",");
    }

    private static void add(
            List<Passage> passages,
            CorpusDocument document,
            String section,
            @Nullable Integer page,
            List<String> lines) {
        String text = String.join("\n", lines).strip();
        if (!text.isEmpty()) {
            passages.add(new Passage(document.id(), document.version(), section, page, text));
        }
    }
}
