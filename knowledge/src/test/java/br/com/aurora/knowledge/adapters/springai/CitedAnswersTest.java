package br.com.aurora.knowledge.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.knowledge.domain.Answer;
import br.com.aurora.knowledge.domain.Citation;
import java.net.URI;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.core.io.ClassPathResource;

class CitedAnswersTest {

    private static final Document GLASS = Document.builder()
            .text("## Cláusula 8. Vidros\n8.1. Cobre a troca ou o reparo do para-brisa.")
            .metadata("title", "Condições gerais")
            .metadata("version", "2026.1")
            .metadata("section", "Cláusula 8. Vidros")
            .metadata(CorpusDocuments.APPLIES_FROM, "2026-01-01")
            .build();
    private static final Document PAYMENT = Document.builder()
            .text("Art. 29. O pagamento da indenização deverá ocorrer em até 30 dias.")
            .metadata("title", "Resolução CNSP nº 496")
            .metadata("version", "versão original")
            .metadata("section", "Art. 29")
            .metadata("page", 9)
            .metadata("source", "https://www2.susep.gov.br/safe/scripts/bnweb/bnmapi.exe?router=upload/33901")
            .metadata(CorpusDocuments.APPLIES_FROM, "2027-01-05")
            .build();

    private final List<Prompt> prompts = new ArrayList<>();

    private Answer ask(List<Document> passages, String reply) {
        return ask("O para-brisa está coberto?", passages, reply);
    }

    private Answer ask(String question, List<Document> passages, String reply) {
        ChatModel model = prompt -> {
            prompts.add(prompt);
            return new ChatResponse(List.of(new Generation(new AssistantMessage(reply))));
        };
        return new CitedAnswers(ChatClient.builder(model), new ClassPathResource("prompts/cited-answer-v1.st"))
                .answer(question, passages);
    }

    @Test
    void thePassagesGoNumberedWithWhereTheyComeFromAndFromWhenTheyApply() {
        ask(List.of(GLASS, PAYMENT), "Sim [1].");

        Prompt prompt = prompts.getFirst();
        assertThat(prompt.getSystemMessage().getText()).startsWith("Você responde dúvidas de segurados da Aurora Auto");
        assertThat(prompt.getUserMessage().getText()).isEqualTo("""
                Trechos:

                [1] Condições gerais, Cláusula 8. Vidros (2026.1, vale a partir de 01/01/2026)
                ## Cláusula 8. Vidros
                8.1. Cobre a troca ou o reparo do para-brisa.

                [2] Resolução CNSP nº 496, Art. 29, p. 9 (versão original, vale a partir de 05/01/2027)
                Art. 29. O pagamento da indenização deverá ocorrer em até 30 dias.

                Pergunta: O para-brisa está coberto?""");
    }

    @Test
    void theAnswerComesWithTheCitationsOfThePassagesItCites() {
        assertThat(ask(List.of(GLASS, PAYMENT), "Paga em até 30 dias [2]."))
                .isEqualTo(new Answer.Cited(
                        "Paga em até 30 dias [2].",
                        List.of(new Citation(
                                "Resolução CNSP nº 496",
                                "versão original",
                                "Art. 29",
                                9,
                                URI.create(
                                        "https://www2.susep.gov.br/safe/scripts/bnweb/bnmapi.exe?router=upload/33901"),
                                LocalDate.of(2027, 1, 5)))));
    }

    @Test
    void withoutPassagesTheModelIsNotAsked() {
        // Asked with nothing to cite, the model answers from what it learned, and nobody can check it.
        assertThat(ask(List.of(), "Sim, está coberto.")).isEqualTo(new Answer.NoSource("no passage was found"));
        assertThat(prompts).isEmpty();
    }

    @Test
    void thePersonalDataOfTheQuestionDoesNotReachTheModel() {
        ask("Meu CPF é 123.456.789-09 e a placa BRA2E19. O para-brisa está coberto?", List.of(GLASS), "Sim [1].");

        assertThat(prompts.getFirst().getUserMessage().getText())
                .endsWith("Pergunta: Meu CPF é [CPF] e a placa [placa]. O para-brisa está coberto?");
    }
}
