package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.Coverage;
import br.com.aurora.assistance.domain.CoverageStatus;
import java.time.Clock;
import java.time.LocalDate;

/** Use case: does the policy of the insured have a coverage today. The model reaches it through a tool. */
public final class CheckCoverage {

    private final PolicyCoverages policies;
    private final Clock clock;

    public CheckCoverage(PolicyCoverages policies, Clock clock) {
        this.policies = policies;
        this.clock = clock;
    }

    public CoverageStatus check(String policyNumber, Coverage coverage) {
        return policies.statusOf(policyNumber, coverage, LocalDate.now(clock));
    }
}
