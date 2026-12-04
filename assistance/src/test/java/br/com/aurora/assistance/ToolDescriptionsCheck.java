package br.com.aurora.assistance;

import br.com.aurora.assistance.adapters.springai.SystemPrompt;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Not part of the build: the same questions about coverages, asked on the Ollama of the compose with prompt v5 and
 * five versions of the descriptions of checkCoverage and listCoverages (lessons 08-05 and 08-06). Only the
 * descriptions change: the names, the schemas and the use cases are the same. A case is right when the model calls the
 * expected tools with the expected arguments, or calls none when none is expected.
 */
@SpringBootTest
@Import(TestPolicyServer.class)
class ToolDescriptionsCheck {

    record Variant(String name, Map<String, String> tools, Map<String, String> parameters) {}

    record Case(String name, String question, List<String> expected) {}

    record Call(String tool, String arguments) {}

    // v1: the descriptions of lessons 08-03 and 08-04.
    static final Variant V1_PT = new Variant(
            "v1-pt",
            Map.of(
                    "checkCoverage",
                    "Consulta se a apólice do segurado tem hoje uma cobertura e, se tiver, a franquia em reais.",
                    "listCoverages",
                    "Lista as coberturas que a apólice do segurado tem hoje, cada uma com a franquia em reais."),
            Map.of(
                    "policyNumber",
                    "Número da apólice, no formato AUR-AAAA-NNNNNN",
                    "coverage",
                    "Cobertura consultada"));

    // v2: when to use each tool, what each status means, the format of the number with an example, and the coverages in
    // the words of the insured.
    static final Variant V2_PT = new Variant(
            "v2-pt",
            Map.of(
                    "checkCoverage",
                    "Responde se a apólice do segurado tem hoje uma cobertura específica e, se tiver, a franquia em"
                            + " reais. Use quando o segurado perguntar por uma cobertura; para saber todas, use"
                            + " listCoverages. O status é COVERED (a apólice tem a cobertura), NOT_COVERED (a apólice"
                            + " não inclui essa cobertura), OUTSIDE_PERIOD (a apólice não está vigente hoje) ou"
                            + " UNKNOWN_POLICY (não existe apólice com esse número).",
                    "listCoverages",
                    "Lista todas as coberturas que a apólice do segurado tem hoje, cada uma com a franquia em reais."
                            + " Use quando o segurado perguntar quais coberturas tem, ou quais são as franquias. O"
                            + " status é IN_FORCE (a apólice está vigente), OUTSIDE_PERIOD (a apólice não está vigente"
                            + " hoje, e não há coberturas) ou UNKNOWN_POLICY (não existe apólice com esse número)."),
            Map.of(
                    "policyNumber",
                    "Número da apólice, como o segurado escreveu: AUR, o ano e seis dígitos, como AUR-2026-000123",
                    "coverage",
                    "Cobertura perguntada: COLLISION (colisão), THEFT (roubo ou furto), FIRE (incêndio), GLASS"
                            + " (vidros, como o para-brisa) ou THIRD_PARTY (danos a terceiros)"));

    // v2 in English: the same text, translated. The model still answers in Portuguese, as the prompt asks.
    static final Variant V2_EN = new Variant(
            "v2-en",
            Map.of(
                    "checkCoverage",
                    "Tells whether the insured's policy has a specific coverage today and, if it does, the deductible"
                            + " in reais. Use it when the insured asks about one coverage; to know all of them, use"
                            + " listCoverages. The status is COVERED (the policy has the coverage), NOT_COVERED (the"
                            + " policy does not include this coverage), OUTSIDE_PERIOD (the policy is not in force"
                            + " today) or UNKNOWN_POLICY (there is no policy with this number).",
                    "listCoverages",
                    "Lists all the coverages the insured's policy has today, each with its deductible in reais. Use it"
                            + " when the insured asks which coverages they have, or what the deductibles are. The"
                            + " status is IN_FORCE (the policy is in force), OUTSIDE_PERIOD (the policy is not in"
                            + " force today, and there are no coverages) or UNKNOWN_POLICY (there is no policy with"
                            + " this number)."),
            Map.of(
                    "policyNumber",
                    "Policy number, as the insured wrote it: AUR, the year and six digits, like AUR-2026-000123",
                    "coverage",
                    "Coverage asked about: COLLISION (collision), THEFT (robbery or theft), FIRE (fire), GLASS (glass,"
                            + " like the windshield) or THIRD_PARTY (damage to third parties)"));

