package br.com.aurora.knowledge.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingOptions;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.embedding.TokenCountBatchingStrategy;

class PrefixedEmbeddingModelTest {

    /** Records the texts it was asked to embed, and answers a vector of one number per text. */
    static final class RecordingModel implements EmbeddingModel {

        final List<String> texts = new ArrayList<>();

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            List<Embedding> embeddings = new ArrayList<>();
            for (String text : request.getInstructions()) {
                texts.add(text);
                embeddings.add(new Embedding(new float[] {text.length()}, embeddings.size()));
            }
            return new EmbeddingResponse(embeddings);
        }

        @Override
        public float[] embed(Document document) {
            throw new UnsupportedOperationException("the vector store embeds documents in batches");
        }
    }

    private final RecordingModel model = new RecordingModel();
    private final EmbeddingModel prefixed = PrefixedEmbeddingModel.embeddingGemma(model);

    @Test
    void aQuestionGetsTheQueryPrefix() {
        prefixed.embed("O seguro paga o para-brisa?");

        assertThat(model.texts).containsExactly("task: search result | query: O seguro paga o para-brisa?");
    }

    @Test
    void aPassageGetsTheDocumentPrefix() {
        Document clause = Document.builder()
                .text("Cláusula 8. Vidros.")
                .metadata("title", "Condições gerais")
                .build();

        prefixed.embed(List.of(clause), EmbeddingOptions.builder().build(), new TokenCountBatchingStrategy());

        assertThat(model.texts).containsExactly("title: none | text: Cláusula 8. Vidros.");
    }

    @Test
    void theStoredTextKeepsNoPrefix() {
        Document clause = Document.builder().text("Cláusula 8. Vidros.").build();

        prefixed.embed(List.of(clause), EmbeddingOptions.builder().build(), new TokenCountBatchingStrategy());

        @Nullable String stored = clause.getText();
        assertThat(stored).isEqualTo("Cláusula 8. Vidros.");
    }
}
