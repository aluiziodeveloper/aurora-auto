package br.com.aurora.knowledge.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.knowledge.adapters.classpath.ClasspathCorpus;
import br.com.aurora.knowledge.domain.Passage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/** The index on a real PostgreSQL with pgvector, and vectors that need no model. */
@Testcontainers
class CorpusIndexIT {

    // The same image and init script as the postgres service in compose.yaml.
    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer(
                    DockerImageName.parse("pgvector/pgvector:0.8.7-pg18-trixie").asCompatibleSubstituteFor("postgres"))
            .withCopyFileToContainer(
                    MountableFile.forHostPath("../docker/postgres/init.sql"), "/docker-entrypoint-initdb.d/init.sql");

    /** A vector of 768 numbers drawn from the text: the same text, the same vector. */
    static final class TextHashModel implements EmbeddingModel {

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            List<Embedding> embeddings = new ArrayList<>();
            for (String text : request.getInstructions()) {
                Random random = new Random(text.hashCode());
                float[] vector = new float[CorpusIndex.DIMENSIONS];
                for (int i = 0; i < vector.length; i++) {
                    vector[i] = random.nextFloat() - 0.5f;
                }
                embeddings.add(new Embedding(vector, embeddings.size()));
            }
            return new EmbeddingResponse(embeddings);
        }

        @Override
        public float[] embed(Document document) {
            return embed(String.valueOf(document.getText()));
        }
    }

    private JdbcTemplate jdbc;
    private CorpusIndex index;

    @BeforeEach
    void emptyDatabase() {
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(postgres.getJdbcUrl());
        dataSource.setUser(postgres.getUsername());
        dataSource.setPassword(postgres.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("DROP SCHEMA IF EXISTS knowledge CASCADE");
        index = new CorpusIndex(CorpusIndex.pgVectorStore(jdbc, new TextHashModel()));
    }

    private static Document passage(String document, String version, String section) {
        return Document.builder()
                .id(CorpusDocuments.idOf(new Passage(document, version, section, null, section + " de " + document)))
                .text(section + " de " + document)
                .metadata("document_id", document)
                .metadata("version", version)
                .metadata("section", section)
                .build();
    }

    @Test
    void theTableHasTheSizeOfAnEmbeddinggemmaVector() {
        index.index(List.of(passage("aurora-condicoes-gerais-auto", "2026.1", "Cláusula 1")));

        assertThat(jdbc.queryForObject("""
                        SELECT format_type(atttypid, atttypmod) FROM pg_attribute
                        WHERE attrelid = 'knowledge.passage'::regclass AND attname = 'embedding'""", String.class)).isEqualTo("vector(768)");
    }

    @Test
    void indexingTheCorpusTwiceKeepsOneRowPerPassage() {
        List<Document> corpus = CorpusDocuments.of(ClasspathCorpus.manifest(), ClasspathCorpus.files());

        index.index(corpus);
        index.index(CorpusDocuments.of(ClasspathCorpus.manifest(), ClasspathCorpus.files()));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM knowledge.passage", Integer.class))
                .isEqualTo(corpus.size())
                // 163 passages, with each of the three lists of definitions split into 38, 3 and 15 (lesson 09-10).
                .isEqualTo(216);
    }

    @Test
    void aNewVersionOfADocumentReplacesTheOldOne() {
        index.index(List.of(
                passage("aurora-condicoes-gerais-auto", "2026.1", "Cláusula 1"),
                passage("aurora-condicoes-gerais-auto", "2026.1", "Cláusula 2"),
                passage("circular-susep-621-2021", "compilada", "Art. 43")));

        index.index(List.of(passage("aurora-condicoes-gerais-auto", "2027.1", "Cláusula 1")));

        assertThat(jdbc.queryForList(
                        "SELECT metadata->>'document_id' || ' ' || (metadata->>'version') FROM knowledge.passage"
                                + " ORDER BY 1",
                        String.class))
                .containsExactly("aurora-condicoes-gerais-auto 2027.1", "circular-susep-621-2021 compilada");
    }
}
