package br.com.aurora.knowledge.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.knowledge.domain.AccessPolicy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;

/** RN04 in the index: what it keeps, and what the embedding model reads. */
class CorpusIndexTest {

    // Fictitious, as the report of lesson 09-01.
    private static final String REPORT =
            "Parecer do sinistro SIN-2026-000398. Segurada Marina Duarte, CPF 123.456.789-09,"
                    + " telefone (11) 98765-4321, placa QRS4T56. Para-brisa trincado; franquia de vidros de R$ 400,00.";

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
    void theIndexKeepsNoPersonalDataAndTheModelReadsNone() {
        SimpleVectorStore store = SimpleVectorStore.builder(model).build();
        Document report = Document.builder()
                .id("8f1f5c3e-0000-4000-8000-000000000398")
                .text(REPORT)
                .metadata("document_id", "parecer-sin-2026-000398")
                .metadata("version", "1")
                .metadata(CorpusDocuments.READER, AccessPolicy.ofPolicy("AUR-2026-000456"))
                .build();

        new CorpusIndex(store).index(List.of(report));

        assertThat(store.similaritySearch(
                        SearchRequest.builder().query("para-brisa").topK(1).build()))
                .singleElement()
                .extracting(Document::getText)
                .isEqualTo(
                        "Parecer do sinistro SIN-2026-000398. Segurada Marina Duarte, CPF [CPF], telefone [telefone],"
                                + " placa [placa]. Para-brisa trincado; franquia de vidros de R$ 400,00.");
        assertThat(String.join("\n", embedded)).doesNotContain("123.456.789-09", "98765-4321", "QRS4T56");
    }
}
