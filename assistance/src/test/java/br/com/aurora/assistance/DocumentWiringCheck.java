package br.com.aurora.assistance;

import br.com.aurora.assistance.adapters.knowledge.KnowledgeContextAnswers;
import br.com.aurora.assistance.adapters.policy.PolicyContextCoverages;
import br.com.aurora.assistance.adapters.springai.CoverageTools;
import br.com.aurora.assistance.adapters.springai.DocumentTools;
import br.com.aurora.assistance.adapters.springai.MaskingAdvisor;
import br.com.aurora.assistance.adapters.springai.SystemPrompt;
import br.com.aurora.assistance.application.CheckCoverage;
import br.com.aurora.assistance.application.ListCoverages;
import br.com.aurora.knowledge.adapters.classpath.ClasspathCorpus;
import br.com.aurora.knowledge.adapters.springai.CitedAnswers;
import br.com.aurora.knowledge.adapters.springai.CorpusDocuments;
import br.com.aurora.knowledge.adapters.springai.CorpusIndex;
import br.com.aurora.knowledge.adapters.springai.CorpusSearch;
import br.com.aurora.knowledge.domain.AccessPolicy;
import br.com.aurora.policy.adapters.memory.InMemoryPolicyRepository;
import br.com.aurora.policy.adapters.memory.InMemoryVehicleValueTable;
import br.com.aurora.policy.application.PolicyQueries;
import br.com.aurora.policy.domain.AdjustmentFactor;
import br.com.aurora.policy.domain.Coverage;
import br.com.aurora.policy.domain.CoveragePeriod;
import br.com.aurora.policy.domain.CoverageType;
import br.com.aurora.policy.domain.Coverages;
import br.com.aurora.policy.domain.Deductible;
import br.com.aurora.policy.domain.LicensePlate;
import br.com.aurora.policy.domain.Policy;
import br.com.aurora.policy.domain.PolicyNumber;
import br.com.aurora.shared.domain.Money;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.ollama.api.OllamaEmbeddingOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/**
 * Not part of the build: the RAG wired to the assistant in three ways, with the models of the course (lesson 09-11).
 * NONE is the assistant as it was; ADVISOR searches the corpus at every question, with the QuestionAnswerAdvisor of
 * Spring AI, and puts the passages in the prompt; TOOL gives the model consultDocuments. Each call to qwen3:8b is
 * printed with its tokens and its time. The policy AUR-2026-000123 has collision only.
 *
 * <pre>./mvnw -q -ntp -pl assistance test -Dtest=DocumentWiringCheck -Dsurefire.failIfNoSpecifiedTests=false
 *     [-Dmodes=NONE,ADVISOR,TOOL] [-Dprompt=assistant-system-v6.st]</pre>
 */
@Testcontainers
class DocumentWiringCheck {

    enum Mode {
        NONE,
        ADVISOR,
        TOOL
    }

    static final List<String> QUESTIONS = List.of(
            "Bom dia! Tudo bem?",
            "Quais coberturas a minha apólice AUR-2026-000123 tem?",
            "O seguro paga o para-brisa trincado?",
            "Em quantos dias a seguradora tem que pagar a indenização?",
            "Tenho direito a um carro emprestado enquanto o meu está na oficina?",
            "A Aurora cobre viagem à Argentina?");

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer(
                    DockerImageName.parse("pgvector/pgvector:0.8.7-pg18-trixie").asCompatibleSubstituteFor("postgres"))
            .withCopyFileToContainer(
                    MountableFile.forHostPath("../docker/postgres/init.sql"), "/docker-entrypoint-initdb.d/init.sql");

    /** What one question cost: the calls to the model and their tokens. */
    private final List<String> calls = new ArrayList<>();

    private boolean toolsPrinted;
    private int promptTokens;
    private int completionTokens;

