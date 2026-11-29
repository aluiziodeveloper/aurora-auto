package br.com.aurora.claims.adapters.policy;

import br.com.aurora.claims.application.CoverageStarts;
import br.com.aurora.claims.application.PolicyAssessments;
import br.com.aurora.claims.application.PolicyGateway;
import br.com.aurora.claims.domain.PolicyAssessment;
import br.com.aurora.claims.domain.PolicyCover;
import br.com.aurora.policy.application.CoverAnswer;
import br.com.aurora.policy.application.IndemnityAnswer;
import br.com.aurora.policy.application.PolicyQueries;
import br.com.aurora.shared.domain.Money;
import java.time.LocalDate;

/** Adapter and anticorruption layer: asks the policy context and translates its answers to the claims context. */
public final class PolicyContextGateway implements PolicyGateway, PolicyAssessments, CoverageStarts {

    private final PolicyQueries policies;

    public PolicyContextGateway(PolicyQueries policies) {
        this.policies = policies;
    }

    @Override
    public PolicyCover coverFor(String policyNumber, String plate, LocalDate eventDate) {
        CoverAnswer answer = policies.coverFor(policyNumber, plate, eventDate);
        return switch (answer) {
            case COVERED -> PolicyCover.COVERED;
            case UNKNOWN_POLICY -> PolicyCover.POLICY_NOT_FOUND;
            case OUTSIDE_PERIOD -> PolicyCover.NOT_IN_FORCE;
            case OTHER_VEHICLE -> PolicyCover.OTHER_VEHICLE;
        };
    }

    @Override
    public PolicyAssessment assess(String policyNumber, LocalDate eventDate, Money repairEstimate) {
        IndemnityAnswer answer = policies.indemnityFor(policyNumber, eventDate, repairEstimate);
        return switch (answer.loss()) {
            case TOTAL -> new PolicyAssessment.TotalLossIndemnity(answer.indemnity());
            case PARTIAL -> new PolicyAssessment.RepairIndemnity(answer.indemnity());
            case NOT_COVERED -> new PolicyAssessment.NotCovered();
        };
    }

    @Override
    public LocalDate coverageStartOf(String policyNumber) {
        return policies.coverageStartOf(policyNumber);
    }
}
