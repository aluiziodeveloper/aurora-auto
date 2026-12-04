package br.com.aurora.policy.adapters.mcp;

import br.com.aurora.policy.application.CoveragesAnswer;
import br.com.aurora.policy.application.PolicyQueries;
import br.com.aurora.policy.application.PolicySummary;
import io.modelcontextprotocol.modern.McpException;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.springframework.ai.mcp.annotation.McpResource;

/**
 * The resources of the policy server: data the code of the assistant asks for and attaches, and not the model (ADR 0009,
 * decision 4). The summary is text written for the model, as the tools are; the plate stays out (lesson 06-10).
 */
public final class PolicyResources {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final PolicyQueries policies;
    private final Clock clock;
    // RN03 (lesson 13-08): whether who calls may read the data of a policy. The server knows, from the token.
    private final Predicate<String> mayReadPolicy;

    public PolicyResources(PolicyQueries policies, Clock clock, Predicate<String> mayReadPolicy) {
        this.policies = policies;
        this.clock = clock;
        this.mayReadPolicy = mayReadPolicy;
    }

    @McpResource(
            uri = "aurora://policies/{policyNumber}",
            name = "policy",
            description = "Resumo da apólice: vigência e coberturas de hoje, cada uma com a franquia em reais.",
            mimeType = "text/plain")
    public String policy(String policyNumber) {
        // INC-13: the policy of someone else is answered as one that does not exist.
        if (!mayReadPolicy.test(policyNumber)) {
            throw notFound(policyNumber);
        }
        PolicySummary summary;
        try {
            summary = policies.summaryOf(policyNumber, LocalDate.now(clock)).orElseThrow(() -> notFound(policyNumber));
        } catch (IllegalArgumentException malformedNumber) {
            throw notFound(policyNumber);
        }
        String period = DAY.format(summary.start()) + " a " + DAY.format(summary.end());
        if (!summary.inForce()) {
            return "Apólice " + policyNumber + ", com vigência de " + period
                    + ". Hoje ela não está vigente e não tem coberturas.";
        }
        return "Apólice " + policyNumber + ", vigente de " + period + ". Coberturas hoje: "
                + summary.coverages().stream().map(PolicyResources::line).collect(Collectors.joining("; ")) + ".";
    }

    // The spec asks for -32602 with the URI. Any other exception becomes -32603, an internal error: the code of the
    // assistant cannot tell a policy that does not exist from a server that broke.
    private static McpException notFound(String policyNumber) {
        return McpException.invalidParams("Resource not found", Map.of("uri", "aurora://policies/" + policyNumber));
    }

    private static String line(CoveragesAnswer.Line line) {
        return name(line.coverage()) + ", com franquia de "
                + reais(line.deductible().amount());
    }

    private static String name(String coverage) {
        return switch (coverage) {
            case "COLLISION" -> "colisão";
            case "THEFT" -> "roubo ou furto";
            case "FIRE" -> "incêndio";
            case "GLASS" -> "vidros";
            case "THIRD_PARTY" -> "danos a terceiros";
            default -> throw new IllegalStateException("No name in the summary for " + coverage);
        };
    }

    private static String reais(BigDecimal amount) {
        return "R$ "
                + new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.of("pt", "BR"))).format(amount);
    }
}
