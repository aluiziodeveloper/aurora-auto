package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.CoverageList;
import java.time.Clock;
import java.time.LocalDate;

/** Use case: which coverages the policy of the insured has today. The model reaches it through a tool. */
public final class ListCoverages {

    private final PolicyCoverageLists policies;
    private final Clock clock;

    public ListCoverages(PolicyCoverageLists policies, Clock clock) {
        this.policies = policies;
        this.clock = clock;
    }

    public CoverageList list(String policyNumber) {
        return policies.coveragesOf(policyNumber, LocalDate.now(clock));
    }
}
