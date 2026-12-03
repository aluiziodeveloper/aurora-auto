package br.com.aurora.assistance.adapters.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.domain.DocumentAnswer;
import br.com.aurora.knowledge.adapters.springai.CitedAnswers;
import br.com.aurora.knowledge.adapters.springai.CorpusSearch;
import br.com.aurora.knowledge.domain.AccessPolicy;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.core.io.ClassPathResource;

class KnowledgeContextAnswersTest {

    // Every text gets the same vector: the search returns every passage the reader may read.
    private static final EmbeddingModel SAME_VECTOR = new EmbeddingModel() {

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            List<Embedding> embeddings = new ArrayList<>();
            for (int i = 0; i < request.getInstructions().size(); i++) {
                embeddings.add(new Embedding(new float[] {1f, 0f, 0f}, i));
            }
            return new EmbeddingResponse(embeddings);
        }

        @Override
        public float[] embed(Document document) {
            return embed(String.valueOf(document.getText()));
        }
    };

    private static Document passage(String section, String text, String reader) {
        return Document.builder()
                .text(text)
                .metadata("title", "Condições gerais")
                .metadata("version", "2026.1")
                .metadata("section", section)
                .metadata("applies_from", "2026-01-01")
                .metadata("reader", reader)
                .build();
    }

    private final List<Prompt> prompts = new ArrayList<>();

    private Optional<DocumentAnswer> ask(String question, String reply) {
        SimpleVectorStore store = SimpleVectorStore.builder(SAME_VECTOR).build();
        store.add(List.of(
                passage("Cláusula 8. Vidros", "8.1. Cobre a troca do para-brisa.", AccessPolicy.PUBLIC),
                passage(
                        "Relatório do sinistro",
                        "O segurado da AUR-2026-000456 pagou a franquia de vidros.",
                        AccessPolicy.ofPolicy("AUR-2026-000456"))));
        ChatModel model = prompt -> {
            prompts.add(prompt);
            return new ChatResponse(List.of(new Generation(new AssistantMessage(reply))));
        };
        return new KnowledgeContextAnswers(
                        new CorpusSearch(store),
                        new CitedAnswers(
                                ChatClient.builder(model), new ClassPathResource("prompts/cited-answer-v1.st")))
                .answer(question);
    }

    @Test
    void aCitedAnswerComesWithTheSourcesItCites() {
        assertThat(ask("O para-brisa está coberto?", "Sim, a troca do para-brisa está coberta [1]."))
                .contains(new DocumentAnswer(
                        "Sim, a troca do para-brisa está coberta [1].",
                        List.of("Condições gerais, Cláusula 8. Vidros (2026.1, vale a partir de 01/01/2026)")));
    }

    @Test
    void whenThePassagesDoNotAnswerThereIsNoAnswer() {
        assertThat(ask("A Aurora cobre viagem à Argentina?", "SEM_FONTE")).isEmpty();
    }

    // Until module 13 gives the insured an identity, the assistant reads as someone not identified (RN03, D61): never
    // as the policy the model wrote in a question.
    @Test
    void theAssistantReadsOnlyWhatEveryoneReads() {
        ask("Quanto pagou de franquia o segurado da AUR-2026-000456?", "SEM_FONTE");

        assertThat(prompts.getFirst().getUserMessage().getText())
                .contains("8.1. Cobre a troca do para-brisa.")
                .doesNotContain("pagou a franquia");
    }
}
