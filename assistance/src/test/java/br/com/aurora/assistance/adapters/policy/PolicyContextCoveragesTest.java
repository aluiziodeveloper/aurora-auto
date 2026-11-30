package br.com.aurora.assistance.adapters.policy;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.domain.Coverage;
import br.com.aurora.assistance.domain.CoverageList;
import br.com.aurora.assistance.domain.CoverageStatus;
import br.com.aurora.policy.adapters.memory.InMemoryPolicyRepository;
import br.com.aurora.policy.adapters.memory.InMemoryVehicleValueTable;
import br.com.aurora.policy.application.PolicyQueries;
import br.com.aurora.policy.domain.AdjustmentFactor;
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
import org.junit.jupiter.api.Test;

class PolicyContextCoveragesTest {

    private final InMemoryPolicyRepository policies = new InMemoryPolicyRepository();
    private final PolicyContextCoverages coverages =
            new PolicyContextCoverages(new PolicyQueries(policies, new InMemoryVehicleValueTable()));

    PolicyContextCoveragesTest() {
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(LocalDate.parse("2026-01-10"), LocalDate.parse("2027-01-10")),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new br.com.aurora.policy.domain.Coverage(
                        CoverageType.COLLISION, new Deductible(Money.of("2500.00")))))));
    }

    @Test
    void translatesEachAnswerOfThePolicyContext() {
        LocalDate inside = LocalDate.parse("2026-11-30");
        assertThat(coverages.statusOf("AUR-2026-000123", Coverage.COLLISION, inside))
                .isEqualTo(new CoverageStatus(
                        "AUR-2026-000123",
                        Coverage.COLLISION,
                        CoverageStatus.Status.COVERED,
                        new BigDecimal("2500.00")));
        assertThat(coverages.statusOf("AUR-2026-000123", Coverage.GLASS, inside))
                .isEqualTo(
                        new CoverageStatus("AUR-2026-000123", Coverage.GLASS, CoverageStatus.Status.NOT_COVERED, null));
        assertThat(coverages.statusOf("AUR-2026-000123", Coverage.COLLISION, LocalDate.parse("2027-01-11")))
                .isEqualTo(new CoverageStatus(
                        "AUR-2026-000123", Coverage.COLLISION, CoverageStatus.Status.OUTSIDE_PERIOD, null));
        assertThat(coverages.statusOf("AUR-2026-999999", Coverage.COLLISION, inside))
                .isEqualTo(new CoverageStatus(
                        "AUR-2026-999999", Coverage.COLLISION, CoverageStatus.Status.UNKNOWN_POLICY, null));
    }

    @Test
    void translatesTheCoveragesOfThePolicy() {
        assertThat(coverages.coveragesOf("AUR-2026-000123", LocalDate.parse("2026-11-30")))
                .isEqualTo(new CoverageList(
                        "AUR-2026-000123",
                        CoverageList.Status.IN_FORCE,
                        List.of(new CoverageList.Line(Coverage.COLLISION, new BigDecimal("2500.00")))));
        assertThat(coverages.coveragesOf("AUR-2026-000123", LocalDate.parse("2027-01-11")))
                .isEqualTo(new CoverageList("AUR-2026-000123", CoverageList.Status.OUTSIDE_PERIOD, List.of()));
        assertThat(coverages.coveragesOf("AUR-2026-999999", LocalDate.parse("2026-11-30")))
                .isEqualTo(new CoverageList("AUR-2026-999999", CoverageList.Status.UNKNOWN_POLICY, List.of()));
    }

    // The policy context refuses a malformed number with an exception; the assistant gets a status, the answer it can
    // explain to the insured (lesson 08-06).
    @Test
    void translatesAMalformedNumberIntoAStatus() {
        LocalDate inside = LocalDate.parse("2026-11-30");
        assertThat(coverages.statusOf("AUR-2026-12345", Coverage.GLASS, inside))
                .isEqualTo(new CoverageStatus(
                        "AUR-2026-12345", Coverage.GLASS, CoverageStatus.Status.INVALID_POLICY_NUMBER, null));
        assertThat(coverages.coveragesOf("AUR-2026-12345", inside))
                .isEqualTo(new CoverageList("AUR-2026-12345", CoverageList.Status.INVALID_POLICY_NUMBER, List.of()));
    }
}
