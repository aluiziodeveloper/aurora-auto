package br.com.aurora.knowledge.adapters.springai;

import br.com.aurora.knowledge.adapters.classpath.ClasspathCorpus;
import br.com.aurora.knowledge.domain.PassageRef;
import br.com.aurora.knowledge.domain.Reader;
import br.com.aurora.knowledge.domain.Recall;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.ai.document.Document;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaEmbeddingOptions;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/**
 * The recall of the search of the Aurora, with the embeddinggemma of the Compose Ollama, on the questions of
 * {@code retrieval/questions.json}: at 1, at 4 (the passages the answer gets, lesson 09-08) and at 10, and where the
 * expected passages came when they did not reach the answer. Outside the build (lesson 09-10):
 *
 * <pre>./mvnw -q -ntp -pl knowledge test -Dtest=RetrievalCheck -Dsurefire.failIfNoSpecifiedTests=false</pre>
 */
@Testcontainers
class RetrievalCheck {

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer(
                    DockerImageName.parse("pgvector/pgvector:0.8.7-pg18-trixie").asCompatibleSubstituteFor("postgres"))
            .withCopyFileToContainer(
                    MountableFile.forHostPath("../docker/postgres/init.sql"), "/docker-entrypoint-initdb.d/init.sql");

    /** The passages the answer gets (CitedAnswers, lesson 09-08). */
    private static final int ANSWER_K = 4;

    private static final int DEPTH = 10;

    @Test
    void measure() {
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(postgres.getJdbcUrl());
        dataSource.setUser(postgres.getUsername());
        dataSource.setPassword(postgres.getPassword());
        OllamaEmbeddingModel model = OllamaEmbeddingModel.builder()
                .ollamaApi(OllamaApi.builder().baseUrl("http://ollama:11434").build())
                .options(
                        OllamaEmbeddingOptions.builder().model("embeddinggemma").build())
                .build();
        PgVectorStore store = CorpusIndex.pgVectorStore(new JdbcTemplate(dataSource), model);
        List<Document> corpus = CorpusDocuments.of(ClasspathCorpus.manifest(), ClasspathCorpus.files());
        new CorpusIndex(store).index(corpus);
        CorpusSearch search = new CorpusSearch(store);
        System.out.printf("%d passages in the index%n", corpus.size());

        List<RetrievalQuestions.Question> questions = RetrievalQuestions.read().questions();
        double at1 = 0;
        double atAnswer = 0;
        double atDepth = 0;
        for (RetrievalQuestions.Question question : questions) {
            List<PassageRef> found = search.search(Reader.anonymous(), question.question(), DEPTH).stream()
                    .map(passage -> new PassageRef(
                            String.valueOf(passage.getMetadata().get("document_id")),
                            String.valueOf(passage.getMetadata().get("section"))))
                    .toList();
            double recall = Recall.at(ANSWER_K, found, question.expected());
            at1 += Recall.at(1, found, question.expected());
            atAnswer += recall;
            atDepth += Recall.at(DEPTH, found, question.expected());
            System.out.printf(
                    "%n%.2f  first hit %-2s %s%n",
                    recall, Recall.firstHit(found, question.expected()), question.question());
            if (recall < 1) {
                for (PassageRef expected : question.expected()) {
                    int position = found.indexOf(expected) + 1;
                    System.out.printf(
                            "        %s, %s: %s%n",
                            expected.documentId(),
                            expected.section(),
                            position == 0 ? "not in the first " + DEPTH : "position " + position);
                }
            }
        }
        System.out.printf(
                "%n%d questions: recall@1 %.2f, recall@%d %.2f, recall@%d %.2f%n",
                questions.size(),
                at1 / questions.size(),
                ANSWER_K,
                atAnswer / questions.size(),
                DEPTH,
                atDepth / questions.size());
    }
}
