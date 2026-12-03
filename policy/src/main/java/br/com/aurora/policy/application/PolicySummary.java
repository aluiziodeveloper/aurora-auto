package br.com.aurora.policy.application;

import java.time.LocalDate;
import java.util.List;

/**
 * The period of a policy, whether it is in force on a date, and its coverages on that date with their deductibles; none
 * outside the period.
 */
public record PolicySummary(LocalDate start, LocalDate end, boolean inForce, List<CoveragesAnswer.Line> coverages) {

    public PolicySummary {
        coverages = List.copyOf(coverages);
    }
}