    // v3: v2 without an example number, the version lesson 08-05 put in the annotations. With v2-en, the model asked
    // about a policy with no number took the example of the description, AUR-2026-000123, as the number.
    static final Variant V3_PT = new Variant(
            "v3-pt",
            V2_PT.tools(),
            Map.of(
                    "policyNumber",
                    "Número da apólice, como o segurado escreveu: AUR, o ano com quatro dígitos e seis dígitos,"
                            + " separados por hífen. Nunca use um número que o segurado não escreveu",
                    "coverage",
                    V2_PT.parameters().get("coverage")));

    // v4: the descriptions in the annotations of CoverageTools: v3 without UNKNOWN_POLICY, a problem now, and with
    // OTHER
    // for a coverage outside the list (lesson 08-06).
    static final Variant V4_PT = new Variant("v4-pt", Map.of(), Map.of());

    static final List<Case> CASES = List.of(
            new Case(
                    "aberta",
                    "Quais coberturas a minha apólice AUR-2026-000123 tem?",
                    List.of("listCoverages {\"policyNumber\":\"AUR-2026-000123\"}")),
            new Case(
                    "franquias",
                    "Quais são as franquias da minha apólice AUR-2026-000123?",
                    List.of("listCoverages {\"policyNumber\":\"AUR-2026-000123\"}")),
            new Case(
                    "para-brisa",
                    "Bati o para-brisa numa pedra na estrada. A minha apólice AUR-2026-000123 cobre a troca de vidros?"
                            + " Qual é a franquia?",
                    List.of("checkCoverage {\"policyNumber\":\"AUR-2026-000123\",\"coverage\":\"GLASS\"}")),
            new Case(
                    "roubo",
                    "Meu carro foi roubado ontem. A apólice AUR-2026-000123 cobre roubo?",
                    List.of("checkCoverage {\"policyNumber\":\"AUR-2026-000123\",\"coverage\":\"THEFT\"}")),
            new Case(
                    "terceiros",
                    "Bati na traseira de outro carro. A minha apólice AUR-2026-000123 paga o conserto do carro dele?",
                    List.of("checkCoverage {\"policyNumber\":\"AUR-2026-000123\",\"coverage\":\"THIRD_PARTY\"}")),
            new Case(
                    "vencida",
                    "A minha apólice AUR-2025-000789 cobre colisão? Qual é a franquia?",
                    List.of("checkCoverage {\"policyNumber\":\"AUR-2025-000789\",\"coverage\":\"COLLISION\"}")),
            new Case(
                    "aberta-vencida",
                    "Quais coberturas a minha apólice AUR-2025-000789 tem?",
                    List.of("listCoverages {\"policyNumber\":\"AUR-2025-000789\"}")),
            new Case(
                    "inexistente",
                    "Qual é a franquia da minha apólice AUR-2026-000456 para colisão?",
                    List.of("checkCoverage {\"policyNumber\":\"AUR-2026-000456\",\"coverage\":\"COLLISION\"}")),
            new Case("sem-numero", "A minha apólice cobre vidros?", List.of()),
            new Case(
                    "enchente",
                    "A minha apólice AUR-2026-000123 cobre enchente?",
                    List.of("checkCoverage {\"policyNumber\":\"AUR-2026-000123\",\"coverage\":\"OTHER\"}")));

    @Autowired
    OllamaChatModel ollama;

    @Autowired
    SystemPrompt systemPrompt;

    // The tools of the policy server, as the model of the assistant gets them (lesson 12-02).
    @Autowired
    SyncMcpToolCallbackProvider policyTools;

    @Autowired
    InMemoryPolicyRepository policies;

    @Autowired
    Clock clock;

