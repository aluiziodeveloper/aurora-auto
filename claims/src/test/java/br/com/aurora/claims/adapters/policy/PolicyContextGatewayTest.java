package br.com.aurora.claims.adapters.policy;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.claims.domain.PolicyAssessment;
import br.com.aurora.claims.domain.PolicyCover;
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
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class PolicyContextGatewayTest {

    private final InMemoryPolicyRepository policies = new InMemoryPolicyRepository();
    private final InMemoryVehicleValueTable table = new InMemoryVehicleValueTable();
    private final PolicyContextGateway gateway = new PolicyContextGateway(new PolicyQueries(policies, table));

    PolicyContextGatewayTest() {
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(LocalDate.parse("2026-01-10"), LocalDate.parse("2027-01-10")),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(CoverageType.COLLISION, new Deductible(Money.of("2500.00")))))));
        table.put(LicensePlate.parse("BRA2E19"), Money.of("58400.00"));
    }

    @Test
    void translatesEachAnswerOfThePolicyContext() {
        LocalDate inside = LocalDate.parse("2026-11-02");
        assertThat(gateway.coverFor("AUR-2026-000123", "BRA2E19", inside)).isEqualTo(PolicyCover.COVERED);
        assertThat(gateway.coverFor("AUR-2026-999999", "BRA2E19", inside)).isEqualTo(PolicyCover.POLICY_NOT_FOUND);
        assertThat(gateway.coverFor("AUR-2026-000123", "BRA2E19", LocalDate.parse("2027-01-11")))
                .isEqualTo(PolicyCover.NOT_IN_FORCE);
        assertThat(gateway.coverFor("AUR-2026-000123", "QRS4T56", inside)).isEqualTo(PolicyCover.OTHER_VEHICLE);
    }

    @Test
    void answersTheStartOfTheCoverage() {
        assertThat(gateway.coverageStartOf("AUR-2026-000123")).isEqualTo(LocalDate.parse("2026-01-10"));
    }

    @Test
    void translatesEachAssessmentOfThePolicyContext() {
        LocalDate inside = LocalDate.parse("2026-11-02");
        assertThat(gateway.assess("AUR-2026-000123", inside, Money.of("47300.00")))
                .isEqualTo(new PolicyAssessment.TotalLossIndemnity(Money.of("58400.00")));
        assertThat(gateway.assess("AUR-2026-000123", inside, Money.of("8000.00")))
                .isEqualTo(new PolicyAssessment.RepairIndemnity(Money.of("5500.00")));
        assertThat(gateway.assess("AUR-2026-000123", LocalDate.parse("2027-01-11"), Money.of("8000.00")))
                .isEqualTo(new PolicyAssessment.NotCovered());
    }
}
