package br.com.aurora.knowledge.adapters.springai;

import br.com.aurora.knowledge.adapters.classpath.ClasspathCorpus;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.ai.document.Document;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaEmbeddingOptions;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/**
 * Indexes the corpus with the embeddinggemma of the Compose Ollama and asks it four questions. Outside the build
 * (lesson 09-06):
 *
 * <pre>./mvnw -q -ntp -pl knowledge test -Dtest=CorpusSearchCheck -Dsurefire.failIfNoSpecifiedTests=false</pre>
 */
@Testcontainers
class CorpusSearchCheck {

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer(
                    DockerImageName.parse("pgvector/pgvector:0.8.7-pg18-trixie").asCompatibleSubstituteFor("postgres"))
            .withCopyFileToContainer(
                    MountableFile.forHostPath("../docker/postgres/init.sql"), "/docker-entrypoint-initdb.d/init.sql");

    private static final List<String> QUESTIONS = List.of(
            "O seguro paga o para-brisa trincado?",
            "Em quantos dias a seguradora tem que pagar a indenização?",
            "O que é limite máximo de garantia?",
            "Quem escolhe a oficina do conserto?");

    @Test
    void search() {
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(postgres.getJdbcUrl());
        dataSource.setUser(postgres.getUsername());
        dataSource.setPassword(postgres.getPassword());
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        OllamaEmbeddingModel model = OllamaEmbeddingModel.builder()
                .ollamaApi(OllamaApi.builder().baseUrl("http://ollama:11434").build())
                .options(
                        OllamaEmbeddingOptions.builder().model("embeddinggemma").build())
                .build();
        PgVectorStore store = CorpusIndex.pgVectorStore(jdbc, model);
        List<Document> corpus = CorpusDocuments.of(ClasspathCorpus.manifest(), ClasspathCorpus.files());

        long start = System.nanoTime();
        new CorpusIndex(store).index(corpus);
        System.out.printf(
                "indexed %d passages in %.1f s; rows: %d%n",
                corpus.size(),
                (System.nanoTime() - start) / 1e9,
                jdbc.queryForObject("SELECT count(*) FROM knowledge.passage", Integer.class));

        for (String question : QUESTIONS) {
            print(
                    question,
                    store,
                    SearchRequest.builder().query(question).topK(3).build());
        }
        print(
                QUESTIONS.get(1) + " [only the Aurora conditions]",
                store,
                SearchRequest.builder()
                        .query(QUESTIONS.get(1))
                        .topK(3)
                        .filterExpression("document_id == 'aurora-condicoes-gerais-auto'")
                        .build());

        // The definitions of the 496 were one passage of 6,137 characters, 6th for this question (lesson 09-06). Since
        // lesson 09-10 each definition is a passage: where does the question find its own?
        List<Document> all = store.similaritySearch(SearchRequest.builder()
                .query(QUESTIONS.get(2))
                .topK(corpus.size())
                .build());
        for (int i = 0; i < all.size(); i++) {
            Document passage = all.get(i);
            if ("resolucao-cnsp-496-2026".equals(passage.getMetadata().get("document_id"))
                    && "Art. 4, XIX".equals(passage.getMetadata().get("section"))) {
                System.out.printf(
                        "%n%s%n   the definition in the 496 (Art. 4, XIX) comes in position %d, %.3f%n",
                        QUESTIONS.get(2), i + 1, passage.getScore());
            }
        }
    }

    private static void print(String question, PgVectorStore store, SearchRequest request) {
        long start = System.nanoTime();
        List<Document> found = store.similaritySearch(request);
        System.out.printf("%n%s (%d ms)%n", question, (System.nanoTime() - start) / 1_000_000);
        for (Document passage : found) {
            System.out.printf(
                    "   %.3f  %s, %s%n",
                    passage.getScore(),
                    passage.getMetadata().get("document_id"),
                    passage.getMetadata().get("section"));
        }
    }
}