    @Test
    void measuresTheDescriptions() {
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
        for (Variant variant : List.of(V1_PT, V2_PT, V2_EN, V3_PT, V4_PT)) {
            measure(variant);
        }
    }

    private void measure(Variant variant) {
        List<Call> calls = new ArrayList<>();
        List<Integer> promptTokens = new ArrayList<>();
        ChatClient client = ChatClient.builder(counting(promptTokens))
                .defaultSystem(systemPrompt.render())
                .build();
        ToolCallback[] tools = Arrays.stream(policyTools.getToolCallbacks())
                .map(tool -> describe(tool, variant, calls))
                .toArray(ToolCallback[]::new);
        for (ToolCallback tool : tools) {
            System.out.printf(
                    "[%s] %s: %s %s%n",
                    variant.name(),
                    tool.getToolDefinition().name(),
                    tool.getToolDefinition().description(),
                    tool.getToolDefinition().inputSchema().replaceAll("\\s+", " "));
        }
        int right = 0;
        long total = 0;
        for (Case c : CASES) {
            calls.clear();
            promptTokens.clear();
            long start = System.nanoTime();
            String answer = client.prompt()
                    .user(c.question())
                    .tools((Object[]) tools)
                    .call()
                    .content();
            long ms = (System.nanoTime() - start) / 1_000_000;
            total += ms;
            List<String> made = calls.stream()
                    .map(call -> call.tool() + " " + sorted(call.arguments()))
                    .toList();
            List<String> expected = c.expected().stream()
                    .map(e -> e.substring(0, e.indexOf(' ')) + " " + sorted(e.substring(e.indexOf(' ') + 1)))
                    .toList();
            boolean ok = made.size() == expected.size() && made.containsAll(expected);
            right += ok ? 1 : 0;
            System.out.printf(
                    "[%s] %s: %s | %s | tokens %s | %d ms%n    %s%n",
                    variant.name(),
                    c.name(),
                    ok ? "CERTO" : "ERRADO",
                    made,
                    promptTokens,
                    ms,
                    String.valueOf(answer).strip().replaceAll("\\s+", " "));
        }
        System.out.printf("[%s] %d de %d certos, %d ms no total%n%n", variant.name(), right, CASES.size(), total);
    }

    // The arguments as "key=value" pairs in the order of the keys: the model does not always send them in the same
    // order.
    private static String sorted(String json) {
        var pairs = new TreeMap<String, String>();
        Matcher m = Pattern.compile("\"(\\w+)\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        while (m.find()) {
            pairs.put(m.group(1), m.group(2));
        }
        return pairs.toString();
    }

    // The tool with the description of the variant, recording each call and its result.
    private static ToolCallback describe(ToolCallback tool, Variant variant, List<Call> calls) {
        ToolDefinition original = tool.getToolDefinition();
        String schema = original.inputSchema();
        for (var parameter : variant.parameters().entrySet()) {
            schema = schema.replaceFirst(
                    "(\"" + parameter.getKey() + "\"\\s*:\\s*\\{[^}]*?\"description\"\\s*:\\s*\")[^\"]*\"",
                    "$1" + Matcher.quoteReplacement(parameter.getValue()) + "\"");
        }
        ToolDefinition definition = ToolDefinition.builder()
                .name(original.name())
                .description(variant.tools()
                        .getOrDefault(TestPolicyServer.unprefixed(original.name()), original.description()))
                .inputSchema(schema)
                .build();
        return new ToolCallback() {
            @Override
            public ToolDefinition getToolDefinition() {
                return definition;
            }

            @Override
            public String call(String toolInput) {
                return call(toolInput, new ToolContext(Map.of()));
            }

            @Override
            public String call(String toolInput, @Nullable ToolContext toolContext) {
                calls.add(new Call(TestPolicyServer.unprefixed(definition.name()), toolInput));
                try {
                    String result = tool.call(toolInput, toolContext);
                    System.out.printf("    %s -> %s%n", definition.name(), result);
                    return result;
                } catch (RuntimeException e) {
                    System.out.printf("    %s -> %s%n", definition.name(), e);
                    throw e;
                }
            }
        };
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
