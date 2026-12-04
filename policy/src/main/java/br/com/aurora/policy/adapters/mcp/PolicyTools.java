package br.com.aurora.policy.adapters.mcp;

import br.com.aurora.policy.application.CoverageAnswer;
import br.com.aurora.policy.application.CoveragesAnswer;
import br.com.aurora.policy.application.PolicyQueries;
import br.com.aurora.policy.domain.CoverageType;
import br.com.aurora.policy.domain.PolicyNumber;
import java.time.Clock;
import java.time.LocalDate;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;

/**
 * The tools of the policy server: the questions of the insured about coverages, one tool per question (D50). They moved
 * here from the assistant with the catalog measured in module 08, word for word: the descriptions of lesson 08-05, the
 * problems and OTHER of lesson 08-06. The tools only translate; the rules are in {@link PolicyQueries}.
 */
public final class PolicyTools {

    private static final String POLICY_NUMBER = "Número da apólice, como o segurado escreveu: AUR, o ano com quatro"
            + " dígitos e seis dígitos, separados por hífen. Nunca use um número que o segurado não escreveu";

    private final PolicyQueries policies;
    private final Clock clock;
    // RN03 (lesson 13-08): whether who calls may read the data of a policy. The server knows, from the token.
    private final Predicate<String> mayReadPolicy;

    public PolicyTools(PolicyQueries policies, Clock clock, Predicate<String> mayReadPolicy) {
        this.policies = policies;
        this.clock = clock;
        this.mayReadPolicy = mayReadPolicy;
    }

    // Hints for whoever reads the catalog: they only read, the same answer twice, and only the data of the Aurora. The
    // default of @McpTool is the opposite (destructive, open world); a hint is not a rule (ADR 0009).
    @McpTool(
            name = "checkCoverage",
            annotations =
                    @McpTool.McpAnnotations(
                            readOnlyHint = true,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false),
            description = "Responde se a apólice do segurado tem hoje uma cobertura específica e, se tiver, a franquia"
                    + " em reais. Use quando o segurado perguntar por uma cobertura; para saber todas, use"
                    + " listCoverages. O status é COVERED (a apólice tem a cobertura), NOT_COVERED (a apólice não"
                    + " inclui essa cobertura) ou OUTSIDE_PERIOD (a apólice não está vigente hoje).")
    public ToolResult<CoverageStatus> checkCoverage(
            @McpToolParam(description = POLICY_NUMBER) String policyNumber,
            // Not required: a call with no coverage gets a problem that says what to do, and not a schema error.
            @McpToolParam(
                            description = "Cobertura perguntada: COLLISION (colisão), THEFT (roubo ou furto), FIRE"
                                    + " (incêndio), GLASS (vidros, como o para-brisa), THIRD_PARTY (danos a"
                                    + " terceiros) ou OTHER (qualquer outra, que não está nesta lista)",
                            required = false)
                    @Nullable
                    AskedCoverage coverage) {
        if (coverage == null) {
            return new ToolResult.Problem<>(
                    "A chamada veio sem a cobertura.",
                    "Chame checkCoverage de novo com uma das coberturas do esquema; para saber todas, use"
                            + " listCoverages.");
        }
        if (coverage.type().isEmpty()) {
            return new ToolResult.Problem<>(
                    "A Aurora não tem essa cobertura na lista: colisão, roubo ou furto, incêndio, vidros e danos a"
                            + " terceiros.",
                    "Não afirme cobertura nem franquia para o que o segurado perguntou. Diga que um atendente da"
                            + " Aurora vai confirmar.");
        }
        if (!mayReadPolicy.test(policyNumber)) {
            return someoneElses(policyNumber);
        }
        CoverageAnswer answer;
        try {
            answer = policies.coverageOf(policyNumber, coverage.type().get().name(), LocalDate.now(clock));
        } catch (IllegalArgumentException malformedNumber) {
            return malformed(policyNumber);
        }
        return switch (answer.status()) {
            case UNKNOWN_POLICY -> unknown(policyNumber);
            case COVERED ->
                new ToolResult.Answer<>(new CoverageStatus(
                        policyNumber,
                        coverage,
                        CoverageStatus.Status.COVERED,
                        answer.deductible() == null ? null : answer.deductible().amount()));
            case NOT_COVERED ->
                new ToolResult.Answer<>(
                        new CoverageStatus(policyNumber, coverage, CoverageStatus.Status.NOT_COVERED, null));
            case OUTSIDE_PERIOD ->
                new ToolResult.Answer<>(
                        new CoverageStatus(policyNumber, coverage, CoverageStatus.Status.OUTSIDE_PERIOD, null));
        };
    }

    // "Which coverages do I have": one call, and not one call per coverage (lesson 08-04).
    @McpTool(
            name = "listCoverages",
            annotations =
                    @McpTool.McpAnnotations(
                            readOnlyHint = true,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false),
            description = "Lista todas as coberturas que a apólice do segurado tem hoje, cada uma com a franquia em"
                    + " reais. Use quando o segurado perguntar quais coberturas tem, ou quais são as franquias. O status"
                    + " é IN_FORCE (a apólice está vigente) ou OUTSIDE_PERIOD (a apólice não está vigente hoje, e não há"
                    + " coberturas).")
    public ToolResult<CoverageList> listCoverages(@McpToolParam(description = POLICY_NUMBER) String policyNumber) {
        if (!mayReadPolicy.test(policyNumber)) {
            return someoneElses(policyNumber);
        }
        CoveragesAnswer answer;
        try {
            answer = policies.coveragesOf(policyNumber, LocalDate.now(clock));
        } catch (IllegalArgumentException malformedNumber) {
            return malformed(policyNumber);
        }
        if (answer.status() == CoveragesAnswer.Status.UNKNOWN_POLICY) {
            return unknown(policyNumber);
        }
        return new ToolResult.Answer<>(new CoverageList(
                policyNumber,
                answer.status() == CoveragesAnswer.Status.IN_FORCE
                        ? CoverageList.Status.IN_FORCE
                        : CoverageList.Status.OUTSIDE_PERIOD,
                answer.lines().stream()
                        .map(line -> new CoverageList.Line(
                                AskedCoverage.of(CoverageType.valueOf(line.coverage())),
                                line.deductible().amount()))
                        .toList()));
    }

    // No example number: the model took the example of a description as the number of the insured (lesson 08-05).
    private static <T> ToolResult<T> malformed(String policyNumber) {
        return new ToolResult.Problem<>(
                policyNumber + " não é um número de apólice: ele tem AUR, o ano com quatro dígitos e seis dígitos.",
                "Peça ao segurado para conferir o número da apólice. Não tente outro número.");
    }

    // INC-13: the policy of someone else is answered as one that does not exist, and a malformed number as malformed.
    private static <T> ToolResult<T> someoneElses(String policyNumber) {
        try {
            PolicyNumber.parse(policyNumber);
        } catch (IllegalArgumentException malformedNumber) {
            return malformed(policyNumber);
        }
        return unknown(policyNumber);
    }

    private static <T> ToolResult<T> unknown(String policyNumber) {
        return new ToolResult.Problem<>(
                "Não existe apólice com o número " + policyNumber + ".",
                "Peça ao segurado para conferir o número da apólice. Não afirme cobertura nem franquia.");
    }
}
