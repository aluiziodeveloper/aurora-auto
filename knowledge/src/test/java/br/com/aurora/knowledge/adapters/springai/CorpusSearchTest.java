package br.com.aurora.knowledge.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.knowledge.domain.Reader;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.vectorstore.SimpleVectorStore;

/** RN04 in the search: the question is embedded too. */
class CorpusSearchTest {

    /** Writes down every text it is asked to embed; the vector is the same for all of them. */
    private final List<String> embedded = new ArrayList<>();

    private final EmbeddingModel model = new EmbeddingModel() {

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            List<Embedding> embeddings = new ArrayList<>();
            for (String text : request.getInstructions()) {
                embedded.add(text);
                embeddings.add(new Embedding(new float[] {1f, 0f, 0f}, embeddings.size()));
            }
            return new EmbeddingResponse(embeddings);
        }

        @Override
        public float[] embed(Document document) {
            return embed(String.valueOf(document.getText()));
        }
    };

    @Test
    void thePersonalDataOfTheQuestionDoesNotReachTheEmbeddingModel() {
        new CorpusSearch(SimpleVectorStore.builder(model).build())
                .search(
                        Reader.policyholder("AUR-2026-000456"),
                        "Meu CPF é 123.456.789-09, meu telefone (11) 98765-4321. O para-brisa está coberto?",
                        4);

        // The store also embeds "Test String", to learn the size of the vectors.
        assertThat(embedded)
                .contains("Meu CPF é [CPF], meu telefone [telefone]. O para-brisa está coberto?")
                .noneMatch(text -> text.contains("123.456.789-09") || text.contains("98765-4321"));
    }
}
