package br.com.aurora.knowledge.adapters.springai;

import br.com.aurora.knowledge.adapters.classpath.ClasspathCorpus;
import br.com.aurora.knowledge.domain.Corpus;
import br.com.aurora.knowledge.domain.CorpusDocument;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.markdown.MarkdownDocumentReader;
import org.springframework.ai.reader.markdown.config.MarkdownDocumentReaderConfig;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.core.io.ClassPathResource;

/**
 * Reads the corpus twice: with the Spring AI readers and the default TokenTextSplitter, and with the ETL of the Aurora.
 * Outside the build (lesson 09-05):
 *
 * <pre>./mvnw -q -ntp -pl knowledge test -Dtest=CorpusReadingCheck -Dsurefire.failIfNoSpecifiedTests=false</pre>
 */
class CorpusReadingCheck {

    // Two lines to look at in each reading: a paragraph break of the conditions and a definition with a ligature.
    private static final List<Pattern> PROBES = List.of(
            Pattern.compile("emitidas a partir de 1º de janeiro de 2026\\.\\s*A Aurora"),
            Pattern.compile("XIX - limite[^\\n]{0,40}"));

    @Test
    void compare() {
        Corpus corpus = ClasspathCorpus.manifest();
        Map<String, byte[]> files = ClasspathCorpus.files();
        List<Document> aurora = CorpusDocuments.of(corpus, files);
        for (CorpusDocument document : corpus.documents()) {
            ClassPathResource file = new ClassPathResource("corpus/" + document.file());
            List<Document> read = document.file().endsWith(".md")
                    ? new MarkdownDocumentReader(file, MarkdownDocumentReaderConfig.defaultConfig()).get()
                    : new PagePdfDocumentReader(file).get();
            List<Document> springAi = new TokenTextSplitter().apply(read);
            List<Document> ours = aurora.stream()
                    .filter(passage ->
                            document.id().equals(passage.getMetadata().get("document_id")))
                    .toList();
            System.out.println("== " + document.id());
            print("Spring AI", springAi);
            print("Aurora", ours);
        }
    }

    private static void print(String name, List<Document> pieces) {
        IntSummaryStatistics sizes =
                pieces.stream().mapToInt(piece -> textOf(piece).length()).summaryStatistics();
        // A piece that does not end a sentence was cut in the middle of one.
        long cut = pieces.stream()
                .map(piece -> textOf(piece).strip())
                .filter(text -> !text.endsWith(".") && !text.endsWith(";") && !text.endsWith(":"))
                .count();
        System.out.printf(
                "   %-9s %3d pieces, %6d characters, the largest %5d, %2d cut mid-sentence%n",
                name, sizes.getCount(), sizes.getSum(), sizes.getMax(), cut);
        for (Pattern probe : PROBES) {
            for (Document piece : pieces) {
                Matcher found = probe.matcher(textOf(piece));
                if (found.find()) {
                    System.out.println("             \"" + found.group().replace("\n", "\\n") + "\"");
                }
            }
        }
    }

    private static String textOf(Document piece) {
        return Objects.requireNonNullElse(piece.getText(), "");
    }
}
