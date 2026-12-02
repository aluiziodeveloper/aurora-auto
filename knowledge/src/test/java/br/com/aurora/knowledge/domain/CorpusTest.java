package br.com.aurora.knowledge.domain;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CorpusTest {

    private static final byte[] CONDITIONS = "Cláusula 15. Perda total: 75% do valor de referência.".getBytes(UTF_8);

    private static CorpusDocument conditions(byte[] content) {
        return new CorpusDocument(
                "aurora-conditions",
                "Condições gerais",
                "Aurora Auto",
                "2026.1",
                LocalDate.of(2026, 1, 1),
                "aurora/conditions.md",
                null,
                LocalDate.of(2026, 12, 2),
                Corpus.sha256(content));
    }

    @Test
    void theFolderTheManifestDeclaresHasNoProblem() {
        Corpus corpus = new Corpus(List.of(conditions(CONDITIONS)));

        assertThat(corpus.problems(Map.of("aurora/conditions.md", CONDITIONS))).isEmpty();
    }

    @Test
    void aFileTheManifestDoesNotListIsAProblem() {
        Corpus corpus = new Corpus(List.of(conditions(CONDITIONS)));

        assertThat(corpus.problems(Map.of(
                        "aurora/conditions.md",
                        CONDITIONS,
                        "claims/adjuster-report-123.md",
                        "Parecer da regulação".getBytes(UTF_8))))
                .containsExactly("not declared: claims/adjuster-report-123.md;"
                        + " only what corpus.json lists enters the corpus");
    }

    @Test
    void aDeclaredFileThatIsNotThereIsAProblem() {
        Corpus corpus = new Corpus(List.of(conditions(CONDITIONS)));

        assertThat(corpus.problems(Map.of())).containsExactly("missing: aurora/conditions.md (aurora-conditions)");
    }

    @Test
    void aTextChangedUnderTheSameVersionIsAProblem() {
        Corpus corpus = new Corpus(List.of(conditions(CONDITIONS)));
        byte[] edited = "Cláusula 15. Perda total: 80% do valor de referência.".getBytes(UTF_8);

        assertThat(corpus.problems(Map.of("aurora/conditions.md", edited)))
                .singleElement()
                .asString()
                .startsWith("changed: aurora/conditions.md has sha256 " + Corpus.sha256(edited))
                .endsWith("(aurora-conditions 2026.1); a new text is a new version");
    }

    @Test
    void twoDocumentsDoNotShareAnId() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Corpus(List.of(conditions(CONDITIONS), conditions(CONDITIONS))))
                .withMessage("two documents with the id aurora-conditions");
    }
}
