package br.com.aurora.knowledge.adapters.springai;

import br.com.aurora.knowledge.adapters.classpath.ClasspathCorpus;
import br.com.aurora.knowledge.domain.Answer;
import br.com.aurora.knowledge.domain.Reader;
import java.util.List;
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
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/**
 * Questions of policyholders answered from the corpus, with citations: what the search found, what the model wrote,
 * and what the policyholder gets. Two questions also go to the model alone, without passages. Outside the build
 * (lesson 09-08):
 *
 * <pre>./mvnw -q -ntp -pl knowledge test -Dtest=CitedAnswerCheck -Dsurefire.failIfNoSpecifiedTests=false</pre>
 */
@Testcontainers
class CitedAnswerCheck {

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer(
                    DockerImageName.parse("pgvector/pgvector:0.8.7-pg18-trixie").asCompatibleSubstituteFor("postgres"))
            .withCopyFileToContainer(
                    MountableFile.forHostPath("../docker/postgres/init.sql"), "/docker-entrypoint-initdb.d/init.sql");

    private static final List<String> QUESTIONS = List.of(
            "O seguro paga o para-brisa trincado?",
            "Em quantos dias a seguradora tem que pagar a indenização?",
            "O que é limite máximo de garantia?",
            "Qual é o telefone da assistência 24 horas da Aurora?",
            "A Aurora cobre o carro numa viagem para a Argentina?");

    // The two questions the corpus may not answer also go to the model alone, as a chat without RAG would send them.
    private static final List<String> ALONE = QUESTIONS.subList(3, 5);

    @Test
    void answer() {
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(postgres.getJdbcUrl());
        dataSource.setUser(postgres.getUsername());
        dataSource.setPassword(postgres.getPassword());
        OllamaApi ollama = OllamaApi.builder().baseUrl("http://ollama:11434").build();
        OllamaEmbeddingModel embeddings = OllamaEmbeddingModel.builder()
                .ollamaApi(ollama)
                .options(
                        OllamaEmbeddingOptions.builder().model("embeddinggemma").build())
                .build();
        PgVectorStore store = CorpusIndex.pgVectorStore(new JdbcTemplate(dataSource), embeddings);
        new CorpusIndex(store).index(CorpusDocuments.of(ClasspathCorpus.manifest(), ClasspathCorpus.files()));
        CorpusSearch search = new CorpusSearch(store);

        // The model and the options of the assistance (application.yaml), with temperature 0 to compare two runs.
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
        // Prints the size of each prompt: qwen3:8b runs with a context of 4,096 tokens on Ollama (application.yaml).
        ChatModel recording = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                ChatResponse response = chat.call(prompt);
                System.out.printf(
                        "   prompt: %d tokens%n",
                        response.getMetadata().getUsage().getPromptTokens());
                return response;
            }

            @Override
            public ChatOptions getOptions() {
                return chat.getOptions();
            }
        };
        CitedAnswers answers =
                new CitedAnswers(ChatClient.builder(recording), new ClassPathResource("prompts/cited-answer-v1.st"));

        for (String question : QUESTIONS) {
            System.out.printf("%nQ: %s%n", question);
            List<Document> found = search.search(Reader.anonymous(), question, 4);
            for (Document passage : found) {
                System.out.printf(
                        "   %.3f  %s%n",
                        passage.getScore(), CitedAnswers.citationOf(passage).label());
            }
            long start = System.nanoTime();
            Answer answer = answers.answer(question, found);
            System.out.printf("   %.1f s%n", (System.nanoTime() - start) / 1e9);
            switch (answer) {
                case Answer.Cited cited -> {
                    System.out.println("   ANSWER: " + cited.text().strip().replace("\n", "\n           "));
                    cited.citations().forEach(citation -> System.out.println("     - " + citation.label()));
                }
                case Answer.NoSource none -> System.out.println("   NO ANSWER: " + none.reason());
            }
            if (ALONE.contains(question)) {
                String alone =
                        ChatClient.create(chat).prompt().user(question).call().content();
                System.out.println(
                        "   THE MODEL ALONE: " + String.valueOf(alone).strip().replace("\n", "\n           "));
            }
        }
    }
}
