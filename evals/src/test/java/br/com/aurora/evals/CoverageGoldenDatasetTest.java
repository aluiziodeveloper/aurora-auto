package br.com.aurora.evals;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.evals.GoldenCase.Status;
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

class CoverageGoldenDatasetTest {

    static final LocalDate AS_OF = LocalDate.of(2026, 12, 7);

    static Policy collisionOnly(String number, LocalDate start, LocalDate end) {
        return new Policy(
                PolicyNumber.parse(number),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(start, end),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(CoverageType.COLLISION, new Deductible(Money.of("2500.00"))))));
    }

    static final Policy IN_FORCE =
            collisionOnly("AUR-2026-000123", LocalDate.of(2026, 6, 1), LocalDate.of(2027, 5, 31));
    static final Policy EXPIRED = collisionOnly("AUR-2025-000321", LocalDate.of(2025, 3, 1), LocalDate.of(2026, 2, 28));

    @Test
    void asksEveryCoverageOfEveryPolicy() {
        List<GoldenCase> cases = CoverageGoldenDataset.generate(List.of(IN_FORCE, EXPIRED), AS_OF);

        assertThat(cases).hasSize(2 * CoverageType.values().length);
        assertThat(cases).allSatisfy(c -> assertThat(c.question()).contains(c.policyNumber()));
    }

    @Test
    void theCoverageThePolicyHasIsCoveredWithItsDeductible() {
        GoldenCase collision = caseOf(IN_FORCE, CoverageType.COLLISION);

        assertThat(collision.expected()).isEqualTo(Status.COVERED);
        assertThat(collision.deductible()).isEqualByComparingTo("2500.00");
    }

    @Test
    void theCoverageThePolicyLacksIsNotCoveredAndHasNoDeductible() {
        GoldenCase glass = caseOf(IN_FORCE, CoverageType.GLASS);

        assertThat(glass.expected()).isEqualTo(Status.NOT_COVERED);
        assertThat(glass.deductible()).isNull();
    }

    @Test
    void aPolicyOutOfItsPeriodCoversNothingNotEvenWhatItHas() {
        // RN01: the policy covers only inside its period; collision is in the policy, and still not covered today.
        GoldenCase collision = caseOf(EXPIRED, CoverageType.COLLISION);

        assertThat(collision.expected()).isEqualTo(Status.OUTSIDE_PERIOD);
        assertThat(collision.deductible()).isNull();
    }

    static GoldenCase caseOf(Policy policy, CoverageType type) {
        return CoverageGoldenDataset.generate(List.of(policy), AS_OF).stream()
                .filter(c -> c.coverage() == type)
                .findFirst()
                .orElseThrow();
    }
}
