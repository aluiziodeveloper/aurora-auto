package br.com.aurora.knowledge.adapters.springai;

import br.com.aurora.shared.domain.PersonalDataMask;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore.PgDistanceType;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore.PgIndexType;
import org.springframework.jdbc.core.JdbcTemplate;

/** The passages of the corpus in PostgreSQL, through the Spring AI PgVectorStore. */
public final class CorpusIndex {

    /** The size of an embeddinggemma vector (D57). */
    public static final int DIMENSIONS = 768;

    private final VectorStore store;

    public CorpusIndex(VectorStore store) {
        this.store = store;
    }

    /**
     * The table knowledge.passage, with the prefixes of D57 and without a vector index: the search is exact (D60).
     *
     * @param model the embeddinggemma model; the prefixes are added here
     */
    public static PgVectorStore pgVectorStore(JdbcTemplate jdbc, EmbeddingModel model) {
        PgVectorStore store = table(jdbc, model).initializeSchema(true).build();
        // Spring calls it for a bean; outside a context, the table is created here.
        store.afterPropertiesSet();
        return store;
    }

    /**
     * The same table, for who only searches it, like the assistant (lesson 09-11): nothing is created, and nothing
     * touches the database until the first search.
     */
    public static PgVectorStore searchOnly(JdbcTemplate jdbc, EmbeddingModel model) {
        return table(jdbc, model).initializeSchema(false).build();
    }

    private static PgVectorStore.PgVectorStoreBuilder table(JdbcTemplate jdbc, EmbeddingModel model) {
        return PgVectorStore.builder(jdbc, PrefixedEmbeddingModel.embeddingGemma(model))
                .schemaName("knowledge")
                .vectorTableName("passage")
                .dimensions(DIMENSIONS)
                .distanceType(PgDistanceType.COSINE_DISTANCE)
                .indexType(PgIndexType.NONE);
    }

    /**
     * Stores the passages. A passage with the same id is replaced; the passages of an older version of the same
     * document go away, so a question never finds two versions of one clause. Nothing personal is kept, and the
     * embedding model reads nothing personal (RN04): each passage is redacted before both.
     */
    public void index(List<Document> passages) {
        store.add(passages.stream().map(CorpusIndex::redacted).toList());
        Map<String, String> versions = new LinkedHashMap<>();
        for (Document passage : passages) {
            versions.put(
                    String.valueOf(passage.getMetadata().get("document_id")),
                    String.valueOf(passage.getMetadata().get("version")));
        }
        FilterExpressionBuilder filter = new FilterExpressionBuilder();
        versions.forEach((document, version) -> store.delete(
                Objects.requireNonNull(filter.and(filter.eq("document_id", document), filter.ne("version", version))
                        .build())));
    }

    // The id and the metadata stay; the corpus passes unchanged (lesson 09-09).
    private static Document redacted(Document passage) {
        return passage.mutate()
                .text(PersonalDataMask.redact(Objects.requireNonNullElse(passage.getText(), "")))
                .build();
    }
}
