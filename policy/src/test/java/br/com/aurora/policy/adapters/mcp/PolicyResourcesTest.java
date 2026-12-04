package br.com.aurora.policy.adapters.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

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
import io.modelcontextprotocol.modern.McpException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The summary of the policy is text the assistant attaches for the model (ADR 0009, decision 4), so it is written for
 * the model, in Portuguese, as the tools are: nothing reaches the model that nobody wrote for it (ADR 0007).
 */
class PolicyResourcesTest {

    static final Clock TODAY = Clock.fixed(Instant.parse("2026-12-03T12:00:00Z"), ZoneOffset.UTC);

    InMemoryPolicyRepository policies = new InMemoryPolicyRepository();
    PolicyResources resources = new PolicyResources(
            new PolicyQueries(policies, new InMemoryVehicleValueTable()), TODAY, policyNumber -> true);

    @BeforeEach
    void twoPolicies() {
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31")),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(
                        new Coverage(CoverageType.COLLISION, new Deductible(Money.of("2500.00"))),
                        new Coverage(CoverageType.GLASS, new Deductible(Money.of("500.00")))))));
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2025-000456"),
                LicensePlate.parse("QRS4T56"),
                new CoveragePeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-12-31")),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(CoverageType.THEFT, new Deductible(Money.of("1800.00")))))));
    }

    @Test
    void theSummaryHasThePeriodAndTheCoveragesOfTodayWithNoPlate() {
        assertThat(resources.policy("AUR-2026-000123"))
                .isEqualTo("Apólice AUR-2026-000123, vigente de 01/01/2026 a 31/12/2026. Coberturas hoje: colisão,"
                        + " com franquia de R$ 2.500,00; vidros, com franquia de R$ 500,00.")
                .doesNotContain("BRA2E19");
    }

    @Test
    void aPolicyOutsideThePeriodSaysSoAndHasNoCoverage() {
        assertThat(resources.policy("AUR-2025-000456"))
                .isEqualTo("Apólice AUR-2025-000456, com vigência de 01/01/2025 a 31/12/2025. Hoje ela não está"
                        + " vigente e não tem coberturas.");
    }

    // The spec: a resource that does not exist is the error -32602 with its URI. Any other exception is -32603, an
    // internal error, with the stack in the log of the server (lesson 11-06).
    @Test
    void anUnknownOrMalformedNumberIsTheErrorOfAResourceThatDoesNotExist() {
        for (String number : new String[] {"AUR-2026-000999", "AUR-2026-12345"}) {
            McpException error = catchThrowableOfType(McpException.class, () -> resources.policy(number));

            assertThat(error.error().code()).isEqualTo(-32602);
            assertThat(error.error().message()).isEqualTo("Resource not found");
            assertThat(error.error().data()).isEqualTo(Map.of("uri", "aurora://policies/" + number));
        }
    }
}
