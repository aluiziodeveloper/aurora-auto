package br.com.aurora.policy.domain;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.shared.domain.Money;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The numbers of INC-04: a car of 58,400.00 in the Aurora table, factor 1.00, collision deductible of 2,500.00. */
class PolicyAssessTest {

    private static final Money TABLE_VALUE = Money.of("58400.00");
    private static final LocalDate EVENT = LocalDate.parse("2026-11-02");

    private static Policy policyWith(AdjustmentFactor factor, Coverage... coverages) {
        return new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(LocalDate.parse("2026-01-10"), LocalDate.parse("2027-01-10")),
                factor,
                Coverages.of(List.of(coverages)));
    }

    private static final Coverage COLLISION = new Coverage(CoverageType.COLLISION, new Deductible(Money.of("2500.00")));
    private static final Policy POLICY = policyWith(AdjustmentFactor.of("1.00"), COLLISION);

    @Test
    void rn08_anEstimateOfSeventyFivePercentIsATotalLossThatPaysTheReferenceValue() {
        assertThat(POLICY.assess(TABLE_VALUE, EVENT, Money.of("43800.00")))
                .isEqualTo(new LossAssessment.TotalLoss(Money.of("58400.00")));
    }

    @Test
    void rn05_aPartialLossPaysTheEstimateMinusTheDeductible() {
        assertThat(POLICY.assess(TABLE_VALUE, EVENT, Money.of("29200.00")))
                .isEqualTo(new LossAssessment.PartialLoss(Money.of("26700.00")));
    }

    @Test
    void rn05_anEstimateBelowTheDeductiblePaysNothing() {
        assertThat(POLICY.assess(TABLE_VALUE, EVENT, Money.of("584.00")))
                .isEqualTo(new LossAssessment.PartialLoss(Money.ZERO));
    }

    @Test
    void rn09_theReferenceValueFollowsTheAdjustmentFactor() {
        Policy ninetyPercent = policyWith(AdjustmentFactor.of("0.90"), COLLISION);

        assertThat(ninetyPercent.assess(TABLE_VALUE, EVENT, Money.of("43800.00")))
                .isEqualTo(new LossAssessment.TotalLoss(Money.of("52560.00")));
    }

    @Test
    void aPolicyWithoutCollisionCoverageDoesNotCoverTheLoss() {
        Policy glassOnly =
                policyWith(AdjustmentFactor.of("1.00"), new Coverage(CoverageType.GLASS, new Deductible(Money.ZERO)));

        assertThat(glassOnly.assess(TABLE_VALUE, EVENT, Money.of("29200.00")))
                .isEqualTo(new LossAssessment.NotCovered());
    }

    @Test
    void anEventOutsideThePeriodIsNotCovered() {
        assertThat(POLICY.assess(TABLE_VALUE, LocalDate.parse("2027-01-11"), Money.of("29200.00")))
                .isEqualTo(new LossAssessment.NotCovered());
    }
}
