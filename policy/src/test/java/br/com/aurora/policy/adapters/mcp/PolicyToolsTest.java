package br.com.aurora.policy.adapters.mcp;

import static org.assertj.core.api.Assertions.assertThat;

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
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The tools of the policy server answer as the tools of the assistant did in module 08: the same statuses, the same
 * problems, the same JSON. The catalog moves to the server; what the model reads does not change (ADR 0009).
 */
class PolicyToolsTest {

    static final Clock TODAY = Clock.fixed(Instant.parse("2026-12-03T12:00:00Z"), ZoneOffset.UTC);

    InMemoryPolicyRepository policies = new InMemoryPolicyRepository();
    PolicyTools tools =
            new PolicyTools(new PolicyQueries(policies, new InMemoryVehicleValueTable()), TODAY, policyNumber -> true);

    @BeforeEach
    void aPolicyWithCollisionAndGlass() {
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31")),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(
                        new Coverage(CoverageType.COLLISION, new Deductible(Money.of("2500.00"))),
                        new Coverage(CoverageType.GLASS, new Deductible(Money.of("500.00")))))));
    }

    @Test
    void aCoverageOfThePolicyComesWithItsDeductible() {
        assertThat(tools.checkCoverage("AUR-2026-000123", AskedCoverage.GLASS))
                .isEqualTo(new ToolResult.Answer<>(new CoverageStatus(
                        "AUR-2026-000123",
                        AskedCoverage.GLASS,
                        CoverageStatus.Status.COVERED,
                        new BigDecimal("500.00"))));
    }

    @Test
    void aCoverageTheyDidNotBuyIsAnAnswerAndNotAProblem() {
        assertThat(tools.checkCoverage("AUR-2026-000123", AskedCoverage.FIRE))
                .isEqualTo(new ToolResult.Answer<>(new CoverageStatus(
                        "AUR-2026-000123", AskedCoverage.FIRE, CoverageStatus.Status.NOT_COVERED, null)));
    }

    // Lesson 08-06: OTHER is the place in the schema for the question that does not fit in it.
    @Test
    void anotherCoverageGoesToAnAdjusterWithNoAnswerAboutIt() {
        assertThat(tools.checkCoverage("AUR-2026-000123", AskedCoverage.OTHER))
                .isInstanceOfSatisfying(
                        ToolResult.Problem.class,
                        problem -> assertThat(problem.instruction()).contains("um atendente da Aurora vai confirmar"));
    }

    @Test
    void aCallWithNoCoverageIsAProblemThatSaysWhatToDo() {
        assertThat(tools.checkCoverage("AUR-2026-000123", null))
                .isEqualTo(new ToolResult.Problem<>(
                        "A chamada veio sem a cobertura.",
                        "Chame checkCoverage de novo com uma das coberturas do esquema; para saber todas, use"
                                + " listCoverages."));
    }

    @Test
    void aMalformedOrUnknownNumberIsAProblemWithNoNumberToCopy() {
        assertThat(tools.checkCoverage("AUR-2026-12345", AskedCoverage.GLASS))
                .isInstanceOfSatisfying(
                        ToolResult.Problem.class,
                        problem -> assertThat(problem.problem())
                                .isEqualTo(
                                        "AUR-2026-12345 não é um número de apólice: ele tem AUR, o ano com quatro dígitos"
                                                + " e seis dígitos."));
        assertThat(tools.listCoverages("AUR-2026-000999"))
                .isInstanceOfSatisfying(
                        ToolResult.Problem.class,
                        problem -> assertThat(problem.problem())
                                .isEqualTo("Não existe apólice com o número AUR-2026-000999."));
    }

    @Test
    void theOpenQuestionGetsEveryCoverageInOneCall() {
        assertThat(tools.listCoverages("AUR-2026-000123"))
                .isEqualTo(new ToolResult.Answer<>(new CoverageList(
                        "AUR-2026-000123",
                        CoverageList.Status.IN_FORCE,
                        List.of(
                                new CoverageList.Line(AskedCoverage.COLLISION, new BigDecimal("2500.00")),
                                new CoverageList.Line(AskedCoverage.GLASS, new BigDecimal("500.00"))))));
    }
}
