package br.com.aurora.knowledge.domain;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class CorpusDocumentTest {

    private static final String SHA256 = "a".repeat(64);

    private static CorpusDocument withFileAndHash(String file, String sha256) {
        return new CorpusDocument(
                "aurora-conditions",
                "Condições gerais",
                "Aurora Auto",
                "2026.1",
                LocalDate.of(2026, 1, 1),
                file,
                null,
                LocalDate.of(2026, 12, 2),
                sha256);
    }

    @Test
    void theFileStaysInsideTheCorpusFolder() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> withFileAndHash("../../application.properties", SHA256))
                .withMessage("the file is a path inside the corpus folder: ../../application.properties");
    }

    @Test
    void theHashIsASha256() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> withFileAndHash("aurora/conditions.md", "abc"))
                .withMessage("the sha256 has 64 lowercase hexadecimal digits: aurora-conditions");
    }
}
