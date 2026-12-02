package br.com.aurora.assistance;

import br.com.aurora.assistance.ToolDescriptionsCheck.Case;
import br.com.aurora.assistance.adapters.springai.CoverageTools;
import br.com.aurora.assistance.adapters.springai.SystemPrompt;
import br.com.aurora.assistance.application.CheckCoverage;
import br.com.aurora.assistance.application.ListCoverages;
import br.com.aurora.policy.adapters.memory.InMemoryPolicyRepository;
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
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.client.advisor.api.MemoryAdvisor;
import org.springframework.ai.chat.client.advisor.toolsearch.ToolSearchToolCallingAdvisor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.decision.DecisionModel;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.toolsearch.ToolIndex;
import org.springframework.ai.tool.toolsearch.ToolReference;
import org.springframework.ai.tool.toolsearch.ToolSearchRequest;
import org.springframework.ai.tool.toolsearch.ToolSearchResponse;
import org.springframework.ai.tool.toolsearch.index.decision.DecisionToolIndex;
import org.springframework.ai.tool.toolsearch.index.regex.RegexToolIndex;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Not part of the build: the questions of lesson 08-05, asked on the Ollama of the compose with the two tools of today,
 * with the catalog the plan of the course gives the Aurora, and with that catalog behind a tool search (lesson 08-08).
 * The planned tools answer that they are not available yet: only the choice of the model matters here. Run some of
 * the variants with -Dvariants=hoje,catalogo.
 */
@SpringBootTest(
        properties = {
            // The assistant turns the decision models off; the decision index needs the one of the Ollama.
            "spring.ai.model.decision=ollama",
            // The decision index tells, in its log, why it found no tool.
            "logging.level.org.springframework.ai.tool.toolsearch.index.decision=DEBUG"
        })
class ToolSearchCheck {

    record Variant(String name, boolean catalog, @Nullable Supplier<ToolIndex> index) {}

    record Planned(String name, String description, List<String> parameters) {}

    record Call(String tool, String arguments) {}

    // The capabilities of the modules to come: claims, inspection, the partners, and the general conditions.
    static final List<Planned> PLANNED = List.of(
            new Planned(
                    "reportClaim",
                    "Registra o aviso de sinistro do segurado: a data, o local e o que aconteceu com o veículo da"
                            + " apólice.",
                    List.of("policyNumber", "date", "description")),
            new Planned(
                    "claimStatus",
                    "Informa em que etapa está um sinistro do segurado e o que falta para a próxima.",
                    List.of("claimNumber")),
            new Planned(
                    "listClaims",
                    "Lista os sinistros da apólice do segurado, cada um com a data e a etapa.",
                    List.of("policyNumber")),
            new Planned(
                    "scheduleInspection",
                    "Agenda a vistoria do veículo de um sinistro numa data e num endereço.",
                    List.of("claimNumber", "date", "address")),
            new Planned(
                    "inspectionResult",
                    "Informa o resultado da vistoria de um sinistro: os danos encontrados e a estimativa do reparo.",
                    List.of("claimNumber")),
            new Planned(
                    "requestTow",
                    "Aciona o guincho para levar o veículo de um sinistro a uma oficina.",
                    List.of("claimNumber", "address")),
            new Planned(
                    "towStatus",
                    "Informa onde está o guincho acionado para um sinistro e a previsão de chegada.",
                    List.of("claimNumber")),
            new Planned(
                    "findWorkshops",
                    "Lista as oficinas credenciadas da Aurora perto de um endereço.",
                    List.of("address")),
            new Planned(
                    "repairEstimate",
                    "Informa o orçamento de reparo que a oficina enviou para um sinistro.",
                    List.of("claimNumber")),
            new Planned(
                    "repairStatus",
                    "Informa a etapa do reparo do veículo na oficina e a previsão de entrega.",
                    List.of("claimNumber")),
            new Planned(
                    "indemnityStatus",
                    "Informa o valor e a data do pagamento da indenização de um sinistro de perda total.",
                    List.of("claimNumber")),
            new Planned(
                    "searchConditions",
                    "Busca nas condições gerais do seguro da Aurora o trecho que responde a uma pergunta sobre as"
                            + " regras do seguro.",
                    List.of("question")),
            new Planned(
                    "sendClaimDocument",
                    "Recebe um documento de um sinistro, como o boletim de ocorrência ou a foto do veículo.",
                    List.of("claimNumber", "documentType")),
            new Planned(
                    "policyCopy", "Envia ao e-mail do segurado a segunda via da apólice.", List.of("policyNumber")));

