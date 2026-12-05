package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.RepairEstimate;
import br.com.aurora.claims.domain.RepairEstimateId;

/**
 * Use case: the assistant asks an adjuster to decide an estimate above the limit (RN02, lesson 15-09). The estimate
 * waits, saved, until the adjuster authorizes it; nothing of the decision lives in the memory of a process.
 */
public final class AwaitAdjuster {

    private final RepairEstimateRepository estimates;

    public AwaitAdjuster(RepairEstimateRepository estimates) {
        this.estimates = estimates;
    }

    public void await(RepairEstimateId id) {
        RepairEstimate estimate = estimates.find(id).orElseThrow(() -> new RepairEstimateNotFound(id));
        estimate.awaitAdjuster();
        estimates.save(estimate);
    }
}
