package br.com.aurora.assistance.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.domain.DocumentAnswer;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DocumentToolsTest {

    private static final DocumentAnswer GLASS = new DocumentAnswer(
            "A cobertura de vidros inclui o para-brisa [1].",
            List.of("Condições gerais, Cláusula 8. Vidros (2026.1, vale a partir de 01/01/2026)"));

    @Test
    void whatTheDocumentsSayComesAsAnAnswerWithItsSources() {
        DocumentTools tools = new DocumentTools(question -> Optional.of(GLASS));

        assertThat(tools.consultDocuments("A cobertura de vidros inclui o para-brisa?"))
                .isEqualTo(new ToolResult.Answer<>(GLASS));
    }

    // Without it, the model answers from what it learned, which is what INC-09 was about (lesson 09-01).
    @Test
    void whenTheDocumentsDoNotAnswerTheModelIsToldNotToAnswerFromOutsideThem() {
        DocumentTools tools = new DocumentTools(question -> Optional.empty());

        assertThat(tools.consultDocuments("A Aurora cobre viagem à Argentina?"))
                .isEqualTo(new ToolResult.Problem<>(
                        "Os documentos da Aurora não respondem a essa dúvida.",
                        "Não responda com o que você sabe de fora deles. Diga que um atendente da Aurora vai"
                                + " confirmar."));
    }
}
