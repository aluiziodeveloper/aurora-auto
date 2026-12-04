package br.com.aurora.assistance;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.adapters.springai.ScriptedChatModel;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/** The model asks the documents of the Aurora through consultDocuments, and the cited answer reaches it (lesson 09-11). */
@SpringBootTest
// The assistant does not answer without the tools of the policy (lesson 12-04).
@Import(TestPolicyServer.class)
class DocumentToolTest {

    static ScriptedChatModel model = script();

    static ScriptedChatModel script() {
        return ScriptedChatModel.of(
                toolCall("consultDocuments", "{\"question\": \"O para-brisa está coberto?\"}"),
                // The cited answer of the knowledge context: one more call to the model, with the passages.
                text("Sim, a troca do para-brisa está coberta [1]."),
                text("Sim, a troca do para-brisa está coberta, pela cláusula 8 das condições gerais."));
    }

    @TestConfiguration
    static class Scripted {

        @Bean
        @Primary
        ChatModel scriptedModel() {
            return new ChatModel() {
                @Override
                public ChatResponse call(Prompt prompt) {
                    return model.call(prompt);
                }

                @Override
                public ChatOptions getOptions() {
                    return model.getOptions();
                }
            };
        }

        // In memory, with the same vector for every text: the search returns the one passage of the Aurora.
        @Bean
        @Primary
        VectorStore passages() {
            EmbeddingModel sameVector = new EmbeddingModel() {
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
            SimpleVectorStore store = SimpleVectorStore.builder(sameVector).build();
            store.add(List.of(Document.builder()
                    .text("## Cláusula 8. Vidros\n8.1. Cobre a troca ou o reparo do para-brisa.")
                    .metadata("title", "Condições gerais")
                    .metadata("version", "2026.1")
                    .metadata("section", "Cláusula 8. Vidros")
                    .metadata("applies_from", "2026-01-01")
                    .metadata("reader", "public")
                    .build()));
            return store;
        }
    }

    @Autowired
    AnswerQuestion answerQuestion;

    @BeforeEach
    void freshScript() {
        model = script();
    }

    @Test
    void theCitedAnswerOfTheDocumentsReachesTheModelWithItsSources() {
        answerQuestion.answer(ConversationId.newOne(), new Question("O para-brisa está coberto?"));

        assertThat(model.prompts()).hasSize(3);
        assertThat(model.prompts().get(1).getSystemMessage().getText())
                .startsWith("Você responde dúvidas de segurados da Aurora Auto");
        assertThat(toolResults(model.prompts().get(2)))
                .containsExactly("{\"answer\":{\"text\":\"Sim, a troca do para-brisa está coberta [1].\","
                        + "\"sources\":[\"Condições gerais, Cláusula 8. Vidros (2026.1, vale a partir de"
                        + " 01/01/2026)\"]}}");
    }

    private static List<String> toolResults(Prompt prompt) {
        return prompt.getInstructions().stream()
                .filter(ToolResponseMessage.class::isInstance)
                .map(ToolResponseMessage.class::cast)
                .flatMap(message -> message.getResponses().stream())
                .map(ToolResponseMessage.ToolResponse::responseData)
                .toList();
    }
}