    @Autowired
    OllamaChatModel ollama;

    @Autowired
    DecisionModel decisionModel;

    @Autowired
    ToolCallingManager toolCallingManager;

    @Autowired
    SystemPrompt systemPrompt;

    @Autowired
    CheckCoverage checkCoverage;

    @Autowired
    ListCoverages listCoverages;

    @Autowired
    InMemoryPolicyRepository policies;

    @Autowired
    Clock clock;

    @Test
    void measuresTheToolSearch() {
        LocalDate today = LocalDate.now(clock);
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(today.minusMonths(6), today.plusMonths(6)),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(CoverageType.COLLISION, new Deductible(Money.of("2500.00")))))));
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2025-000789"),
                LicensePlate.parse("QRS4T56"),
                new CoveragePeriod(today.minusMonths(13), today.minusMonths(1)),
                AdjustmentFactor.of("0.95"),
                Coverages.of(List.of(
                        new Coverage(CoverageType.COLLISION, new Deductible(Money.of("3000.00"))),
                        new Coverage(CoverageType.GLASS, new Deductible(Money.of("400.00")))))));
        String only = System.getProperty("variants", "");
        for (Variant variant : List.of(
                new Variant("hoje", false, null),
                new Variant("catalogo", true, null),
                new Variant("busca-regex", true, RegexToolIndex::new),
                new Variant(
                        "busca-decisao",
                        true,
                        () -> DecisionToolIndex.builder(decisionModel).build()))) {
            if (only.isEmpty() || List.of(only.split(",")).contains(variant.name())) {
                measure(variant);
            }
        }
    }

    private void measure(Variant variant) {
        List<Call> calls = new ArrayList<>();
        List<Integer> promptTokens = new ArrayList<>();
        ChatClient.Builder builder = ChatClient.builder(counting(promptTokens)).defaultSystem(systemPrompt.render());
        // In place of the ToolCallingAdvisor: the model gets toolSearchTool, and the tools the search found.
        if (variant.index() != null) {
            Advisor search = ToolSearchToolCallingAdvisor.builder()
                    .toolCallingManager(toolCallingManager)
                    .toolIndex(printing(variant.index().get()))
                    .build();
            builder.defaultAdvisors(search);
        }
        ChatClient client = builder.build();
        ToolCallback[] aurora = ToolCallbacks.from(new CoverageTools(checkCoverage, listCoverages));
        ToolCallback[] tools = Stream.concat(
                        Arrays.stream(aurora),
                        variant.catalog() ? PLANNED.stream().map(ToolSearchCheck::planned) : Stream.empty())
                .map(tool -> recording(tool, calls))
                .toArray(ToolCallback[]::new);
        System.out.printf("[%s] %d tools%n", variant.name(), tools.length);
        int right = 0;
        long total = 0;
        int tokens = 0;
        for (Case c : ToolDescriptionsCheck.CASES) {
            calls.clear();
            promptTokens.clear();
            long start = System.nanoTime();
            String answer = client.prompt()
                    .user(c.question())
                    .toolCallbacks(tools)
                    // The search keeps an index for each conversation: one for each question.
                    .advisors(a -> a.param(
                            MemoryAdvisor.CONVERSATION_ID, UUID.randomUUID().toString()))
                    .call()
                    .content();
            long ms = (System.nanoTime() - start) / 1_000_000;
            total += ms;
            tokens += promptTokens.stream().mapToInt(Integer::intValue).sum();
            List<String> made = calls.stream()
                    .map(call -> call.tool() + " " + sorted(call.arguments()))
                    .toList();
            List<String> expected = c.expected().stream()
                    .map(e -> e.substring(0, e.indexOf(' ')) + " " + sorted(e.substring(e.indexOf(' ') + 1)))
                    .toList();
            boolean ok = made.size() == expected.size() && made.containsAll(expected);
            right += ok ? 1 : 0;
            System.out.printf(
                    "[%s] %s: %s | %s | tokens %s | %d ms%n",
                    variant.name(), c.name(), ok ? "CERTO" : "ERRADO", made, promptTokens, ms);
            System.out.printf("    %s%n", String.valueOf(answer).strip().replaceAll("\\s+", " "));
        }
        System.out.printf(
                "[%s] %d de %d certos, %d tokens de prompt, %d ms no total%n%n",
                variant.name(), right, ToolDescriptionsCheck.CASES.size(), tokens, total);
    }

    // The index, printing each search and what it found.
    private static ToolIndex printing(ToolIndex index) {
        return new ToolIndex() {
            @Override
            public void indexTool(String sessionId, ToolReference toolReference) {
                index.indexTool(sessionId, toolReference);
            }

            @Override
            public void indexTools(String sessionId, List<ToolReference> toolReferences) {
                index.indexTools(sessionId, toolReferences);
            }

            @Override
            public ToolSearchResponse search(ToolSearchRequest request) {
                ToolSearchResponse response = index.search(request);
                System.out.printf(
                        "    toolSearchTool \"%s\" (max %s) -> %s%n",
                        request.query(),
                        request.maxResults(),
                        response.toolReferences().stream()
                                .map(r -> r.toolName()
                                        + (r.relevanceScore() == null
                                                ? ""
                                                : String.format(" %.2f", r.relevanceScore())))
                                .toList());
                return response;
            }

            @Override
            public void clearIndex(String sessionId) {
                index.clearIndex(sessionId);
            }
        };
    }

    // A planned tool: its description, its parameters as text, and an answer that it is not available yet.
    private static ToolCallback planned(Planned tool) {
        String properties = tool.parameters().stream()
                .map(parameter -> "\"" + parameter + "\":{\"type\":\"string\"}")
                .collect(Collectors.joining(","));
        String required = tool.parameters().stream()
                .map(parameter -> "\"" + parameter + "\"")
                .collect(Collectors.joining(","));
        ToolDefinition definition = ToolDefinition.builder()
                .name(tool.name())
                .description(tool.description())
                .inputSchema(
                        "{\"type\":\"object\",\"properties\":{" + properties + "},\"required\":[" + required + "]}")
                .build();
        return new ToolCallback() {
            @Override
            public ToolDefinition getToolDefinition() {
                return definition;
            }

            @Override
            public String call(String toolInput) {
                return "{\"problem\":\"Esta ferramenta ainda não está disponível.\"}";
            }
        };
    }

    // The tool, recording each call and its result.
    private static ToolCallback recording(ToolCallback tool, List<Call> calls) {
        return new ToolCallback() {
            @Override
            public ToolDefinition getToolDefinition() {
                return tool.getToolDefinition();
            }

            @Override
            public String call(String toolInput) {
                return call(toolInput, new ToolContext(Map.of()));
            }

            @Override
            public String call(String toolInput, @Nullable ToolContext toolContext) {
                calls.add(new Call(tool.getToolDefinition().name(), toolInput));
                return tool.call(toolInput, toolContext);
            }
        };
    }

    private static String sorted(String json) {
        var pairs = new TreeMap<String, String>();
        Matcher m = Pattern.compile("\"(\\w+)\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        while (m.find()) {
            pairs.put(m.group(1), m.group(2));
        }
        return pairs.toString();
    }

    // The Ollama model, recording the prompt tokens of each request of the loop.
    private ChatModel counting(List<Integer> promptTokens) {
        return new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                ChatResponse response = ollama.call(prompt);
                promptTokens.add(response.getMetadata().getUsage().getPromptTokens());
                return response;
            }

            @Override
            public ChatOptions getOptions() {
                return ollama.getOptions();
            }
        };
    }
}