    @Test
    void check() {
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(postgres.getJdbcUrl());
        dataSource.setUser(postgres.getUsername());
        dataSource.setPassword(postgres.getPassword());
        // The client of the JDK, with no read timeout: with reactor-netty on the class path, the RestClient waits 10 s,
        // and
        // embedding the whole corpus takes longer.
        OllamaApi ollama = OllamaApi.builder()
                .baseUrl("http://ollama:11434")
                .restClientBuilder(RestClient.builder().requestFactory(new JdkClientHttpRequestFactory()))
                .build();
        OllamaEmbeddingModel embeddings = OllamaEmbeddingModel.builder()
                .ollamaApi(ollama)
                .options(
                        OllamaEmbeddingOptions.builder().model("embeddinggemma").build())
                .build();
        PgVectorStore store = CorpusIndex.pgVectorStore(new JdbcTemplate(dataSource), embeddings);
        new CorpusIndex(store).index(CorpusDocuments.of(ClasspathCorpus.manifest(), ClasspathCorpus.files()));

        // The model and the options of the assistance (application.yaml).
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
        ChatModel measured = measured(chat);

        Clock clock = Clock.systemUTC();
        InMemoryPolicyRepository policies = new InMemoryPolicyRepository();
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(
                        LocalDate.now().minusMonths(6), LocalDate.now().plusMonths(6)),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(CoverageType.COLLISION, new Deductible(Money.of("2500.00")))))));
        PolicyContextCoverages coverages =
                new PolicyContextCoverages(new PolicyQueries(policies, new InMemoryVehicleValueTable()));
        CoverageTools coverageTools =
                new CoverageTools(new CheckCoverage(coverages, clock), new ListCoverages(coverages, clock));
        String prompt = System.getProperty("prompt", "assistant-system-v6.st");
        String system = new SystemPrompt(new ClassPathResource("prompts/" + prompt), clock).render();

        for (String name : System.getProperty("modes", "NONE,ADVISOR,TOOL").split(",")) {
            Mode mode = Mode.valueOf(name.strip());
            System.out.printf("%n=== %s, %s%n", mode, prompt);
            ChatClient.Builder builder = ChatClient.builder(measured).defaultAdvisors(new MaskingAdvisor());
            switch (mode) {
                case NONE -> builder.defaultTools(coverageTools);
                case ADVISOR ->
                    builder.defaultTools(coverageTools)
                            .defaultAdvisors(QuestionAnswerAdvisor.builder(store)
                                    .searchRequest(SearchRequest.builder()
                                            .topK(4)
                                            .filterExpression("reader == '" + AccessPolicy.PUBLIC + "'")
                                            .build())
                                    .build());
                case TOOL ->
                    builder.defaultTools(
                            coverageTools,
                            new DocumentTools(new KnowledgeContextAnswers(
                                    new CorpusSearch(store),
                                    new CitedAnswers(
                                            ChatClient.builder(measured).defaultAdvisors(new MaskingAdvisor()),
                                            new ClassPathResource("prompts/cited-answer-v1.st")))));
            }
            ChatClient client = builder.build();
            toolsPrinted = false;
            int modePrompt = 0;
            int modeCompletion = 0;
            long modeStart = System.nanoTime();
            for (String question : QUESTIONS) {
                calls.clear();
                promptTokens = 0;
                completionTokens = 0;
                long start = System.nanoTime();
                ChatClientResponse response =
                        client.prompt().system(system).user(question).call().chatClientResponse();
                double seconds = (System.nanoTime() - start) / 1e9;
                System.out.printf("%n%s%n", question);
                Object retrieved = response.context().get(QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS);
                if (retrieved instanceof List<?> documents) {
                    System.out.println("   passages in the prompt:");
                    for (Object document : documents) {
                        Document passage = (Document) document;
                        System.out.printf(
                                "      %.3f  %s, %s%n",
                                passage.getScore(),
                                passage.getMetadata().get("document_id"),
                                passage.getMetadata().get("section"));
                    }
                }
                calls.forEach(call -> System.out.println("   " + call));
                ChatResponse chatResponse = Objects.requireNonNull(response.chatResponse());
                System.out.printf(
                        "   %d calls, %d prompt + %d completion tokens, %.1f s%n",
                        calls.size(), promptTokens, completionTokens, seconds);
                System.out.println("   ANSWER: "
                        + String.valueOf(Objects.requireNonNull(chatResponse.getResult())
                                        .getOutput()
                                        .getText())
                                .strip()
                                .replace("\n", "\n           "));
                modePrompt += promptTokens;
                modeCompletion += completionTokens;
            }
            System.out.printf(
                    "%n%s: %d prompt + %d completion tokens, %.0f s for %d questions%n",
                    mode, modePrompt, modeCompletion, (System.nanoTime() - modeStart) / 1e9, QUESTIONS.size());
        }
    }

    // Every call to Ollama: who calls (the assistant or the cited answer), its tokens, its time, and the tool results
    // the model reads in it.
    private ChatModel measured(ChatModel chat) {
        return new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                if (prompt.getOptions() instanceof ToolCallingChatOptions options && !toolsPrinted) {
                    toolsPrinted = true;
                    System.out.println("   tools offered: "
                            + Objects.requireNonNullElse(options.getToolCallbacks(), List.<ToolCallback>of()).stream()
                                    .map(tool -> tool.getToolDefinition().name())
                                    .toList());
                }
                long start = System.nanoTime();
                ChatResponse response = chat.call(prompt);
                double seconds = (System.nanoTime() - start) / 1e9;
                String who = String.valueOf(prompt.getSystemMessage().getText())
                                .startsWith("Você responde dúvidas de segurados")
                        ? "cited answer"
                        : "assistant   ";
                Usage usage = response.getMetadata().getUsage();
                promptTokens += usage.getPromptTokens();
                completionTokens += usage.getCompletionTokens();
                List<String> tools = Objects.requireNonNull(response.getResult()).getOutput().getToolCalls().stream()
                        .map(call -> call.name() + " " + call.arguments())
                        .toList();
                StringBuilder line = new StringBuilder("%s %5d prompt tokens (%5d chars) %4d completion %5.1f s"
                        .formatted(
                                who,
                                usage.getPromptTokens(),
                                prompt.getContents().length(),
                                usage.getCompletionTokens(),
                                seconds));
                for (var message : prompt.getInstructions()) {
                    if (message instanceof ToolResponseMessage results) {
                        results.getResponses()
                                .forEach(result -> line.append("\n      read: ")
                                        .append(result.name())
                                        .append(" ")
                                        .append(result.responseData()));
                    }
                }
                tools.forEach(tool -> line.append("\n      calls: ").append(tool));
                calls.add(line.toString());
                return response;
            }

            @Override
            public ChatOptions getOptions() {
                return chat.getOptions();
            }
        };
    }
}
