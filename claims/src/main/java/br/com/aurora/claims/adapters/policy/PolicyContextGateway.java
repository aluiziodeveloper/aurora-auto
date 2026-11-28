package br.com.aurora.claims.adapters.policy;

import br.com.aurora.claims.application.PolicyGateway;
import br.com.aurora.claims.domain.PolicyCover;
import br.com.aurora.policy.application.CoverAnswer;
import br.com.aurora.policy.application.PolicyQueries;
import java.time.LocalDate;

/** Adapter and anticorruption layer: asks the policy context and translates its answer to the claims context. */
public final class PolicyContextGateway implements PolicyGateway {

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
}
