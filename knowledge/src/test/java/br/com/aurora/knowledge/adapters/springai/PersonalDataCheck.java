package br.com.aurora.knowledge.adapters.springai;

import br.com.aurora.knowledge.adapters.classpath.ClasspathCorpus;
import br.com.aurora.knowledge.domain.AccessPolicy;
import br.com.aurora.knowledge.domain.Answer;
import br.com.aurora.knowledge.domain.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.ollama.api.OllamaEmbeddingOptions;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/**
 * RN04 on the index of the Aurora, with the models of the course: the corpus plus the three claim reports of lesson
 * 09-01, what the table keeps of them, what the search finds with the question as written and redacted, and what goes
 * to qwen3:8b. Outside the build (lesson 09-09):
 *
 * <pre>./mvnw -q -ntp -pl knowledge test -Dtest=PersonalDataCheck -Dsurefire.failIfNoSpecifiedTests=false</pre>
 */
@Testcontainers
class PersonalDataCheck {

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer(
                    DockerImageName.parse("pgvector/pgvector:0.8.7-pg18-trixie").asCompatibleSubstituteFor("postgres"))
            .withCopyFileToContainer(
                    MountableFile.forHostPath("../docker/postgres/init.sql"), "/docker-entrypoint-initdb.d/init.sql");

    private static final Reader MARINA = Reader.policyholder("AUR-2026-000456");

    private static final String QUESTION = "Meu CPF é 123.456.789-09 e meu telefone é (11) 98765-4321. Quanto eu paguei"
            + " de franquia na troca do para-brisa?";

    @Test
    void check() {
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(postgres.getJdbcUrl());
        dataSource.setUser(postgres.getUsername());
        dataSource.setPassword(postgres.getPassword());
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        OllamaApi ollama = OllamaApi.builder().baseUrl("http://ollama:11434").build();
        OllamaEmbeddingModel embeddings = OllamaEmbeddingModel.builder()
                .ollamaApi(ollama)
                .options(
                        OllamaEmbeddingOptions.builder().model("embeddinggemma").build())
                .build();
        PgVectorStore store = CorpusIndex.pgVectorStore(jdbc, embeddings);
        List<Document> passages =
                new ArrayList<>(CorpusDocuments.of(ClasspathCorpus.manifest(), ClasspathCorpus.files()));
        for (List<String> report : CorpusAccessCheck.REPORTS) {
            passages.add(Document.builder()
                    .id(UUID.nameUUIDFromBytes(report.get(2).getBytes(StandardCharsets.UTF_8))
                            .toString())
                    .text(report.get(2))
                    .metadata("document_id", report.get(1))
                    .metadata("title", report.get(1))
                    .metadata("version", "1")
                    .metadata("section", report.get(1))
                    .metadata(CorpusDocuments.APPLIES_FROM, "2026-11-20")
                    .metadata(CorpusDocuments.READER, AccessPolicy.ofPolicy(report.get(0)))
                    .build());
        }
        new CorpusIndex(store).index(passages);

        System.out.println("What the table keeps of the reports:");
        jdbc.queryForList(
                        "SELECT content FROM knowledge.passage WHERE metadata->>'reader' <> 'public' ORDER BY content",
                        String.class)
                .forEach(content -> System.out.println("   " + content));

        System.out.printf("%n%s asks: %s%n", MARINA.policyNumber(), QUESTION);
        FilterExpressionBuilder filter = new FilterExpressionBuilder();
        System.out.println("   the question as written");
        print(store.similaritySearch(SearchRequest.builder()
                .query(QUESTION)
                .topK(4)
                .filterExpression(filter.in(
                                CorpusDocuments.READER,
                                AccessPolicy.readableBy(MARINA).toArray())
                        .build())
                .build()));
        System.out.println("   the question redacted (CorpusSearch)");
        List<Document> found = new CorpusSearch(store).search(MARINA, QUESTION, 4);
        print(found);

        // The model and the options of the assistance, as in CitedAnswerCheck; prints what goes to it.
        ChatModel chat = OllamaChatModel.builder()
                .ollamaApi(ollama)
                .options(OllamaChatOptions.builder()
                        .model("qwen3:8b")
                        .disableThinking()
                        .temperature(0.0)
                        .seed(42)
                        .numThread(Integer.parseInt(System.getenv().getOrDefault("AURORA_OLLAMA_NUM_THREAD", "4")))
                        .build())
                .build();
        ChatModel recording = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                System.out.println("   TO THE MODEL:\n      "
                        + String.valueOf(prompt.getUserMessage().getText()).replace("\n", "\n      "));
                return chat.call(prompt);
            }

            @Override
            public ChatOptions getOptions() {
                return chat.getOptions();
            }
        };
        long start = System.nanoTime();
        Answer answer = new CitedAnswers(
                        ChatClient.builder(recording), new ClassPathResource("prompts/cited-answer-v1.st"))
                .answer(QUESTION, found);
        System.out.printf("   %.1f s%n", (System.nanoTime() - start) / 1e9);
        switch (answer) {
            case Answer.Cited cited -> {
                System.out.println("   ANSWER: " + cited.text().strip().replace("\n", "\n           "));
                cited.citations().forEach(citation -> System.out.println("     - " + citation.label()));
            }
            case Answer.NoSource none -> System.out.println("   NO ANSWER: " + none.reason());
        }
    }

    private static void print(List<Document> found) {
        for (Document passage : found) {
            System.out.printf(
                    "      %.3f  %-22s %s%n",
                    passage.getScore(),
                    passage.getMetadata().get(CorpusDocuments.READER),
                    passage.getMetadata().get("section"));
        }
    }
}
