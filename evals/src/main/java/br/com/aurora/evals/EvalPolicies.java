package br.com.aurora.evals;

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

/**
 * The policies the evaluations ask about, saved by whoever runs them: one with collision only (the policy of the
 * course since lesson 06-01), one with three coverages, and one whose period has ended.
 */
public final class EvalPolicies {

    /** The day of the golden dataset: the statuses are the ones of this day. */
    public static final LocalDate AS_OF = LocalDate.of(2026, 12, 7);

    public static final List<Policy> ALL = List.of(
            policy(
                    "AUR-2026-000123",
                    "BRA2E19",
                    LocalDate.of(2026, 6, 1),
                    LocalDate.of(2027, 5, 31),
                    List.of(coverage(CoverageType.COLLISION, "2500.00"))),
            policy(
                    "AUR-2026-000789",
                    "QXJ4B21",
                    LocalDate.of(2026, 9, 15),
                    LocalDate.of(2027, 9, 14),
                    List.of(
                            coverage(CoverageType.COLLISION, "3000.00"),
                            coverage(CoverageType.THEFT, "3000.00"),
                            coverage(CoverageType.GLASS, "400.00"))),
            policy(
                    "AUR-2025-000321",
                    "RTA1C35",
                    LocalDate.of(2025, 3, 1),
                    LocalDate.of(2026, 2, 28),
                    List.of(coverage(CoverageType.COLLISION, "2500.00"), coverage(CoverageType.GLASS, "400.00"))));

    private EvalPolicies() {}

    private static Policy policy(
            String number, String plate, LocalDate start, LocalDate end, List<Coverage> coverages) {
        return new Policy(
                PolicyNumber.parse(number),
                LicensePlate.parse(plate),
                new CoveragePeriod(start, end),
                AdjustmentFactor.of("1.00"),
                Coverages.of(coverages));
    }

    private static Coverage coverage(CoverageType type, String deductible) {
        return new Coverage(type, new Deductible(Money.of(deductible)));
    }
}
