package br.com.aurora.assistance;

import br.com.aurora.assistance.application.AnalyzeClaim;
import br.com.aurora.assistance.application.ClaimCases;
import br.com.aurora.assistance.domain.ClaimAnalysis;
import br.com.aurora.assistance.domain.ClaimCase;
import br.com.aurora.inspection.application.InspectionRepository;
import br.com.aurora.inspection.domain.Inspection;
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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/**
 * Not part of the build: the analysis of the claim of INC-15 by the coordinator and its four specialists, on the
 * Ollama of the compose (lesson 15-04). The claims API is a fixed answer (the claim after the inspection, already a
 * total loss); the policy and the inspection servers are the ones of module 11, in the JVM of the tests. Every call to
 * the model is printed, with its tokens and its time.
 */
@SpringBootTest
@Import({TestPolicyServer.class, TestAuroraServers.class})
class ClaimAnalysisCheck {

    // When the analysis started: each call prints when it started and ended, from here (lesson 15-06).
    static volatile long started = System.nanoTime();

    static final UUID CLAIM = UUID.fromString("5b0c1f3e-7a2d-4c61-9e8f-0d4a6b2c3e15");

    static final ClaimCase INC_15 = new ClaimCase(
            CLAIM,
            "AUR-2026-000321",
            "RIO4F27",
            LocalDate.parse("2026-12-04"),
            "NEEDS_TOW",
            "TotalLoss",
            new BigDecimal("58400.00"),
            Set.of("EARLY_NOTICE"));

    @TestConfiguration
    static class Setup {

        @Bean
        @Primary
        ClaimCases inc15() {
            return id -> Optional.of(INC_15).filter(claim -> claim.id().equals(id));
        }

        @Bean
        @Primary
        ChatModel measuredModel(OllamaChatModel ollama) {
            return new ChatModel() {
                @Override
                public ChatResponse call(Prompt prompt) {
                    long start = System.nanoTime();
                    ChatResponse response = ollama.call(prompt);
                    Usage usage = response.getMetadata().getUsage();
                    List<String> calls = response.getResults().getFirst().getOutput().getToolCalls().stream()
                            .map(call -> call.name() + " " + call.arguments())
                            .toList();
                    System.out.printf(
                            "  call: %d in, %d out, %d ms (from %d to %d ms)%s%n",
                            usage.getPromptTokens(),
                            usage.getCompletionTokens(),
                            (System.nanoTime() - start) / 1_000_000,
                            (start - started) / 1_000_000,
                            (System.nanoTime() - started) / 1_000_000,
                            calls.isEmpty() ? "" : ", asks " + calls);
                    return response;
                }

                @Override
                public ChatOptions getOptions() {
                    return ollama.getOptions();
                }
            };
        }
    }

    @Autowired
    AnalyzeClaim analyzeClaim;

    @Autowired
    InMemoryPolicyRepository policies;

    @Autowired
    InspectionRepository inspections;

    @Test
    void analyzesTheClaimOfInc15() {
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000321"),
                LicensePlate.parse("RIO4F27"),
                new CoveragePeriod(LocalDate.parse("2026-12-01"), LocalDate.parse("2027-11-30")),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(CoverageType.COLLISION, new Deductible(Money.of("2500.00")))))));
        Inspection inspection = Inspection.schedule(inspections.nextId(), CLAIM, "AUR-2026-000321", "RIO4F27");
        inspection.complete(Money.of("47300.00"));
        inspections.save(inspection);

        System.out.println("== the analysis of " + CLAIM);
        started = System.nanoTime();
        ClaimAnalysis analysis = analyzeClaim.analyze(CLAIM);
        System.out.printf("== done in %d ms%n", (System.nanoTime() - started) / 1_000_000);
        analysis.findings().forEach(finding -> {
            System.out.printf("  %s%n", finding.part());
            finding.facts().forEach((name, value) -> System.out.printf("    fact %s = %s%n", name, value));
            System.out.printf("    summary: %s%n", finding.summary().replaceAll("\\s+", " "));
        });
        System.out.printf("  next step: %s%n", analysis.next());
    }
}
