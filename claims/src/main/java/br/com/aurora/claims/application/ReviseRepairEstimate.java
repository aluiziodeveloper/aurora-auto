package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.RepairEstimate;
import br.com.aurora.claims.domain.RepairEstimateId;
import br.com.aurora.shared.domain.Money;
import java.time.Clock;

/**
 * Use case: the shop changes an estimate. The estimate decides what a change is (RN11); the use case saves what the
 * estimate returned, the estimate itself and what it published.
 */
public final class ReviseRepairEstimate {

    private final RepairEstimateRepository estimates;
    private final ClaimEventPublisher publisher;
    private final Clock clock;

    public ReviseRepairEstimate(RepairEstimateRepository estimates, ClaimEventPublisher publisher, Clock clock) {
        this.estimates = estimates;
        this.publisher = publisher;
        this.clock = clock;
    }

    /** Returns the estimate that is open after the change: the same one, or a new one after the authorization. */
    public RepairEstimateId revise(RepairEstimateId id, Money amount) {
        RepairEstimate estimate = estimates.find(id).orElseThrow(() -> new RepairEstimateNotFound(id));
        RepairEstimate open = estimate.revise(estimates.nextId(), amount);
        estimates.save(estimate);
        estimates.save(open);
        publisher.publishPulledFrom(estimate, clock.instant());
        return open.id();
    }
}
