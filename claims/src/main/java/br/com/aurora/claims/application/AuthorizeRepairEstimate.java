package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.RepairEstimate;
import br.com.aurora.claims.domain.RepairEstimateId;

/** Use case: the adjustment authorizes an open estimate. From here on, a change is a new estimate (RN11). */
public final class AuthorizeRepairEstimate {

    private final RepairEstimateRepository estimates;

    public AuthorizeRepairEstimate(RepairEstimateRepository estimates) {
        this.estimates = estimates;
    }

    public void authorize(RepairEstimateId id) {
        RepairEstimate estimate = estimates.find(id).orElseThrow(() -> new RepairEstimateNotFound(id));
        estimate.authorize();
        estimates.save(estimate);
    }
}
